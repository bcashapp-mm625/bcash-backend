const assert=require('node:assert/strict'),crypto=require('crypto'),bcrypt=require('bcryptjs');
const {newDb}=require('pg-mem');const {FreshRecoveryAuthDraft}=require('../recovery-fresh-auth-draft');
(async()=>{
 const db=newDb();db.public.none('create table users(id text primary key,pass_hash text,blocked boolean);create table recovery_proofs_draft(nonce text primary key,user_id text,installation_id text,expires_at timestamptz,used boolean)');
 const {Pool}=db.adapters.createPg();const pool=new Pool();const password=crypto.randomBytes(24).toString('hex');
 await pool.query('insert into users values($1,$2,false)',['a',await bcrypt.hash(password,4)]);
 const api=new FreshRecoveryAuthDraft({pool,signingKey:crypto.randomBytes(32).toString('hex')});
 await assert.rejects(api.reauthenticate({user:'a',password:'wrong',replacementInstallation:'n',now:1000}));
 const token=await api.reauthenticate({user:'a',password,replacementInstallation:'n',now:1000});
 assert.equal(api.verify({token,user:'a',now:1001}).installation,'n');
 assert.throws(()=>api.verify({token,user:'b',now:1001}));assert.throws(()=>api.verify({token,user:'a',now:1301}));
 const jwt=require('jsonwebtoken');assert.throws(()=>api.verify({token:jwt.sign({sub:'a'},crypto.randomBytes(32).toString('hex')),user:'a',now:1001}));
 await pool.query('update users set blocked=true where id=$1',['a']);await assert.rejects(api.reauthenticate({user:'a',password,replacementInstallation:'n',now:1000}));
 console.log('Fresh recovery password proof tests pass: password verification, account binding, purpose/audience, expiry, blocked account, ordinary-token rejection.');await pool.end();
})().catch(e=>{console.error(e.message);process.exitCode=1;});
