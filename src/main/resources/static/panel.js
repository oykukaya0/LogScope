const $=id=>document.getElementById(id);
const el=(tag,text='')=>{const node=document.createElement(tag);node.textContent=text;return node};
const hour=ms=>new Date(ms).toLocaleTimeString('tr-TR');
const cloud=location.pathname.startsWith('/logscope/');
if(cloud){
 $('mode').options[1].textContent='ConversationAI';
 $('mode').value='false';
 $('add').textContent='API’yi ölç';
 $('guide').innerHTML='<summary>Ölçümler nasıl toplanıyor?</summary><p>API’yi ölç düğmesi ConversationAI durum servisine gerçek bir istek gönderir. Aynı tarayıcıda paneli kullanarak diğer uç noktaları da ölçebilirsin. Son bir saatteki en fazla 40 istek imzalı bir çerezde tutulur. Çerezde mesajlar, müşteri adları veya kayıt numaraları yoktur. Süre, sunucu tarafında ölçülür. Simülasyonu incelemek için Örnek veriler’i seç.</p>';
}
let filter=null, recent=[], sequence=0;
function table(){
 const query=$('search').value.trim().toLowerCase();
 const rows=recent.filter(r=>[r.service,r.route,r.status,r.detail].join(' ').toLowerCase().includes(query));
 $('empty').textContent=rows.length?'':'Eşleşen istek yok.';
 $('rows').replaceChildren(...rows.map(r=>{
  const row=el('tr');
  row.append(el('td',hour(r.time)),el('td',r.service),el('td',r.route),el('td',r.status),el('td',r.ms+' ms'),el('td',r.detail));
  row.children[3].className=r.status>=500?'pink':r.status>=400?'':'mint';
  return row;
 }));
}
function render(data){
 const {summary:s,points,incidents}=data;
 const alerts=data.alerts||[];
 $('alerts').className=alerts.length?'banner':'';
 $('alerts').textContent=alerts.length?'⚠ Hata oranında sıçrama · '+alerts[0]+' · Önceki 5 dakikaya göre en az 10 puan artış':!s.total&&cloud?'Henüz ölçüm yok. API’yi ölç veya ConversationAI’da işlem yap.':'';
 const service=$('service').value;
 const key=data.services.join(',');
 if($('service').dataset.key!==key){
  $('service').replaceChildren(new Option('Tüm servisler',''));
  for(const name of data.services)$('service').add(new Option(name,name));
  if(service&&!data.services.includes(service))$('service').add(new Option(service,service));
  $('service').value=service;
  $('service').dataset.key=key;
 }
 $('total').textContent=s.total.toLocaleString('tr-TR');
 $('errors').textContent=s.errors;
 $('p95').textContent=s.total?s.p95+' ms':'—';
 $('rate').textContent=s.total?'%'+s.rate.toLocaleString('tr-TR',{maximumFractionDigits:2}):'—';
 const max=Math.max(...points.map(p=>p.total));
 $('peak').textContent='En yoğun dakika · '+max+' istek';
 $('from').textContent=hour(points[0].time);
 $('chart').replaceChildren(...points.map(p=>{
  const bar=el('i'),bad=el('b');
  bar.style.height=100*p.total/(max||1)+'%';
  bad.style.height=100*p.errors/(p.total||1)+'%';
  bar.title=hour(p.time)+' · '+p.total+' istek / '+p.errors+' hata';
  bar.append(bad);return bar;
 }));
 $('groups').replaceChildren(...incidents.map(g=>{
  const b=el('button'),title=el('span',g.key.service+' · '+g.key.status);
  title.append(el('small',g.key.route));
  b.title=g.detail+' · '+hour(g.last);
  const n=el('strong',g.count);n.className='pink';b.append(title,n);
  b.onclick=()=>{filter=g.key;$('search').value='';load()};
  return b;
 }));
 if(!incidents.length)$('groups').append(el('p',s.total?'5xx hatası yok.':'Henüz veri yok.'));
 recent=data.recent;table();
 $('sync').textContent='● '+hour(Date.now());
}
async function load(){
 const seq=++sequence;
 const demo=$('mode').value;
 $('hint').textContent=demo==='true'?'Simülasyon · Gerçek kayıtlardan bağımsız':cloud?'ConversationAI · Bu tarayıcıdaki son 40 istek · 15 sn aralıklarla yenilenir':'Yerel istekler · 5 saniyede bir yenilenir';
 $('add').hidden=demo==='true';
 $('current').hidden=!filter;
 if(filter)$('current').textContent=filter.service+' · '+filter.route+' · '+filter.status+'  × Filtreyi kaldır';
 const args=new URLSearchParams({demo,minutes:$('minutes').value,service:$('service').value,...filter});
 try{
  const r=await fetch((cloud?'/api/scope?':'/api/panel?')+args,{cache:'no-store'});
  if(!cloud&&r.status===401){if(!$('login').open)$('login').showModal();return;}
  if(!r.ok)throw Error();
  const data=await r.json();
  if(seq===sequence){$('err').textContent='';render(data)}
 }catch{if(seq===sequence){$('sync').textContent='Bağlantı yok';$('err').textContent='Veri alınamadı. Son gösterilen değerler güncel olmayabilir.'}}
}
$('add').onclick=async()=>{
 $('add').disabled=true;
 try{
 if(cloud){ await fetch('/api/info',{cache:'no-store'});filter=null;$('search').value='';await load();return }
 const event={id:crypto.randomUUID(),service:'checkout',status:504,route:'/api/payments',ms:1050,detail:'Örnek zaman aşımı'};
 const r=await fetch('/api/events',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify(event)});
 if(!r.ok)throw Error();
 $('service').value=$('search').value='';filter=null;await load();
 }catch{$('err').textContent='Test isteği gönderilemedi.'}finally{$('add').disabled=false}
};
$('search').oninput=table;
$('current').onclick=$('service').onchange=()=>{filter=null;load()};
$('mode').onchange=()=>{$('service').value=$('search').value='';filter=null;load()};
$('minutes').onchange=load;
if(!cloud){
 let socket,timer;
 function listen(){
  if(socket&&socket.readyState<2)return;
  socket=new WebSocket((location.protocol==='https:'?'wss://':'ws://')+location.host+'/updates');
  socket.onmessage=()=>{if($('mode').value==='false'){clearTimeout(timer);timer=setTimeout(load,180)}};
  socket.onclose=()=>setTimeout(()=>{if(!$('login').open)listen()},7000);
 }
 $('auth').onsubmit=async e=>{
  e.preventDefault();
  const r=await fetch('/api/login',{method:'POST',headers:{'X-Scope-Key':$('password').value}});
  $('password').value='';
  if(!r.ok){$('loginStatus').textContent='Giriş yapılamadı.';return}
  $('login').close();listen();load();
 };
 listen();
}
if(cloud)fetch('/api/info',{cache:'no-store'}).catch(()=>{}).finally(load);
else load();
setInterval(()=>{if(!document.hidden)load()},cloud?15000:5000);
