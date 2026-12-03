// v1.2 routes: devices/numbers, transactions sync, feed (push by polling), admin notify, app updates
module.exports = function (app, { pool, auth, adminOnly, apiLimiter }) {
  const wrap = fn => (req, res) => fn(req, res).catch(e => { console.error(e); res.status(500).json({ error: 'خطأ في السيرفر' }); });
  const clean = (s, n) => String(s == null ? '' : s).slice(0, n);
  const normPhone = s => clean(s, 32).replace(/[^\d+]/g, '');

  // ----- devices / numbers -----
  app.post('/api/v1/devices', apiLimiter, auth, wrap(async (req, res) => {
    const label = clean(req.body.label, 60).trim() || 'موبايل';
    const phone = normPhone(req.body.phone);
    const platform = clean(req.body.platform, 20) || 'android';
    const count = await pool.query('select count(*)::int n from devices where user_id=$1', [req.user.sub]);
    if (count.rows[0].n >= 50) return res.status(400).json({ error: 'وصلت للحد الأقصى من الأرقام (50)' });
    const r = await pool.query(
      `insert into devices (user_id,label,phone,platform) values ($1,$2,$3,$4)
       on conflict (user_id,phone,label) do update set last_seen=now(), platform=excluded.platform
       returning id,label,phone,platform`, [req.user.sub, label, phone, platform]);
    res.json(r.rows[0]);
  }));

  const balsFor = async (ids) => {
    if (!ids.length) return {};
    const r = await pool.query('select device_id, wallet, amount, ts, manual from wallet_balances where device_id = any($1::uuid[]) order by wallet', [ids]);
    const m = {};
    for (const x of r.rows) (m[x.device_id] = m[x.device_id] || []).push({ wallet: x.wallet, amount: Number(x.amount), ts: x.ts, manual: x.manual });
    return m;
  };
  app.get('/api/v1/devices', apiLimiter, auth, wrap(async (req, res) => {
    const r = await pool.query(
      `select d.id,d.label,d.phone,d.platform,d.last_seen,
              coalesce(sum(t.amount) filter (where t.kind='IN'),0) income,
              coalesce(sum(t.amount) filter (where t.kind='OUT'),0) expense,
              count(t.seq)::int count
       from devices d left join transactions t on t.device_id=d.id
       where d.user_id=$1 group by d.id order by d.created_at`, [req.user.sub]);
    const bm = await balsFor(r.rows.map(x => x.id));
    res.json({ devices: r.rows.map(x => ({ ...x, income: Number(x.income), expense: Number(x.expense), balances: bm[x.id] || [] })) });
  }));

  app.post('/api/v1/devices/balance', apiLimiter, auth, wrap(async (req, res) => {
    const amount = Number(req.body.amount);
    const wallet = clean(req.body.wallet, 40).trim();
    if (!wallet || !Number.isFinite(amount) || Math.abs(amount) > 1e12) return res.status(400).json({ error: 'قيمة غير صحيحة' });
    const d = await pool.query('select 1 from devices where id=$1 and user_id=$2', [req.body.device_id, req.user.sub]);
    if (!d.rowCount) return res.status(400).json({ error: 'الجهاز مش مسجل' });
    const ts = new Date(Math.min(Number(req.body.ts) || Date.now(), Date.now() + 60000));
    const r = await pool.query(
      `insert into wallet_balances (device_id,wallet,amount,ts,manual) values ($1,$2,$3,$4,$5)
       on conflict (device_id,wallet) do update set amount=excluded.amount, ts=excluded.ts, manual=excluded.manual, updated_at=now()
       where wallet_balances.ts <= excluded.ts returning amount`,
      [req.body.device_id, wallet, amount, ts, !!req.body.manual]);
    res.json({ ok: true, applied: r.rowCount > 0 });
  }));

  app.delete('/api/v1/devices/:id', apiLimiter, auth, wrap(async (req, res) => {
    await pool.query('delete from devices where id=$1 and user_id=$2', [req.params.id, req.user.sub]);
    res.json({ ok: true });
  }));

  // ----- transactions -----
  app.post('/api/v1/transactions/delete', apiLimiter, auth, wrap(async (req, res) => {
    let n = 0;
    if (req.body.all === true) {
      const where = req.body.device_id ? 'user_id=$1 and device_id=$2' : 'user_id=$1';
      const r = await pool.query('delete from transactions where ' + where, req.body.device_id ? [req.user.sub, req.body.device_id] : [req.user.sub]);
      n = r.rowCount;
    } else if (Array.isArray(req.body.cids)) {
      const r = await pool.query('delete from transactions where user_id=$1 and cid = any($2::text[])', [req.user.sub, req.body.cids.slice(0, 500).map(x => clean(x, 80))]);
      n = r.rowCount;
    }
    await pool.query(
      `update users u set income=s.i, expense=s.e, tx_count=s.c, updated_at=now() from
       (select coalesce(sum(amount) filter (where kind='IN'),0) i, coalesce(sum(amount) filter (where kind='OUT'),0) e, count(*)::int c
        from transactions where user_id=$1) s where u.id=$1`, [req.user.sub]);
    res.json({ ok: true, deleted: n });
  }));

  app.post('/api/v1/transactions', apiLimiter, auth, wrap(async (req, res) => {
    const items = Array.isArray(req.body.items) ? req.body.items.slice(0, 200) : [];
    const deviceId = req.body.device_id || null;
    if (deviceId) {
      const d = await pool.query('select 1 from devices where id=$1 and user_id=$2', [deviceId, req.user.sub]);
      if (!d.rowCount) return res.status(400).json({ error: 'الجهاز مش مسجل' });
    }
    let added = 0;
    for (const it of items) {
      const amount = Number(it.amount);
      const kind = it.type === 'IN' ? 'IN' : it.type === 'OUT' ? 'OUT' : null;
      const cid = clean(it.cid, 80);
      if (!kind || !cid || !Number.isFinite(amount) || amount < 0 || amount > 1e12) continue;
      const ts = new Date(Number(it.ts) || Date.now());
      const r = await pool.query(
        `insert into transactions (user_id,cid,phone,device_id,amount,kind,party,sender,body,ts)
         values ($1,$2,$3,$4,$5,$6,$7,$8,$9,$10) on conflict (user_id,cid) do nothing`,
        [req.user.sub, cid, normPhone(it.phone), deviceId, amount, kind, clean(it.party, 60), clean(it.sender, 60), clean(it.body, 600), ts]);
      added += r.rowCount;
    }
    if (added) {
      await pool.query(
        `update users u set income=s.i, expense=s.e, tx_count=s.c, updated_at=now() from
         (select coalesce(sum(amount) filter (where kind='IN'),0) i, coalesce(sum(amount) filter (where kind='OUT'),0) e, count(*)::int c
          from transactions where user_id=$1) s where u.id=$1`, [req.user.sub]);
    }
    res.json({ ok: true, added });
  }));

  app.get('/api/v1/transactions', apiLimiter, auth, wrap(async (req, res) => {
    const limit = Math.min(Math.max(parseInt(req.query.limit || '100', 10) || 100, 1), 500);
    const phone = req.query.phone ? normPhone(req.query.phone) : null;
    const before = parseInt(req.query.before || '0', 10) || 0;
    const params = [req.user.sub];
    let where = 'user_id=$1';
    if (phone) { params.push(phone); where += ` and phone=$${params.length}`; }
    if (before) { params.push(before); where += ` and seq<$${params.length}`; }
    params.push(limit);
    const r = await pool.query(
      `select seq,cid,phone,amount,kind,party,sender,body,ts from transactions where ${where} order by ts desc, seq desc limit $${params.length}`, params);
    const tot = await pool.query(
      `select coalesce(sum(amount) filter (where kind='IN'),0) i, coalesce(sum(amount) filter (where kind='OUT'),0) e, count(*)::int c
       from transactions where user_id=$1 ${phone ? 'and phone=$2' : ''}`, phone ? [req.user.sub, phone] : [req.user.sub]);
    res.json({
      income: Number(tot.rows[0].i), expense: Number(tot.rows[0].e), count: tot.rows[0].c,
      items: r.rows.map(x => ({ ...x, seq: Number(x.seq), amount: Number(x.amount) }))
    });
  }));

  // ----- feed: new notifications + new transactions from other devices (polling push) -----
  app.get('/api/v1/feed', apiLimiter, auth, wrap(async (req, res) => {
    let afterN = parseInt(req.query.after_n || '-1', 10);
    let afterT = parseInt(req.query.after_t || '-1', 10);
    const maxes = await pool.query(
      `select (select coalesce(max(id),0) from notifications where user_id is null or user_id=$1)::bigint n,
              (select coalesce(max(seq),0) from transactions where user_id=$1)::bigint t`, [req.user.sub]);
    const maxN = Number(maxes.rows[0].n), maxT = Number(maxes.rows[0].t);
    if (afterN < 0 || afterT < 0) return res.json({ notifications: [], transactions: [], last_n: maxN, last_t: maxT });
    const device = req.query.device_id || null;
    const n = await pool.query(
      `select id,title,body,created_at from notifications where (user_id is null or user_id=$1) and id>$2 order by id limit 20`, [req.user.sub, afterN]);
    const t = await pool.query(
      `select seq,phone,amount,kind,party,ts from transactions where user_id=$1 and seq>$2 and ($3::uuid is null or device_id is distinct from $3::uuid) order by seq limit 20`,
      [req.user.sub, afterT, device]);
    res.json({
      notifications: n.rows.map(x => ({ ...x, id: Number(x.id) })),
      transactions: t.rows.map(x => ({ ...x, seq: Number(x.seq), amount: Number(x.amount) })),
      last_n: n.rows.length ? Number(n.rows[n.rows.length - 1].id) : afterN,
      last_t: t.rows.length ? Number(t.rows[t.rows.length - 1].seq) : afterT
    });
  }));

  // ----- admin: send notifications -----
  app.post('/api/v1/admin/notify', apiLimiter, auth, adminOnly, wrap(async (req, res) => {
    const title = clean(req.body.title, 80).trim();
    const body = clean(req.body.body, 500).trim();
    if (!title) return res.status(400).json({ error: 'اكتب عنوان الإشعار' });
    let uid = null;
    if (req.body.user_id) {
      const u = await pool.query('select id from users where id=$1', [req.body.user_id]);
      if (!u.rowCount) return res.status(404).json({ error: 'المستخدم مش موجود' });
      uid = u.rows[0].id;
    }
    const r = await pool.query('insert into notifications (user_id,title,body) values ($1,$2,$3) returning id', [uid, title, body]);
    res.json({ ok: true, id: Number(r.rows[0].id), to: uid ? 'user' : 'all' });
  }));


  // ----- subscriptions (price/duration management; no payment collection) -----
  const subsOn = async () => (await pool.query("select value from app_settings where key='subscriptions'")).rows[0]?.value === 'on';
  app.get('/api/v1/plans', apiLimiter, wrap(async (req, res) => {
    const p = await pool.query('select id,days,price,title,feature from plans order by days');
    const st = await pool.query("select key,value from app_settings where key in ('gated','number_limit')");
    const m = Object.fromEntries(st.rows.map(r => [r.key, r.value]));
    const gated = m.gated === undefined ? ['stats', 'subs'] : m.gated.split(',').filter(Boolean);
    res.json({ enabled: await subsOn(), gated, number_limit: parseInt(m.number_limit || '0', 10) || 0, plans: p.rows.map(x => ({ id: x.id, days: x.days, title: x.title, price: Number(x.price), features: (x.feature || 'all').split(',').filter(Boolean) })) });
  }));
  const FEATURES = ['stats', 'subs', 'support', 'export', 'budget'];
  app.put('/api/v1/admin/features', apiLimiter, auth, adminOnly, wrap(async (req, res) => {
    const g = (Array.isArray(req.body.gated) ? req.body.gated : []).filter(x => FEATURES.includes(x));
    const lim = Math.max(0, Math.min(1000, parseInt(req.body.number_limit, 10) || 0));
    await pool.query("insert into app_settings (key,value) values ('gated',$1) on conflict (key) do update set value=$1", [g.join(',')]);
    await pool.query("insert into app_settings (key,value) values ('number_limit',$1) on conflict (key) do update set value=$1", [String(lim)]);
    res.json({ ok: true, gated: g, number_limit: lim });
  }));
  app.put('/api/v1/admin/subscriptions', apiLimiter, auth, adminOnly, wrap(async (req, res) => {
    await pool.query("insert into app_settings (key,value) values ('subscriptions',$1) on conflict (key) do update set value=$1", [req.body.enabled ? 'on' : 'off']);
    res.json({ ok: true, enabled: !!req.body.enabled });
  }));
  app.post('/api/v1/admin/plans', apiLimiter, auth, adminOnly, wrap(async (req, res) => {
    const days = parseInt(req.body.days, 10), price = Number(req.body.price);
    if (!(days > 0 && days <= 3650) || !(price >= 0) || price > 1e9) return res.status(400).json({ error: 'عدد الأيام أو السعر غير صحيح' });
    const feats = (Array.isArray(req.body.features) ? req.body.features : []).filter(x => ['stats','subs','support','export'].includes(x));
    const r = await pool.query('insert into plans (days,price,title,feature) values ($1,$2,$3,$4) returning id', [days, price, clean(req.body.title, 40), feats.length ? feats.join(',') : 'all']);
    res.json({ ok: true, id: r.rows[0].id });
  }));
  app.delete('/api/v1/admin/plans/:id', apiLimiter, auth, adminOnly, wrap(async (req, res) => {
    await pool.query('delete from plans where id=$1', [parseInt(req.params.id, 10) || 0]);
    res.json({ ok: true });
  }));
  app.post('/api/v1/admin/users/:id/subscription', apiLimiter, auth, adminOnly, wrap(async (req, res) => {
    let days = parseInt(req.body.days, 10), feat = 'all';
    if (req.body.plan_id) {
      const pl = await pool.query('select days, feature from plans where id=$1', [parseInt(req.body.plan_id, 10) || 0]);
      if (!pl.rowCount) return res.status(404).json({ error: 'الباقة مش موجودة' });
      days = pl.rows[0].days; feat = pl.rows[0].feature || 'all';
    }
    if (!Number.isFinite(days) || days < 0 || days > 3650) return res.status(400).json({ error: 'عدد الأيام غير صحيح' });
    const r = days === 0
      ? await pool.query("update users set sub_until=null, sub_features='all' where id=$1 returning sub_until, sub_features", [req.params.id])
      : await pool.query("update users set sub_until=greatest(coalesce(sub_until,now()),now()) + ($2 || ' days')::interval, sub_features=$3 where id=$1 returning sub_until, sub_features", [req.params.id, String(days), feat]);
    if (!r.rowCount) return res.status(404).json({ error: 'المستخدم مش موجود' });
    res.json({ ok: true, sub_until: r.rows[0].sub_until, features: r.rows[0].sub_features });
  }));

  app.get('/api/v1/admin/stats', apiLimiter, auth, adminOnly, wrap(async (req, res) => {
    const t = await pool.query("select count(*)::int total, count(*) filter (where created_at > now()-interval '7 days')::int new7, count(*) filter (where sub_until > now())::int subs, count(*) filter (where blocked)::int blocked from users");
    const d = await pool.query("select to_char(g::date,'MM-DD') d, count(u.id)::int n from generate_series(now()::date-13, now()::date, interval '1 day') g left join users u on u.created_at::date=g::date group by g order by g");
    const w = await pool.query("select count(*)::int devices from devices");
    const tx = await pool.query("select to_char(g::date,'MM-DD') d, count(t.seq)::int n from generate_series(now()::date-13, now()::date, interval '1 day') g left join transactions t on t.ts::date=g::date group by g order by g");
    const x = await pool.query("select count(*) filter (where sub_until > now() and sub_until < now()+interval '7 days')::int expiring7, count(*) filter (where sub_until is not null and sub_until <= now())::int expired, count(*) filter (where created_at > now()-interval '30 days')::int new30 from users");
    const tt = await pool.query("select count(*) filter (where ts::date = now()::date)::int tx_today, count(*)::int tx_total from transactions");
    const act = await pool.query("select count(distinct user_id) filter (where created_at > now()-interval '1 day')::int active1, count(distinct user_id) filter (where created_at > now()-interval '7 days')::int active7, count(distinct user_id) filter (where created_at > now()-interval '30 days')::int active30 from transactions where created_at > now()-interval '30 days'");
    res.json({ ...t.rows[0], ...x.rows[0], ...tt.rows[0], ...act.rows[0], devices: w.rows[0].devices, users_by_day: d.rows, tx_by_day: tx.rows });
  }));

  // ----- in-app update -----
  // v1.73: update prompt only for installs signed with the new key (versionCode >= 109, they send ?cur=).
  // Latest release is read from GitHub (cached 5 min); versionCode = minor + 42 (1.67 -> 109).
  const REPO = 'bcashapp-mm625/bcash-backend';
  let ghCache = { at: 0, v: null };
  async function latestRelease() {
    if (Date.now() - ghCache.at < 300000) return ghCache.v;
    try {
      const r = await fetch('https://api.github.com/repos/' + REPO + '/releases/latest', { headers: { 'User-Agent': 'bcash', Accept: 'application/vnd.github+json' } });
      if (r.ok) {
        const j = await r.json(); const m = /^v?(\d+)\.(\d+)\.(\d+)$/.exec(j.tag_name || '');
        if (m) {
          const name = m[1] + '.' + m[2] + '.' + m[3];
          const base = 'https://github.com/' + REPO + '/releases/download/v' + name + '/BCash-' + name;
          ghCache = { at: Date.now(), v: { version_code: parseInt(m[2], 10) + 42, version_name: name, user: base + '-user.apk', admin: base + '-admin.apk', notes: String(j.body || '').split('\n').slice(0, 6).join(' ').slice(0, 300) } };
          return ghCache.v;
        }
      }
    } catch (e) { /* fall back to the stored record */ }
    ghCache.at = Date.now() - 240000; return ghCache.v;
  }
  let noticeDone = false;
  async function keyChangeNotice() {
    if (noticeDone) return; noticeDone = true;
    try {
      const k = await pool.query("select 1 from admin_settings where k='keychange_notice'");
      if (k.rowCount) return;
      await pool.query("insert into admin_settings (k, v) values ('keychange_notice','1') on conflict do nothing");
      await pool.query('insert into notifications (user_id,title,body) values (null,$1,$2)', ['تحديث مهم لتطبيق B Cash', 'لو نسختك 1.66 أو أقدم: صدّر نسخة احتياطية من الإعدادات، امسح النسخة القديمة وثبّت النسخة الجديدة من صفحة الإصدارات على GitHub. بعد كده التحديثات هتظهر جوه التطبيق تلقائي.']);
    } catch (e) { noticeDone = false; }
  }
  app.get('/api/v1/app/version', apiLimiter, wrap(async (req, res) => {
    const a = req.query.app === 'admin' ? 'admin' : 'user';
    keyChangeNotice();
    const cur = parseInt(req.query.cur, 10);
    if (!(cur >= 109)) return res.json({ version_code: 0, legacy: true });
    const g = await latestRelease();
    if (g) return res.json({ version_code: g.version_code, version_name: g.version_name, apk_url: a === 'admin' ? g.admin : g.user, notes: g.notes });
    const r = await pool.query('select version_code,version_name,apk_url,notes from app_versions where app=$1', [a]);
    res.json(r.rowCount ? r.rows[0] : { version_code: 0 });
  }));

  app.put('/api/v1/admin/app-version', apiLimiter, auth, adminOnly, wrap(async (req, res) => {
    const a = req.body.app === 'admin' ? 'admin' : 'user';
    const vc = parseInt(req.body.version_code, 10);
    const url = clean(req.body.apk_url, 500);
    if (!Number.isFinite(vc) || !/^https:\/\//.test(url)) return res.status(400).json({ error: 'بيانات غير صحيحة' });
    const oldV = await pool.query('select version_code from app_versions where app=$1', [a]);
    await pool.query(
      `insert into app_versions (app,version_code,version_name,apk_url,notes) values ($1,$2,$3,$4,$5)
       on conflict (app) do update set version_code=$2,version_name=$3,apk_url=$4,notes=$5,updated_at=now()`,
      [a, vc, clean(req.body.version_name, 20), url, clean(req.body.notes, 500)]);
    if (a === 'user' && (!oldV.rowCount || vc > oldV.rows[0].version_code)) await pool.query('insert into notifications (user_id,title,body) values (null,$1,$2)', ['تحديث جديد لـ B Cash ' + clean(req.body.version_name, 20), clean(req.body.notes, 200) || 'افتح التطبيق واضغط تحديث']);
    await pool.query('insert into app_version_history (app,version_code,version_name,apk_url,notes) values ($1,$2,$3,$4,$5)', [a, vc, clean(req.body.version_name, 20), url, clean(req.body.notes, 500)]);
    res.json({ ok: true });
  }));
};
