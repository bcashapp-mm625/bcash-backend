// Unmounted draft transport; no routes added to live server.
// Setup accepts a verifier computed on the phone, never the recovery secret.
const crypto=require('crypto');
const validVerifier=v=>v&&/^[0-9a-f]{32}$/.test(v.salt)&&/^[0-9a-f]{64}$/.test(v.digest);
function recoveryTransportDraft({store,recovery,identifyInstallation,freshAuth}) {
 return {
  async setup(req){
   if(!req.secure)throw Error('https_required');
   const device=await identifyInstallation(req);
   if(!device?.approved)throw Error('approved_installation_required');
   if(!req.body.saved_confirmed||!req.body.explicit_opt_in||!validVerifier(req.body.verifier))throw Error('invalid_setup');
   // Reject rather than accidentally log/store plaintext setup input.
   if(Object.keys(req.body).some(k=>/secret|code/i.test(k)))throw Error('plaintext_setup_forbidden');
   return store.lock(req.user.sub,async row=>{
    if(row.protected)throw Error('explicit_rotation_required');
    row.protected=true;row.recovery={salt:req.body.verifier.salt,digest:req.body.verifier.digest};row.recoveryGeneration=1;
    return {ok:true,generation:1};
   });
  },
  async recover(req){
   if(!req.secure||!freshAuth)throw Error('fresh_login_required');
   const proof=freshAuth.verify({token:req.body.reauth_proof,user:req.user.sub});
   // DB store must atomically consume proof nonce and recovery verifier.
   return recovery.recover({user:req.user.sub,validAccountLogin:true,secret:req.body.recovery_secret,replacementInstallation:proof.installation,proofNonce:proof.nonce,now:Date.now()});
  }
 };
}
module.exports={recoveryTransportDraft,validVerifier};
