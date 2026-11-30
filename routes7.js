const crypto = require('crypto');
const hash = s => crypto.createHash('sha256').update(String(s)).digest('hex');
const validCode = s => /^\d{6}$/.test(String(s));
module.exports = function(app, {pool, auth, apiLimiter}) {
  let ready;
  const init = () => ready || (ready = pool.query(`create table if not exists pair_devices (
    id uuid primary key, user_id uuid not null references users(id) on delete cascade,
    secret_hash text not null, label text not null, phone text not null, created_at timestamptz not null default now());
    create table if not exists pair_requests (
    id uuid primary key, user_id uuid not null references users(id) on delete cascade,
    requester uuid not null references pair_devices(id) on delete cascade,
    target uuid not null references pair_devices(id) on delete cascade,
    code_hash text, attempts int not null default 0, expires_at timestamptz not null,
    used boolean not null default false);`).catch(e => {ready=null;throw e;}));
  const wrap = fn => async (req,res) => {try {await init();await fn(req,res);} catch(e) {res.status(500).json({error:'تعذر إتمام ربط الجهاز'});} };
  const own = async req => {
    const r = await pool.query('select * from pair_devices where id=$1 and user_id=$2 and secret_hash=$3',
      [req.body.device_id,req.user.sub,hash(req.body.device_secret || '')]);
    return r.rows[0];
  };
  const route = (path,fn) => app.post('/api/v1/pair/'+path,apiLimiter,auth,wrap(fn));
  route('enroll',async(req,res)=>{
    const n = await pool.query('select count(*)::int n from pair_devices where user_id=$1',[req.user.sub]);
    if(n.rows[0].n>=10) return res.status(400).json({error:'حد الأجهزة 10'});
    const id=crypto.randomUUID(), secret=crypto.randomBytes(32).toString('hex');
    const phone=String(req.body.phone||'').replace(/[^\d+]/g,'').slice(0,20);
    await pool.query('insert into pair_devices(id,user_id,secret_hash,label,phone) values($1,$2,$3,$4,$5)',[id,req.user.sub,hash(secret),String(req.body.label||'موبايل').slice(0,60),phone]);
    res.json({id,secret});
  });
  route('revoke',async(req,res)=>{
    const d=await own(req); if(!d) return res.sendStatus(403);
    await pool.query('delete from pair_requests where user_id=$1 and (requester=$2 or target=$2)',[req.user.sub,d.id]);
    await pool.query('delete from pair_devices where id=$1 and user_id=$2',[d.id,req.user.sub]);
    res.json({ok:true});
  });
  route('list',async(req,res)=>{
    const d=await own(req); if(!d) return res.sendStatus(403);
    const r=await pool.query('select id,label,phone from pair_devices where user_id=$1 and id<>$2 order by created_at',[req.user.sub,d.id]);
    const pairs=await pool.query('select requester,target from pair_requests where user_id=$1 and used=true',[req.user.sub]);
    res.json({devices:r.rows.map(x=>({...x,paired:pairs.rows.some(p=>(p.requester===d.id && p.target===x.id)||(p.target===d.id && p.requester===x.id))}))});
  });
  route('request',async(req,res)=>{
    const d=await own(req); if(!d) return res.sendStatus(403);
    const t=await pool.query('select id from pair_devices where id=$1 and user_id=$2 and id<>$3',[req.body.target,req.user.sub,d.id]);
    if(!t.rowCount) return res.status(400).json({error:'الجهاز الآخر مش متسجل في نفس الحساب'});
    const n=await pool.query('select count(*)::int n from pair_requests where user_id=$1 and expires_at>now()',[req.user.sub]);
    if(n.rows[0].n>=5) return res.status(429).json({error:'طلبات كتير. استنى خمس دقايق'});
    const id=crypto.randomUUID();
    await pool.query("insert into pair_requests(id,user_id,requester,target,expires_at) values($1,$2,$3,$4,now()+interval '5 minutes')",[id,req.user.sub,d.id,t.rows[0].id]);
    res.json({id,expires_seconds:300});
  });
  route('pending',async(req,res)=>{
    const d=await own(req); if(!d) return res.sendStatus(403);
    const r=await pool.query('select r.id,d.label from pair_requests r join pair_devices d on d.id=r.requester where r.target=$1 and r.user_id=$2 and r.used=false and r.expires_at>now() and r.attempts<5',[d.id,req.user.sub]);
    res.json({requests:r.rows});
  });
  route('issue',async(req,res)=>{
    const d=await own(req); if(!d) return res.sendStatus(403);
    const code=String(crypto.randomInt(100000,1000000));
    const r=await pool.query('update pair_requests set code_hash=$1 where id=$2 and target=$3 and user_id=$4 and used=false and code_hash is null and expires_at>now() returning id,expires_at',[hash(req.body.request_id+":"+code),req.body.request_id,d.id,req.user.sub]);
    if(!r.rowCount) return res.status(409).json({error:'الطلب انتهى أو الكود اتعرض قبل كده. اعمل طلب جديد'});
    res.json({code,remaining_seconds:Math.max(0,Math.floor((new Date(r.rows[0].expires_at)-Date.now())/1000))});
  });
  route('confirm',async(req,res)=>{
    const d=await own(req); if(!d) return res.sendStatus(403);
    if(!validCode(req.body.code)) return res.status(400).json({error:'الكود 6 أرقام'});
    // Single atomic update counts all attempts and consumes a successful code exactly once.
    const r=await pool.query('update pair_requests set attempts=attempts+1, used=(code_hash=$1) where id=$2 and requester=$3 and user_id=$4 and used=false and attempts<5 and code_hash is not null and expires_at>now() returning used,target',[hash(req.body.request_id+":"+req.body.code),req.body.request_id,d.id,req.user.sub]);
    if(!r.rowCount || !r.rows[0].used) return res.status(400).json({error:'كود غلط أو منتهي. الحد 5 محاولات'});
    const t=await pool.query('select label,phone from pair_devices where id=$1',[r.rows[0].target]);
    res.json({ok:true,label:t.rows[0].label,phone:t.rows[0].phone,sim_verified:false});
  });
};
module.exports.hash=hash;
module.exports.validCode=validCode;
