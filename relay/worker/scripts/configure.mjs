import { readFileSync, writeFileSync } from 'node:fs';

const firebasePath = new URL('../../../app/google-services.json', import.meta.url);
const firebase = JSON.parse(readFileSync(firebasePath, 'utf8'));
const client = firebase.client?.find(c => c.client_info?.android_client_info?.package_name === 'id.couplemood');
if (!client || !firebase.project_info?.project_id || !firebase.project_info?.project_number) {
  throw Error('google-services.json harus berisi aplikasi Android id.couplemood');
}
const vars = {
  FIREBASE_PROJECT_ID: firebase.project_info.project_id,
  FIREBASE_PROJECT_NUMBER: String(firebase.project_info.project_number),
  FIREBASE_APP_ID: client.client_info.mobilesdk_app_id,
};
if (!vars.FIREBASE_APP_ID?.startsWith(`1:${vars.FIREBASE_PROJECT_NUMBER}:android:`)) {
  throw Error('Firebase App ID tidak cocok dengan project number');
}
const configPath = new URL('../wrangler.jsonc', import.meta.url);
const config = JSON.parse(readFileSync(configPath, 'utf8'));
config.vars = vars;
writeFileSync(configPath, JSON.stringify(config, null, 2) + '\n');
console.log('Konfigurasi Worker diisi dari google-services.json. Tidak ada private key atau API key yang disalin.');
