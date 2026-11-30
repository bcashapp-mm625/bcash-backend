// Real PostgreSQL only, dedicated ephemeral CI database. Never use production URL.
const assert=require('node:assert/strict'),crypto=require('crypto');const {Pool}=require('pg');
const {RecoveryPgStoreDraft}=require('../recovery-pg-draft');const {RecoveryDraft,verifier}=require('../recovery-draft');
(async()=>{
 if(process.env.DRAFT_TEST_DATABASE!=='ephemeral-ci')throw Error('ephemeral CI database required');
 const p=new Pool({connectionString:process.env.DRAFT_TEST_URL});
 try{
 await p.query(`create table recovery_state_draft(user_id text primary key,state jsonb);create table pair_devices(id text primary key,user_id text,revoked boolean default false);create table access_grants_draft(user_id text,source_id text,reader_id text,revoked boolean);create table pair_requests(user_id text,used boolean);create table recovery_proofs_draft(nonce text primary key,user_id text,installation_id text,expires_at timestamptz,used boolean);create table draft_history(user_id text,body text);`);
 const secret=crypto.randomBytes(32).toString('hex');
 const v=await verifier(secret);
 await p.query('insert into recovery_state_draft values($1,$2)',['u',JSON.stringify({protected:true,recovery:v})]);
 await p.query("insert into pair_devices(id,user_id) values('old','u'),('new','u');insert into access_grants_draft values('u','old','new',false);insert into pair_requests values('u',false);insert into draft_history values('u','synthetic preserve')");
 await p.query('insert into recovery_proofs_draft values($1,$2,$3,$4,false)',['proof','u','new',new Date(Date.now()+300000)]);
 const store=new RecoveryPgStoreDraft(p),api=new RecoveryDraft(store);
 const args={user:'u',validAccountLogin:true,secret,replacementInstallation:'new',proofNonce:'proof',now:Date.now()};
 const results=await Promise.all([api.recover(args),api.recover(args)]);
 assert.equal(results.filter(x=>x.ok).length,1);
 assert.equal((await p.query("select revoked from pair_devices where id='old'")).rows[0].revoked,true);
 assert.equal((await p.query("select used from recovery_proofs_draft where nonce='proof'")).rows[0].used,true);
 assert.equal((await p.query('select count(*)::int n from draft_history')).rows[0].n,1);
 // Deliberate error after a mutation must roll back every table.
 await assert.rejects(store.lock('u',async(row,tx)=>{await tx.revoke('new');row.shouldNotPersist=true;throw Error('rollback check');}));
 assert.ok(!(await p.query("select state from recovery_state_draft where user_id='u'")).rows[0].state.shouldNotPersist);
 console.log('REAL PostgreSQL integration passed: concurrent recovery succeeds once, nonce consumed, old credentials revoked, history retained, rollback verified.');
 }finally{await p.end();}
})().catch(e=>{console.error(e.message);process.exitCode=1;});
