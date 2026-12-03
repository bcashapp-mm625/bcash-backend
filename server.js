require('dotenv').config();
const express = require('express');
const helmet = require('helmet');
const cors = require('cors');
const rateLimit = require('express-rate-limit');
const bcrypt = require('bcryptjs');
const jwt = require('jsonwebtoken');
const { Pool } = require('pg');

const app = express();
app.set('trust proxy', 1);
app.use(helmet());
app.use(cors({ origin: '*' }));
app.use(express.json({ limit: '1mb' }));

const JWT_SECRET = process.env.JWT_SECRET;
if (!JWT_SECRET || JWT_SECRET.length < 32) {
  console.error('JWT_SECRET missing or shorter than 32 chars');
  process.exit(1);
}

const pool = new Pool({
  connectionString: process.env.DATABASE_URL,
  ssl: process.env.PGSSL === 'off' ? false : { rejectUnauthorized: false },
  max: Number(process.env.PG_POOL || 10),
  idleTimeoutMillis: 30000
});

const authLimiter = rateLimit({ windowMs: 60_000, max: 20, standardHeaders: true, legacyHeaders: false });
const apiLimiter = rateLimit({ windowMs: 60_000, max: 120 });

const EMAIL_RE = /^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/;

function sign(user, isAdmin) {
  return jwt.sign({ sub: user.id, email: user.email, adm: isAdmin }, JWT_SECRET, { expiresIn: '90d' });
}

async function auth(req, res, next) {
  const h = req.headers.authorization || '';
  const t = h.startsWith('Bearer ') ? h.slice(7) : null;
  if (!t) return res.status(401).json({ error: 'مطلوب تسجيل الدخول' });
  try {
    req.user = jwt.verify(t, JWT_SECRET);
    const r = await pool.query('select blocked, extract(epoch from sessions_valid_after) as sva from users where id=$1', [req.user.sub]);
    if (!r.rowCount) return res.status(401).json({ error: 'الحساب مش موجود' });
    if (r.rows[0].blocked) return res.status(403).json({ error: 'الحساب موقوف' });
    if (r.rows[0].sva && (req.user.iat || 0) < Math.floor(Number(r.rows[0].sva))) return res.status(401).json({ error: 'الجلسة انتهت، سجّل دخول تاني' });
    next();
  } catch {
    return res.status(401).json({ error: 'الجلسة انتهت، سجّل دخول تاني' });
  }
}

const T = require('./totp');
const ADMIN_ALLOW = {
  support: (m, u) => /\/admin\/support/.test(u) || (m === 'GET' && /\/admin\/(users|stats)/.test(u)),
  finance: (m, u) => /\/admin\/(plans|subscriptions)/.test(u) || /\/admin\/users\/[^/]+\/subscription/.test(u) || (m === 'GET' && /\/admin\/(users|stats)/.test(u))
};
async function adminOnly(req, res, next) {
  const r = await pool.query('select role, totp_on from admins where user_id=$1', [req.user.sub]);
  if (!r.rowCount) return res.status(403).json({ error: 'الحساب ده مش أدمن' });
  const { role, totp_on } = r.rows[0];
  const url = req.originalUrl.split('?')[0];
  req.adminRole = role;
  const is2fa = /\/admin\/2fa/.test(url);
  if (role !== 'super' && !is2fa && !(ADMIN_ALLOW[role] && ADMIN_ALLOW[role](req.method, url))) return res.status(403).json({ error: 'صلاحيتك مش كفاية للإجراء ده' });
  if (!is2fa && !totp_on) {
    const m = await pool.query("select v from admin_settings where k='mandatory_2fa'");
    if (m.rows[0] && m.rows[0].v === '1') return res.status(403).json({ error: 'لازم تفعّل التحقق بخطوتين الأول', need_enroll: true });
  }
  if (req.method !== 'GET' || /\/admin\/users\/[0-9a-f-]{36}/.test(url)) {
    res.on('finish', () => {
      const meta = req._auditMeta || (Buffer.isBuffer(req.body) ? 'raw ' + req.body.length : JSON.stringify(Object.keys(req.body || {})).slice(0, 300));
      pool.query('insert into admin_audit (admin_id, admin_email, role, method, path, status, ip, meta) values ($1,$2,$3,$4,$5,$6,$7,$8)',
        [req.user.sub, req.user.email, role, req.method, url.slice(0, 200), res.statusCode, req.ip, meta]).catch(() => {});
    });
  }
  next();
}
async function adminLoginGate(userId, req, res) {
  const a = await pool.query('select totp_on, totp_secret from admins where user_id=$1', [userId]);
  if (!a.rowCount) return true;
  if (a.rows[0].totp_on && !T.verify(a.rows[0].totp_secret, req.body.code)) { res.status(401).json({ error: 'مطلوب رمز التحقق بخطوتين', need2fa: true }); return false; }
  return true;
}

const BUILD = '1.103.0';
app.get('/health', async (_req, res) => {
  // build: بصمة بسيطة من كود السيرفر نفسه، بتخلّي التحقق من إن النسخة الجديدة اتنشرت ممكن من غير تسجيل دخول
  try { await pool.query('select 1'); res.json({ ok: true, ts: Date.now(), build: BUILD }); }
  catch { res.status(500).json({ ok: false }); }
});

const GOOGLE_WEB_CLIENT_ID = process.env.GOOGLE_WEB_CLIENT_ID || '73802983175-huocmj9iek9jrlf4i2e7q6b95dlf430h.apps.googleusercontent.com';
const USER_RE = /^[a-zA-Z0-9_.]{3,24}$/;
const cl = (v, n) => String(v == null ? '' : v).trim().slice(0, n);

const hwOf = (req) => cl(req.body && req.body.hw, 64).replace(/[^\w-]/g, '');
const hwBanned = async (hw) => !!hw && (await pool.query("select 1 from banned_identities where kind='hw' and value=$1", [hw])).rowCount > 0;

app.post('/api/v1/auth/register', authLimiter, async (req, res) => {
  const email = String(req.body.email || '').trim().toLowerCase();
  const password = String(req.body.password || '');
  const name = cl(req.body.name, 60);
  const username = cl(req.body.username, 24) || null;
  const phone = cl(req.body.phone, 20).replace(/[^\d+]/g, '');
  if (!EMAIL_RE.test(email)) return res.status(400).json({ error: 'بريد إلكتروني غير صحيح' });
  if (password.length < 6) return res.status(400).json({ error: 'كلمة المرور 6 أحرف على الأقل' });
  if (username && !USER_RE.test(username)) return res.status(400).json({ error: 'اسم المستخدم 3-24 حرف إنجليزي أو أرقام أو _ .' });
  try {
    if (await hwBanned(hwOf(req))) return res.status(403).json({ error: 'الجهاز ده محظور' });
    const bn = await pool.query("select 1 from banned_identities where (kind='email' and value=$1) or (kind='phone' and value=$2 and $2<>'')", [email, phone]);
    if (bn.rowCount) return res.status(403).json({ error: 'الحساب ده محظور' });
    const hash = await bcrypt.hash(password, 10);
    const r = await pool.query(
      'insert into users (email, pass_hash, name, username, phone, hw) values ($1,$2,$3,$4,$5,$6) returning id, email',
      [email, hash, name, username, phone, hwOf(req)]
    );
    res.status(201).json({ token: sign(r.rows[0], false), email: r.rows[0].email, admin: false });
  } catch (e) {
    if (e.code === '23505' || e.code === '23000') return res.status(409).json({ error: String(e.constraint || '').includes('username') ? 'اسم المستخدم ده محجوز' : 'البريد ده مستخدم بالفعل' });
    console.error(e);
    res.status(500).json({ error: 'خطأ في السيرفر' });
  }
});

app.post('/api/v1/auth/google', authLimiter, async (req, res) => {
  try {
    const idt = String(req.body.id_token || '');
    if (!idt) return res.status(400).json({ error: 'توكن ناقص' });
    const r = await fetch('https://oauth2.googleapis.com/tokeninfo?id_token=' + encodeURIComponent(idt));
    const g = await r.json();
    if (!r.ok || g.aud !== GOOGLE_WEB_CLIENT_ID || !['accounts.google.com', 'https://accounts.google.com'].includes(g.iss) || String(g.email_verified) !== 'true' || !g.email)
      return res.status(401).json({ error: 'تسجيل جوجل فشل' });
    if (await hwBanned(hwOf(req))) return res.status(403).json({ error: 'الجهاز ده محظور' });
    const email = String(g.email).toLowerCase();
    let u = await pool.query('select id, email, blocked from users where lower(email)=$1', [email]);
    if (!u.rowCount) {
      const hash = await bcrypt.hash(require('crypto').randomBytes(24).toString('hex'), 10);
      u = await pool.query('insert into users (email, pass_hash, name, google_sub, phone) values ($1,$2,$3,$4,$5) returning id, email, blocked',
        [email, hash, cl(req.body.name, 60) || cl(g.name, 60), g.sub, cl(req.body.phone, 20).replace(/[^\d+]/g, '')]);
    } else {
      await pool.query("update users set google_sub=coalesce(google_sub,$2), name=case when name='' then $3 else name end where id=$1", [u.rows[0].id, g.sub, cl(g.name, 60)]);
    }
    const x = u.rows[0];
    if (x.blocked) return res.status(403).json({ error: 'الحساب موقوف' });
    if (hwOf(req)) await pool.query('update users set hw=$2 where id=$1', [x.id, hwOf(req)]);
    if (!(await adminLoginGate(x.id, req, res))) return;
    const a = await pool.query('select 1 from admins where user_id=$1', [x.id]);
    res.json({ token: sign(x, a.rowCount > 0), email: x.email, admin: a.rowCount > 0 });
  } catch (e) { console.error(e); res.status(500).json({ error: 'خطأ في السيرفر' }); }
});

app.post('/api/v1/auth/login', authLimiter, async (req, res) => {
  const id = String(req.body.email || '').trim().toLowerCase();
  const password = String(req.body.password || '');
  const ph = id.replace(/[^\d+]/g, '');
  const r = await pool.query(
    "select id, email, pass_hash, blocked from users where lower(email)=$1 or lower(username)=$1 or ($2 <> '' and length($2) >= 8 and phone=$2) limit 5", [id, ph]);
  if (!r.rowCount) return res.status(401).json({ error: 'البيانات أو كلمة المرور غلط' });
  let u = null;
  for (const x of r.rows) { if (await bcrypt.compare(password, x.pass_hash)) { u = x; break; } }
  if (!u) return res.status(401).json({ error: 'البيانات أو كلمة المرور غلط' });
  if (u.blocked) return res.status(403).json({ error: 'الحساب موقوف' });
  if (await hwBanned(hwOf(req))) return res.status(403).json({ error: 'الجهاز ده محظور' });
  if (hwOf(req)) await pool.query('update users set hw=$2 where id=$1', [u.id, hwOf(req)]);
  if (!(await adminLoginGate(u.id, req, res))) return;
  const a = await pool.query('select 1 from admins where user_id=$1', [u.id]);
  res.json({ token: sign(u, a.rowCount > 0), email: u.email, admin: a.rowCount > 0 });
});

app.get('/api/v1/me', auth, async (req, res) => {
  const r = await pool.query('select id, email, income, expense, tx_count, blocked, created_at, subs_enabled, old_enabled, sub_until, sub_features from users where id=$1', [req.user.sub]);
  if (!r.rowCount) return res.status(404).json({ error: 'الحساب مش موجود' });
  const u = r.rows[0];
  res.json({
    id: u.id, email: u.email,
    income: Number(u.income), expense: Number(u.expense),
    count: u.tx_count, blocked: u.blocked, created: u.created_at, subs_enabled: u.subs_enabled, old_enabled: u.old_enabled, sub_until: u.sub_until, sub_features: u.sub_features
  });
});

app.post('/api/v1/sync/totals', apiLimiter, auth, async (req, res) => {
  const income = Number(req.body.income || 0);
  const expense = Number(req.body.expense || 0);
  const count = parseInt(req.body.count || 0, 10);
  if (!Number.isFinite(income) || !Number.isFinite(expense) || !Number.isFinite(count)) {
    return res.status(400).json({ error: 'قيم غير صحيحة' });
  }
  await pool.query(
    'update users set income=$2, expense=$3, tx_count=$4, updated_at=now() where id=$1',
    [req.user.sub, income, expense, count]
  );
  res.json({ ok: true });
});

// ---------- admin ----------
app.get('/api/v1/admin/users', apiLimiter, auth, adminOnly, async (req, res) => {
  const limit = Math.min(Math.max(parseInt(req.query.limit || '100', 10) || 100, 1), 500);
  const offset = Math.max(parseInt(req.query.offset || '0', 10) || 0, 0);
  const q = String(req.query.q || '').trim().toLowerCase();
  const r = q
    ? await pool.query(
        'select id, email, income, expense, tx_count, blocked, created_at, subs_enabled, old_enabled from users where lower(email) like $1 order by created_at desc limit $2 offset $3',
        [q + '%', limit, offset])
    : await pool.query(
        'select id, email, income, expense, tx_count, blocked, created_at, subs_enabled, old_enabled from users order by created_at desc limit $1 offset $2',
        [limit, offset]);
  const total = await pool.query('select count(*)::int as n from users');
  res.json({
    total: total.rows[0].n,
    users: r.rows.map(u => ({
      id: u.id, email: u.email, income: Number(u.income), expense: Number(u.expense),
      count: u.tx_count, blocked: u.blocked, created: u.created_at, subs_enabled: u.subs_enabled, old_enabled: u.old_enabled
    }))
  });
});

app.patch('/api/v1/admin/users/:id/blocked', apiLimiter, auth, adminOnly, async (req, res) => {
  const blocked = !!req.body.blocked;
  const r = await pool.query('update users set blocked=$2, updated_at=now() where id=$1 returning id', [req.params.id, blocked]);
  if (!r.rowCount) return res.status(404).json({ error: 'المستخدم مش موجود' });
  res.json({ ok: true, blocked });
});

app.get('/api/v1/admin/users/:id', apiLimiter, auth, adminOnly, async (req, res) => {
  const u = await pool.query('select id, email, name, username, phone, sub_until, income, expense, tx_count, blocked, created_at, subs_enabled, old_enabled from users where id=$1', [req.params.id]);
  if (!u.rowCount) return res.status(404).json({ error: 'المستخدم مش موجود' });
  const d = await pool.query(
    `select d.id,d.label,d.phone,d.platform,d.last_seen,
            coalesce(sum(t.amount) filter (where t.kind='IN'),0) income,
            coalesce(sum(t.amount) filter (where t.kind='OUT'),0) expense, count(t.seq)::int count
     from devices d left join transactions t on t.device_id=d.id where d.user_id=$1 group by d.id order by d.created_at`, [req.params.id]);
  const x = u.rows[0];
  const rt = await pool.query('select kind, amount, party, sender, phone, ts from transactions where user_id=$1 order by ts desc limit 40', [req.params.id]);
  res.json({ recent: rt.rows.map(r => ({ ...r, amount: Number(r.amount) })), id: x.id, email: x.email, sub_until: x.sub_until, name: x.name, username: x.username, phone: x.phone, income: Number(x.income), expense: Number(x.expense), count: x.tx_count, blocked: x.blocked,
    created: x.created_at, subs_enabled: x.subs_enabled, old_enabled: x.old_enabled,
    devices: await (async () => { const b = await pool.query('select device_id, wallet, amount, ts from wallet_balances where device_id = any($1::uuid[]) order by wallet', [d.rows.map(r => r.id)]); return d.rows.map(r => ({ ...r, income: Number(r.income), expense: Number(r.expense), balances: b.rows.filter(w => w.device_id === r.id).map(w => ({ wallet: w.wallet, amount: Number(w.amount), ts: w.ts })) })); })() });
});

app.patch('/api/v1/admin/users/:id/flags', apiLimiter, auth, adminOnly, async (req, res) => {
  const b = req.body || {};
  const r = await pool.query(
    'update users set subs_enabled=coalesce($2,subs_enabled), old_enabled=coalesce($3,old_enabled), updated_at=now() where id=$1 returning subs_enabled, old_enabled',
    [req.params.id, typeof b.subs_enabled === 'boolean' ? b.subs_enabled : null, typeof b.old_enabled === 'boolean' ? b.old_enabled : null]);
  if (!r.rowCount) return res.status(404).json({ error: 'المستخدم مش موجود' });
  res.json({ ok: true, ...r.rows[0] });
});

// make an existing account an admin: set ADMIN_EMAIL + ADMIN_PASSWORD and restart
async function ensureAdmin() {
  const email = (process.env.ADMIN_EMAIL || '').trim().toLowerCase();
  const pass = process.env.ADMIN_PASSWORD || '';
  if (!email || pass.length < 6) return;
  try { const l = await pool.query('select 1 from admin_account_lock limit 1'); if (l.rowCount) { console.log('admin managed in-app, env ignored'); return; } } catch (e) { /* table not created yet */ }
  const hash = await bcrypt.hash(pass, 10);
  const r = await pool.query(
    `insert into users (email, pass_hash) values ($1,$2)
     on conflict (email) do update set pass_hash = excluded.pass_hash
     returning id`,
    [email, hash]
  );
  await pool.query('insert into admins (user_id) values ($1) on conflict do nothing', [r.rows[0].id]);
  console.log('admin ready:', email);
}

require('./routes2')(app, { pool, auth, adminOnly, apiLimiter });
require('./routes3')(app, { pool, auth, adminOnly, apiLimiter });
require('./routes4')(app, { pool, auth, adminOnly, apiLimiter });
require('./routes5')(app, { pool, auth, adminOnly, apiLimiter });
require('./routes6')(app, { pool, auth, adminOnly, apiLimiter });
require('./routes7')(app, { pool, auth, adminOnly, apiLimiter });
require('./routes8')(app, { pool, auth, adminOnly, apiLimiter });
const path = require('path');
app.use(express.static(path.join(__dirname, 'public')));

if (process.env.VERCEL) {
  const ready = ensureAdmin().catch(e => console.error('ensureAdmin', e));
  module.exports = (req, res) => ready.then(() => app(req, res));
} else {
  const port = process.env.PORT || 8080;
  app.listen(port, () => console.log('B Cash API on :' + port));
  ensureAdmin().catch(e => console.error('ensureAdmin', e));
}
