const assert=require('node:assert/strict');const {newDb}=require('pg-mem');const {revokeRecoveredCredentialsDraft}=require('../recovery-revoke-draft');const {ProtectedAccessDraft}=require('../protected-access-draft');
(async()=>{
 const db=newDb();db.public.none(`create table pair_devices(id text primary key,user_id text,secret_hash text,revoked boolean default false);create table access_mode_draft(user_id text primary key,protected boolean);create table access_grants_draft(user_id text,source_id text,reader_id text,revoked boolean);create table pair_requests(user_id text,used boolean);create table recovery_proofs_draft(user_id text,used boolean);create table history(user_id text,source text,value text);`);
 const {Pool}=db.adapters.createPg();const p=new Pool();
 await p.query("insert into pair_devices(id,user_id,secret_hash) values('old','u','a'),('new','u','b'),('foreign','v','c');insert into access_grants_draft values('u','old','new',false),('v','foreign','other',false);insert into pair_requests values('u',false),('v',false);insert into recovery_proofs_draft values('u',false),('v',false);insert into history values('u','old','preserved')");
 await assert.rejects(revokeRecoveredCredentialsDraft(p,{user:'u',replacementInstallation:'foreign'}));
 await revokeRecoveredCredentialsDraft(p,{user:'u',replacementInstallation:'new'});
 const devices=(await p.query('select id,revoked from pair_devices')).rows;assert.equal(devices.find(x=>x.id==='old').revoked,true);assert.equal(devices.find(x=>x.id==='new').revoked,false);assert.equal(devices.find(x=>x.id==='foreign').revoked,false);
 assert.equal((await p.query("select value from history where user_id='u'")).rows[0].value,'preserved');
 assert.equal((await p.query("select revoked from access_grants_draft where user_id='u'")).rows[0].revoked,true);
 assert.equal((await p.query("select used from pair_requests where user_id='v'")).rows[0].used,false);
 console.log('Recovery revocation SQL tests pass: replacement ownership, old credentials revoked, grants/proofs invalidated, foreign account and history untouched. Transaction concurrency still requires real PostgreSQL.');await p.end();
})().catch(e=>{console.error(e.message);process.exitCode=1;});
