# Ringkasan Sesi Couple Mood Widget

## Description

Status implementasi dan konfigurasi terakhir, 29 Desember 2026. Dokumen ini menggantikan catatan hambatan API/deployment sebelumnya.

## Important

Kode aktif berada di `app/` dan `relay/`. Firebase App Check API sudah aktif, Worker sudah dideploy, secret FCM tersimpan, dan jalur App Check valid hingga FCM lolos dengan FID fiktif. Jangan meminta pengguna mengaktifkan API atau login Cloudflare lagi. Token debug tiap HP dan delivery nyata belum diverifikasi. Preferensi pengguna tetap Firebase Spark + Cloudflare Workers Free, tanpa Cloud Run atau upgrade berbayar.

## Table of Contents

- [Keputusan dan implementasi](#keputusan-dan-implementasi)
- [Konfigurasi aktif](#konfigurasi-aktif)
- [Hasil verifikasi](#hasil-verifikasi)
- [Lanjutkan dari sini](#lanjutkan-dari-sini)

## Keputusan dan implementasi

Aturan MVP-01 hingga MVP-08 sudah disetujui; jangan mengulang perencanaan. Satu pasangan aktif tanpa akun, undangan 24 jam, pemilihan pemenang atomik dan konfirmasi ulang tersimpan. Empat slot, 16 mood, catatan maksimal 100 karakter, reaction, antrean offline dan riwayat lokal 30 hari. Widget Glance 2×2 dan 4×1. Banner hanya pada riwayat setelah consent UMP; debug memakai iklan uji. Rewarded dan ekspor/impor menyusul.

Android Kotlin memakai Compose, Room, DataStore, WorkManager, Tink dan Android Keystore. Minimum API 26, target/compile API 37, tanpa maksimum SDK. Ini konfigurasi build, bukan bukti semua versi kompatibel. Mode demo satu HP hanya pada debug. Tiga klien dapat diuji lewat simulasi, tanpa meminta tiga HP. Desain mengacu pada [images_file](../../images_file/) dan iklan pada [ID-Admob.md](../../ID-Admob.md).

## Konfigurasi aktif

- APK: [app-debug.apk](../../../app/build/outputs/apk/debug/app-debug.apk), sudah memakai Firebase pengguna dan URL relay yang benar. Aktivasi API/perbaikan server tidak membutuhkan rebuild APK.
- Worker: `couplemood-relay`, URL `https://couplemood-relay.muh-farrijrifai.workers.dev`.
- Versi terakhir: `b52701f0-db9c-4374-920d-eb76ac030ef1`.
- Firebase project: `couple-mood-widget`, number `1069766752012`, Android app `1:1069766752012:android:3da25eb36cff90cbacfb29`.
- `app/google-services.json` valid. JSON service account di folder app sudah diabaikan Git, permission 600, cocok proyek dan tidak masuk APK. Jangan mencetak isi file, kunci privat atau token. Worker secret `FIREBASE_SERVICE_ACCOUNT_JSON` sudah diunggah melalui stdin.
- Cloudflare CLI sudah login melalui profil global pengguna. Jangan memakai XDG_CONFIG_HOME lama karena profil itu tidak login. Telemetri dapat dimatikan dengan WRANGLER_SEND_METRICS=false, dan log diarahkan ke .prototype-tools.
- Source Worker di `relay/worker/`; implementasi Node lama di `relay/src/`. Cloud Run deploy.sh dinonaktifkan. Tidak ada KV, D1, R2, Durable Objects, penyimpanan pairing atau antrean server.
- Debug memakai App Check debug provider; release memakai Play Integrity. Signing rilis belum tersedia.

## Hasil verifikasi

17 tes JVM, APK debug, APK instrumentasi dan lint berhasil pada build terakhir. Signature v2 dan alignment valid, tidak ada service account/PEM private key dalam ZIP. Tiga tes instrumentasi hanya dikompilasi: emulator API 37 arm64 macet, QEMU keluar kode 139. Jangan mengklaim tes UI/widget runtime lulus atau terus mengulang emulator yang sama.

6 tes relay Node dan 13 tes Worker lulus. Regresi terbaru memeriksa pemanggilan global fetch tanpa receiver kelas: transport awal menghasilkan 503 pada Workers, lalu diperbaiki dengan pembungkus `(input, init) => fetch(input, init)`. Log aman hanya kategori tetap dan status HTTP upstream. Observability tersimpan tetap dimatikan.

Live: health 200, body salah 400, App Check hilang/tidak valid 403. Setelah pengguna mengaktifkan App Check API, Admin SDK berhasil membuat token valid. Tiga permintaan awal dan empat dengan tail menghasilkan 410 untuk FID fiktif yang tidak terdaftar. Ini memverifikasi App Check → Worker → OAuth → FCM, bukan delivery HP. createToken(appId) sudah mengembalikan token siap pakai; jangan exchange dua kali. Token hanya di memori. Jangan mengubah IAM demi tes.

CPU empat sampel tail: 11, 2, 4, 2 ms; outcome ok, tanpa exception. Satu sampel melewati nominal Free 10 ms. Cloudflare memberi kelonggaran sesekali per isolate, tetapi ini bukan jaminan semua cold request atau beban nyata lolos. Paket tidak dinaikkan. Pantau pelampauan berulang/Error 1102. Detail dan batas ada di [pengujian](../development/testing.md#aktivasi-app-check-dan-verifikasi-live).

## Lanjutkan dari sini

1. Debug token tiap HP belum didaftarkan. Pasang APK, buka aplikasi dengan internet aktif, mulai pairing, ambil token lewat `adb logcat -s DebugAppCheckProvider`, lalu daftarkan secara privat pada Firebase Console → App Check → aplikasi Android → Manage debug tokens. Jangan membagikan token secara publik. Saat pemeriksaan terakhir `adb devices` kosong.
2. Buka ulang aplikasi, keluar dari demo dan validasi pairing serta mood/reaction dua arah. Pengguna punya satu HP; gunakan emulator yang benar-benar bisa boot bila perlu, jangan mewajibkan tiga HP. Belum ada bukti delivery ke perangkat nyata.
3. Pantau CPU cold request/beberapa isolate dan beban nyata pada paket Free. Jika terus melewati batas, optimalkan tanpa mengusulkan upgrade otomatis.
4. Sebelum rilis: verifikasi widget launcher, Doze, rotasi FID, Play Integrity, lintas versi Android, signing rilis dan protokol.

Perintah dan langkah konfigurasi tersedia di [README root](../../../README.md) dan [README relay](../../../relay/README.md). Jangan mengulang deployment atau build tanpa perubahan yang memerlukannya. Worker sudah mengganti Hello World; API App Check sudah aktif. Browser otomatis sebelumnya tidak tersedia; tidak ada sesi browser aktif. Workspace bukan repositori Git.
