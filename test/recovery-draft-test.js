const assert=require('node:assert/strict');
const crypto=require('crypto');
const {RecoveryDraft,matches}=require('../recovery-draft');
class TestStore {
 constructor(){this.rows=new Map();this.queue=new Map();}
 lock(user,fn){
  const previous=this.queue.get(user)||Promise.resolve();
  const next=previous.then(()=>{if(!this.rows.has(user))this.rows.set(user,{});return fn(this.rows.get(user));});
  this.queue.set(user,next.catch(()=>{}));return next;
 }
}
(async()=>{
 const store=new TestStore(),api=new RecoveryDraft(store);
 const secret=crypto.randomBytes(32).toString('hex');
 await assert.rejects(api.activate({user:'a',secret,approvedInstallation:true,savedConfirmed:false,explicitOptIn:true}));
 await api.activate({user:'a',secret,approvedInstallation:true,savedConfirmed:true,explicitOptIn:true});
 const row=store.rows.get('a');assert.ok(!JSON.stringify(row).includes(secret));assert.equal(await matches(secret,row.recovery),true);
 row.history=['immutable original'];row.installations=['old'];row.grants=['g'];row.pending=['p'];
 const requests=await Promise.all([api.recover({user:'a',validAccountLogin:true,secret,replacementInstallation:'new',now:100}),api.recover({user:'a',validAccountLogin:true,secret,replacementInstallation:'attacker',now:100})]);
 assert.equal(requests.filter(x=>x.ok).length,1);assert.deepEqual(row.history,['immutable original']);assert.deepEqual(row.grants,[]);assert.deepEqual(row.pending,[]);assert.deepEqual(row.installations,['new']);assert.equal(row.recovery,null);assert.equal(row.recoverySetupRequired,true);
 const s2=crypto.randomBytes(32).toString('hex');await api.activate({user:'b',secret:s2,approvedInstallation:true,savedConfirmed:true,explicitOptIn:true});
 await assert.rejects(api.recover({user:'b',validAccountLogin:false,secret:s2,replacementInstallation:'x',now:1}));
 for(let i=0;i<5;i++)assert.equal((await api.recover({user:'b',validAccountLogin:true,secret,replacementInstallation:'x',now:1})).ok,false);
 assert.equal((await api.recover({user:'b',validAccountLogin:true,secret:s2,replacementInstallation:'x',now:2})).locked,true);
 assert.equal((await api.recover({user:'b',validAccountLogin:true,secret:s2,replacementInstallation:'x',now:31*60_000})).ok,true);
 const s3=crypto.randomBytes(32).toString('hex'),s4=crypto.randomBytes(32).toString('hex');await api.activate({user:'c',secret:s3,approvedInstallation:true,savedConfirmed:true,explicitOptIn:true});
 await api.rotate({user:'c',approvedInstallation:true,newSecret:s4,savedConfirmed:true});
 assert.equal((await api.recover({user:'c',validAccountLogin:true,secret:s3,replacementInstallation:'n',now:1})).ok,false);
 assert.equal((await api.recover({user:'c',validAccountLogin:true,secret:s4,replacementInstallation:'n',now:2})).ok,true);
 console.log('Private recovery draft tests passed: consent, no plaintext storage, single use/concurrency, revocation, history preservation, login requirement, lockout, explicit rotation.');
})().catch(e=>{console.error(e.message);process.exitCode=1;});
