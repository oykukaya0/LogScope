const {read}=require('../telemetry.cjs');
const {execFile}=require('node:child_process');
const path=require('node:path');
const fs=require('node:fs');
const engine=path.resolve('engine');
let dir;
module.exports=async(req,res)=>{
 res.setHeader('Cache-Control','private, no-store');
 if(req.method!=='GET')return res.status(405).end();
 const q=req.query, minutes=Number(q.minutes||30);
 if(![15,30,60].includes(minutes))return res.status(400).end();
 const events=read(req).map(([time,method,name,status,ms])=>({
  id:null,service:'conversation-ai',route:'/api/'+name,status,ms,detail:method+' · ConversationAI',time
 }));
 const payload={demo:q.demo==='true',minutes,service:String(q.service||''),route:String(q.route||''),status:Number(q.status)||0,events};
 try{
  if(!dir){
    const tmp=fs.mkdtempSync('/tmp/jre-');
    fs.cpSync(engine,tmp,{recursive:true});
    fs.chmodSync(tmp+'/jre/bin/java',0o755);dir=tmp;
  }
  const output=await new Promise((resolve,reject)=>{
   const child=execFile(dir+'/jre/bin/java',['-Xmx80m','-XX:ActiveProcessorCount=1','-XX:+UseSerialGC','-cp',dir+'/classes:'+dir+'/lib/*','dev.logscope.Cloud'],{timeout:15000},(err,out)=>err?reject(err):resolve(out));
   child.stdin.on('error',()=>{});child.stdin.end(JSON.stringify(payload));
  });
  res.setHeader('X-LogScope-Engine','Java-21');
  res.status(200).json(JSON.parse(output));
 }catch(e){console.error(e.message);res.status(503).json({error:'Analytics unavailable'})}
};
