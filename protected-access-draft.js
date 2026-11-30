// Draft enforcement adapter. Deliberately NOT registered in server.js.
// All legacy transaction/feed/device endpoints must route through this policy
// before activation; registering just a pairing-code endpoint is insufficient.
const crypto=require('crypto');
const sha=s=>crypto.createHash('sha256').update(String(s)).digest('hex');
class ProtectedAccessDraft {
 constructor(pool){this.pool=pool;}
 async identity(user,id,secret){
  if(!id||!secret)return null;
  const r=await this.pool.query('select id from pair_devices where id=$1 and user_id=$2 and secret_hash=$3 and revoked=false',[id,user,sha(secret)]);
  return r.rows[0]?.id||null;
 }
 async enabled(user){const r=await this.pool.query('select protected from access_mode_draft where user_id=$1',[user]);return r.rows[0]?.protected===true;}
 async authorize({user,installation,source,operation}){
  if(!await this.enabled(user))return {allowed:true,legacyMode:true};
  // Owner/source association is a server-side immutable installation ID,
  // never a caller-supplied phone or old devices.id claim.
  if(!source)return {allowed:operation==='read',legacyHistory:true};
  if(!installation)return {allowed:false,reason:'upgrade_and_enroll'};
  const reader=await this.pool.query('select id from pair_devices where user_id=$1 and id=$2 and revoked=false',[user,installation]);
  if(!reader.rowCount)return {allowed:false,reason:'credential_revoked'};
  const owners=await this.pool.query('select id from pair_devices where user_id=$1 and id=$2 and revoked=false',[user,source]);
  if(!owners.rowCount)return {allowed:false,reason:'not_this_account'};
  if(installation===source)return {allowed:true,owner:true};
  if(operation!=='read')return {allowed:false,reason:'owner_only'};
  const g=await this.pool.query('select source_id from access_grants_draft where user_id=$1 and source_id=$2 and reader_id=$3 and revoked=false',[user,source,installation]);
  return {allowed:g.rowCount>0,reason:g.rowCount?'approved':'approval_required'};
 }
 // Row-wise scoping must apply equally to records, totals, balance, feed,
 // export and pagination. Do not load unfiltered records then filter in UI.
 async visibleSources({user,installation}){
  if(!await this.enabled(user))return {legacyMode:true};
  if(!installation)return {legacyHistory:true,sources:[]};
  const own=await this.pool.query('select id from pair_devices where user_id=$1 and id=$2 and revoked=false',[user,installation]);
  if(!own.rowCount)return {legacyHistory:true,sources:[]};
  const g=await this.pool.query('select source_id from access_grants_draft where user_id=$1 and reader_id=$2 and revoked=false',[user,installation]);
  return {legacyHistory:true,sources:[installation,...g.rows.map(x=>x.source_id)]};
 }
 async grant({user,source,reader}){
  const d=await this.pool.query('select id from pair_devices where user_id=$1 and (id=$2 or id=$3) and revoked=false',[user,source,reader]);
  if(source===reader||d.rowCount!==2)throw Error('invalid grant boundary');
  await this.pool.query('insert into access_grants_draft(user_id,source_id,reader_id,revoked) values($1,$2,$3,false) on conflict(user_id,source_id,reader_id) do update set revoked=false',[user,source,reader]);
 }
 async revoke({user,source,reader}){await this.pool.query('update access_grants_draft set revoked=true where user_id=$1 and source_id=$2 and reader_id=$3',[user,source,reader]);}
}
module.exports={ProtectedAccessDraft};
