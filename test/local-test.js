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
  process.env.PORT = '8099';

  require(path.join(__dirname, '..', 'server.js'));
  await new Promise(r => setTimeout(r, 700));

  const base = 'http://127.0.0.1:8099';
  const j = async (method, p, body, token) => {
    const r = await fetch(base + p, {
      method,
      headers: { 'content-type': 'application/json', ...(token ? { authorization: 'Bearer ' + token } : {}) },
      body: body ? JSON.stringify(body) : undefined,
    });
    const t = await r.text();
    let b; try { b = JSON.parse(t); } catch { b = t; }
    return { code: r.status, body: b };
  };

  const out = [];
  const check = (name, cond, extra) => { out.push([cond ? 'PASS' : 'FAIL', name, cond ? '' : JSON.stringify(extra)]); };

  let r = await j('GET', '/health');
  check('health', r.code === 200 && r.body.ok === true, r);

  r = await j('POST', '/api/v1/auth/register', { email: 'User@Example.com', password: 'secret123' });
  check('register 201', r.code === 201 && !!r.body.token && r.body.admin === false, r);
  const userToken = r.body.token;

  r = await j('POST', '/api/v1/auth/register', { email: 'user@example.com', password: 'secret123' });
  check('duplicate email 409', r.code === 409, r);

  r = await j('POST', '/api/v1/auth/register', { email: 'bad', password: 'secret123' });
  check('bad email 400', r.code === 400, r);

  r = await j('POST', '/api/v1/auth/register', { email: 'x@y.zz', password: '123' });
  check('short password 400', r.code === 400, r);

  r = await j('POST', '/api/v1/auth/login', { email: 'user@example.com', password: 'wrongpass' });
  check('wrong password 401', r.code === 401, r);

  r = await j('POST', '/api/v1/auth/login', { email: 'USER@example.com', password: 'secret123' });
  check('login case-insensitive 200', r.code === 200 && !!r.body.token, r);

  r = await j('GET', '/api/v1/me', null, userToken);
  check('me 200 blocked=false', r.code === 200 && r.body.blocked === false, r);

  r = await j('GET', '/api/v1/me', null, 'garbage');
  check('me bad token 401', r.code === 401, r);

  r = await j('POST', '/api/v1/sync/totals', { income: 1500.5, expense: 320.25, count: 7 }, userToken);
  check('sync totals 200', r.code === 200 && r.body.ok === true, r);

  r = await j('GET', '/api/v1/me', null, userToken);
  check('totals stored', r.code === 200 && Math.abs(r.body.income - 1500.5) < 0.01 && r.body.count === 7, r);

  r = await j('GET', '/api/v1/admin/users', null, userToken);
  check('non-admin blocked 403', r.code === 403, r);

  r = await j('POST', '/api/v1/auth/login', { email: 'admin@bcash.app', password: 'adminpass123' });
  check('admin login admin=true', r.code === 200 && r.body.admin === true, r);
  const adminToken = r.body.token;

  r = await j('GET', '/api/v1/admin/users?limit=50', null, adminToken);
  check('admin list users', r.code === 200 && Array.isArray(r.body.users) && r.body.users.length >= 2, r);
  const target = (r.body.users || []).find(u => u.email === 'user@example.com');

  r = await j('PATCH', '/api/v1/admin/users/' + (target ? target.id : '00000000-0000-0000-0000-000000000000') + '/blocked', { blocked: true }, adminToken);
  check('admin block user', r.code === 200 && r.body.blocked === true, r);

  r = await j('GET', '/api/v1/me', null, userToken);
  check('blocked user rejected 403', r.code === 403, r);

  r = await j('POST', '/api/v1/auth/login', { email: 'user@example.com', password: 'secret123' });
  check('blocked user cannot login 403', r.code === 403, r);

  r = await j('PATCH', '/api/v1/admin/users/' + (target ? target.id : 'x') + '/blocked', { blocked: false }, adminToken);
  check('admin unblock', r.code === 200 && r.body.blocked === false, r);

  r = await j('POST', '/api/v1/auth/login', { email: 'user@example.com', password: 'secret123' });
  check('unblocked can login again', r.code === 200, r);

  console.log(out.map(o => o.join(' | ')).join('\n'));
  const fails = out.filter(o => o[0] === 'FAIL').length;
  console.log('\n' + (out.length - fails) + '/' + out.length + ' passed');
  process.exit(fails ? 1 : 0);
})().catch(e => { console.error('HARNESS ERROR', e); process.exit(2); });
