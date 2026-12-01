// UNMOUNTED draft data gateway. Uses separate draft tables only.
// Production migration must copy history with source_installation=NULL and
// attach new sources server-side, never from a typed phone number.
class ScopedDataDraft {
 constructor(pool,access){this.pool=pool;this.access=access;}
 async scope(user,installation,alias=''){
  // The alias is pasted into SQL text, so it must never carry caller-supplied syntax.
  if(alias&&!/^[A-Za-z_][A-Za-z0-9_]{0,15}$/.test(alias))throw Error('invalid_alias');
  const s=await this.access.visibleSources({user,installation});
  const p=alias?alias+'.':'';
  if(s.legacyMode)return {sql:p+'user_id=$1',params:[user]};
  return {sql:`${p}user_id=$1 and (${p}source_installation is null or ${p}source_installation=any($2::text[]))`,params:[user,s.sources||[]]};
 }
 async transactions(user,installation,{after=0,limit=100}={}){
  const w=await this.scope(user,installation);
  return (await this.pool.query(`select seq,amount,kind,source_installation from scoped_transactions_draft where ${w.sql} and seq>$${w.params.length+1} order by seq limit $${w.params.length+2}`,[...w.params,after,Math.min(200,Math.max(1,limit))])).rows;
 }
 async totals(user,installation){
  const w=await this.scope(user,installation);
  return (await this.pool.query(`select kind,sum(amount) as total,count(*)::int as count from scoped_transactions_draft where ${w.sql} group by kind`,w.params)).rows;
 }
 async balances(user,installation){
  const w=await this.scope(user,installation);
  return (await this.pool.query(`select wallet,amount,source_installation from scoped_balances_draft where ${w.sql}`,w.params)).rows;
 }
 async devices(user,installation){
  const w=await this.scope(user,installation);
  return (await this.pool.query(`select source_installation,count(*)::int as count from scoped_transactions_draft where ${w.sql} group by source_installation`,w.params)).rows;
 }
 async exportPage(user,installation,after){return this.transactions(user,installation,{after,limit:200});}
 async writeBalance(user,installation,{wallet,amount}){
  if(!installation)throw Error('enroll_required');
  const a=await this.access.authorize({user,installation,source:installation,operation:'write'});
  if(!a.allowed||typeof wallet!=='string'||!wallet.trim()||!Number.isFinite(amount))throw Error('balance_denied');
  await this.pool.query('insert into scoped_balances_draft(user_id,source_installation,wallet,amount) values($1,$2,$3,$4) on conflict(user_id,source_installation,wallet) do update set amount=excluded.amount',[user,installation,wallet.slice(0,40),amount]);
 }
 async deleteOwnBatch(user,installation,ids){
  if(!installation)throw Error('enroll_required');
  const a=await this.access.authorize({user,installation,source:installation,operation:'delete'});
  if(!a.allowed)throw Error('delete_denied');
  const clean=Array.isArray(ids)?ids.filter(Number.isSafeInteger).slice(0,200):[];
  if(!clean.length)return 0;
  return (await this.pool.query('delete from scoped_transactions_draft where user_id=$1 and source_installation=$2 and seq in ('+clean.map((_,i)=>'$'+(i+3)).join(',')+')',[user,installation,...clean])).rowCount;
 }
 async feed(user,installation,after){return this.transactions(user,installation,{after,limit:20});}
 async write(user,installation,item){
  // Always bind the source to the authenticated installation. Ignores caller's source claim.
  if(!installation)throw Error('enroll_required');
  const a=await this.access.authorize({user,installation,source:installation,operation:'write'});
  if(!a.allowed)throw Error('write_denied');
  if(!Number.isFinite(item.amount)||item.amount<=0||!['IN','OUT'].includes(item.kind))throw Error('invalid_record');
  await this.pool.query('insert into scoped_transactions_draft(user_id,source_installation,amount,kind) values($1,$2,$3,$4)',[user,installation,item.amount,item.kind]);
 }
 async deleteOwn(user,installation,seq){
  if(!installation)throw Error('enroll_required');
  const a=await this.access.authorize({user,installation,source:installation,operation:'delete'});
  if(!a.allowed)throw Error('delete_denied');
  // One SQL predicate prevents selecting an authorized source then deleting a different row.
  return (await this.pool.query('delete from scoped_transactions_draft where user_id=$1 and source_installation=$2 and seq=$3',[user,installation,seq])).rowCount;
 }
}
module.exports={ScopedDataDraft};
