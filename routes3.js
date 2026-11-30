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

  // user deletes own account and all server-side data (cascade). Password required; google-only accounts confirm by typing the email.
  app.post('/api/v1/me/delete', apiLimiter, auth, wrap(async (req, res) => {
    const bcrypt = require('bcryptjs');
    const a = await pool.query('select 1 from admins where user_id=$1', [req.user.sub]);
    if (a.rowCount) return res.status(403).json({ error: 'حساب الأدمن مينفعش يتمسح من هنا' });
    const u = await pool.query('select email, pass_hash, google_sub from users where id=$1', [req.user.sub]);
    if (!u.rowCount) return res.status(404).json({ error: 'الحساب مش موجود' });
    const pw = clean(req.body && req.body.password, 200);
    const em = clean(req.body && req.body.email, 200).toLowerCase();
    let ok = pw ? await bcrypt.compare(pw, u.rows[0].pass_hash) : false;
    if (!ok && u.rows[0].google_sub && !pw && em === u.rows[0].email.toLowerCase()) ok = true;
    if (!ok) return res.status(403).json({ error: 'كلمة السر غلط' });
    await pool.query('delete from users where id=$1', [req.user.sub]);
    res.json({ ok: true });
  }));

  // تسجيل خروج من كل الأجهزة: أي توكن اتصدر قبل دلوقتي بيبطل، ويرجع توكن جديد للجهاز ده.
  app.post('/api/v1/me/logout-all', apiLimiter, auth, wrap(async (req, res) => {
    await pool.query('update users set sessions_valid_after = now() where id=$1', [req.user.sub]);
    const jwt = require('jsonwebtoken');
    const token = jwt.sign({ sub: req.user.sub, email: req.user.email, adm: !!req.user.adm }, process.env.JWT_SECRET, { expiresIn: '90d' });
    res.json({ ok: true, token });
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

  // ----- APK مرفوع من تطبيق الأدمن: بيتخزن أجزاء 3MB (حد Vercel 4.5MB للطلب/الرد) -----
  const crypto = require('crypto');
  const express = require('express');
  const rawBody = express.raw({ type: () => true, limit: '4mb' });
  const okApp = a => (a === 'admin' ? 'admin' : a === 'user' ? 'user' : null);
  app.post('/api/v1/admin/apk/:app/part', apiLimiter, auth, adminOnly, rawBody, wrap(async (req, res) => {
    const a = okApp(req.params.app); const part = parseInt(req.query.part, 10); const parts = parseInt(req.query.parts, 10);
    if (!a || !(part >= 0) || !(parts > 0 && parts <= 40) || part >= parts || !Buffer.isBuffer(req.body) || !req.body.length || req.body.length > 3.5 * 1024 * 1024) return res.status(400).json({ error: 'بيانات الرفع غير صحيحة' });
    if (part === 0) { await pool.query('delete from apk_files where app=$1', [a]); await pool.query('delete from apk_meta where app=$1', [a]); }
    await pool.query('insert into apk_files (app,part,data) values ($1,$2,$3) on conflict (app,part) do update set data=$3', [a, part, req.body]);
    if (part === parts - 1) {
      const r = await pool.query('select part, data from apk_files where app=$1 order by part', [a]);
      if (r.rowCount !== parts || r.rows.some((x, i) => x.part !== i)) return res.status(409).json({ error: 'أجزاء ناقصة، أعد الرفع' });
      const h = crypto.createHash('md5'); let size = 0;
      r.rows.forEach(x => { h.update(x.data); size += x.data.length; });
      const md5 = h.digest('hex');
      await pool.query('insert into apk_meta (app,size,parts,md5) values ($1,$2,$3,$4) on conflict (app) do update set size=$2, parts=$3, md5=$4, updated_at=now()', [a, size, parts, md5]);
      return res.json({ ok: true, done: true, size, parts, md5 });
    }
    res.json({ ok: true, done: false });
  }));
  app.get('/api/v1/app/apk/:app/meta', apiLimiter, wrap(async (req, res) => {
    const a = okApp(req.params.app); if (!a) return res.status(404).json({ error: 'غير موجود' });
    const r = await pool.query('select size, parts, md5 from apk_meta where app=$1', [a]);
    if (!r.rowCount) return res.status(404).json({ error: 'مفيش ملف مرفوع' });
    res.json(r.rows[0]);
  }));
  app.get('/api/v1/app/apk/:app/:part', apiLimiter, wrap(async (req, res) => {
    const a = okApp(req.params.app); const part = parseInt(req.params.part, 10); if (!a || !(part >= 0)) return res.status(404).end();
    const r = await pool.query('select data from apk_files where app=$1 and part=$2', [a, part]);
    if (!r.rowCount) return res.status(404).end();
    res.set('Content-Type', 'application/octet-stream').send(r.rows[0].data);
  }));
};
