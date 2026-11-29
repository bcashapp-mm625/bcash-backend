// v1.21: admin roles, 2FA, audit log, settings
const T = require('./totp');
module.exports = function (app, { pool, auth, adminOnly, apiLimiter }) {
  const wrap = fn => (req, res) => fn(req, res).catch(e => { console.error(e); res.status(500).json({ error: 'خطأ في السيرفر' }); });
  const superOnly = (req, res, next) => req.adminRole === 'super' ? next() : res.status(403).json({ error: 'للسوبر أدمن فقط' });
  const ROLES = ['super', 'support', 'finance'];

  app.get('/api/v1/admin/audit', apiLimiter, auth, adminOnly, superOnly, wrap(async (req, res) => {
    const lim = Math.min(parseInt(req.query.limit, 10) || 100, 500);
    const r = await pool.query('select id, ts, admin_email, role, method, path, status, ip, meta from admin_audit order by id desc limit $1', [lim]);
    res.json({ items: r.rows });
  }));

  app.get('/api/v1/admin/admins', apiLimiter, auth, adminOnly, superOnly, wrap(async (_req, res) => {
    const r = await pool.query('select a.user_id as id, u.email, a.role, a.totp_on, a.added_at from admins a join users u on u.id=a.user_id order by a.added_at');
    res.json({ admins: r.rows });
  }));
  app.post('/api/v1/admin/admins', apiLimiter, auth, adminOnly, superOnly, wrap(async (req, res) => {
    const email = String(req.body.email || '').trim().toLowerCase(); const role = String(req.body.role || '');
    if (!ROLES.includes(role)) return res.status(400).json({ error: 'دور غير صحيح' });
    const u = await pool.query('select id from users where lower(email)=$1', [email]);
    if (!u.rowCount) return res.status(404).json({ error: 'مفيش مستخدم بالإيميل ده' });
    if (u.rows[0].id === req.user.sub && role !== 'super') return res.status(400).json({ error: 'متقدرش تنزّل دورك بنفسك' });
    await pool.query('insert into admins (user_id, role) values ($1,$2) on conflict (user_id) do update set role=$2', [u.rows[0].id, role]);
    res.json({ ok: true });
  }));
  app.delete('/api/v1/admin/admins/:id', apiLimiter, auth, adminOnly, superOnly, wrap(async (req, res) => {
    if (req.params.id === req.user.sub) return res.status(400).json({ error: 'متقدرش تشيل نفسك' });
    const left = await pool.query("select count(*)::int c from admins where role='super' and user_id<>$1", [req.params.id]);
    if (!left.rows[0].c) return res.status(400).json({ error: 'لازم يفضل سوبر أدمن واحد على الأقل' });
    await pool.query('delete from admins where user_id=$1', [req.params.id]);
    res.json({ ok: true });
  }));

  // 2FA (TOTP)
  app.get('/api/v1/admin/2fa', apiLimiter, auth, adminOnly, wrap(async (req, res) => {
    const r = await pool.query('select totp_on from admins where user_id=$1', [req.user.sub]);
    const m = await pool.query("select v from admin_settings where k='mandatory_2fa'");
    res.json({ enabled: r.rows[0].totp_on, mandatory: m.rows[0] ? m.rows[0].v === '1' : false, role: req.adminRole });
  }));
  app.post('/api/v1/admin/2fa/setup', apiLimiter, auth, adminOnly, wrap(async (req, res) => {
    const r = await pool.query('select totp_on from admins where user_id=$1', [req.user.sub]);
    if (r.rows[0].totp_on) return res.status(400).json({ error: '2FA مفعّل بالفعل' });
    const s = T.newSecret();
    await pool.query('update admins set totp_secret=$2 where user_id=$1', [req.user.sub, s]);
    res.json({ secret: s, uri: 'otpauth://totp/BCash%20Admin:' + encodeURIComponent(req.user.email) + '?secret=' + s + '&issuer=BCash%20Admin' });
  }));
  app.post('/api/v1/admin/2fa/verify', apiLimiter, auth, adminOnly, wrap(async (req, res) => {
    const r = await pool.query('select totp_secret from admins where user_id=$1', [req.user.sub]);
    if (!T.verify(r.rows[0].totp_secret, req.body.code)) return res.status(400).json({ error: 'الرمز غلط' });
    await pool.query('update admins set totp_on=true where user_id=$1', [req.user.sub]);
    res.json({ ok: true });
  }));
  app.post('/api/v1/admin/2fa/disable', apiLimiter, auth, adminOnly, wrap(async (req, res) => {
    const m = await pool.query("select v from admin_settings where k='mandatory_2fa'");
    if (m.rows[0] && m.rows[0].v === '1') return res.status(400).json({ error: '2FA إجباري حاليا' });
    const r = await pool.query('select totp_secret from admins where user_id=$1', [req.user.sub]);
    if (!T.verify(r.rows[0].totp_secret, req.body.code)) return res.status(400).json({ error: 'الرمز غلط' });
    await pool.query('update admins set totp_on=false, totp_secret=null where user_id=$1', [req.user.sub]);
    res.json({ ok: true });
  }));
  // إجباري: لازم الأدمن اللي بيفعّله يكون فعّل 2FA لنفسه الأول
  app.put('/api/v1/admin/settings/mandatory-2fa', apiLimiter, auth, adminOnly, superOnly, wrap(async (req, res) => {
    const on = req.body.on === true;
    if (on) { const r = await pool.query('select totp_on from admins where user_id=$1', [req.user.sub]); if (!r.rows[0].totp_on) return res.status(400).json({ error: 'فعّل 2FA لحسابك الأول' }); }
    await pool.query("insert into admin_settings (k, v) values ('mandatory_2fa', $1) on conflict (k) do update set v=$1", [on ? '1' : '0']);
    res.json({ ok: true, mandatory: on });
  }));
};
