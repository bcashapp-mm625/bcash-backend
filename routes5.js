// v1.67: SMS training samples (opt-in), admin Messages section, feature flags, announcements, bug reports
const crypto = require('crypto');
module.exports = function (app, { pool, auth, adminOnly, apiLimiter }) {
  const wrap = fn => (req, res) => fn(req, res).catch(e => { console.error(e); res.status(500).json({ error: 'خطأ في السيرفر' }); });
  const SECRET = process.env.JWT_SECRET || '';
  const KEY = crypto.createHash('sha256').update('bcash-sms-v1|' + (process.env.SMS_KEY || SECRET)).digest();
  const pseudo = id => 'U-' + crypto.createHmac('sha256', SECRET).update('pseudo|' + id).digest('hex').slice(0, 10);

  const enc = txt => { const iv = crypto.randomBytes(12); const c = crypto.createCipheriv('aes-256-gcm', KEY, iv); const e = Buffer.concat([c.update(txt, 'utf8'), c.final()]); return Buffer.concat([iv, c.getAuthTag(), e]).toString('base64'); };
  const dec = b64 => { try { const b = Buffer.from(b64, 'base64'); const d = crypto.createDecipheriv('aes-256-gcm', KEY, b.subarray(0, 12)); d.setAuthTag(b.subarray(12, 28)); return Buffer.concat([d.update(b.subarray(28)), d.final()]).toString('utf8'); } catch { return ''; } };

  const D = s => String(s).replace(/[٠-٩]/g, c => String(c.charCodeAt(0) - 0x660));
  // حذف الأكواد وأرقام الكروت. بيرجع null لو الرسالة رمز تحقق (تتحذف بالكامل).
  function redact(raw) {
    let s = D(String(raw || '')).slice(0, 700);
    if (/(otp|رمز التحقق|كود التحقق|رمز تحقق|كود التفعيل|verification code|one.time|password|كلمة المرور|الرقم السري|pin)/i.test(s)) return null;
    s = s.replace(/\b\d{4}[ -]?\d{4}[ -]?\d{4}[ -]?\d{1,7}\b/g, '[CARD]');
    s = s.replace(/(?:\*{2,}|x{2,}|X{2,}|#{2,})\s?\d{3,6}/g, '[CARD]');
    s = s.replace(/(?:بطاقة|كارت|card)[^\d]{0,15}\d{4,}/gi, m => m.replace(/\d{4,}/, '[CARD]'));
    s = s.replace(/\b\d{14}\b/g, '[ID]'); // رقم قومي
    return s;
  }
  const CATS = ['income', 'spend', 'balance', 'fee', 'transfer', 'other'];

  let ready = null;
  const ensure = () => ready || (ready = pool.query(`
    create table if not exists sms_consent (user_id uuid primary key, pseudo text not null, consented_at timestamptz, withdrawn_at timestamptz);
    create table if not exists sms_samples (
      id bigserial primary key, pseudo text not null, sender text not null, category text not null default 'other',
      body_enc text not null, h text not null, msg_ts timestamptz not null, created_at timestamptz not null default now(),
      unique (pseudo, h));
    alter table sms_samples add column if not exists labeled boolean not null default false;
    create index if not exists sms_samples_ts on sms_samples (msg_ts desc);
    create index if not exists sms_samples_sender on sms_samples (sender);
    create table if not exists feature_flags (k text primary key, v text not null, note text not null default '', updated_at timestamptz not null default now());
    create table if not exists announcements (id bigserial primary key, title text not null, body text not null, active boolean not null default true, created_at timestamptz not null default now());
    create table if not exists bug_reports (id bigserial primary key, pseudo text not null, app_ver text not null default '', text text not null, created_at timestamptz not null default now());
  `).catch(e => { ready = null; throw e; }));
  const withDb = fn => wrap(async (req, res) => { await ensure(); return fn(req, res); });

  // ---------- المستخدم ----------
  app.get('/api/v1/app/sms-consent', apiLimiter, auth, withDb(async (req, res) => {
    const r = await pool.query('select consented_at, withdrawn_at from sms_consent where user_id=$1', [req.user.sub]);
    const x = r.rows[0];
    res.json({ consented: !!(x && x.consented_at && !x.withdrawn_at) });
  }));
  app.post('/api/v1/app/sms-consent', apiLimiter, auth, withDb(async (req, res) => {
    const p = pseudo(req.user.sub);
    if (req.body.consent === true) {
      await pool.query(`insert into sms_consent (user_id, pseudo, consented_at, withdrawn_at) values ($1,$2,now(),null)
        on conflict (user_id) do update set consented_at=now(), withdrawn_at=null`, [req.user.sub, p]);
      return res.json({ consented: true });
    }
    const d = await pool.query('delete from sms_samples where pseudo=$1', [p]);
    await pool.query(`insert into sms_consent (user_id, pseudo, consented_at, withdrawn_at) values ($1,$2,null,now())
      on conflict (user_id) do update set withdrawn_at=now()`, [req.user.sub, p]);
    res.json({ consented: false, deleted: d.rowCount });
  }));
  app.post('/api/v1/app/sms-samples', apiLimiter, auth, withDb(async (req, res) => {
    const p = pseudo(req.user.sub);
    const c = await pool.query('select 1 from sms_consent where user_id=$1 and consented_at is not null and withdrawn_at is null', [req.user.sub]);
    if (!c.rowCount) return res.status(403).json({ error: 'مفيش موافقة على مشاركة الرسائل' });
    const items = Array.isArray(req.body.items) ? req.body.items.slice(0, 100) : [];
    let saved = 0, dropped = 0;
    for (const it of items) {
      const body = redact(it.body);
      const sender = String(it.sender || '').slice(0, 40);
      const ts = Number(it.ts);
      if (!body || !sender || !ts || ts > Date.now() + 86400000) { dropped++; continue; }
      const cat = CATS.includes(it.category) ? it.category : 'other';
      const h = crypto.createHash('sha256').update(sender + '|' + ts + '|' + body).digest('hex').slice(0, 32);
      const r = await pool.query('insert into sms_samples (pseudo, sender, category, body_enc, h, msg_ts) values ($1,$2,$3,$4,$5,to_timestamp($6/1000.0)) on conflict do nothing', [p, sender, cat, enc(body), h, ts]);
      saved += r.rowCount;
    }
    res.json({ saved, dropped });
  }));
  app.get('/api/v1/app/flags', apiLimiter, auth, withDb(async (_req, res) => {
    const r = await pool.query('select k, v from feature_flags');
    const o = {}; r.rows.forEach(x => { o[x.k] = x.v; });
    res.json({ flags: o });
  }));
  app.get('/api/v1/app/announcements', apiLimiter, auth, withDb(async (_req, res) => {
    const r = await pool.query('select id, title, body, created_at from announcements where active order by id desc limit 10');
    res.json({ items: r.rows });
  }));
  app.post('/api/v1/app/bug-report', apiLimiter, auth, withDb(async (req, res) => {
    const t = String(req.body.text || '').trim().slice(0, 2000);
    if (!t) return res.status(400).json({ error: 'اكتب المشكلة' });
    await pool.query('insert into bug_reports (pseudo, app_ver, text) values ($1,$2,$3)', [pseudo(req.user.sub), String(req.body.ver || '').slice(0, 20), t]);
    res.json({ ok: true });
  }));

  // ---------- الأدمن (سوبر أدمن فقط، الدور بيتفحص في adminOnly) ----------
  app.get('/api/v1/admin/messages', apiLimiter, auth, adminOnly, withDb(async (req, res) => {
    const q = req.query;
    const w = []; const a = [];
    if (q.sender) { a.push('%' + String(q.sender).toLowerCase() + '%'); w.push(`lower(sender) like $${a.length}`); }
    if (q.category && CATS.includes(q.category)) { a.push(q.category); w.push(`category=$${a.length}`); }
    if (q.from && !isNaN(Date.parse(q.from))) { a.push(new Date(q.from).toISOString()); w.push(`msg_ts >= $${a.length}`); }
    if (q.to && !isNaN(Date.parse(q.to))) { a.push(new Date(new Date(q.to).getTime() + 86400000).toISOString()); w.push(`msg_ts < $${a.length}`); }
    if (q.user) { a.push(String(q.user)); w.push(`pseudo=$${a.length}`); }
    const where = w.length ? 'where ' + w.join(' and ') : '';
    const lim = Math.min(parseInt(q.limit, 10) || 50, 200); const off = Math.max(parseInt(q.offset, 10) || 0, 0);
    const text = String(q.q || '').trim().toLowerCase();
    let items, total;
    if (text) { // البحث في النص بيحصل بعد فك التشفير (حد أقصى ٥٠٠٠ رسالة)
      const r = await pool.query(`select id, pseudo, sender, category, body_enc, msg_ts from sms_samples ${where} order by msg_ts desc limit 5000`, a);
      const m = r.rows.map(x => ({ id: x.id, user: x.pseudo, sender: x.sender, category: x.category, body: dec(x.body_enc), ts: x.msg_ts })).filter(x => x.body.toLowerCase().includes(text));
      total = m.length; items = m.slice(off, off + lim);
    } else {
      const c = await pool.query(`select count(*)::int n from sms_samples ${where}`, a);
      const r = await pool.query(`select id, pseudo, sender, category, body_enc, msg_ts from sms_samples ${where} order by msg_ts desc, id desc limit ${lim} offset ${off}`, a);
      total = c.rows[0].n; items = r.rows.map(x => ({ id: x.id, user: x.pseudo, sender: x.sender, category: x.category, body: dec(x.body_enc), ts: x.msg_ts }));
    }
    res.json({ total, items });
  }));
  app.get('/api/v1/admin/messages/stats', apiLimiter, auth, adminOnly, withDb(async (_req, res) => {
    const t = await pool.query('select count(*)::int n, count(distinct pseudo)::int users from sms_samples');
    const s = await pool.query('select sender, count(*)::int n from sms_samples group by sender order by n desc limit 30');
    const c = await pool.query('select category, count(*)::int n from sms_samples group by category order by n desc');
    const k = await pool.query('select count(*) filter (where consented_at is not null and withdrawn_at is null)::int on_, count(*) filter (where withdrawn_at is not null)::int withdrawn from sms_consent');
    res.json({ total: t.rows[0].n, users: t.rows[0].users, senders: s.rows, categories: c.rows, consent: k.rows[0] });
  }));
  app.get('/api/v1/admin/messages/review', apiLimiter, auth, adminOnly, withDb(async (req, res) => {
    const lim = Math.min(parseInt(req.query.limit, 10) || 30, 100);
    const r = await pool.query("select id, pseudo, sender, category, body_enc, msg_ts from sms_samples where category='other' and not labeled order by msg_ts desc, id desc limit $1", [lim]);
    const c = await pool.query("select count(*)::int n from sms_samples where category='other' and not labeled");
    res.json({ total: c.rows[0].n, items: r.rows.map(x => ({ id: x.id, user: x.pseudo, sender: x.sender, category: x.category, body: dec(x.body_enc), ts: x.msg_ts })) });
  }));
  app.put('/api/v1/admin/messages/:id/label', apiLimiter, auth, adminOnly, withDb(async (req, res) => {
    const c = String((req.body || {}).category || '');
    if (!CATS.includes(c)) return res.status(400).json({ error: 'تصنيف غلط' });
    const r = await pool.query('update sms_samples set category=$1, labeled=true where id=$2', [c, parseInt(req.params.id, 10) || 0]);
    res.json({ ok: true, updated: r.rowCount });
  }));
  app.get('/api/v1/admin/messages/metrics', apiLimiter, auth, adminOnly, withDb(async (_req, res) => {
    const d = await pool.query("select to_char(date_trunc('day', msg_ts),'YYYY-MM-DD') day, count(*)::int n from sms_samples where msg_ts > now() - interval '14 days' group by 1 order by 1 desc");
    const l = await pool.query("select count(*) filter (where labeled)::int labeled, count(*) filter (where category='other' and not labeled)::int unlabeled, count(*)::int total from sms_samples");
    const s = await pool.query('select count(distinct sender)::int senders from sms_samples');
    res.json({ days: d.rows, ...l.rows[0], ...s.rows[0] });
  }));
  app.get('/api/v1/admin/messages/export', apiLimiter, auth, adminOnly, withDb(async (req, res) => {
    const only = req.query.labeled === '1' ? 'where labeled' : '';
    const r = await pool.query(`select sender, category, body_enc, msg_ts from sms_samples ${only} order by msg_ts desc limit 5000`);
    res.json({ items: r.rows.map(x => ({ sender: x.sender, category: x.category, body: dec(x.body_enc), ts: x.msg_ts })) });
  }));
  app.delete('/api/v1/admin/messages/:id', apiLimiter, auth, adminOnly, withDb(async (req, res) => {
    await pool.query('delete from sms_samples where id=$1', [parseInt(req.params.id, 10) || 0]); res.json({ ok: true });
  }));
  app.get('/api/v1/admin/flags', apiLimiter, auth, adminOnly, withDb(async (_req, res) => {
    const r = await pool.query('select k, v, note, updated_at from feature_flags order by k'); res.json({ items: r.rows });
  }));
  app.put('/api/v1/admin/flags/:k', apiLimiter, auth, adminOnly, withDb(async (req, res) => {
    const k = String(req.params.k).replace(/[^a-z0-9_.-]/gi, '').slice(0, 40); if (!k) return res.status(400).json({ error: 'اسم غلط' });
    await pool.query('insert into feature_flags (k, v, note) values ($1,$2,$3) on conflict (k) do update set v=$2, note=$3, updated_at=now()', [k, String(req.body.v ?? '').slice(0, 200), String(req.body.note || '').slice(0, 200)]);
    res.json({ ok: true });
  }));
  app.delete('/api/v1/admin/flags/:k', apiLimiter, auth, adminOnly, withDb(async (req, res) => { await pool.query('delete from feature_flags where k=$1', [req.params.k]); res.json({ ok: true }); }));
  app.get('/api/v1/admin/announcements', apiLimiter, auth, adminOnly, withDb(async (_req, res) => {
    const r = await pool.query('select id, title, body, active, created_at from announcements order by id desc limit 50'); res.json({ items: r.rows });
  }));
  app.post('/api/v1/admin/announcements', apiLimiter, auth, adminOnly, withDb(async (req, res) => {
    const t = String(req.body.title || '').trim().slice(0, 100); const b = String(req.body.body || '').trim().slice(0, 1000);
    if (!t || !b) return res.status(400).json({ error: 'العنوان والنص مطلوبين' });
    await pool.query('insert into announcements (title, body) values ($1,$2)', [t, b]); res.json({ ok: true });
  }));
  app.delete('/api/v1/admin/announcements/:id', apiLimiter, auth, adminOnly, withDb(async (req, res) => { await pool.query('update announcements set active=false where id=$1', [parseInt(req.params.id, 10) || 0]); res.json({ ok: true }); }));
  app.get('/api/v1/admin/bug-reports', apiLimiter, auth, adminOnly, withDb(async (_req, res) => {
    const r = await pool.query('select id, pseudo as "user", app_ver, text, created_at from bug_reports order by id desc limit 100'); res.json({ items: r.rows });
  }));
  app.get('/api/v1/admin/overview', apiLimiter, auth, adminOnly, withDb(async (_req, res) => {
    const u = await pool.query("select count(*)::int total, count(*) filter (where created_at > now()-interval '1 day')::int d1, count(*) filter (where created_at > now()-interval '7 days')::int d7, count(*) filter (where blocked)::int blocked from users");
    const m = await pool.query('select count(*)::int n from sms_samples');
    const b = await pool.query('select count(*)::int n from bug_reports');
    res.json({ users: u.rows[0], samples: m.rows[0].n, bugs: b.rows[0].n });
  }));
};

module.exports.redactForTest = null;
