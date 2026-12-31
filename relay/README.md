# Couple Mood relay — Firebase Spark + Workers Free

Target aktif adalah Cloudflare Workers Free. Firebase tetap Spark, memakai Cloud Messaging (FCM) dan App Check. Node.js/Docker di `src/` adalah implementasi relay terdahulu untuk uji lokal; skrip deployment Cloud Run `deploy.sh` sudah dinonaktifkan.

## Batas gratis

| Komponen | Konfigurasi | Batas |
| --- | --- | --- |
| Firebase | Spark, tanpa menautkan Cloud Billing | FCM dan App Check merupakan produk tanpa biaya; kuota FCM, App Check dan provider attestation tetap berlaku. |
| Cloudflare | Workers Free, subdomain `workers.dev` | 100.000 request/hari per akun, CPU 10 ms/request. |
| Data aplikasi | Room/DataStore di Android | Relay tidak menyimpan akun, pasangan, mood atau riwayat. |

Sumber yang diperiksa 29 Desember 2026: [paket Firebase](https://firebase.google.com/docs/projects/billing/firebase-pricing-plans), [harga Workers](https://developers.cloudflare.com/workers/platform/pricing/) dan [batas Workers](https://developers.cloudflare.com/workers/platform/limits/). Tetap gunakan paket Free/Spark. Melebihi kuota gratis dapat menghentikan layanan atau menolak request; jangan menjanjikan gratis tanpa batas atau otomatis meningkatkan paket. CPU di lingkungan Free, termasuk cold start dan verifikasi JWT, perlu diukur setelah deployment. Tes Node dan bundling lokal belum membuktikan kelulusan batas CPU 10 ms.

## Persiapan Firebase

1. `app/google-services.json` harus berisi aplikasi `id.couplemood`. Ini konfigurasi klien, bukan kredensial server.
2. Pastikan Firebase Cloud Messaging API (HTTP v1) aktif di proyek yang sama. Tetap pertahankan paket Spark.
3. Buka Google Cloud Console → IAM & Admin → Service Accounts untuk proyek Firebase tersebut. Buat service account khusus relay dan beri role **Firebase Cloud Messaging API Admin** (`roles/firebasecloudmessaging.admin`). IAM dan FCM tidak mengharuskan deployment Cloud Run.
4. Dari service account itu, buka **Keys → Add key → Create new key → JSON**. Simpan unduhannya di luar folder proyek. File ini berisi private key server dan hanya akan dimasukkan ke Cloudflare Secret. Jangan masukkan ke APK, repository atau percakapan.
5. Siapkan App Check untuk aplikasi Android. Build debug memakai debug provider; daftarkan token masing-masing HP melalui **App Check → aplikasi → Manage debug tokens**. Build rilis tetap Play Integrity. Lihat [panduan App Check](https://firebase.google.com/docs/app-check/android/debug-provider).

Otorisasi FCM mengikuti [OAuth service account resmi](https://firebase.google.com/docs/cloud-messaging/auth-server). App Check diverifikasi dengan pustaka JOSE, JWKS publik Firebase serta pemeriksaan issuer, audience, expiry dan App ID sesuai [panduan backend Firebase](https://firebase.google.com/docs/app-check/custom-resource-backend).

## Deploy ke Workers Free

Gunakan akun Cloudflare pada paket Workers Free dan Node 24 atau Node yang didukung `engines` paket. Jalankan dari root proyek:

```sh
npm --prefix relay ci --ignore-scripts
npm --prefix relay run configure:worker
npm --prefix relay run login:worker
npm --prefix relay run deploy:worker
```

`configure:worker` membaca Project ID, project number dan Firebase Android App ID dari `google-services.json` ke `worker/wrangler.jsonc`. Script tidak menyalin API key atau private key. `login:worker` membuka autentikasi Cloudflare. `deploy:worker` menerbitkan Worker dan mencetak URL HTTPS `https://couple-mood-relay.<subdomain>.workers.dev`.

Setelah Worker dibuat, masukkan kredensial server sebagai secret terenkripsi. Ganti path berikut dengan lokasi file service account hasil unduhan:

```sh
npm --prefix relay run secret:worker < "/lokasi/firebase-service-account.json"
```

Perintah secret tersebut menerbitkan versi Worker baru. Worker sebelum memiliki secret mengembalikan 503 untuk pengiriman; tidak ada jalur kirim tanpa App Check. Simpan dan rotasi kredensial di [Workers Secrets](https://developers.cloudflare.com/workers/configuration/secrets/). Lalu periksa liveness dan build Android:

```sh
curl -i https://URL_WORKER/health
./gradlew :app:assembleDebug -PrelayUrl=https://URL_WORKER
```

Gunakan URL dasar tanpa `/v1/messages` pada `relayUrl`. `/health` hanya membuktikan Worker merespons, belum membuktikan konfigurasi IAM/FCM atau pengiriman ke HP. Pasang APK hasil build pada dua HP, keluar dari demo, daftarkan debug token keduanya dan tes pairing. Tidak perlu domain sendiri; `workers.dev` menyediakan HTTPS.

## Implementasi dan uji

`worker/src/` memakai Fetch API dan Web Crypto melalui JOSE, tanpa Firebase Admin SDK atau dependensi Node di bundle Worker. Cache JWKS, access token OAuth dan pembatas laju hanya berada di memori isolate. Tidak ada KV, D1, R2, Durable Objects atau antrean server.

```sh
npm --prefix relay test
npm --prefix relay run check:worker
```

Tes mencakup kontrak HTTP, batas body/data FCM, App Check dan claim proyek/aplikasi, OAuth, refresh access token, FID, TTL dan pemetaan galat upstream. Pengujian memakai provider pengganti; tidak mengirim ke FCM sungguhan. `check:worker` hanya melakukan dry run bundling dan tidak deploy.

Endpoint `POST /v1/messages` tetap mengikuti [kontrak v1](../docs/project-docs/development/api-contract.md). Respons 200 berarti FCM menerima kiriman. 403 menandakan App Check tidak valid, 410 menandakan FID tidak terdaftar, 429/503 meminta retry. Kesalahan IAM server dipetakan ke 503 agar antrean Android tidak ditandai gagal permanen hanya karena konfigurasi server belum benar. Batas 600 request/menit dan 32 request aktif bersifat per-isolate, bukan pembatas global.

Kode tidak mencatat payload, token, private key atau FID. Log kegagalan hanya berisi kategori tetap dan status HTTP upstream. Observability tersimpan tetap dimatikan; verifikasi CPU menggunakan tail sementara. Relay sudah dideploy ke `https://couplemood-relay.muh-farrijrifai.workers.dev` dan FIREBASE_SERVICE_ACCOUNT_JSON sudah diunggah sebagai secret. Firebase App Check API sudah aktif. Uji langsung lulus untuk health 200, format salah 400 dan App Check hilang/tidak valid 403. App Check valid mencapai FCM dan mengembalikan 410 untuk FID fiktif yang tidak terdaftar, tanpa mengirim ke HP. Deployment perbaikan transport: `b52701f0-db9c-4374-920d-eb76ac030ef1`; 6 tes Node dan 13 tes Worker lulus.

Empat sampel tail pada jalur valid mencatat CPU 11, 2, 4 dan 2 ms, outcome `ok`, tanpa exception. Satu sampel melebihi batas nominal Free 10 ms. Dokumentasi Cloudflare menyebut kelonggaran sesekali per isolate, tetapi pelampauan berulang dapat dihentikan: hasil ini bukan jaminan semua cold request aman. Paket tidak dinaikkan. Pengiriman ke HP, debug token perangkat dan ketahanan saat beban nyata masih perlu diverifikasi. Detail ada di [hasil pengujian](../docs/project-docs/development/testing.md#aktivasi-app-check-dan-verifikasi-live).
