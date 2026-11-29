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
    const r = await pool.query('select blocked from users where id=$1', [req.user.sub]);
    if (!r.rowCount) return res.status(401).json({ error: 'الحساب مش موجود' });
    if (r.rows[0].blocked) return res.status(403).json({ error: 'الحساب موقوف' });
    next();
  } catch {
    return res.status(401).json({ error: 'الجلسة انتهت، سجّل دخول تاني' });
  }
}

async function adminOnly(req, res, next) {
  const r = await pool.query('select 1 from admins where user_id=$1', [req.user.sub]);
  if (!r.rowCount) return res.status(403).json({ error: 'الحساب ده مش أدمن' });
  next();
}

app.get('/health', async (_req, res) => {
  try { await pool.query('select 1'); res.json({ ok: true, ts: Date.now() }); }
  catch { res.status(500).json({ ok: false }); }
});

app.post('/api/v1/auth/register', authLimiter, async (req, res) => {
  const email = String(req.body.email || '').trim().toLowerCase();
  const password = String(req.body.password || '');
  if (!EMAIL_RE.test(email)) return res.status(400).json({ error: 'بريد إلكتروني غير صحيح' });
  if (password.length < 6) return res.status(400).json({ error: 'كلمة المرور 6 أحرف على الأقل' });
  try {
    const hash = await bcrypt.hash(password, 10);
    const r = await pool.query(
      'insert into users (email, pass_hash) values ($1,$2) returning id, email',
      [email, hash]
    );
    res.status(201).json({ token: sign(r.rows[0], false), email: r.rows[0].email, admin: false });
  } catch (e) {
    if (e.code === '23505' || e.code === '23000') return res.status(409).json({ error: 'البريد ده مستخدم بالفعل' });
    console.error(e);
    res.status(500).json({ error: 'خطأ في السيرفر' });
  }
});

app.post('/api/v1/auth/login', authLimiter, async (req, res) => {
  const email = String(req.body.email || '').trim().toLowerCase();
  const password = String(req.body.password || '');
  const r = await pool.query('select id, email, pass_hash, blocked from users where lower(email)=$1', [email]);
  if (!r.rowCount) return res.status(401).json({ error: 'البريد أو كلمة المرور غلط' });
  const u = r.rows[0];
  const ok = await bcrypt.compare(password, u.pass_hash);
  if (!ok) return res.status(401).json({ error: 'البريد أو كلمة المرور غلط' });
  if (u.blocked) return res.status(403).json({ error: 'الحساب موقوف' });
  const a = await pool.query('select 1 from admins where user_id=$1', [u.id]);
  res.json({ token: sign(u, a.rowCount > 0), email: u.email, admin: a.rowCount > 0 });
});

app.get('/api/v1/me', auth, async (req, res) => {
  const r = await pool.query('select id, email, income, expense, tx_count, blocked, created_at, subs_enabled, old_enabled from users where id=$1', [req.user.sub]);
  if (!r.rowCount) return res.status(404).json({ error: 'الحساب مش موجود' });
  const u = r.rows[0];
  res.json({
    id: u.id, email: u.email,
    income: Number(u.income), expense: Number(u.expense),
    count: u.tx_count, blocked: u.blocked, created: u.created_at, subs_enabled: u.subs_enabled, old_enabled: u.old_enabled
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
  const u = await pool.query('select id, email, income, expense, tx_count, blocked, created_at, subs_enabled, old_enabled from users where id=$1', [req.params.id]);
  if (!u.rowCount) return res.status(404).json({ error: 'المستخدم مش موجود' });
  const d = await pool.query(
    `select d.id,d.label,d.phone,d.platform,d.last_seen,
            coalesce(sum(t.amount) filter (where t.kind='IN'),0) income,
            coalesce(sum(t.amount) filter (where t.kind='OUT'),0) expense, count(t.seq)::int count
     from devices d left join transactions t on t.device_id=d.id where d.user_id=$1 group by d.id order by d.created_at`, [req.params.id]);
  const x = u.rows[0];
  res.json({ id: x.id, email: x.email, income: Number(x.income), expense: Number(x.expense), count: x.tx_count, blocked: x.blocked,
    created: x.created_at, subs_enabled: x.subs_enabled, old_enabled: x.old_enabled,
    devices: d.rows.map(r => ({ ...r, income: Number(r.income), expense: Number(r.expense) })) });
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
