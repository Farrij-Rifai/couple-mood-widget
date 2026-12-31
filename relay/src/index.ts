import {initializeApp} from 'firebase-admin/app';
import {getAppCheck} from 'firebase-admin/app-check';
import {getMessaging} from 'firebase-admin/messaging';
import {createRelay} from './server.js';
initializeApp();
const allowed=process.env.FIREBASE_APP_ID;
if(!allowed)throw Error('Set FIREBASE_APP_ID to the Android Firebase App ID');
const server=createRelay({verify:async token=>{const result=await getAppCheck().verifyToken(token);if(result.appId!==allowed)throw Error('app');return result.appId},send:m=>getMessaging().send(m)});
server.listen(Number(process.env.PORT??8080),'0.0.0.0');
