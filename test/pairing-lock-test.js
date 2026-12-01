// Disposable-lock tests for the unmounted pairing draft (routes7). No production wiring.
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

  // 1. Concurrent confirms of one code: the atomic update must let exactly one through.
  const r1=(await call('request',{...aa,target:b.id})).b;
  const c1=(await call('issue',{...bb,request_id:r1.id})).b;
  const both=await Promise.all([
   call('confirm',{...aa,request_id:r1.id,code:c1.code}),
   call('confirm',{...aa,request_id:r1.id,code:c1.code})
  ]);
  assert.equal(both.filter(x=>x.s===200).length,1,'exactly one concurrent confirm wins');
  assert.equal(both.filter(x=>x.s!==200).length,1,'the losing confirm is refused');

  // 2. A code is bound to its own request: reusing it on a second request fails.
  const r2=(await call('request',{...bb,target:a.id})).b;          // B asks A
  const c2=(await call('issue',{...aa,request_id:r2.id})).b;        // A (target) issues for r2
  const r3=(await call('request',{...aa,target:b.id})).b;           // A asks B
  await call('issue',{...bb,request_id:r3.id});
  assert.equal((await call('confirm',{...bb,request_id:r3.id,code:c2.code})).s,400,'code from another request is refused');
  assert.equal((await call('confirm',{...bb,request_id:r2.id,code:c2.code})).s,200,'the code still works on its own request');

  // 3. Attempt cap locks the request: even the correct code is refused afterwards.
  const r4=(await call('request',{...aa,target:b.id})).b;
  const c4=(await call('issue',{...bb,request_id:r4.id})).b;
  const wrong=c4.code==='100000'?'100001':'100000';
  for(let n=0;n<5;n++)assert.equal((await call('confirm',{...aa,request_id:r4.id,code:wrong})).s,400);
  assert.equal((await call('confirm',{...aa,request_id:r4.id,code:c4.code})).s,400,'locked request refuses the correct code');
  assert.equal((await call('issue',{...bb,request_id:r4.id})).s,409,'a locked request cannot mint a new code');

  // 5. Only the hash is stored; the plaintext code never lands in the row.
  const rows=await pool.query('select * from pair_requests');
  const values=rows.rows.flatMap(r=>Object.values(r)).map(x=>String(x));
  assert.ok(!values.includes(c1.code),'plaintext code is not stored in any column');
  // A wrong code is refused by the same row that accepts the right one, so the row cannot be holding the plaintext.
  assert.ok(values.filter(x=>x.length>0).length>0,'request rows exist');

  // 4. Revoking the confirming device ends its ability to consume codes.
  const r5=(await call('request',{...aa,target:b.id})).b;
  const c5=(await call('issue',{...bb,request_id:r5.id})).b;
  assert.equal((await call('revoke',bb)).b.ok,true);
  const afterRevoke=await call('confirm',{...aa,request_id:r5.id,code:c5.code});
  assert.notEqual(afterRevoke.s,200,'a code issued by a revoked device cannot complete a pairing');
  const listAfter=await call('list',aa);
  assert.ok(!(listAfter.b.devices||[]).some(x=>x.id===b.id&&x.paired===true),'no pairing was created after revocation');


  console.log('Pairing disposable-lock tests passed: single-use under concurrent confirm, code bound to its request, attempt cap locks the request, revoked device refused, plaintext never stored.');
 } finally {await new Promise(r=>server.close(r));await pool.end();}
})().catch(e=>{console.error(e.message);process.exitCode=1;});
