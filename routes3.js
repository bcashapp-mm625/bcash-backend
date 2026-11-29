// v1.6 routes: support chat, user delete + ban, version history
module.exports = function (app, { pool, auth, adminOnly, apiLimiter }) {
  const wrap = fn => (req, res) => fn(req, res).catch(e => { console.error(e); res.status(500).json({ error: 'خطأ في السيرفر' }); });
  const clean = (s, n) => String(s == null ? '' : s).slice(0, n);

  const sleep = ms => new Promise(r => setTimeout(r, ms));
  // long-poll: يفضل مفتوح لحد 20 ثانية ويرد فورا أول ما توصل رسالة جديدة
  const waitMsgs = async (uid, after, wait) => {
    const deadline = Date.now() + (wait ? 15000 : 0);
    for (;;) {
      const r = await pool.query('select id, from_admin, body, created_at from support_messages where user_id=$1 and id>$2 order by id limit 200', [uid, after]);
      if (r.rowCount || Date.now() >= deadline) return r.rows;
      await sleep(1000);
    }
  };
  // user side
  app.get('/api/v1/support/messages', apiLimiter, auth, wrap(async (req, res) => {
    const after = parseInt(req.query.after, 10) || 0;
    res.json({ messages: await waitMsgs(req.user.sub, after, req.query.wait === '1') });
  }));
  app.post('/api/v1/support/messages', apiLimiter, auth, wrap(async (req, res) => {
    const body = clean(req.body.body, 2000).trim();
    if (!body) return res.status(400).json({ error: 'الرسالة فاضية' });
    const r = await pool.query('insert into support_messages (user_id, from_admin, body) values ($1,false,$2) returning id, from_admin, body, created_at', [req.user.sub, body]);
    res.json(r.rows[0]);
  }));

  // admin side
  app.get('/api/v1/admin/support', apiLimiter, auth, adminOnly, wrap(async (req, res) => {
    const r = await pool.query(`select u.id, u.email, u.name, m.body last_body, m.created_at last_at, m.from_admin last_from_admin
      from users u join lateral (select body, created_at, from_admin from support_messages where user_id=u.id order by id desc limit 1) m on true order by m.created_at desc limit 100`);
    res.json({ threads: r.rows });
  }));
  app.get('/api/v1/admin/support/:uid', apiLimiter, auth, adminOnly, wrap(async (req, res) => {
    const after = parseInt(req.query.after, 10) || 0;
    res.json({ messages: await waitMsgs(req.params.uid, after, req.query.wait === '1') });
  }));
  app.post('/api/v1/admin/support/:uid', apiLimiter, auth, adminOnly, wrap(async (req, res) => {
    const body = clean(req.body.body, 2000).trim();
    if (!body) return res.status(400).json({ error: 'الرسالة فاضية' });
    const r = await pool.query('insert into support_messages (user_id, from_admin, body) values ($1,true,$2) returning id, from_admin, body, created_at', [req.params.uid, body]);
    res.json(r.rows[0]);
  }));

  // delete user (+ optional ban of email/phone so they cannot re-register)
  app.delete('/api/v1/admin/users/:id', apiLimiter, auth, adminOnly, wrap(async (req, res) => {
    if (req.params.id === req.user.sub) return res.status(400).json({ error: 'مينفعش تمسح حسابك' });
    const u = await pool.query('select email, phone, hw from users where id=$1', [req.params.id]);
    if (!u.rowCount) return res.status(404).json({ error: 'المستخدم مش موجود' });
    if (req.query.ban === '1') {
      await pool.query("insert into banned_identities (kind,value) values ('email',$1) on conflict do nothing", [u.rows[0].email.toLowerCase()]);
      if (u.rows[0].hw) await pool.query("insert into banned_identities (kind,value) values ('hw',$1) on conflict do nothing", [u.rows[0].hw]);
      if (u.rows[0].phone) await pool.query("insert into banned_identities (kind,value) values ('phone',$1) on conflict do nothing", [u.rows[0].phone]);
    }
    await pool.query('delete from users where id=$1', [req.params.id]);
    res.json({ ok: true });
  }));

  // version history
  app.get('/api/v1/admin/app-versions', apiLimiter, auth, adminOnly, wrap(async (req, res) => {
    const r = await pool.query('select id, app, version_code, version_name, apk_url, notes, created_at from app_version_history order by created_at desc limit 100');
    res.json({ versions: r.rows });
  }));
  app.delete('/api/v1/admin/app-versions/:id', apiLimiter, auth, adminOnly, wrap(async (req, res) => {
    const r = await pool.query('delete from app_version_history where id=$1', [parseInt(req.params.id, 10) || 0]);
    res.json({ ok: r.rowCount > 0 });
  }));
};
