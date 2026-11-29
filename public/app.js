
const $=id=>document.getElementById(id);let T=localStorage.t||'',ADMIN=localStorage.a==='1',reg=false,lastN=-1,lastT=-1,oldest=0,items=[];
const fmt=n=>Number(n).toLocaleString('en',{maximumFractionDigits:2});
async function api(p,m='GET',b){const r=await fetch(p,{method:m,headers:{'content-type':'application/json',...(T?{authorization:'Bearer '+T}:{})},body:b?JSON.stringify(b):undefined});
const j=await r.json().catch(()=>({}));if(r.status===401){logout();throw Error(j.error||'سجّل دخول')}if(!r.ok)throw Error(j.error||'خطأ '+r.status);return j}
function show(){const ok=!!T;$('auth').classList.toggle('hide',ok);$('app').classList.toggle('hide',!ok);$('out').classList.toggle('hide',!ok);$('t3').classList.toggle('hide',!ok||!ADMIN)}
function logout(){T='';localStorage.removeItem('t');localStorage.removeItem('a');show()}
$('out').onclick=logout;
$('sw').onclick=()=>{reg=!reg;$('at').textContent=reg?'حساب جديد':'تسجيل الدخول';$('go').textContent=reg?'إنشاء':'دخول';$('sw').textContent=reg?'عندي حساب':'حساب جديد';document.querySelectorAll('.rg').forEach(e=>e.classList.toggle('hide',!reg));$('em').placeholder=reg?'البريد الإلكتروني':'البريد أو اسم المستخدم أو الموبايل'};
$('go').onclick=async()=>{$('ae').textContent='';try{const j=await api('/api/v1/auth/'+(reg?'register':'login'),'POST',(reg?{email:$('em').value,password:$('pw').value,name:$('nm').value,username:$('un').value,phone:$('ph').value}:{email:$('em').value,password:$('pw').value}));T=j.token;ADMIN=!!j.admin;localStorage.t=T;localStorage.a=ADMIN?'1':'0';show();init()}catch(e){$('ae').textContent=e.message}};
function tab(n){for(let i=1;i<=3;i++){$('p'+i).classList.toggle('hide',i!==n);$('t'+i).className=i===n?'':'sec'}}
$('t1').onclick=()=>{tab(1);load(true)};$('t2').onclick=()=>{tab(2);devs()};$('t3').onclick=()=>{tab(3);users()};
async function devs(){const j=await api('/api/v1/devices');$('devs').innerHTML=j.devices.map(d=>`<div class="tx"><div><b>${esc(d.label)}</b><small>${esc(d.phone||'بدون رقم')} · ${d.count} عملية</small>${(d.balances||[]).map(b=>`<small class="bal">💰 ${esc(b.wallet)}: ${fmt(b.amount)} ج.م</small>`).join('')}</div><div><span class="in">+${fmt(d.income)}</span><br><span class="out">-${fmt(d.expense)}</span> <button class="red" data-d="${d.id}">حذف</button></div></div>`).join('')||'لا توجد أرقام';
document.querySelectorAll('[data-d]').forEach(b=>b.onclick=async()=>{await api('/api/v1/devices/'+b.dataset.d,'DELETE');devs();fillFlt()});fillFlt(j.devices)}
async function fillFlt(ds){ds=ds||(await api('/api/v1/devices')).devices;const cur=$('flt').value;$('flt').innerHTML='<option value="">كل الأرقام</option>'+[...new Set(ds.map(d=>d.phone).filter(Boolean))].map(p=>{const d=ds.find(x=>x.phone===p);return`<option value="${esc(p)}">${esc(d.label)} (${esc(p)})</option>`}).join('');$('flt').value=cur}
$('flt').onchange=()=>load(true);
$('dadd').onclick=async()=>{await api('/api/v1/devices','POST',{label:$('dl').value,phone:$('dp').value,platform:'web'});$('dl').value=$('dp').value='';devs()};
function esc(s){return String(s??'').replace(/[&<>"]/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;'}[c]))}
async function load(reset){if(reset){items=[];oldest=0}const q=new URLSearchParams({limit:50});if($('flt').value)q.set('phone',$('flt').value);if(!reset&&oldest)q.set('before',oldest);
const j=await api('/api/v1/transactions?'+q);$('ti').textContent=fmt(j.income);$('te').textContent=fmt(j.expense);$('tc').textContent=j.count;items=items.concat(j.items);if(j.items.length)oldest=j.items[j.items.length-1].seq;$('more').classList.toggle('hide',j.items.length<50);
$('list').innerHTML=items.map(t=>`<div class="tx"><div><b>${esc(t.party||t.sender||'عملية')}</b><small>${new Date(t.ts).toLocaleString('ar-EG')} ${t.phone?'· '+esc(t.phone):''}</small></div><b class="${t.kind==='IN'?'in':'out'}">${t.kind==='IN'?'+':'-'}${fmt(t.amount)}</b></div>`).join('')||'لا توجد عمليات'}
$('more').onclick=()=>load(false);
$('madd').onclick=async()=>{const a=Number($('ma').value);if(!(a>0))return;await api('/api/v1/transactions','POST',{items:[{cid:'web-'+Date.now()+'-'+Math.random().toString(36).slice(2,8),amount:a,type:$('mk').value,party:$('mp').value,phone:$('flt').value,sender:'web',body:'',ts:Date.now()}]});$('ma').value=$('mp').value='';load(true)};
async function users(){const j=await api('/api/v1/admin/users?limit=100&q='+encodeURIComponent($('uq').value));$('nu').innerHTML='<option value="">كل المستخدمين</option>'+j.users.map(u=>`<option value="${u.id}">${esc(u.email)}</option>`).join('');
$('users').innerHTML=`<small>الإجمالي: ${j.total}</small>`+j.users.map(u=>`<div class="tx"><div><b>${esc(u.email)}</b><small>+${fmt(u.income)} / -${fmt(u.expense)} · ${u.count}</small></div><button class="${u.blocked?'':'red'}" data-b="${u.id}" data-v="${u.blocked?0:1}">${u.blocked?'فك الحظر':'حظر'}</button></div>`).join('');
document.querySelectorAll('[data-b]').forEach(b=>b.onclick=async()=>{await api('/api/v1/admin/users/'+b.dataset.b+'/blocked','PATCH',{blocked:b.dataset.v==='1'});users()})}
$('uq').oninput=()=>users();
$('nsend').onclick=async()=>{await api('/api/v1/admin/notify','POST',{title:$('nt').value,body:$('nb').value,user_id:$('nu').value||undefined});$('nt').value=$('nb').value='';toast('تم إرسال الإشعار')};
function toast(m){const t=$('toast');t.textContent=m;t.style.display='block';setTimeout(()=>t.style.display='none',6000);try{if(Notification.permission==='granted')new Notification('B Cash',{body:m,icon:'/icon-192.png'})}catch(e){}}
async function poll(){if(!T)return;try{const j=await api(`/api/v1/feed?after_n=${lastN}&after_t=${lastT}`);
if(lastN>=0){j.notifications.forEach(n=>toast(n.title+(n.body?' - '+n.body:'')));j.transactions.forEach(t=>toast((t.kind==='IN'?'+':'-')+fmt(t.amount)+' ج.م '+(t.party||'')));if(j.transactions.length&&!$('p1').classList.contains('hide'))load(true)}
lastN=j.last_n;lastT=j.last_t}catch(e){}}
async function init(){if(!T){show();return}show();tab(1);fillFlt();load(true);lastN=lastT=-1;poll();if('Notification' in window&&Notification.permission==='default')Notification.requestPermission()}
setInterval(poll,15000);init();
let dp;addEventListener('beforeinstallprompt',e=>{e.preventDefault();dp=e;$('inst').classList.remove('hide')});$('inst').onclick=()=>dp&&dp.prompt();
if('serviceWorker' in navigator)navigator.serviceWorker.register('/sw.js');
