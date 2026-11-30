// Private draft, not mounted on any HTTP route. No owner account state is changed.
// 256-bit client-generated recovery secret, sent only over HTTPS during recovery.
// Server stores a random salt and scrypt verifier, never plaintext.
const crypto=require('crypto');
const derive=(secret,salt)=>new Promise((resolve,reject)=>crypto.scrypt(secret,salt,32,(e,k)=>e?reject(e):resolve(k)));
const validSecret=s=>typeof s==='string' && /^[0-9a-f]{64}$/.test(s);
async function verifier(secret) {
  if(!validSecret(secret))throw Error('invalid recovery secret');
  const salt=crypto.randomBytes(16).toString('hex');
  return {salt,digest:(await derive(secret,salt)).toString('hex')};
}
async function matches(secret,record) {
  if(!validSecret(secret)||!record||!record.salt||!record.digest)return false;
  const got=await derive(secret,record.salt);
  const wanted=Buffer.from(record.digest,'hex');
  return wanted.length===got.length && crypto.timingSafeEqual(wanted,got);
}
// Store must provide serializable per-user transaction + row lock. Kept abstract
// here so this draft cannot accidentally mutate an actual account.
class RecoveryDraft {
  constructor(store){this.store=store;}
  async activate({user,approvedInstallation,secret,savedConfirmed,explicitOptIn}) {
    if(!approvedInstallation||!savedConfirmed||!explicitOptIn)throw Error('explicit activation and saved-code acknowledgement required');
    const v=await verifier(secret);
    return this.store.lock(user,async row=>{
      if(row.protected)throw Error('already active; use explicit rotation');
      row.protected=true;row.recovery=v;row.recoveryGeneration=1;
      return {active:true,generation:1};
    });
  }
  async rotate({user,approvedInstallation,newSecret,savedConfirmed}) {
    if(!approvedInstallation||!savedConfirmed)throw Error('approved phone and saved-code acknowledgement required');
    const v=await verifier(newSecret);
    return this.store.lock(user,async row=>{
      if(!row.protected)throw Error('not active');
      row.recovery=v;row.recoveryGeneration++;
      return {generation:row.recoveryGeneration};
    });
  }
  async recover({user,validAccountLogin,secret,replacementInstallation,proofNonce,now}) {
    if(!validAccountLogin||!replacementInstallation)throw Error('account login and replacement device required');
    return this.store.lock(user,async (row,transaction)=>{
      if(!row.protected||!row.recovery)return {ok:false};
      // Counts persisted under the same lock, not an in-memory per-process limiter.
      if(row.lockedUntil && row.lockedUntil>now)return {ok:false,locked:true};
      if(!(await matches(secret,row.recovery))) {
        row.failures=(row.failures||0)+1;
        if(row.failures>=5){row.lockedUntil=now+30*60_000;row.failures=0;}
        return {ok:false};
      }
      if(proofNonce && (!transaction || !await transaction.consumeProof(proofNonce,replacementInstallation,now)))return {ok:false};
      if(transaction?.revoke)await transaction.revoke(replacementInstallation);
      // The recovery verifier is consumed atomically with all revocations.
      row.recovery=null;row.failures=0;row.lockedUntil=0;
      row.credentialEpoch=(row.credentialEpoch||0)+1;
      row.installations=[replacementInstallation];row.grants=[];row.pending=[];
      // Affects cloud access only; downloaded copies cannot be revoked.
      // History is deliberately untouched. A replacement code must be saved
      // before protected sync is re-enabled; no automatic second recovery.
      row.recoverySetupRequired=true;
      return {ok:true,credentialEpoch:row.credentialEpoch,setupRequired:true};
    });
  }
}
module.exports={RecoveryDraft,validSecret,verifier,matches};
