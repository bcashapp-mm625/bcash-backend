// Unmounted recovery reauthentication: real password verification, server-signed
// purpose-bound proof. Not interchangeable with ordinary 90-day login tokens.
const crypto=require('crypto');
const bcrypt=require('bcryptjs');
const jwt=require('jsonwebtoken');
class FreshRecoveryAuthDraft {
 constructor({pool,signingKey,issuer='bcash-recovery-draft'}){
  if(!signingKey||signingKey.length<32)throw Error('strong independent signing key required');
  this.pool=pool;this.key=signingKey;this.issuer=issuer;
 }
 async reauthenticate({user,password,replacementInstallation,now=Math.floor(Date.now()/1000)}){
  if(!replacementInstallation||typeof password!=='string')throw Error('missing reauthentication');
  const r=await this.pool.query('select pass_hash,blocked from users where id=$1',[user]);
  if(!r.rowCount||r.rows[0].blocked||!await bcrypt.compare(password,r.rows[0].pass_hash))throw Error('reauthentication_failed');
  const nonce=crypto.randomBytes(24).toString('hex');
  await this.pool.query('insert into recovery_proofs_draft(nonce,user_id,installation_id,expires_at,used) values($1,$2,$3,$4,false)',[nonce,user,replacementInstallation,new Date((now+300)*1000)]);
  return jwt.sign({sub:user,installation:replacementInstallation,nonce,purpose:'recover-protected-data',iat:now,exp:now+300},this.key,{algorithm:'HS256',issuer:this.issuer,audience:'bcash-recovery'});
 }
 verify({token,user,now=Math.floor(Date.now()/1000)}){
  const p=jwt.verify(token,this.key,{algorithms:['HS256'],issuer:this.issuer,audience:'bcash-recovery',clockTimestamp:now});
  if(p.sub!==user||p.purpose!=='recover-protected-data'||!p.installation||!p.nonce||now-p.iat>300)throw Error('wrong_recovery_proof');
  return p;
 }
}
module.exports={FreshRecoveryAuthDraft};
