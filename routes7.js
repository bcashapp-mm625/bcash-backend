// Admin review and activation of staged parser rules, and the typed app-flag editor.
// Nothing here changes what phones receive until an admin activates a reviewed set (see routes6 readServedRules).
const crypto = require('crypto');
module.exports = function (app, { pool, auth, adminOnly, apiLimiter }) {
  const wrap = fn => (req, res) => fn(req, res).catch(e => { console.error(e); res.status(500).json({ error: 'خطأ في السيرفر' }); });
  const SECRET = process.env.JWT_SECRET || '';
  const KEY = crypto.createHash('sha256').update('bcash-sms-v1|' + (process.env.SMS_KEY || SECRET)).digest();
  const dec = b64 => { try { const b = Buffer.from(b64, 'base64'); const d = crypto.createDecipheriv('aes-256-gcm', KEY, b.subarray(0, 12)); d.setAuthTag(b.subarray(12, 28)); return Buffer.concat([d.update(b.subarray(28)), d.final()]).toString('utf8'); } catch { return ''; } };
  const validRules = r => app.locals.validRules(r);

  // sms_samples and feature_flags are created lazily by routes5; this only makes sure
  // feature_flags exists before the first flag read on a fresh database.
  let ready = null;
  const ensure = () => ready || (ready = pool.query(`
    create table if not exists feature_flags (k text primary key, v text not null, note text not null default '', updated_at timestamptz not null default now());
  `).catch(e => { ready = null; throw e; }));
  const withDb = fn => wrap(async (req, res) => { await ensure(); return fn(req, res); });

  const getSetting = async k => { const q = await pool.query('select v from admin_settings where k=$1', [k]); return q.rowCount ? q.rows[0].v : null; };
  const setSetting = (k, v) => pool.query('insert into admin_settings (k, v) values ($1,$2) on conflict (k) do update set v=excluded.v', [k, v]);
  const delSetting = k => pool.query('delete from admin_settings where k=$1', [k]);
  const getJson = async k => { const v = await getSetting(k); if (v === null) return null; try { return JSON.parse(v); } catch (e) { return null; } };
  const hashOf = rules => crypto.createHash('sha256').update(JSON.stringify(rules)).digest('hex').slice(0, 32);
  const candidate = async () => { const c = await getJson('parser_rules'); return Array.isArray(c) ? c : []; };
  const nextVersion = async () => { const n = (parseInt(await getSetting('parser_rules_version_counter'), 10) || 0) + 1; await setSetting('parser_rules_version_counter', String(n)); return n; };
  const brief = a => a ? { version: a.version, at: a.at, by: a.by, count: Array.isArray(a.rules) ? a.rules.length : 0 } : null;

  const EXPECT = { IN: ['income'], OUT: ['spend', 'fee', 'transfer'] };
  const MAX_SAMPLES = 2000;

  app.get('/api/v1/admin/rules-review', apiLimiter, auth, adminOnly, withDb(async (_req, res) => {
    const rules = await candidate();
    let rows = [];
    try { rows = (await pool.query('select category, body_enc from sms_samples order by id desc limit $1', [MAX_SAMPLES])).rows; } catch (e) { rows = []; }
    const samples = rows.map(r => ({ cat: r.category, body: dec(r.body_enc).slice(0, 600) })).filter(s => s.body);
    const items = rules.map(r => {
      const safety = validRules([r]);
      let n = 0, conflicts = 0;
      if (!safety) {
        let re = null; try { re = new RegExp(r.rx); } catch (e) { re = null; }
        if (re) for (const s of samples) if (re.test(s.body)) { n++; if (!(EXPECT[r.type] || []).includes(s.cat)) conflicts++; }
      }
      return { name: String(r.name || '').slice(0, 60), rx: r.rx, type: r.type, amount: r.amount, party: r.party === undefined ? 0 : r.party, samples: n, conflicts, safe: !safety, safety_msg: safety || '' };
    });
    const h = hashOf(rules);
    const rej = await getJson('parser_rules_rejected');
    res.json({ rules: items, hash: h, total_samples: samples.length, active: brief(await getJson('parser_rules_active')), has_previous: !!(await getJson('parser_rules_active_prev')), rejected: !!(rej && rej.hash === h) });
  }));

  app.post('/api/v1/admin/rules-review/activate', apiLimiter, auth, adminOnly, withDb(async (req, res) => {
    const b = req.body || {};
    if (b.reviewed !== true) return res.status(400).json({ error: 'لازم تأكد إنك راجعت كل قاعدة' });
    const rules = await candidate();
    if (!rules.length) return res.status(400).json({ error: 'مفيش قواعد للتفعيل' });
    if (b.hash !== hashOf(rules)) return res.status(409).json({ error: 'القواعد اتغيرت بعد ما فتحت الشاشة. افتحها تاني وراجع.' });
    const err = validRules(rules);
    if (err) return res.status(400).json({ error: err });
    const rej = await getJson('parser_rules_rejected');
    if (rej && rej.hash === b.hash) return res.status(409).json({ error: 'المجموعة دي اترفضت. عدّل القواعد الأول.' });
    const cur = await getJson('parser_rules_active');
    if (cur) await setSetting('parser_rules_active_prev', JSON.stringify(cur));
    const a = { version: await nextVersion(), rules, hash: b.hash, by: req.user.email, at: new Date().toISOString() };
    await setSetting('parser_rules_active', JSON.stringify(a));
    await delSetting('parser_rules_rejected');
    res.json({ ok: true, active: brief(a) });
  }));

  app.post('/api/v1/admin/rules-review/reject', apiLimiter, auth, adminOnly, withDb(async (req, res) => {
    const rules = await candidate();
    const h = hashOf(rules);
    if ((req.body || {}).hash !== h) return res.status(409).json({ error: 'القواعد اتغيرت بعد ما فتحت الشاشة. افتحها تاني.' });
    await setSetting('parser_rules_rejected', JSON.stringify({ hash: h, by: req.user.email, at: new Date().toISOString() }));
    res.json({ ok: true });
  }));

  app.post('/api/v1/admin/rules-review/rollback', apiLimiter, auth, adminOnly, withDb(async (_req, res) => {
    const prev = await getJson('parser_rules_active_prev');
    const cur = await getJson('parser_rules_active');
    if (!prev || !cur) return res.status(400).json({ error: 'مفيش نسخة سابقة' });
    const a = { version: await nextVersion(), rules: prev.rules, hash: prev.hash, by: _req.user.email, at: new Date().toISOString(), rolled_back_from: cur.version };
    await setSetting('parser_rules_active', JSON.stringify(a));
    await delSetting('parser_rules_active_prev');
    res.json({ ok: true, active: brief(a) });
  }));

  // ----- typed flags: only these four keys, validated -----
  const MIN_FEED = 15, MAX_FEED = 300;
  const asOn = v => ['1', 'true', 'on', 'yes'].includes(String(v ?? '').trim().toLowerCase());
  const readFlags = async () => {
    const r = await pool.query("select k, v from feature_flags where k in ('parser_rules_enabled','feed_interval_sec','old_tx_allowed','parser_party_names')");
    const m = {}; r.rows.forEach(x => { m[x.k] = x.v; });
    const on = asOn(m.parser_rules_enabled);
    const n = parseInt(String(m.feed_interval_sec ?? '').trim(), 10);
    return {
      parser_rules_enabled: on,
      feed_interval_sec: Number.isFinite(n) ? Math.min(MAX_FEED, Math.max(MIN_FEED, n)) : MIN_FEED,
      // Defaults: old transactions may be revealed (hidden by default anyway), party names stay excluded.
      old_tx_allowed: m.old_tx_allowed === undefined ? true : asOn(m.old_tx_allowed),
      parser_party_names: m.parser_party_names === undefined ? false : asOn(m.parser_party_names)
    };
  };
  app.get('/api/v1/admin/app-flags', apiLimiter, auth, adminOnly, withDb(async (_req, res) => {
    res.json({ ...(await readFlags()), min: MIN_FEED, max: MAX_FEED });
  }));
  app.put('/api/v1/admin/app-flags', apiLimiter, auth, adminOnly, withDb(async (req, res) => {
    const b = req.body || {};
    const before = await readFlags();
    const known = ['parser_rules_enabled', 'feed_interval_sec', 'old_tx_allowed', 'parser_party_names'];
    if (Object.keys(b).some(k => !known.includes(k))) return res.status(400).json({ error: 'مفتاح مش مدعوم' });
    if (b.parser_rules_enabled !== undefined && typeof b.parser_rules_enabled !== 'boolean') return res.status(400).json({ error: 'القيمة لازم تشغيل أو إيقاف' });
    if (b.feed_interval_sec !== undefined && (!Number.isInteger(b.feed_interval_sec) || b.feed_interval_sec < MIN_FEED || b.feed_interval_sec > MAX_FEED)) return res.status(400).json({ error: `الرقم لازم بين ${MIN_FEED} و ${MAX_FEED}` });
    if (b.old_tx_allowed !== undefined && typeof b.old_tx_allowed !== 'boolean') return res.status(400).json({ error: 'القيمة لازم تشغيل أو إيقاف' });
    if (b.parser_party_names !== undefined && typeof b.parser_party_names !== 'boolean') return res.status(400).json({ error: 'القيمة لازم تشغيل أو إيقاف' });
    const up = (k, v) => pool.query("insert into feature_flags (k, v, note) values ($1,$2,'typed') on conflict (k) do update set v=$2, note='typed', updated_at=now()", [k, v]);
    if (b.parser_rules_enabled !== undefined) await up('parser_rules_enabled', b.parser_rules_enabled ? 'true' : 'false');
    if (b.feed_interval_sec !== undefined) await up('feed_interval_sec', String(b.feed_interval_sec));
    if (b.old_tx_allowed !== undefined) await up('old_tx_allowed', b.old_tx_allowed ? 'true' : 'false');
    if (b.parser_party_names !== undefined) await up('parser_party_names', b.parser_party_names ? 'true' : 'false');
    const after = await readFlags();
    // اللي بيتغيّر بس، بالقيمة قبل وبعد، عشان سجل الأدمن يوضّح مين فتح إيه وإمتى
    const changed = {};
    Object.keys(b).forEach(k => { changed[k] = { before: before[k], after: after[k] }; });
    req._auditMeta = JSON.stringify(changed).slice(0, 400);
    res.json({ ok: true, ...after });
  }));
};
