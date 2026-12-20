// Deliberately omit user identities, query strings, payloads and actual ticket IDs.
const crypto=require('node:crypto');
const fs=require('node:fs');
function sign(value){
 return crypto.createHmac('sha256',fs.readFileSync(fs.existsSync('engine/session.key')?'engine/session.key':'runtime/session.key')).update('scope:'+value).digest('base64url');
}
function read(req){
 const token=(req.headers.cookie||'').split(';').map(x=>x.trim()).find(x=>x.startsWith('ls_history='))?.slice(11);
 if(!token)return [];
 const [data,sig]=token.split('.');
 if(!sig||sig!==sign(data))return [];
 return JSON.parse(Buffer.from(data,'base64url').toString()).filter(r=>Date.now()-r[0]<3600000);
}
function record(req,res,start,route,status){
 try{
  const history=read(req).slice(-39);
  const name=route.startsWith('tickets/')?'tickets/{id}':route.startsWith('demo/')?'demo/{role}':route;
  history.push([Date.now(),req.method,name,status,Math.max(0,Date.now()-start)]);
  const data=Buffer.from(JSON.stringify(history)).toString('base64url');
  const old=res.getHeader('Set-Cookie')||[];
  res.setHeader('Set-Cookie',[...([].concat(old)),'ls_history='+data+'.'+sign(data)+'; HttpOnly; Secure; Path=/api; SameSite=Strict; Max-Age=3600']);
 }catch{ /* Telemetry must never block ticket operations. */ }
}
module.exports={read,record};
