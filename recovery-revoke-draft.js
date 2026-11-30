// Unmounted draft PostgreSQL revocation helper. Call only within the SAME
// transaction that consumes recovery proof and verifier; never standalone.
async function revokeRecoveredCredentialsDraft(c,{user,replacementInstallation}){
 const owns=await c.query('select id from pair_devices where user_id=$1 and id=$2 for update',[user,replacementInstallation]);
 if(owns.rowCount!==1)throw Error('replacement_not_enrolled_to_account');
 // Keep installation rows for history attribution. Revoke credentials instead
 // of deleting rows, avoiding ON DELETE CASCADE history loss.
 await c.query('update pair_devices set revoked=true where user_id=$1 and id<>$2',[user,replacementInstallation]);
 await c.query('update access_grants_draft set revoked=true where user_id=$1',[user]);
 await c.query('update pair_requests set used=true where user_id=$1',[user]);
 await c.query('update recovery_proofs_draft set used=true where user_id=$1',[user]);
}
module.exports={revokeRecoveredCredentialsDraft};
