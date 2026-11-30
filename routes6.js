// v1.69: admin changes own password/email from Settings; env ADMIN_PASSWORD stops overwriting after that
const bcrypt = require('bcryptjs');
module.exports = function (app, { pool, auth, adminOnly, apiLimiter }) {
  const wrap = fn => (req, res) => fn(req, res).catch(e => { console.error(e); res.status(500).json({ error: 'خطأ في السيرفر' }); });
  const strong = p => typeof p === 'string' && p.length >= 12 && /[a-z]/.test(p) && /[A-Z]/.test(p) && /\d/.test(p) && /[^A-Za-z0-9]/.test(p);
  app.post('/api/v1/admin/account', apiLimiter, auth, adminOnly, wrap(async (req, res) => {
    const { current_password, new_password, new_email } = req.body || {};
    if (!current_password) return res.status(400).json({ error: 'اكتب كلمة المرور الحالية' });
    const u = await pool.query('select id, email, pass_hash from users where id=$1', [req.user.sub]);
    if (!u.rowCount || !(await bcrypt.compare(String(current_password), u.rows[0].pass_hash))) return res.status(403).json({ error: 'كلمة المرور الحالية غلط' });
    if (!new_password && !new_email) return res.status(400).json({ error: 'مفيش تغيير' });
    let email = u.rows[0].email, hash = u.rows[0].pass_hash;
    if (new_password) {
      if (!strong(new_password)) return res.status(400).json({ error: 'كلمة المرور لازم 12 حرف على الأقل وفيها حرف كبير وصغير ورقم ورمز' });
      hash = await bcrypt.hash(String(new_password), 10);
    }
    if (new_email) {
      email = String(new_email).trim().toLowerCase();
      if (!/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(email)) return res.status(400).json({ error: 'الإيميل مش مظبوط' });
      const dup = await pool.query('select 1 from users where email=$1 and id<>$2', [email, req.user.sub]);
      if (dup.rowCount) return res.status(409).json({ error: 'الإيميل ده مستخدم' });
    }
    await pool.query('create table if not exists admin_account_lock (user_id uuid primary key, changed_at timestamptz not null default now())');
    await pool.query('update users set email=$1, pass_hash=$2, sessions_valid_after=now() where id=$3', [email, hash, req.user.sub]);
    await pool.query('insert into admin_account_lock (user_id) values ($1) on conflict (user_id) do update set changed_at=now()', [req.user.sub]);
    res.json({ ok: true, email, relogin: true });
  }));
};
