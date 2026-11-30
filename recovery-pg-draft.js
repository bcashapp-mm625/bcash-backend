// Draft SQL transaction adapter, never called by live server.
// Initialization belongs in reviewed migration, not an automatic live request.
class RecoveryPgStoreDraft {
 constructor(pool){this.pool=pool;}
 async lock(user,fn){
  const c=await this.pool.connect();
  try {
   await c.query('BEGIN');
   await c.query("insert into recovery_state_draft(user_id,state) values($1,'{}') on conflict(user_id) do nothing",[user]);
   const q=await c.query('select state from recovery_state_draft where user_id=$1 for update',[user]);
   const row=typeof q.rows[0].state==='string'?JSON.parse(q.rows[0].state):q.rows[0].state;
   const transaction={
    revoke:async replacementInstallation=>require('./recovery-revoke-draft').revokeRecoveredCredentialsDraft(c,{user,replacementInstallation}),
    consumeProof:async(nonce,installation,now)=>{
      const p=await c.query('update recovery_proofs_draft set used=true where nonce=$1 and user_id=$2 and installation_id=$3 and used=false and expires_at>$4 returning nonce',[nonce,user,installation,new Date(now)]);
      return p.rowCount===1;
    }
   };
   const out=await fn(row,transaction);
   await c.query('update recovery_state_draft set state=$1 where user_id=$2',[JSON.stringify(row),user]);
   await c.query('COMMIT');return out;
  }catch(e){await c.query('ROLLBACK');throw e;}finally{c.release();}
 }
}
module.exports={RecoveryPgStoreDraft};
