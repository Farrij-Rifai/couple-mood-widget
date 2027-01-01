import {test} from 'node:test';
import assert from 'node:assert/strict';
import {createRelay} from '../dist/server.js';
async function setup(send=async()=>{}) {
 const calls=[];
 const server=createRelay({verify:async t=>{if(t!=='valid')throw Error();return 'app'},send:async m=>{calls.push(m);return send(m)}});
 await new Promise(r=>server.listen(0,'127.0.0.1',r));
 return {calls,close:()=>new Promise(r=>server.close(r)),url:`http://127.0.0.1:${server.address().port}/v1/messages`};
}
const body={v:1,fid:'c123456789012345678901',ttlSeconds:86400,payload:'YWJjZA'};
const post=(s,b=body,token='valid')=>fetch(s.url,{method:'POST',headers:{'Content-Type':'application/json','X-Firebase-AppCheck':token},body:JSON.stringify(b)});
test('only acknowledges after FCM accepts and sets data-only delivery',async()=>{
 const s=await setup();try{assert.equal((await post(s)).status,200);assert.equal(s.calls.length,1);assert.equal(s.calls[0].fid,body.fid);assert.equal(s.calls[0].android.ttl,86400000);assert.equal(s.calls[0].android.priority,'normal');assert.deepEqual(s.calls[0].data,{v:'1',payload:body.payload});assert.equal(s.calls[0].notification,undefined);assert.equal(s.calls[0].android.collapseKey,undefined)}finally{await s.close()}
});
test('forwards notification priority and rejects unsupported priorities',async()=>{
 const s=await setup();try{assert.equal((await post(s,{...body,priority:'high'})).status,200);assert.equal(s.calls[0].android.priority,'high');for(const priority of ['urgent',null,1])assert.equal((await post(s,{...body,priority})).status,400);assert.equal(s.calls.length,1)}finally{await s.close()}
});
test('rejects proof, malformed and oversized requests before sending',async()=>{
 const s=await setup();try{assert.equal((await post(s,body,'wrong')).status,403);for(const b of [{...body,ttlSeconds:0},{...body,fid:'bad'},{...body,v:2},{...body,payload:'not valid'}])assert.equal((await post(s,b)).status,400);assert.equal((await post(s,{...body,payload:'x'.repeat(4096)})).status,413);assert.equal(s.calls.length,0)}finally{await s.close()}
});
for(const [code,status] of [['messaging/registration-token-not-registered',410],['messaging/installation-id-not-registered',410],['messaging/server-unavailable',503],['messaging/quota-exceeded',429]])test(code,async()=>{
 const s=await setup(async()=>{throw Object.assign(Error(),{code})});try{assert.equal((await post(s)).status,status)}finally{await s.close()}
});
