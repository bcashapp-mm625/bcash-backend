const assert=require('node:assert/strict');
const {recoveryTransportDraft}=require('../recovery-transport-draft');
(async()=>{
 const rows=new Map();const store={lock:async(u,f)=>{const r=rows.get(u)||{};rows.set(u,r);return f(r);}};
 const verifier={salt:'a'.repeat(32),digest:'b'.repeat(64)};
 const t=recoveryTransportDraft({store,recovery:{recover:async()=>({ok:true})},identifyInstallation:async r=>r.device,freshAuth:{verify:({token})=>{if(token!=='server-proof')throw Error('bad proof');return {installation:'new',nonce:'test-nonce'};}}});
 const base={secure:true,user:{sub:'u'},device:{approved:true},body:{verifier,saved_confirmed:true,explicit_opt_in:true}};
 await assert.rejects(t.setup({...base,secure:false}));
 await assert.rejects(t.setup({...base,device:{approved:false}}));
 await assert.rejects(t.setup({...base,body:{...base.body,recovery_secret:'must-not-send'}}));
 assert.equal((await t.setup(base)).ok,true);assert.deepEqual(rows.get('u').recovery,verifier);
 await assert.rejects(t.setup(base));
 await assert.rejects(t.recover({...base,body:{...base.body,reauth_proof:'bad'}}));
 assert.equal((await t.recover({...base,body:{...base.body,reauth_proof:'server-proof'}})).ok,true);
 console.log('Unmounted recovery transport tests pass: HTTPS, approved device, explicit setup, plaintext rejection, fresh login requirement.');
})().catch(e=>{console.error(e.message);process.exitCode=1;});
