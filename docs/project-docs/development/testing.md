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

Coba pada perangkat Android nyata untuk latar belakang, Doze, koneksi putus dan pulih, serta kedua ukuran widget. Rekam perangkat dan versi yang dipakai. Target API 26–37. Prioritaskan emulator API 26, 32, 33 dan 37 untuk batas dukungan serta perubahan izin. Pengujian penerimaan aktif memakai dua HP fisik sesuai panduan release. Simulasi klien tetap hanya untuk tes domain.

## Verifikasi implementasi v1

Pembaruan 1 Januari 2027 menambahkan kuota mood: 2 dasar per jam sejak penggunaan pertama, satu reward +2 tanpa penumpukan, maksimal 4 per periode. Tes domain mencakup batas jam persis, timer saat sisa satu, kuota setelah restart/pairing ulang, callback reward duplikat/kedaluwarsa, retry tanpa biaya ulang, validasi gagal dan jam mundur. Tes relay menambahkan prioritas `high` untuk mood/reaction serta validasi field opsional. Hasil lokal: 24 tes domain, 7 tes Node dan 14 tes Worker lulus; build APK debug, APK instrumentasi dan lint debug berhasil. Bundling Worker dry run lulus. Tidak ada deployment pada sesi ini.

Validasi perangkat masih diperlukan untuk izin notifikasi setelah pairing nyata, notifikasi saat aplikasi ditutup/Doze, pembaruan beberapa widget saat sesi Glance masih aktif, opacity pada wallpaper terang/gelap, pemulihan setelah reboot serta alur rewarded (consent, selesai, ditutup sebelum hadiah, gagal muat, rotasi dan batas jam saat iklan tampil). Tiga tes instrumentasi yang ada hanya dikompilasi. Relay terbaru harus dideploy sebelum pengaturan prioritas baru berlaku di layanan aktif.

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

Artefak aktif: `app/build/outputs/apk/release/app-release.apk` (1.1.4/6), dengan ID AdMob produksi. APK debug dalam catatan historis berikut bukan artefak distribusi pengujian ini. Laporan domain: `app/build/reports/tests/testDebugUnitTest/index.html`. Laporan lint: `app/build/reports/lint-results-debug.html`. Log lokal toolchain tersimpan di `.prototype-tools/` dan tidak masuk versi kode.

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

APK debug yang tersedia sudah berisi konfigurasi Firebase dan URL relay yang benar; aktivasi API serta perbaikan server tidak membutuhkan rebuild APK. `adb devices` saat verifikasi tidak menampilkan perangkat terhubung. Debug token masing-masing HP belum didaftarkan atau diverifikasi. Tes pairing/delivery nyata, widget, Doze, Play Integrity dan kompatibilitas lintas versi tetap belum lulus. Catatan ini merekam pengujian debug terdahulu. Panduan yang berlaku sekarang: [testing release dua HP](../../PANDUAN-TESTING-2-HP-DAN-FIREBASE.md).


### Persiapan APK release dua HP — 1 Januari 2027

Artefak tunggal: `app/build/outputs/apk/release/app-release.apk`, package `id.couplemood`, versi 1.1.0 (2), minimum API 26 dan target API 37. Dibangun dengan `scripts/siapkan-rilis.command`: `assembleRelease`, `lintRelease`, dan 24 tes domain bersama melalui `testDebugUnitTest` lulus. Konfigurasi AGP ini hanya menyediakan task unit test debug. Relay: 7 tes Node dan 14 tes Worker lulus. Lint release: 0 error dan 23 warning (atribut API baru serta pemberitahuan versi tool/dependensi).

APK berukuran 15.572.216 byte. SHA-256 file saat verifikasi: `fc73239ff802712f522410370032727e71d49fa2d3abf1b0785ae8d7265157e9`. Rebuild dapat mengubah hash file, sedangkan sertifikat signing harus tetap sama. `apksigner` memverifikasi satu penanda tangan CN=Couple Mood, RSA 3072, signature v2 valid; `zipalign -c -P 16 4` lulus. Manifest release tidak mengaktifkan debuggable, backup false dan cleartext false. Pemindaian DEX menemukan PlayIntegrityAppCheckProviderFactory dan tidak menemukan DebugAppCheckProviderFactory. Pemeriksaan ZIP tidak menemukan nama file kredensial server/keystore atau penanda PEM private key. APK memuat URL Worker yang benar dan unit iklan uji Google; provider keamanan tetap release.

SHA-256 sertifikat release `A5:E1:37:F7:57:A2:03:BB:CB:E0:D5:A3:3B:5F:50:8F:C4:30:79:76:C6:A1:F3:20:7F:44:65:D9:3E:76:11:42` ditambahkan melalui Firebase Management API, kemudian keberadaannya diverifikasi lewat GET. Sertifikat terdahulu dipertahankan. App Check diperbarui mengikuti rekomendasi distribusi eksklusif luar Play: allowUnrecognizedVersion true, minimum MEETS_DEVICE_INTEGRITY, requireLicensed false (default). GET sesudah PATCH mengonfirmasi nilai tersebut; TTL token lama 604800 detik dipertahankan. Validasi token Worker tidak diubah. GET health Worker menghasilkan HTTP 200; tidak ada deployment backend dalam tahap release ini.

Kunci dan properties signing lokal diabaikan Git dengan izin 600, direktori 700. Dua pemanggilan prepare-only menghasilkan fingerprint sama tanpa mengganti kunci. Panduan tunggal berisi langkah instalasi, cadangan signing dan penanganan sertifikat debug yang berbeda.

Belum terverifikasi: pengaitan Play Console, attestation Play Integrity asli di dua HP, pairing/delivery FCM internet nyata, callback iklan pada perangkat, notifikasi/widget/background/Doze dan kompatibilitas semua versi Android. Status health serta konfigurasi API tidak menggantikan uji tersebut. Tidak dipakai token debug untuk mengklaim kelulusan release.

### Pemeriksaan ulang dan perbaikan 1.1.1 (3) — 1 Januari 2027

Tiga regresi berhasil direproduksi sebelum perbaikan: mood pertama hilang bila tiba sebelum konfirmasi pairing, mood berurutan terbalik sebelum konfirmasi tidak memulihkan widget, serta pesan disconnect sebelum konfirmasi dapat meninggalkan penerima tetap Terhubung. Tiga dari 28 tes gagal pada kode awal pemeriksaan (`.prototype-tools/audit-regression-before.log`).

Perbaikan mempertahankan kontrak relay v1. Penerima menyimpan sementara maksimal 32 paket sesi dari host undangan yang sudah diverifikasi, di snapshot lokal terenkripsi, hingga konfirmasi pasangan valid diterima. Paket diproses ulang dalam transaksi yang sama setelah konfirmasi; ID tetap dideduplikasi. Buffer berumur maksimal 24 jam dan dibersihkan saat pembatalan, undangan baru atau putus pasangan. Pesan dengan sesi yang tidak cocok tetap ditolak. Replay disconnect tidak menghidupkan ulang pairing. Mood lama yang tiba setelah mood lebih baru tetap masuk riwayat, tetapi tidak menggantikan widget atau notifikasi terbaru.

Penjadwalan pengiriman sekarang dilakukan sebelum pekerjaan render widget, sehingga kegagalan Glance tidak menahan pesan dalam antrean. Jalur penerima menampilkan notifikasi dan menyegarkan state sebelum menjadwalkan render widget. Antrean juga mengambil ulang alamat tujuan setelah penantian token App Check agar perubahan FID yang sudah diterima tidak terabaikan oleh snapshot antrean lama.

Hasil akhir: **31 tes domain + 7 tes Node + 14 tes Worker lulus**, tanpa kegagalan atau tes dilewati. Tujuh tes domain tambahan mencakup mood sebelum konfirmasi dengan restart/deduplikasi, urutan terbalik, disconnect sebelum konfirmasi, pembatalan undangan, notifikasi mood lama, pergantian alamat sebelum konfirmasi, serta penghapusan buffer kedaluwarsa. `assembleRelease` dan `lintRelease` lulus; lint tetap memiliki 23 warning atribut API/tool/dependensi dan 0 error. `git diff --check` lulus.

APK tunggal diperbarui menjadi **1.1.1 (versionCode 3)** di lokasi yang sama, ukuran 15.572.212 byte, SHA-256 file `c0dd6e9781dfb53a9b2f5e257f5ebbc90416212c5afc97bb08a6cd3c413e6b81`. Sertifikat release tidak berubah. Verifikasi signature v2, alignment 16 KB, metadata paket, non-debuggable/backup false/cleartext false, Play Integrity, URL relay dan ketiadaan Debug App Check/berkas kredensial server dalam APK lulus. Tidak diperlukan pendaftaran sertifikat baru untuk versi ini.

Tidak ada HP terhubung pada pemeriksaan ADB. Tes instrumentasi/perangkat, attestation Play Integrity, pairing melalui internet, notifikasi/background/Doze, callback iklan serta pembaruan widget launcher masih memerlukan dua HP. Percobaan baca daftar deployment Worker ditolak karena autentikasi Cloudflare tidak tersedia pada sesi ini; kesesuaian deployment aktif dengan dukungan prioritas `high` pada kode lokal belum terverifikasi. Tidak dilakukan login baru, pembuatan backend atau deployment.

### Perbaikan pendaftaran FCM dan tombol Buat key — 1.1.2 (4)

Laporan perangkat menunjukkan tombol Buat key nonaktif. Penelusuran menemukan akar konfigurasi yang pasti: aplikasi memanggil `FirebaseMessaging.register()` tetapi metadata `firebase_messaging_installation_id_enabled=true` belum ada dalam manifest. Dokumentasi API resmi dan bytecode SDK 25.1.2 sama-sama menunjukkan API mengembalikan task gagal IllegalStateException saat opt-in tidak aktif. Hasil task sebelumnya diabaikan, `onRegistered()` tidak menyimpan FID, dan `Engine.ready()` tetap false. Pemeriksaan build/unit terdahulu belum mencakup flag ini; kelulusan build bukan bukti pendaftaran perangkat berhasil.

Perbaikan menambahkan metadata FID, menunggu serta menangani hasil task register, menampilkan status/error pendaftaran dan menyediakan tombol coba lagi. Permintaan pendaftaran dijaga agar tidak berjalan paralel dari UI, menunggu inisialisasi data lokal, dan memakai timeout UI 45 detik. Callback tetap menyimpan FID asli dari FCM. Tidak digunakan ID palsu, getToken legacy, token debug, maupun bypass App Check. Play Integrity dan signing release tetap sama.

Verifikasi: 31 tes domain dan satu tes konfigurasi manifest lulus; `assembleRelease` dan `lintRelease` berhasil tanpa error. APK **1.1.2 (4)** di lokasi tunggal yang sama lolos signature, alignment 16 KB, metadata versi/package, serta pemeriksaan manifest biner hasil `aapt2 dump xmltree`: flag FID benar-benar bernilai true dalam APK. DEX memuat PlayIntegrityAppCheckProviderFactory dan tidak memuat DebugAppCheckProviderFactory. Sertifikat SHA-256 tetap `A5:E1:37:F7:57:A2:03:BB:CB:E0:D5:A3:3B:5F:50:8F:C4:30:79:76:C6:A1:F3:20:7F:44:65:D9:3E:76:11:42`. SHA-256 file APK saat verifikasi: `6f5fa88d583fc70be4a3b17612e43dc4400c2070a5c4faeed48cbcc4e5b92125`, ukuran 15.572.240 byte. Log build lokal: `.prototype-tools/fid-fix-release-build.log`.

Tidak ada HP terhubung pada sesi diagnosis. Perbaikan hambatan konfigurasi sudah diverifikasi dalam APK, tetapi keberhasilan pendaftaran melalui jaringan/Google Play services HP pengguna, attestation dan pengiriman tetap memerlukan pengujian setelah pembaruan. Pasang sebagai update pada kedua HP tanpa uninstall untuk mempertahankan data. Jika gagal, UI baru menampilkan status dan tombol pendaftaran ulang.


### Konfigurasi AdMob produksi — 1.1.3 (5)

ID App/Banner/Rewarded dari catatan AdMob pengguna telah cocok dengan Gradle. Artefak terdahulu memakai unit uji karena helper dijalankan tanpa `--production-ads`; versi ini dibangun secara eksplisit dengan flag produksi. Tidak mengubah arsitektur Firebase/Worker atau mekanisme kuota.

Alur UMP dipindahkan ke satu state per Activity yang dipakai banner, rewarded dan pilihan privasi. Status consent diperbarui pada pembukaan aplikasi, cached consent dapat dipakai sesuai canRequestAds, dan callback Activity yang sudah dilepas diabaikan. Pilihan privasi mengikuti status reaktif. Banner menunggu callback inisialisasi MobileAds sebelum request, menghancurkan AdView saat dilepas, serta menampilkan pesan/kode dan retry bila gagal; sebelumnya banner hanya disembunyikan. Rewarded menampilkan kode gagal dan tetap memberikan bonus hanya melalui earned-reward callback untuk periode yang sama. Tidak ada bypass consent.

Build `assembleRelease`, `lintRelease` dan 32 tes unit berhasil, 0 kegagalan, lint 0 error/23 warning. APK 1.1.3 (5), 15.588.624 byte, SHA-256 file `dd217973b0d61f8e39f87cbf57885c22454bcf33be943ceabed57a8bfa22f357`. Signature/sertifikat release sama dan alignment 16 KB lulus. DEX mengandung ID banner/rewarded produksi dan tidak mengandung kedua ID unit uji yang dipakai build testing. Play Integrity ditemukan dan Debug App Check Provider tidak ditemukan. Manifest final diperiksa untuk App ID produksi serta flag FID. Log build lokal `.prototype-tools/admob-production-build.log`.

Belum diuji pada HP: respons UMP sebenarnya, pemuatan/banner layout, no-fill produksi, callback rewarded dan rotasi saat iklan. Status akun, app readiness, unit aktif, pesan privasi dashboard dan kelayakan penayangan AdMob belum diverifikasi. Tidak ada bukti yang cukup untuk menjanjikan iklan produksi langsung tampil; dokumentasi utama menjelaskan pemeriksaan akun/store dan diagnosis kode. Native tidak ditambahkan.

### Periode 30 menit, opacity widget dan regresi iklan — 1.1.4 (6)

Periode kuota diubah menjadi **1.800.000 ms (30 menit)**, tetap sejak mood pertama. Dua kiriman dasar, satu reward +2, deduplikasi retry dan batas maksimum empat kiriman dipertahankan. Snapshot menyimpan `periodMillis`; snapshot lama tanpa durasi dinormalisasi dari deadline satu jam menjadi 30 menit sejak awal periode, tanpa menghapus pairing/riwayat. Empat tes tambahan mencakup batas tepat 30 menit, migrasi dengan bonus tersisa, migrasi periode yang sudah lewat dan persistensi tanpa pemendekan berulang. Kedua ukuran widget tetap hitam dengan alpha **0,80** (sebelumnya 0,86); teks/emoji tidak diubah.

State consent serta alur load/show rewarded diberi batas adapter SDK agar controller yang dipakai UI dapat diuji di JVM. Adapter runtime tetap memanggil Google UMP dan Mobile Ads, tanpa mengganti iklan dengan data simulasi di APK. Enam belas tes iklan mencakup consent berhasil/gagal dan cached consent, kegagalan consent sinkron tidak terhapus, perubahan pilihan privasi, Activity dilepas, permintaan ganda, load/show gagal, tutup tanpa hadiah, callback hadiah duplikat, periode/consent berubah selama load, callback percobaan lama serta earned sesudah dismiss untuk mediasi. Tes integrasi controller-domain memastikan earned sesudah batas 30 menit tidak menambah kuota. Callback banner yang AdView-nya sudah dilepas diabaikan. Kode error load dan show kini dibedakan agar error fullscreen tidak salah diterjemahkan sebagai error pemuatan.

Hasil: **52 tes aplikasi (35 domain + 16 iklan + 1 manifest) dan 21 tes relay (7 Node + 14 Worker) lulus**, tanpa gagal atau tes dilewati. `assembleRelease` dan `lintRelease` lulus dengan 0 error dan 23 warning atribut API/tool/dependensi. `git diff --check` lulus. APK produksi tunggal versi **1.1.4 (6)**, 15.588.624 byte, SHA-256 file `476ab221ff337fd8bf09738acac71148fc405d5f6e97899a6c6b88b629349dc6`. Signature/sertifikat release tidak berubah; alignment 16 KB, package/versi, Play Integrity, flag FCM FID dan App ID produksi diperiksa pada artefak final. ID banner produksi tetap `ca-app-pub-3575766394070384/6781495649`; rewarded mempertahankan unit sebelumnya `ca-app-pub-3575766394070384/7180950892`. Entri rewarded tambahan `.../6182019401` di catatan pengguna belum dipilih untuk build ini; file catatan tidak diubah. Tidak ada Debug App Check Provider maupun penanda PEM private key di APK.

Log lokal: `.prototype-tools/half-hour-ad-tests.log`, `.prototype-tools/half-hour-release-build.log`, `.prototype-tools/half-hour-relay-tests.log`. ADB diperiksa beberapa kali tanpa perangkat terhubung; pertanyaan untuk menghubungkan HP sudah disampaikan. **Belum ada pengujian pemuatan/penayangan AdMob lewat jaringan pada perangkat, interaksi fullscreen, layout widget di wallpaper, atau callback SDK nyata pada sesi ini.** Tes controller memakai pengganti SDK khusus tes dan tidak membuktikan fill rate/kelayakan akun AdMob. Penayangan aktual tetap memerlukan HP dan unit uji/test device; tidak dilakukan klik iklan produksi atau deployment backend.


### Diagnosis AdMob no fill — 1.1.5 (7), 2 Januari 2027

Laporan kode 3 ditelusuri ke kegagalan load Google Mobile Ads (no fill). Ini menunjukkan inventori tidak dikembalikan untuk permintaan tersebut; penyebab spesifik pada akun atau permintaan perangkat belum terbukti. App ID dan kedua unit produksi pada Gradle cocok dengan catatan pemilik; unit alternatif tidak dipilih tanpa informasi dashboard.

Banner sekarang memakai large anchored adaptive banner berdasarkan lebar container dan tinggi SDK, menggantikan 320×50 tetap. Kegagalan banner/rewarded menyimpan domain, kode, pesan SDK, Response ID dan ringkasan adapter ke diagnosis sementara per format serta Logcat. Menu Pengaturan menyediakan salin diagnosis termasuk versi aplikasi/SDK dan mode iklan. Kredensial adapter, response extras, data mood dan key pairing tidak disertakan. Keberhasilan satu format hanya menghapus kegagalan format tersebut.

Verifikasi akhir: **55 tes aplikasi lulus** (35 domain, 16 flow iklan, 1 manifest, 3 diagnosis), tanpa gagal/error/skipped. Regresi diagnosis memastikan kode 3 saat show atau dari domain lain tidak disebut no fill, bukti SDK/unit tetap ada, dan keberhasilan satu format tidak menghilangkan error format lain. `assembleRelease`, `lintRelease` dan `git diff --check` lulus; lint release 0 error/23 warning. Tes relay tidak diulang karena backend tidak berubah.

APK tunggal `app/build/outputs/apk/release/app-release.apk` versi **1.1.5 (7)** memakai unit produksi. SHA-256 file `65f0efd29140807bc1f18096a0c6877d79127530542406044e0c5daa1b0c3e61`. Signature v2 dan alignment 16 KB valid, sertifikat release tetap sama. DEX memuat ID banner/rewarded produksi dan Play Integrity, tanpa kedua ID unit uji maupun Debug App Check Provider.

`adb devices` kosong. Akses browser otomatis ke dashboard tidak berhasil, sehingga app readiness, verifikasi akun/aplikasi, app-ads.txt, Policy center, inventory dan respons perangkat belum diperiksa. Penayangan produksi, layout banner adaptif pada HP/rotasi, consent dan callback rewarded nyata belum terverifikasi. Perubahan ini tidak membuktikan no fill sudah teratasi; minta diagnosis dari HP sesudah mencoba format yang gagal dan status aplikasi dari dashboard AdMob untuk menentukan tindak lanjut.


### Loading pairing dan tambah widget — 1.1.6 (8), 2 Januari 2027

Pairing menampilkan status persiapan, antre kirim, menunggu konfirmasi, tertunda 30 detik, gagal kirim dan ditolak. Status berasal dari Engine/outbox yang sudah dipersistensikan; flag persiapan hanya selama operasi lokal dan mencegah submit ganda. Key tidak valid menampilkan error inline. Pada status tertunda, pengguna bisa retry dengan ID/payload tetap atau membatalkan; konfirmasi terlambat tetap diterima selama belum dibatalkan. State sukses mengganti kartu pairing dengan kartu pasangan Terhubung.

Pengaturan menyediakan **Tambahkan Widget** dengan pemilih persegi 2×2 dan memanjang 4×1. Permintaan memakai `AppWidgetManager.requestPinAppWidget` ke receiver Glance yang sesuai. Launcher tetap meminta konfirmasi pengguna; hasil boolean tidak dianggap bukti widget sudah dipasang. Dukungan diperiksa setiap permintaan. Launcher yang tidak mendukung, hasil false atau kegagalan runtime menampilkan instruksi pemasangan manual. Tidak ada izin atau backend tambahan.

`./scripts/siapkan-rilis.command --production-ads` berhasil: **61 tes aplikasi lulus**, tanpa error/gagal/skipped; termasuk 6 tes baru status pairing (persistensi/restart, batas tepat 30 detik, retry identitas tetap, kegagalan kirim, penolakan, kedaluwarsa antrean, hasil terlambat dan pembatalan). Build release/lint release berhasil dengan 0 error/23 warning. `:app:assembleDebugAndroidTest` juga berhasil; tes UI baru memeriksa tombol Pengaturan, kedua opsi ukuran, dan batal sebelum meminta launcher. Empat tes instrumentasi hanya dikompilasi, belum dijalankan.

APK tunggal `app/build/outputs/apk/release/app-release.apk`: versi **1.1.6 (8)**, 15.605.008 byte, SHA-256 `bb8efb0e808629c402d398073963eb6562fa82338649c8327926ac1b58756813`. Signature v2, sertifikat release tetap dan alignment 16 KB valid. DEX memuat fitur widget/pairing baru, Play Integrity dan kedua unit AdMob produksi; tidak memuat Debug App Check Provider. Tidak ada deployment backend atau perubahan protokol.

ADB tidak menampilkan perangkat terhubung. Tampilan/rotasi pairing, delivery jaringan dua HP, dialog pemasangan kedua ukuran, pembatalan dialog launcher dan launcher tanpa dukungan belum diverifikasi pada perangkat. Tidak diklaim tes UI atau pemasangan widget runtime lulus.
