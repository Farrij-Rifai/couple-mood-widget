# Strategi Pengujian

## Description

Matriks penerimaan yang diturunkan dari PRD.

## Important

Prototipe MVP-01 memiliki uji otomatis dengan `./prototype/test.sh`. Uji Android dan skenario MVP lain belum dijalankan. Lihat [panduan prototipe](pairing-prototype.md).

## Table of Contents

- [Scope](#scope)
- [Goals](#goals)
- [Non Goals](#non-goals)
- [Matriks penerimaan](#matriks-penerimaan)
- [Pemeriksaan rilis](#pemeriksaan-rilis)

## Scope

Uji unit, integrasi, dan perangkat nyata sebelum rilis.

## Goals

Verifikasi semua kebutuhan MVP dan kegagalan penting.

## Non Goals

Tidak menjanjikan pembaruan seketika atau menjadikan penerimaan FCM sebagai bukti pesan sampai.

## Matriks penerimaan

| PRD | Skenario | Tingkat |
| --- | --- | --- |
| MVP-01 | B menempel key tanpa persetujuan manual. B dan C mencoba bersamaan, hanya satu berhasil. Pemenang tetap sama setelah konfirmasi hilang atau A restart. Saat A tidak bisa dihubungi, pengaju tetap menunggu. C yang tahu key tidak bisa membuka isi sesi atau mengirim sebagai pasangan. Uji putus pairing dan key baru setelah ganti HP. | Integrasi, tiga klien simulasi |
| MVP-02 | Satu ketukan mengirim mood, slot bisa diganti, catatan kosong dan 100 karakter diterima, serta 101 karakter ditolak tanpa dipotong. | Unit dan UI |
| MVP-03 | Reaction yang datang lebih dulu menunggu mood rujukannya. Perubahan reaction tidak menggandakan entri pada model satu reaction aktif. | Unit dan integrasi |
| MVP-04 | Antrean offline bertahan setelah restart. Beberapa mood diantrekan, percobaan ulang tidak menggandakan entri, dan pesan lama tidak menimpa widget. Ikon hijau baru muncul setelah FCM menerima kiriman. Uji timeout dan retry. | Unit, integrasi, perangkat |
| MVP-05 | Uji widget 2×2 dan 4×1 saat kosong, offline, ruang sempit, dan setelah putus pairing. Ketukan membuka aplikasi. | Perangkat |
| MVP-06 | Riwayat melampaui 30 hari kedaluwarsa. Putus pairing membersihkan widget dan antrean serta memberi opsi menghapus data pasangan. Relay tidak menyimpan data pairing atau pesan persisten. | Unit dan integrasi |
| MVP-07 | Banner hanya muncul di riwayat. Gagal muat iklan tidak menghalangi akses fitur. | UI dan perangkat |
| MVP-08 | Uji kedua sakelar secara independen, izin ditolak, isi tanpa catatan, ketukan membuka aplikasi, dan widget tetap diperbarui. | UI dan integrasi |

Uji tambahan sesuai [aturan interaksi](../foundation/prd.md#aturan-interaksi) dengan waktu simulasi.

- MVP-01 dan MVP-06. Uji key sendiri, salah, diganti, kedaluwarsa 24 jam, pasangan aktif, coba lagi setelah 30 detik, pembatalan sebelum konfirmasi, putus sepihak online dan offline, pemberitahuan terlambat, serta pemisahan riwayat antar-sesi.
- MVP-02 dan MVP-03. Periksa slot bawaan dan duplikat, jeda satu detik, catatan spasi, riwayat setelah mengganti slot, larangan edit dan tarik, reaction sendiri, penggantian dan penghapusan offline yang tiba terbalik, serta mood kedaluwarsa.
- MVP-04. Uji jam HP berbeda, urutan per sesi setelah restart, percobaan bertahap, gagal setelah 24 jam, coba manual dengan ID sama, dan TTL FCM 24 jam.
- MVP-05 dan MVP-06. Uji beberapa widget, restart, lepas dan pasang ulang, usia 24 jam dan 30 hari, pembersihan reaction, hapus manual lokal serta instal ulang.

- MVP-01 dan MVP-04. Uji kontrak v1 untuk 200, 400, 403, 410, 413, 429, 5xx dan timeout. Verifikasi batas 4096 byte setelah pengemasan, termasuk catatan 100 karakter multibita. Uji pertukaran pesan Tink lintas versi Android, pergantian FID, alamat lama, dan pemulihan setelah kehilangan kedua alamat.
- MVP-02 dan MVP-05. Cocokkan 16 ID katalog dengan tampilan di aplikasi, riwayat dan widget. Uji empat slot awal sesuai urutan.

## Pemeriksaan rilis

Coba pada perangkat Android nyata untuk latar belakang, Doze, koneksi putus dan pulih, serta kedua ukuran widget. Rekam perangkat dan versi yang dipakai. Target API 26–37. Prioritaskan emulator API 26, 32, 33 dan 37 untuk batas dukungan serta perubahan izin. Gunakan satu HP bila tersedia. Simulasi tiga klien tidak memerlukan tiga HP.

## Verifikasi implementasi v1

Uji domain JVM memakai penyimpanan snapshot terpisah dan waktu terkontrol. Cakup pemilihan pemenang, restart, konfirmasi ulang, pembatalan, batas waktu, mood, reaction terbalik, deduplikasi, antrean dan putus sesi. Uji relay memakai pengirim FCM dan pemeriksa App Check pengganti. Tidak diperlukan tiga HP. Build debug tanpa konfigurasi Firebase menggunakan mode demo berlabel. Pengiriman produksi memerlukan google-services.json dan URL relay HTTPS.

Perintah dari root proyek dengan JDK 17 dan Android SDK sesuai [panduan build](../../../README.md):

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleDebugAndroidTest
npm --prefix relay ci --ignore-scripts
npm --prefix relay test
```

Pada emulator yang sudah selesai boot, jalankan `./gradlew :app:connectedDebugAndroidTest`. Tiga tes instrumentasi mencakup UI demo mood/reaction dan riwayat setelah Activity dibuat ulang, independensi preferensi dan slot, serta baca/tulis snapshot Room melalui Android Keystore. Pembuatan ulang Activity tidak setara dengan mematikan proses; pemulihan proses tetap perlu diperiksa terpisah.

Hasil lokal 29 Desember 2026:

- 17 uji domain JVM lulus tanpa kegagalan, termasuk pergantian alamat FID dengan antrean setelah restart dan pembersihan payload berumur 30 hari setelah percobaan ulang manual.
- 5 uji kontrak relay lulus tanpa kredensial Firebase. Pengirim FCM dan pemeriksa App Check digantikan dependensi uji.
- APK aplikasi dan APK instrumentasi berhasil dibangun. Lint debug lulus tanpa error; masih ada peringatan versi dependensi dan atribut widget API 31 yang diabaikan pada Android lama.
- APK debug lolos verifikasi tanda tangan v2 dan pemeriksaan `zipalign` dengan alignment halaman 16 KB. Metadata paket mengonfirmasi `id.couplemood`, versi 1.0.0, minimum API 26 dan target API 37. Build `preReleaseBuild` tanpa konfigurasi Firebase/relay ditolak sesuai harapan; signing rilis belum diuji menggunakan keystore produksi.
- Tes instrumentasi belum dijalankan. Emulator 37.3.10 dengan image API 37 arm64 dicoba secara headless di macOS. Guest mulai boot, tetapi akselerasi HVF tidak aktif dan proses QEMU macet lalu keluar dengan kode 139 sebelum Android siap. Status ADB `device` sempat muncul, tetapi perintah shell dan instalasi APK tidak berhasil.
- Belum ada hasil screenshot runtime, uji launcher/widget, FCM, Play Integrity, Doze atau validasi lintas versi Android. Build yang lulus tidak menggantikan pemeriksaan tersebut.

Artefak aplikasi aktif: `app/build/outputs/apk/debug/app-debug.apk`. Laporan domain: `app/build/reports/tests/testDebugUnitTest/index.html`. Laporan lint: `app/build/reports/lint-results-debug.html`. Log lokal toolchain tersimpan di `.prototype-tools/` dan tidak masuk versi kode.

### Migrasi Workers Free — 29 Desember 2026

Preferensi biaya pengguna menetapkan Firebase Spark + Cloudflare Workers Free sebagai target aktif. Pada tahap migrasi awal, `npm --prefix relay test` menjalankan 5 tes relay Node terdahulu dan 12 tes Worker. Semuanya lulus. Uji Worker mencakup kontrak HTTP, batas byte persis, streaming body, batas request aktif, validasi App Check melalui JOSE, OAuth service account, cache/refresh access token dan pemetaan respons FCM. Jumlah tes terbaru dicatat pada verifikasi live di bawah.

`npm --prefix relay run check:worker` lulus bundling dry run tanpa akses akun Cloudflare; bundle sekitar 60 KiB sebelum gzip. Identitas proyek di konfigurasi Worker diisi dari google-services.json, tanpa API key atau private key. `relay/deploy.sh` lama dinonaktifkan.

Smoke test pada runtime workerd melalui `wrangler dev` berhasil: `/health` mengembalikan 200, dan POST pengiriman tanpa secret server mengembalikan 503. Server pengembangan dihentikan setelah pemeriksaan.

Verifikasi awal ini belum meliputi deployment atau pengukuran CPU pada Cloudflare; hasil lanjutan ada di bawah. App Check perangkat dan delivery HP tetap belum diuji. Petunjuk konfigurasi dan batas gratis ada di [README relay](../../../relay/README.md).

### URL Worker pengguna dan build Firebase

`relayUrl` diarahkan ke Worker `couplemood-relay.muh-farrijrifai.workers.dev`. Build debug dengan konfigurasi Firebase pengguna, 17 tes JVM, APK uji dan lint berhasil. Signature v2 valid; pemeriksaan ZIP tidak menemukan file adminsdk atau penanda PEM private key.

Kredensial server dicoba melalui FCM HTTP v1 `validate_only` dengan FID fiktif. API merespons 404 UNREGISTERED; tidak ada pesan yang dikirim dan belum ada bukti delivery ke HP. Ditambahkan regresi untuk UNREGISTERED_FID dan messaging/installation-id-not-registered; total terbaru 6 tes Node + 12 tes Worker lulus.

Pada pemeriksaan awal, endpoint publik masih merespons Hello World. Status health 200 dan POST 200 dari template tersebut bukan bukti relay terpasang. Deployment kode dan secret kemudian diselesaikan setelah pengguna login, seperti dicatat di bawah.

### Verifikasi deployment Workers dan hambatan App Check

Setelah autentikasi Cloudflare pengguna, kode dan secret server berhasil dideploy pada URL Worker yang telah dikonfigurasi dalam APK. Uji live mengembalikan health 200, body salah 400, App Check hilang 403 dan App Check tidak valid 403. Tidak ada private key yang dicetak atau dibundel ke APK.

Pada tahap ini API App Check mengembalikan SERVICE_DISABLED. Upaya aktivasi memakai service account ditolak AUTH_PERMISSION_DENIED, sehingga pemilik proyek mengaktifkannya sendiri. Hambatan API tersebut sudah selesai pada verifikasi berikutnya. Startup time 2 ms yang dilaporkan Wrangler saat deploy bukan pengukuran CPU per request.

### Aktivasi App Check dan verifikasi live

Pada 29 Desember 2026 pengguna mengonfirmasi App Check API aktif. Admin SDK berhasil membuat token Google yang valid; token hanya dipakai di memori. Verifikasi JOSE lokal dan FCM `validate_only` berhasil, tetapi Worker awalnya memberi 503. Perbaikan transport membungkus global `fetch` agar tidak dipanggil dengan receiver objek kelas pada Workers. Ditambahkan regresi yang menolak receiver kelas tersebut; 6 tes Node dan 13 tes Worker lulus. Log kegagalan hanya memakai kategori tetap dan status upstream, tanpa token, payload, FID atau kunci privat.

Perbaikan dideploy sebagai versi `b52701f0-db9c-4374-920d-eb76ac030ef1`. Tiga permintaan awal dan empat permintaan dengan tail menggunakan token valid menghasilkan HTTP 410 untuk FID fiktif yang sudah dipastikan tidak terdaftar. Ini memverifikasi App Check → Worker → OAuth → FCM serta pemetaan UNREGISTERED, tanpa mengirim pesan ke HP. Endpoint health dan penolakan input/App Check juga diuji terpisah.

Empat event tail memberikan CPU **11, 2, 4, 2 ms**, wall time 348, 285, 300, 292 ms, outcome `ok`, tanpa exception atau log kegagalan. Satu sampel melampaui batas nominal Workers Free 10 ms. [Batas Cloudflare](https://developers.cloudflare.com/workers/platform/limits/) menjelaskan kelonggaran sesekali pada isolate, tetapi pelampauan berulang dapat menghentikan eksekusi. Jangan menganggap hasil ini jaminan semua cold request atau beban nyata lolos. Paket tidak dinaikkan; tidak ditambahkan KV, D1 atau layanan berbayar.

APK debug yang tersedia sudah berisi konfigurasi Firebase dan URL relay yang benar; aktivasi API serta perbaikan server tidak membutuhkan rebuild APK. `adb devices` saat verifikasi tidak menampilkan perangkat terhubung. Debug token masing-masing HP belum didaftarkan atau diverifikasi. Tes pairing/delivery nyata, widget, Doze, Play Integrity dan kompatibilitas lintas versi tetap belum lulus. Panduan token debug ada di [README root](../../../README.md#hubungkan-firebase-dan-relay).
