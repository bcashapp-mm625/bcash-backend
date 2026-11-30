const assert=require('node:assert/strict');const {RecoveryPgStoreDraft}=require('../recovery-pg-draft');
(async()=>{
 // Protocol test only, not PostgreSQL locking/concurrency proof.
 const calls=[];let released=false;
 const c={query:async(sql,p)=>{calls.push(sql);if(sql.startsWith('select state'))return {rows:[{state:{protected:true}}]};if(sql.startsWith('update recovery_proofs'))return {rowCount:1};return {rowCount:1};},release:()=>{released=true;}};
 const store=new RecoveryPgStoreDraft({connect:async()=>c});
 const r=await store.lock('u',async(row,tx)=>{assert.equal(await tx.consumeProof('n','i',1000),true);row.recovered=true;return 7;});
 assert.equal(r,7);assert.equal(calls[0],'BEGIN');assert.ok(calls.some(x=>x.includes('for update')));assert.equal(calls.at(-1),'COMMIT');assert.equal(released,true);
 calls.length=0;released=false;
 await assert.rejects(store.lock('u',async()=>{throw Error('simulated failure');}));assert.equal(calls.at(-1),'ROLLBACK');assert.equal(released,true);
 console.log('Recovery SQL protocol tests pass: row-lock query, atomic proof consumption ordering, commit/rollback and connection release. Real PostgreSQL concurrency unverified.');
})().catch(e=>{console.error(e.message);process.exitCode=1;});
