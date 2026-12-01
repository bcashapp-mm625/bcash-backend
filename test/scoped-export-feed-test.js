// Export/feed SQL authorization tests for the unmounted draft gateway. Synthetic rows only.
const assert=require('node:assert/strict');
const {newDb}=require('pg-mem');
const {ProtectedAccessDraft}=require('../protected-access-draft');
const {ScopedDataDraft}=require('../scoped-data-draft');
(async()=>{
 const db=newDb();
 db.public.none(`create table pair_devices(id text primary key,user_id text,secret_hash text,revoked boolean default false);
  create table access_mode_draft(user_id text primary key,protected boolean);
  create table access_grants_draft(user_id text,source_id text,reader_id text,revoked boolean,primary key(user_id,source_id,reader_id));
  create table scoped_transactions_draft(seq serial primary key,user_id text,source_installation text,amount numeric,kind text);
  create table scoped_balances_draft(user_id text,source_installation text,wallet text,amount numeric,unique(user_id,source_installation,wallet));`);
 const {Pool}=db.adapters.createPg();const p=new Pool(),access=new ProtectedAccessDraft(p),api=new ScopedDataDraft(p,access);
 await p.query("insert into pair_devices(id,user_id,secret_hash) values('A','u','a'),('B','u','b'),('X','v','x')");
 await p.query("insert into access_mode_draft values('u',true)");
 // Interleaved sources: legacy, A, B, X alternating so pagination must filter, not slice a pre-filtered page.
 for(let n=1;n<=12;n++){
  const src=[null,'A','B','X'][n%4];
  const user=src==='X'?'v':'u';
  await p.query('insert into scoped_transactions_draft(user_id,source_installation,amount,kind) values($1,$2,$3,$4)',[user,src,n,'IN']);
 }
 try {
  // 1. Export pages as A: only legacy + A rows, and pagination keeps advancing.
  let after=0,seen=[],guard=0;
  while(guard++<20){
   const page=await api.exportPage('u','A',after);
   if(!page.length)break;
   seen.push(...page);
   after=page[page.length-1].seq;
  }
  assert.ok(seen.length>0,'export returns rows');
  assert.ok(seen.every(r=>r.source_installation===null||r.source_installation==='A'),'export never leaks another source');
  assert.equal(new Set(seen.map(r=>r.seq)).size,seen.length,'pagination does not repeat rows');

  // 2. Feed uses the same scope as export.
  const feed=await api.feed('u','A',0);
  assert.ok(feed.every(r=>r.source_installation===null||r.source_installation==='A'),'feed never leaks another source');
  assert.ok(feed.length<=20);

  // 3. Grant then revoke changes export and feed immediately.
  await access.grant({user:'u',source:'B',reader:'A'});
  const granted=await api.exportPage('u','A',0);
  assert.ok(granted.some(r=>r.source_installation==='B'),'granted source appears in export');
  assert.ok(!granted.some(r=>r.source_installation==='X'),'foreign account never appears');
  await access.revoke({user:'u',source:'B',reader:'A'});
  const revoked=await api.exportPage('u','A',0);
  assert.ok(!revoked.some(r=>r.source_installation==='B'),'revocation applies to export at once');
  assert.ok(!(await api.feed('u','A',0)).some(r=>r.source_installation==='B'),'revocation applies to feed at once');

  // 4. A read grant is not a write or delete grant.
  await access.grant({user:'u',source:'B',reader:'A'});
  await api.write('u','A',{source_installation:'B',amount:5,kind:'OUT'});
  const forged=await p.query("select source_installation from scoped_transactions_draft where amount=5");
  assert.equal(forged.rows[0].source_installation,'A','a granted source is never written to on the caller\'s claim');
  const bRow=await p.query("select seq from scoped_transactions_draft where user_id='u' and source_installation='B' limit 1");
  assert.equal(await api.deleteOwn('u','A',bRow.rows[0].seq),0,'a read grant does not allow deleting the granted source rows');
  const ownRow=await p.query("select seq from scoped_transactions_draft where amount=5");
  assert.equal(await api.deleteOwn('u','A',ownRow.rows[0].seq),1,'the owner can still delete its own row');
  await access.revoke({user:'u',source:'B',reader:'A'});

  // 5. No installation means legacy rows only, never a device's rows.
  const legacy=await api.exportPage('u',null,0);
  assert.ok(legacy.every(r=>r.source_installation===null),'unpaired reader sees only legacy rows');
  const legacyFeed=await api.feed('u',null,0);
  assert.ok(legacyFeed.every(r=>r.source_installation===null),'unpaired feed sees only legacy rows');

  // 6. A hostile alias cannot be pasted into the SQL text.
  await assert.rejects(api.scope('u','A',"t' or 1=1 --"),/invalid_alias/,'hostile alias rejected');
  const okScope=await api.scope('u','A','t');
  assert.match(okScope.sql,/^t\.user_id=\$1/,'plain alias still accepted');

  console.log('Scoped export/feed authorization tests passed: same scope for export and feed, no cross-source or cross-account rows, pagination advances without repeats, grant/revoke take effect immediately, read grant is not write/delete, unpaired sees legacy only, alias injection rejected.');
 } finally {await p.end();}
})().catch(e=>{console.error(e.message);process.exitCode=1;});
