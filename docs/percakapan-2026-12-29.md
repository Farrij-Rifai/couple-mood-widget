# Catatan Percakapan — 29 Desember 2026

Ringkasan keputusan dan pekerjaan Couple Mood Widget untuk dilanjutkan besok. Ini ringkasan percakapan dan status terakhir, bukan transkrip verbatim.

## Permintaan dan keputusan pengguna

- Implementasi dilanjutkan sampai konfigurasi konkret, tanpa mengulang perencanaan yang sudah disetujui.
- Pengguna memiliki satu HP. Gunakan pengujian otomatis atau emulator bila memungkinkan; jangan mensyaratkan tiga HP.
- Backend harus mengikuti preferensi biaya nol: **Firebase Spark + Cloudflare Workers Free**. Jangan memakai Cloud Run, mengaktifkan billing, atau meningkatkan paket otomatis.
- Referensi desain tersedia di [images_file](images_file/), ID iklan di [ID-Admob.md](ID-Admob.md).
- Pengguna sudah menambahkan konfigurasi Firebase, menyediakan service account, login Cloudflare, dan mengaktifkan Firebase App Check API. Langkah tersebut sudah selesai dan tidak perlu diminta ulang.
- Pengguna ingin melanjutkan pekerjaan besok dari keadaan terakhir.

## Fitur yang sudah diimplementasikan

Aturan MVP-01 sampai MVP-08 sudah disetujui. Aplikasi Android menggunakan Kotlin, Compose, Glance, Room, DataStore, WorkManager, Tink dan Android Keystore.

- Satu pasangan aktif tanpa akun, undangan 24 jam, penentuan pasangan atomik dan konfirmasi ulang tersimpan.
- Empat slot, 16 mood, catatan maksimal 100 karakter, reaction, antrean offline dan riwayat lokal 30 hari.
- Widget 2×2 dan 4×1.
- Banner hanya pada halaman riwayat setelah consent UMP; debug memakai iklan uji.
- Mode demo satu HP hanya pada debug. Rewarded dan ekspor/impor belum menjadi bagian MVP aktif.
- Minimum Android API 26; compile/target API 37; tanpa maksimum SDK. Kompatibilitas runtime seluruh versi belum diverifikasi.

## Konfigurasi yang sudah selesai

| Komponen | Keadaan terakhir |
| --- | --- |
| Firebase | Proyek `couple-mood-widget`; `app/google-services.json` valid. |
| App Check API | Sudah aktif; token valid berhasil dibuat melalui Admin SDK. |
| Relay HTTPS | `https://couplemood-relay.muh-farrijrifai.workers.dev` |
| Nama Worker | `couplemood-relay` |
| Versi deployment terakhir | `b52701f0-db9c-4374-920d-eb76ac030ef1` |
| Secret server | `FIREBASE_SERVICE_ACCOUNT_JSON` sudah tersimpan di Cloudflare Workers Secrets. |
| Cloudflare CLI | Sudah login melalui profil global pengguna. |
| APK debug | [app-debug.apk](../app/build/outputs/apk/debug/app-debug.apk), sudah memakai Firebase dan URL relay yang benar. |
| Signing rilis | Belum disiapkan. |

Service account lokal berada di `app/couple-mood-widget-firebase-adminsdk-fbsvc-0644ff2c8e.json`, permission 600, diabaikan Git dan tidak masuk APK. Jangan menyalin isi file, private key, OAuth token atau App Check token ke percakapan/dokumentasi.

Aktivasi API dan perbaikan backend terakhir **tidak membutuhkan rebuild APK**.

## Pekerjaan pada sesi terakhir

Setelah pengguna mengonfirmasi App Check API aktif, pembuatan token valid berhasil. Relay awalnya masih mengembalikan 503, sedangkan verifikasi token lokal dan akses FCM langsung berhasil.

Transport Worker diperbaiki: global `fetch` dibungkus dengan `(input, init) => fetch(input, init)` agar tidak dipanggil dengan receiver objek kelas. Ditambahkan tes regresi dan log kegagalan yang hanya berisi kategori tetap atau status HTTP upstream, tanpa kredensial, FID atau isi pesan. Perbaikan sudah dideploy ke Worker yang sama.

File kode yang diubah:

- [firebase.ts](../relay/worker/src/firebase.ts)
- [relay.ts](../relay/worker/src/relay.ts)
- [firebase.test.mjs](../relay/worker/tests/firebase.test.mjs)

README serta dokumen status, pengujian, operasi dan serah terima juga sudah diperbarui.

## Hasil verifikasi terakhir

| Pemeriksaan | Hasil |
| --- | --- |
| Tes domain Android pada build terakhir | 17 lulus. |
| Tes relay Node | 6 lulus. |
| Tes Worker setelah perbaikan | 13 lulus. |
| APK debug, APK instrumentasi dan lint pada build terakhir | Berhasil; lint tanpa error. |
| Signature APK dan alignment | Valid; service account/private key tidak ditemukan dalam APK. |
| GET `/health` | 200. |
| POST dengan body salah | 400. |
| App Check hilang atau tidak valid | 403. |
| App Check valid dan FID fiktif tidak terdaftar | Tiga percobaan awal dan empat dengan tail menghasilkan 410 sesuai harapan. |
| ADB | Tidak ada perangkat terhubung pada pemeriksaan terakhir. |

Respons 410 tersebut membuktikan jalur **App Check → Worker → OAuth → FCM** dan pemetaan tujuan tidak terdaftar bekerja. Pengujian ini tidak mengirim pesan ke HP dan **belum membuktikan pairing/delivery antar-HP**.

CPU empat sampel tail adalah **11, 2, 4 dan 2 ms**, seluruhnya outcome `ok`, tanpa exception. Satu sampel melewati batas nominal Workers Free 10 ms. Kelulusan permintaan tersebut belum menjamin ketahanan cold request atau beban nyata; pantau pelampauan berulang/Error 1102. Paket tidak dinaikkan. Tidak ditambahkan KV, D1, R2 atau layanan berbayar.

Tiga tes instrumentasi Android baru dikompilasi, belum dijalankan. Emulator API 37 arm64 gagal boot dan QEMU keluar kode 139. Jangan mengklaim pengujian UI/widget runtime lulus atau mengulang emulator yang sama tanpa alasan baru.

## Langkah besok

1. **Daftarkan App Check debug token tiap perangkat uji.** Ini masih belum dilakukan atau diverifikasi. Pasang APK, buka aplikasi dengan internet aktif dan mulai alur pairing. Hubungkan HP melalui ADB dan jalankan:

   ```sh
   adb devices
   adb logcat -s DebugAppCheckProvider
   ```

   Salin token secara privat ke **Firebase Console → App Check → aplikasi Android → Manage debug tokens → Add debug token**. Setiap perangkat mempunyai token sendiri; jangan mempublikasikannya.

2. Buka ulang aplikasi, keluar dari mode demo, lalu uji pairing dan pengiriman mood/reaction dua arah. Gunakan dua HP bila tersedia, atau satu HP dan emulator yang benar-benar bisa boot. Belum ada hasil delivery perangkat nyata.
3. Pantau CPU cold request dan beban nyata pada Workers Free; optimalkan bila pelampauan berulang, tanpa menaikkan paket otomatis.
4. Sebelum rilis, verifikasi widget pada launcher, Doze/latar belakang, rotasi FID, Play Integrity, kompatibilitas versi Android dan signing rilis.

## Catatan teknis agar tidak mengulang masalah

- `getAppCheck(app).createToken(appId)` sudah menghasilkan App Check token siap pakai; jangan melakukan exchange kedua kali.
- Jangan memperluas IAM service account hanya untuk pengujian.
- Source backend aktif berada di `relay/worker/`. `relay/src/` adalah implementasi Node terdahulu; `relay/deploy.sh` untuk Cloud Run sudah dinonaktifkan.
- Jangan memakai `XDG_CONFIG_HOME` profil workspace lama saat operasi Cloudflare yang membutuhkan login; pengguna login di profil global.
- Startup time Wrangler 2 ms bukan CPU per request. Gunakan hasil tail untuk pengukuran permintaan.
- Tidak ada sesi browser aktif. Akses browser otomatis sebelumnya tidak tersedia.
- Workspace belum merupakan repositori Git.

## Dokumen lanjutan

- [Serah terima teknis terbaru](project-docs/foundation/session-resume.md)
- [Status proyek](project-docs/foundation/status.md)
- [Hasil pengujian](project-docs/development/testing.md#aktivasi-app-check-dan-verifikasi-live)
- [Panduan Firebase dan APK](../README.md#hubungkan-firebase-dan-relay)
- [Panduan relay](../relay/README.md)

## Pesan untuk melanjutkan besok

> Lanjutkan project Couple Mood Widget. Baca docs/percakapan-2026-12-29.md dan docs/project-docs/foundation/session-resume.md. Firebase App Check API sudah aktif, Worker dan secret sudah terpasang, perbaikan 503 sudah dideploy, serta tes server dengan App Check valid menghasilkan 410 untuk FID fiktif. Berikutnya pendaftaran debug token perangkat dan verifikasi pairing/delivery nyata. Tetap gunakan Firebase Spark + Cloudflare Workers Free dan jangan mengulang konfigurasi yang sudah selesai.
