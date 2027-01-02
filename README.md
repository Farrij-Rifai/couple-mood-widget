# Couple Mood Widget

Aplikasi Android untuk berbagi mood dengan satu pasangan tanpa akun. Android menyimpan pairing, mood, riwayat dan antrean secara lokal; Cloudflare Worker meneruskan payload terenkripsi melalui FCM HTTP v1. Arsitektur backend tetap menggunakan Firebase Spark dan Cloudflare Workers Free.

**Panduan utama:** [Testing release pada dua HP dan pengaturan Firebase](docs/PANDUAN-TESTING-2-HP-DAN-FIREBASE.md). Panduan ini mencakup sertifikat release, Play Integrity untuk instalasi manual, pairing nyata, kuota, iklan, notifikasi dan widget.

**Satu APK untuk dibagikan:** [app-release.apk](app/build/outputs/apk/release/app-release.apk), package `id.couplemood`, versi **1.1.6 (8)**, dengan ID AdMob produksi. Folder `build/testing` dan APK `id.couplemood.demo` lama sudah dihentikan. APK debug hasil pengembangan bukan artefak pengujian dua HP ini.

## Build dan pemasangan release

Gunakan JDK 17, Python 3, Android SDK Platform 37 dan Build Tools 36.0.0. `local.properties` menunjuk SDK lokal. `app/google-services.json` sudah sesuai proyek `couple-mood-widget`; URL Worker berasal dari `gradle.properties`.

```sh
./scripts/siapkan-rilis.command --production-ads
```

Script memakai kembali konfigurasi signing yang ada. Jika belum ada, script membuat keystore lokal pada `.local-signing/` yang diabaikan Git, dengan akses direktori 700 dan file 600. **Cadangkan folder tersebut secara pribadi**, termasuk properties; jangan hapus keystore karena diperlukan untuk pembaruan APK berikutnya. Prioritas konfigurasi: environment `COUPLE_SIGNING_*`, `~/.config/couple-mood/signing.properties`, lalu `.local-signing/keystore.properties`.

Release memakai **Play Integrity**. APK 1.1.6 saat ini dibangun dengan `--production-ads` dan memakai ID AdMob produksi. Script tanpa flag tersebut tetap menghasilkan unit iklan Google uji untuk pengujian; pilihan iklan tidak mengganti provider keamanan. `--prepare-only` hanya menyiapkan signing dan mencetak fingerprint publik. Tidak ada password atau private key yang dicetak.

Pindahkan APK yang sama ke kedua HP dan pasang manual. Installer USB opsional:

```sh
./scripts/pasang-testing.command HP_A_SERIAL
./scripts/pasang-testing.command HP_B_SERIAL
```

Installer selalu memakai APK release di atas, tanpa membuat salinan. Sertifikat release baru berbeda dari debug; jika Android menolak pembaruan, ikuti penjelasan pencadangan/data di panduan sebelum mencopot aplikasi lama.

## Firebase dan relay yang sudah ada

Worker: `https://couplemood-relay.muh-farrijrifai.workers.dev`; endpoint `/health` dan `/v1/messages`. Kredensial FCM hanya disimpan sebagai Cloudflare Secret `FIREBASE_SERVICE_ACCOUNT_JSON`. Tidak diperlukan Firebase Authentication, Firestore, Realtime Database, Cloud Functions atau Cloud Run.

Build release harus memakai SHA-256 sertifikat yang terdaftar di Firebase dan konfigurasi Play Integrity sesuai saluran distribusi. Untuk APK manual, ikuti [pengaturan sideload dalam panduan](docs/PANDUAN-TESTING-2-HP-DAN-FIREBASE.md#3-firebase-app-check-untuk-apk-manual). SHA-256 APK release sudah didaftarkan dan dibaca ulang melalui API Firebase; kebijakan sideload juga terverifikasi dengan minimum `MEETS_DEVICE_INTEGRITY`. Attestation Play Integrity pada kedua HP dan pengaitan Play Console masih memerlukan validasi perangkat/pemilik proyek. Tidak ada Debug App Check Provider di release dan tidak perlu mengambil token debug lewat ADB.

Pairing yang dipertahankan memakai key privat `cm1.` yang dibuat aplikasi dan disalin dari HP A ke HP B; identitas FID otomatis. Pairing disimpan lokal sehingga tetap aktif setelah aplikasi dibuka ulang. Tombol Hubungkan menampilkan proses pemeriksaan key, pengiriman dan menunggu konfirmasi. Jika belum ada jawaban setelah 30 detik, tersedia coba lagi atau batalkan tanpa menutup peluang konfirmasi terlambat. Relay v1 stateless; verifikasi sesi/pasangan dilakukan di perangkat. Detail kontrak ada di [dokumen proyek](docs/project-docs/index.md).

Kuota mood: 2 kiriman per 30 menit sejak mood pertama; timer tetap berjalan saat sisa satu. Satu reward iklan menambah 2 saat kuota habis, maksimal 4 per periode, tanpa penumpukan. Retry ID yang sama tidak memakai kuota lagi. Kuota tersimpan lokal dan mengikuti jam perangkat. Periode 60 menit dari APK lama disesuaikan ke 30 menit sejak kiriman pertama tanpa menghapus data. Widget tetap hitam dengan opacity 80%.

Mood/reaction meminta prioritas FCM tinggi; notifikasi lokal dan pembaruan widget diproses penerima. Android 13+ meminta izin notifikasi setelah pairing. Pengaturan aplikasi menyediakan tautan izin serta pengaturan baterai. Tombol **Tambahkan Widget** menawarkan ukuran 2×2/4×1 dan meminta dialog pemasangan launcher; bila tidak didukung, aplikasi menampilkan langkah manual. WorkManager memulihkan antrean sesuai kondisi Android; Doze, pembatasan OEM dan force-stop dapat memengaruhi penerimaan. Kode prioritas relay lokal perlu sesuai dengan deployment aktif; sesi persiapan release ini tidak melakukan deployment backend.

## Verifikasi pengembangan

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebugAndroidTest
npm --prefix relay test
```

Script release menjalankan `assembleRelease`, `lintRelease` dan tes unit domain pada task `testDebugUnitTest` yang tersedia di konfigurasi AGP ini. Tes unit tidak membuktikan delivery FCM atau attestation perangkat. [Hasil dan batas pengujian](docs/project-docs/development/testing.md) mencatat verifikasi lokal serta pemeriksaan yang masih memerlukan dua HP.


Iklan produksi versi 1.1.6: banner berada di bagian bawah tab Riwayat, rewarded muncul saat dua kuota dasar habis dan reward periode itu belum dipakai. Consent UMP diperiksa sekali per Activity dan dibagikan antarformat. Jika iklan gagal, aplikasi menampilkan kode dan tombol coba lagi; rincian format, respons SDK dan Response ID dapat disalin dari **Pengaturan → Diagnosis iklan** atau dibaca pada Logcat `CoupleMoodAds`. Banner memakai ukuran adaptif sesuai ruang layar. Kode 3 berarti no fill dari AdMob; pembaruan aplikasi tidak menjamin inventori produksi tersedia. Ketersediaan produksi memerlukan akun/aplikasi AdMob yang memenuhi persyaratan penayangan. Lihat bagian 13 pada panduan utama.
