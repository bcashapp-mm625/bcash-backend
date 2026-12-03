// Runs the real server.js against an in-memory Postgres (pg-mem) and exercises every route.
const fs = require('fs');
const path = require('path');
const crypto = require('crypto');
const { newDb, DataType } = require('pg-mem');

const db = newDb({ autoCreateForeignKeyIndices: true });
db.public.registerFunction({
  name: 'gen_random_uuid',
  returns: DataType.uuid,
  impure: true,
  implementation: () => crypto.randomUUID(),
});

db.public.registerFunction({ name: 'length', args: [DataType.text], returns: DataType.integer, implementation: x => String(x).length });

// schema: strip what pg-mem cannot do (extension install) and expression index
let sql = fs.readFileSync(path.join(__dirname, '..', 'schema.sql'), 'utf8');
sql = sql.replace(/create extension[^;]+;/gi, '');
sql = sql.replace(/create unique index if not exists users_email_lower_idx[^;]+;/gi, '');


(async () => {
  await db.public.none(sql);
  const adapter = db.adapters.createPg();
  require.cache[require.resolve('pg')] = { id: 'pg', filename: 'pg', loaded: true, exports: adapter };
  process.env.DATABASE_URL = 'postgres://mem/mem';
  process.env.PGSSL = 'off';
  process.env.JWT_SECRET = 'x'.repeat(40);
  process.env.ADMIN_EMAIL = 'admin@bcash.app';
  process.env.ADMIN_PASSWORD = 'adminpass123';
  process.env.PORT = '8098';
  require(path.join(__dirname, '..', 'server.js'));
  await new Promise(r => setTimeout(r, 700));

  const base = 'http://127.0.0.1:8098';
  const j = async (method, p, body, token) => {
    const r = await fetch(base + p, { method, headers: { 'content-type': 'application/json', ...(token ? { authorization: 'Bearer ' + token } : {}) }, body: body ? JSON.stringify(body) : undefined });
    const t = await r.text(); let b; try { b = JSON.parse(t); } catch { b = t; }
    return { code: r.status, body: b };
  };
  const out = [];
  const check = (name, cond, extra) => { out.push([cond ? 'PASS' : 'FAIL', name, cond ? '' : JSON.stringify(extra)]); };

  // synthetic sample encryption, same scheme as the server
  const KEY = crypto.createHash('sha256').update('bcash-sms-v1|' + process.env.JWT_SECRET).digest();
  const enc = txt => { const iv = crypto.randomBytes(12); const c = crypto.createCipheriv('aes-256-gcm', KEY, iv); const e = Buffer.concat([c.update(txt, 'utf8'), c.final()]); return Buffer.concat([iv, c.getAuthTag(), e]).toString('base64'); };

  let r = await j('GET', '/health');
  check('health reports ok and the build marker', r.code === 200 && r.body.ok === true && r.body.build === '1.104.0', r);
  r = await j('POST', '/api/v1/auth/register', { email: 'plain@example.com', password: 'secret123' });
  const userToken = r.body.token;
  r = await j('POST', '/api/v1/auth/login', { email: 'admin@bcash.app', password: 'adminpass123' });
  const A = r.body.token;
  check('admin login', !!A, r);

  for (const [m, p, b] of [['GET', '/api/v1/admin/rules-review'], ['POST', '/api/v1/admin/rules-review/activate', { reviewed: true }], ['POST', '/api/v1/admin/rules-review/rollback', {}], ['GET', '/api/v1/admin/app-flags'], ['PUT', '/api/v1/admin/app-flags', { feed_interval_sec: 30 }]]) {
    r = await j(m, p, b, userToken);
    check('non-admin 403 ' + m + ' ' + p, r.code === 403, r);
  }

  const rulesA = [
    { name: 'خصم محفظة', rx: 'تم خصم ([0-9,.]+) جنيه لصالح (\\S+)', type: 'OUT', amount: 1, party: 2 },
    { name: 'إيداع', rx: 'تم إيداع ([0-9,.]+) جنيه', type: 'IN', amount: 1 }
  ];
  r = await j('POST', '/api/v1/admin/parser-rules', { rules: rulesA }, A);
  check('save candidate', r.code === 200 && r.body.count === 2, r);
  r = await j('GET', '/api/v1/parser-rules', null, userToken);
  check('before any activation phones get the saved set unchanged', r.code === 200 && r.body.rules.length === 2, r);
  check('party names are not served by default', r.body.rules.every(x => x.party === undefined), r.body.rules);
  r = await j('GET', '/api/v1/admin/parser-rules', null, A);
  check('the admin still sees the stored party group', r.code === 200 && r.body.rules[0].party === 2, r.body);

  r = await j('GET', '/api/v1/admin/rules-review', null, A);
  check('review: no samples, nothing active, not rejected', r.code === 200 && r.body.rules.length === 2 && r.body.active === null && r.body.rejected === false && r.body.total_samples === 0 && r.body.rules.every(x => x.samples === 0 && x.safe), r);

  await db.public.none(`create table sms_samples (id bigserial primary key, pseudo text not null, sender text not null, category text not null, body_enc text not null, h text not null, msg_ts timestamptz not null)`);
  const ins = (cat, body, i) => db.public.none(`insert into sms_samples (pseudo, sender, category, body_enc, h, msg_ts) values ('U-t', 'SYN', '${cat}', '${enc(body)}', 'h${i}', now())`);
  await ins('spend', 'تم خصم 50 جنيه لصالح متجر', 1);
  await ins('spend', 'تم خصم 70.5 جنيه لصالح كافيه', 2);
  await ins('other', 'تم خصم 5 جنيه لصالح اعلان', 3);
  await ins('income', 'تم إيداع 100 جنيه', 4);
  await ins('spend', 'تم إيداع 10 جنيه', 5);
  await ins('other', 'رسالة مختلفة تماما', 6);
  r = await j('GET', '/api/v1/admin/rules-review', null, A);
  const [r1, r2] = r.body.rules;
  check('review counts matches and conflicts per rule', r.body.total_samples === 6 && r1.samples === 3 && r1.conflicts === 1 && r2.samples === 2 && r2.conflicts === 1, r.body);
  check('review exposes the rule fields as stored', r1.name === 'خصم محفظة' && r1.type === 'OUT' && r1.amount === 1 && r1.party === 2 && r2.party === 0, r1);
  const h1 = r.body.hash;

  r = await j('POST', '/api/v1/admin/rules-review/activate', { hash: h1 }, A);
  check('activate refuses without the reviewed confirmation', r.code === 400, r);
  r = await j('POST', '/api/v1/admin/rules-review/activate', { reviewed: true, hash: 'stale' }, A);
  check('activate refuses a stale hash', r.code === 409, r);
  r = await j('GET', '/api/v1/parser-rules', null, userToken);
  check('failed activations changed nothing for phones', r.body.rules.length === 2, r);

  r = await j('POST', '/api/v1/admin/rules-review/reject', { hash: h1 }, A);
  check('reject records the decision', r.code === 200, r);
  r = await j('GET', '/api/v1/admin/rules-review', null, A);
  check('review shows rejected', r.body.rejected === true && r.body.active === null, r.body);
  r = await j('POST', '/api/v1/admin/rules-review/activate', { reviewed: true, hash: h1 }, A);
  check('a rejected set cannot be activated', r.code === 409, r);

  // edit the candidate: rejection no longer applies to the new set
  const rulesB = [rulesA[0]];
  await j('POST', '/api/v1/admin/parser-rules', { rules: rulesB }, A);
  r = await j('GET', '/api/v1/admin/rules-review', null, A);
  const h2 = r.body.hash;
  check('new candidate has a new hash and is not rejected', h2 !== h1 && r.body.rejected === false, r.body);
  r = await j('POST', '/api/v1/admin/rules-review/activate', { reviewed: true, hash: h2 }, A);
  check('activate version 1', r.code === 200 && r.body.active.version === 1 && r.body.active.by === 'admin@bcash.app' && r.body.active.count === 1, r);
  r = await j('GET', '/api/v1/parser-rules', null, userToken);
  check('phones now get only the activated set', r.body.rules.length === 1 && r.body.rules[0].name === 'خصم محفظة', r);

  // changing the candidate after activation does not reach phones
  await j('POST', '/api/v1/admin/parser-rules', { rules: rulesA }, A);
  r = await j('GET', '/api/v1/parser-rules', null, userToken);
  check('editing the candidate does not change what phones get', r.body.rules.length === 1, r);
  r = await j('GET', '/api/v1/admin/rules-review', null, A);
  check('review shows active v1 and no previous', r.body.active.version === 1 && r.body.has_previous === false && r.body.rules.length === 2, r.body);
  const h3 = r.body.hash;
  r = await j('POST', '/api/v1/admin/rules-review/activate', { reviewed: true, hash: h2 }, A);
  check('old hash is refused after the candidate changed', r.code === 409, r);
  r = await j('POST', '/api/v1/admin/rules-review/rollback', {}, A);
  check('rollback refused with no previous version', r.code === 400, r);

  r = await j('POST', '/api/v1/admin/rules-review/activate', { reviewed: true, hash: h3 }, A);
  check('activate version 2', r.code === 200 && r.body.active.version === 2 && r.body.active.count === 2, r);
  r = await j('GET', '/api/v1/parser-rules', null, userToken);
  check('phones get v2', r.body.rules.length === 2, r);
  r = await j('POST', '/api/v1/admin/rules-review/rollback', {}, A);
  check('rollback restores the previous set as a new version', r.code === 200 && r.body.active.version === 3 && r.body.active.count === 1, r);
  r = await j('GET', '/api/v1/parser-rules', null, userToken);
  check('phones get the rolled-back set', r.body.rules.length === 1, r);
  r = await j('POST', '/api/v1/admin/rules-review/rollback', {}, A);
  check('second rollback refused', r.code === 400, r);

  // unsafe rule is reported, never counted
  await j('POST', '/api/v1/admin/parser-rules', { rules: rulesA }, A);
  await db.public.none(`update admin_settings set v='[{"name":"bad","rx":"(a+)+عشوائي","type":"OUT","amount":1}]' where k='parser_rules'`);
  r = await j('GET', '/api/v1/admin/rules-review', null, A);
  check('unsafe stored rule is flagged, not run', r.body.rules[0].safe === false && r.body.rules[0].samples === 0 && r.body.rules[0].safety_msg.length > 0, r.body);
  const hb = r.body.hash;
  r = await j('POST', '/api/v1/admin/rules-review/activate', { reviewed: true, hash: hb }, A);
  check('unsafe set cannot be activated', r.code === 400, r);

  // typed flags
  r = await j('GET', '/api/v1/admin/app-flags', null, A);
  check('flags default off and 15s', r.code === 200 && r.body.parser_rules_enabled === false && r.body.feed_interval_sec === 15 && r.body.min === 15 && r.body.max === 300, r);
  for (const [name, body] of [['below minimum', { feed_interval_sec: 10 }], ['above maximum', { feed_interval_sec: 301 }], ['fractional', { feed_interval_sec: 15.5 }], ['string number', { feed_interval_sec: '60' }], ['unknown key', { share_sms: true }], ['non-boolean switch', { parser_rules_enabled: 'yes' }]]) {
    r = await j('PUT', '/api/v1/admin/app-flags', body, A);
    check('flags reject ' + name, r.code === 400, r);
  }
  r = await j('GET', '/api/v1/admin/app-flags', null, A);
  check('rejected saves changed nothing', r.body.parser_rules_enabled === false && r.body.feed_interval_sec === 15, r.body);
  r = await j('PUT', '/api/v1/admin/app-flags', { feed_interval_sec: 60, parser_rules_enabled: true }, A);
  check('flags save valid values', r.code === 200 && r.body.feed_interval_sec === 60 && r.body.parser_rules_enabled === true, r);
  const ff = (await db.public.many("select k, v, note from feature_flags order by k")).filter(x => x.k === 'feed_interval_sec' || x.k === 'parser_rules_enabled');
  check('saved flags are stored as plain strings in the existing table', ff.length === 2 && ff.find(x => x.k === 'feed_interval_sec').v === '60' && ff.find(x => x.k === 'parser_rules_enabled').v === 'true' && ff.every(x => x.note === 'typed'), ff);
  r = await j('PUT', '/api/v1/admin/app-flags', { parser_rules_enabled: false }, A);
  check('switch can be turned back off without touching the interval', r.body.parser_rules_enabled === false && r.body.feed_interval_sec === 60, r);

  // privacy defaults: old transactions revealable (hidden by default on the phone), party names excluded
  r = await j('GET', '/api/v1/admin/app-flags', null, A);
  check('old transactions are allowed by default and party names are not', r.body.old_tx_allowed === true && r.body.parser_party_names === false, r.body);
  r = await j('PUT', '/api/v1/admin/app-flags', { old_tx_allowed: false }, A);
  check('admin can switch old transactions off', r.code === 200 && r.body.old_tx_allowed === false && r.body.parser_party_names === false, r);
  r = await j('PUT', '/api/v1/admin/app-flags', { parser_party_names: 'yes' }, A);
  check('party name switch rejects a non-boolean', r.code === 400, r);
  r = await j('PUT', '/api/v1/admin/app-flags', { parser_party_names: true }, A);
  check('admin can turn party names on explicitly', r.code === 200 && r.body.parser_party_names === true, r);
  r = await j('GET', '/api/v1/parser-rules', null, userToken);
  check('party group is served once an admin allows it', r.body.rules[0].party === 2, r.body.rules);
  await j('PUT', '/api/v1/admin/app-flags', { parser_party_names: false, old_tx_allowed: true }, A);
  r = await j('GET', '/api/v1/parser-rules', null, userToken);
  check('turning it back off removes the party group again', r.body.rules.every(x => x.party === undefined), r.body.rules);

  // user tags, internal notes, CSV export
  r = await j('GET', '/api/v1/me', null, userToken);
  const uid = r.body.id || (r.body.user && r.body.user.id);
  check('test user id found', /^[0-9a-f-]{36}$/i.test(uid || ''), r.body);
  r = await j('GET', '/api/v1/admin/users/' + uid + '/notes', null, A);
  check('no notes yet: empty tags and note', r.code === 200 && r.body.tags.length === 0 && r.body.note === '', r);
  r = await j('PUT', '/api/v1/admin/users/' + uid + '/notes', { tags: ['#VIP', 'vip', ' beta ', ''], note: ' يفضل الدعم بالتليفون ' }, A);
  check('tags are cleaned and deduped, note trimmed', r.code === 200 && JSON.stringify(r.body.tags) === JSON.stringify(['VIP', 'vip', 'beta']) && r.body.note === 'يفضل الدعم بالتليفون', r);
  r = await j('PUT', '/api/v1/admin/users/' + uid + '/notes', { note: 'تاني' }, A);
  check('updating only the note keeps the tags', r.code === 200 && r.body.tags.length === 3 && r.body.note === 'تاني', r);
  r = await j('PUT', '/api/v1/admin/users/' + uid + '/notes', { tags: 'x' }, A);
  check('tags must be a list', r.code === 400, r);
  r = await j('PUT', '/api/v1/admin/users/00000000-0000-4000-8000-000000000000/notes', { note: 'x' }, A);
  check('unknown user is 404', r.code === 404, r);
  r = await j('PUT', '/api/v1/admin/users/nope/notes', { note: 'x' }, A);
  check('bad id is 400', r.code === 400, r);
  r = await j('GET', '/api/v1/admin/users/' + uid + '/notes', null, userToken);
  check('a normal user cannot read admin notes', r.code === 403 || r.code === 401, r);
  r = await j('PUT', '/api/v1/admin/users/' + uid + '/notes', { note: 'x' }, userToken);
  check('a normal user cannot write admin notes', r.code === 403 || r.code === 401, r);
  r = await j('GET', '/api/v1/me', null, userToken);
  check('notes never appear in the user own profile', !JSON.stringify(r.body).includes('تاني'), r.body);
  r = await j('POST', '/api/v1/admin/users/export', null, A);
  check('export is CSV with a header, the user and the tags', r.code === 200 && typeof r.body === 'string' && r.body.includes('id,email,created') && r.body.includes('plain@example.com') && r.body.includes('VIP vip beta'), String(r.body).slice(0, 300));
  r = await fetch(base + '/api/v1/admin/users/export', { method: 'POST', headers: { authorization: 'Bearer ' + A, accept: 'application/json' } });
  const jb = await r.json();
  check('export as JSON for the admin app carries the csv text and row count', r.status === 200 && typeof jb.csv === 'string' && jb.csv.includes('VIP vip beta') && jb.rows >= 1, jb);
  r = await j('GET', '/api/v1/admin/user-tags', null, A);
  check('tag map lists the tagged user', r.code === 200 && Array.isArray(r.body.tags[uid]) && r.body.tags[uid].includes('VIP'), r);
  r = await j('GET', '/api/v1/admin/user-tags', null, userToken);
  check('normal user cannot read the tag map', r.code === 403 || r.code === 401, r);
  r = await j('GET', '/api/v1/admin/user-tags', null, null);
  check('tag map without a token is 401', r.code === 401, r);
  r = await j('GET', '/api/v1/admin/stats', null, null);
  check('stats without a token is 401', r.code === 401, r);
  r = await j('POST', '/api/v1/admin/users/export', null, null);
  check('export without a token is 401', r.code === 401, r);
  r = await j('GET', '/api/v1/admin/users/' + uid + '/notes', null, null);
  check('notes without a token are 401', r.code === 401, r);
  r = await j('PUT', '/api/v1/admin/users/' + uid + '/notes', { note: 'x' }, null);
  check('note write without a token is 401', r.code === 401, r);
  r = await j('POST', '/api/v1/admin/users/export', null, userToken);
  check('a normal user cannot export', r.code === 403 || r.code === 401, r);
  r = await j('GET', '/api/v1/admin/audit?limit=100', null, A);
  const au = (r.body.items || r.body.rows || []);
  check('note saves and the export are in the audit log', au.some(x => x.method === 'PUT' && x.path.endsWith('/notes')) && au.some(x => x.method === 'POST' && x.path === '/api/v1/admin/users/export'), au.slice(0, 3));
  check('audit meta for notes does not copy the note text', !au.filter(x => x.path.endsWith('/notes')).some(x => String(x.meta).includes('تاني') || String(x.meta).includes('بالتليفون')), au.filter(x => x.path.endsWith('/notes')).map(x => x.meta));

  r = await j('GET', '/api/v1/admin/audit?limit=50', null, A);
  const paths = (r.body.items || r.body.rows || []).map(x => x.method + ' ' + x.path);
  const flagRows = (r.body.items || r.body.rows || []).filter(x => x.method === 'PUT' && x.path === '/api/v1/admin/app-flags');
  const withBeforeAfter = flagRows.map(x => String(x.meta || '')).filter(m => m.includes('old_tx_allowed') && m.includes('parser_party_names') && m.includes('"before"') && m.includes('"after"'));
  check('flag saves are audited with before/after for both new keys', withBeforeAfter.length > 0, flagRows.slice(0, 2).map(x => x.meta));
  check('activation, reject, rollback and flag saves are in the admin audit log', ['POST /api/v1/admin/rules-review/activate', 'POST /api/v1/admin/rules-review/reject', 'POST /api/v1/admin/rules-review/rollback', 'PUT /api/v1/admin/app-flags'].every(p => paths.includes(p)), paths.slice(0, 12));

  console.log(out.map(o => o.join(' | ')).join('\n'));
  const fails = out.filter(o => o[0] === 'FAIL').length;
  console.log('\n' + (out.length - fails) + '/' + out.length + ' passed');
  process.exit(fails ? 1 : 0);
})().catch(e => { console.error('HARNESS ERROR', e); process.exit(2); });
