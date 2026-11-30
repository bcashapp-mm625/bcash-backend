const assert=require('node:assert/strict');
const {newDb,DataType}=require('pg-mem');
const express=require('express');
(async()=>{
 const db=newDb(); db.public.registerFunction({name:'now',returns:DataType.timestamptz,impure:true,implementation:()=>new Date()});
 db.public.none('create table users(id uuid primary key)');
 const {Pool}=db.adapters.createPg(); const pool=new Pool();
 const u='00000000-0000-4000-8000-000000000001',v='00000000-0000-4000-8000-000000000002';
 await pool.query('insert into users values($1),($2)',[u,v]);
 const app=express();app.use(express.json());
 require('../routes7')(app,{pool,auth:(req,res,next)=>{req.user={sub:req.headers['x-test-user']||u};next();},apiLimiter:(a,b,n)=>n()});
 const server=app.listen(0,'127.0.0.1'); await new Promise(r=>server.once('listening',r));
 const base='http://127.0.0.1:'+server.address().port+'/api/v1/pair/';
 async function call(p,b,user=u){const r=await fetch(base+p,{method:'POST',headers:{'content-type':'application/json','x-test-user':user},body:JSON.stringify(b)});let j;try{j=await r.json();}catch{j={};}return {s:r.status,b:j};}
 try {
  const a=(await call('enroll',{label:'A',phone:'01000000000'})).b;
  const b=(await call('enroll',{label:'B',phone:'01100000000'})).b;
  const aa={device_id:a.id,device_secret:a.secret},bb={device_id:b.id,device_secret:b.secret};
  assert.equal((await call('list',{...aa,device_secret:'wrong'})).s,403);
  assert.equal((await call('list',aa,v)).s,403);
  const req=(await call('request',{...aa,target:b.id})).b;
  assert.ok(req.id);
  assert.equal((await call('issue',{...aa,request_id:req.id})).s,409);
  const pending=await call('pending',bb);assert.equal(pending.b.requests.length,1);assert.ok(!JSON.stringify(pending.b).includes('code_hash'));
  const issue=await call('issue',{...bb,request_id:req.id});assert.equal(issue.s,200);assert.match(issue.b.code,/^\d{6}$/);
  assert.equal((await call('issue',{...bb,request_id:req.id})).s,409);
  const c=await call('confirm',{...aa,request_id:req.id,code:issue.b.code});assert.equal(c.b.ok,true);assert.equal(c.b.sim_verified,false);
  assert.equal((await call('list',aa)).b.devices.find(x=>x.id===b.id).paired,true);
  assert.equal((await call('confirm',{...aa,request_id:req.id,code:issue.b.code})).s,400);
  const q=(await call('request',{...aa,target:b.id})).b;
  const i=(await call('issue',{...bb,request_id:q.id})).b;
  const wrong=i.code==='100000'?'100001':'100000';
  for(let n=0;n<5;n++)assert.equal((await call('confirm',{...aa,request_id:q.id,code:wrong})).s,400);
  assert.equal((await call('confirm',{...aa,request_id:q.id,code:i.code})).s,400);
  const exp=(await call('request',{...aa,target:b.id})).b;
  await pool.query('update pair_requests set expires_at=$1 where id=$2',[new Date(Date.now()-1000),exp.id]);
  assert.equal((await call('issue',{...bb,request_id:exp.id})).s,409);
  assert.equal((await call('revoke',bb)).b.ok,true);
  assert.equal((await call('pending',bb)).s,403);
  console.log('Pairing integration tests passed: device binding, account isolation, target restriction, expiry, attempt cap, single use.');
 } finally {await new Promise(r=>server.close(r));await pool.end();}
})().catch(e=>{console.error(e.message);process.exitCode=1;});
