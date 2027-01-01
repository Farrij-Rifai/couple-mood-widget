import {createServer} from 'node:http';
import type {Message} from 'firebase-admin/messaging';
type Dependencies={verify:(token:string)=>Promise<string>,send:(message:Message)=>Promise<unknown>};
export function createRelay(deps:Dependencies) {
 let active=0,windowStart=Date.now(),requests=0;
 return createServer({requestTimeout:15000,headersTimeout:10000,maxHeaderSize:8192},async(req,res)=>{
  const respond=(status:number)=>{if(!res.writableEnded){res.writeHead(status,{'Cache-Control':'no-store',...(status===429||status===503?{'Retry-After':'60'}:{})});res.end()}};
  if(req.url==='/health'&&req.method==='GET')return respond(200);
  if(req.url!=='/v1/messages')return respond(404);
  if(req.method!=='POST')return respond(405);
  if(Date.now()-windowStart>=60000){windowStart=Date.now();requests=0}
  if(++requests>600||active>=32)return respond(429);
  active++;
  try {
   if(req.headers['content-type']?.split(';')[0]!=='application/json')return respond(400);
   const token=req.headers['x-firebase-appcheck'];
   if(typeof token!=='string'||token.length>4096)return respond(403);
   try{await deps.verify(token)}catch{return respond(403)}
   const chunks:Buffer[]=[];let size=0;
   for await(const chunk of req){size+=chunk.length;if(size>8192){respond(413);return}chunks.push(Buffer.from(chunk))}
   let b:any;try{b=JSON.parse(Buffer.concat(chunks).toString('utf8'))}catch{return respond(400)}
   if(!b||b.v!==1||typeof b.fid!=='string'||!/^[-_A-Za-z0-9]{22}$/.test(b.fid)||!Number.isInteger(b.ttlSeconds)||b.ttlSeconds<1||b.ttlSeconds>86400||typeof b.payload!=='string'||!/^[-_A-Za-z0-9]+$/.test(b.payload)||(b.priority!==undefined&&b.priority!=='normal'&&b.priority!=='high'))return respond(400);
   const data={v:'1',payload:b.payload};
   if(Buffer.byteLength('v1payload'+b.payload,'utf8')>4096)return respond(413);
   await deps.send({fid:b.fid,data,android:{ttl:b.ttlSeconds*1000,priority:b.priority??'normal'}});
   respond(200);
  }catch(error:any){
   const code=error?.code;
   respond(code==='messaging/registration-token-not-registered'||code==='messaging/installation-id-not-registered'?410:code==='messaging/invalid-argument'?400:code==='messaging/quota-exceeded'?429:503);
  }finally{active--}
 });
}
