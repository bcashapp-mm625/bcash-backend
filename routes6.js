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

  // v1.80: remote parser rules (fallback when the built-in parser fails)
  const validRules = rules => {
    if (!Array.isArray(rules) || rules.length > 50) return 'القواعد لازم تكون قايمة (٥٠ قاعدة بالكتير)';
    for (const r of rules) {
      if (!r || typeof r.rx !== 'string' || r.rx.length < 6 || r.rx.length > 200) return 'regex لازم يكون من ٦ لـ ٢٠٠ حرف';
      if (!/[\u0600-\u06FFa-zA-Z]{3,}/.test(r.rx)) return 'لازم يكون في الـ regex كلمة ثابتة (٣ حروف على الأقل)';
      if (/\([^)]*[+*][^)]*\)[+*{]|\.\*.*\.\*.*\.\*|\(\?[=!<]/.test(r.rx)) return 'regex خطير: تكرار متداخل أو lookaround ممنوع';
      try { new RegExp(r.rx); } catch (e) { return 'regex مش صالح: ' + String(r.name || '').slice(0, 30); }
      if (r.type !== 'IN' && r.type !== 'OUT') return 'النوع لازم IN أو OUT';
      if (!Number.isInteger(r.amount) || r.amount < 1 || r.amount > 9) return 'رقم جروب المبلغ مش مظبوط';
      if (r.party !== undefined && (!Number.isInteger(r.party) || r.party < 0 || r.party > 9)) return 'رقم جروب الطرف مش مظبوط';
    }
    return null;
  };
  app.locals.validRules = validRules;
  const readRules = async () => {
    const q = await pool.query("select v from admin_settings where k='parser_rules'");
    try { return q.rowCount ? JSON.parse(q.rows[0].v) : []; } catch (e) { return []; }
  };
  // Party names stay out of what phones receive unless an admin explicitly turns them on.
  // Privacy-safe default: the staged set can carry a party group, the served copy does not.
  const partyNamesAllowed = async () => {
    // Missing table or unreadable value means "not allowed": the safe direction.
    try {
      const q = await pool.query("select v from feature_flags where k='parser_party_names'");
      return q.rowCount ? ['1', 'true', 'on', 'yes'].includes(String(q.rows[0].v).trim().toLowerCase()) : false;
    } catch (e) { return false; }
  };
  const withoutParty = (rules, allow) => allow ? rules : rules.map(r => { const c = Object.assign({}, r); delete c.party; return c; });
  // After the first reviewed activation (routes7), phones only receive the activated set.
  // Until then the saved set is served exactly as before, so deploying this changes nothing for existing installs.
  const readServedRules = async () => {
    const allowParty = await partyNamesAllowed();
    const a = await pool.query("select v from admin_settings where k='parser_rules_active'");
    if (a.rowCount) { try { const o = JSON.parse(a.rows[0].v); if (o && Array.isArray(o.rules)) return withoutParty(o.rules, allowParty); } catch (e) { return []; } }
    return withoutParty(await readRules(), allowParty);
  };
  app.get('/api/v1/parser-rules', apiLimiter, auth, wrap(async (req, res) => { res.json({ rules: await readServedRules() }); }));
  app.get('/api/v1/admin/parser-rules', apiLimiter, auth, adminOnly, wrap(async (req, res) => { res.json({ rules: await readRules() }); }));
  app.post('/api/v1/admin/parser-rules', apiLimiter, auth, adminOnly, wrap(async (req, res) => {
    const rules = (req.body || {}).rules;
    const err = validRules(rules);
    if (err) return res.status(400).json({ error: err });
    await pool.query("insert into admin_settings (k, v) values ('parser_rules', $1) on conflict (k) do update set v=excluded.v", [JSON.stringify(rules)]);
    res.json({ ok: true, count: rules.length });
  }));
};
