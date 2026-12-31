# Couple Mood Widget

Aplikasi Android untuk berbagi mood dengan satu pasangan tanpa akun. Spesifikasi ada di [dokumen proyek](docs/project-docs/index.md).

## Jalankan build

Gunakan JDK 17, Android SDK Platform 37.0 dan Build Tools 36.0.0. Tetapkan `ANDROID_HOME` ke SDK lokal. Wrapper Gradle tersedia di repository.

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleDebugAndroidTest
npm --prefix relay ci --ignore-scripts
npm --prefix relay test
```

APK debug berada di `app/build/outputs/apk/debug/app-debug.apk`. Tanpa konfigurasi Firebase, buka **Coba mode demo di satu HP** pada layar pairing. Kirim mood, simulasikan mood dan reaction pasangan, lalu cek riwayat serta widget. Semua status dalam mode demo diberi label simulasi. Mode demo hanya disediakan pada build debug.

Pada emulator yang sudah selesai boot, jalankan `./gradlew :app:connectedDebugAndroidTest` untuk tes instrumentasi. [Hasil verifikasi lokal dan batasannya](docs/project-docs/development/testing.md#verifikasi-implementasi-v1) dicatat terpisah; kompilasi APK uji tidak berarti tes UI sudah dijalankan.

## Hubungkan Firebase dan relay

1. Daftarkan aplikasi Android `id.couplemood` dalam proyek Firebase. Letakkan konfigurasi hasil unduhan di `app/google-services.json`. File ini diabaikan oleh Git.
2. Pastikan Firebase Cloud Messaging API aktif. Daftarkan aplikasi di Firebase App Check. Build debug menggunakan debug provider: daftarkan debug token dari Logcat masing-masing HP pada **App Check → aplikasi → Manage debug tokens**. Build rilis menggunakan Play Integrity dan memerlukan konfigurasi sertifikat SHA-256 serta distribusi yang memenuhi kebijakan integritas.
3. Gunakan **Firebase Spark + Cloudflare Workers Free** sesuai [panduan relay](relay/README.md). `npm --prefix relay run configure:worker` mengambil identitas proyek dari file Firebase. Deploy Worker, lalu simpan kredensial service account FCM di Cloudflare Secret. Firebase tetap Spark dan Cloudflare tetap Free; kapasitas mengikuti kuota layanan.
4. Build dengan `./gradlew :app:assembleDebug -PrelayUrl=https://alamat-relay`. Pasang APK yang sama pada kedua HP, daftarkan token debug masing-masing HP, lalu keluar dari mode demo sebelum pairing. Perangkat harus dapat mendaftar ke FCM dan lulus App Check. Token debug bersifat rahasia; jangan masukkan ke kode, Git atau APK.
5. Untuk rilis, tetapkan variabel lingkungan `COUPLE_SIGNING_STORE_FILE`, `COUPLE_SIGNING_STORE_PASSWORD`, `COUPLE_SIGNING_KEY_ALIAS` dan `COUPLE_SIGNING_KEY_PASSWORD` melalui lingkungan lokal atau secret CI. Path keystore boleh absolut atau relatif terhadap root proyek. Lalu jalankan `./gradlew :app:bundleRelease -PrelayUrl=https://alamat-relay`. Build rilis menolak Firebase, relay HTTPS atau signing yang belum lengkap. Kunci dan kata sandi signing tidak disertakan.

ID AdMob produksi diambil dari [ID-Admob.md](docs/ID-Admob.md). Build debug menggunakan unit iklan uji. Banner hanya dimuat pada halaman riwayat setelah alur persetujuan UMP mengizinkan permintaan. Rewarded dan Native belum diaktifkan.

`app/google-services.json` sudah tersedia dan cocok dengan aplikasi. Relay aktif di `https://couplemood-relay.muh-farrijrifai.workers.dev` dan secret FCM sudah tersimpan di Cloudflare. Firebase App Check API sudah aktif. Uji App Check valid → Worker → OAuth → FCM berhasil mengembalikan 410 untuk FID fiktif yang tidak terdaftar; ini belum membuktikan delivery ke HP. APK debug yang tersedia sudah memakai konfigurasi tersebut dan tidak perlu dibangun ulang karena aktivasi API. Debug token tiap HP masih perlu didaftarkan sebelum pairing; signing rilis, Doze dan Play Integrity belum diverifikasi.

Untuk mengambil token debug, pasang APK, buka aplikasi dengan internet aktif dan mulai alur pairing. Pada komputer yang terhubung ke HP melalui ADB, jalankan `adb logcat -s DebugAppCheckProvider`, lalu salin token ke **Firebase Console → App Check → aplikasi Android → Manage debug tokens → Add debug token**. Ulangi pada HP satunya, lalu buka ulang aplikasi. Jangan membagikan token tersebut secara publik.

Sampel CPU Worker setelah perbaikan transport adalah 11, 2, 4 dan 2 ms, semuanya selesai tanpa exception. Satu sampel melewati batas nominal Free 10 ms; ketahanan cold request dan beban nyata masih perlu dipantau. Lihat [hasil pengujian](docs/project-docs/development/testing.md#aktivasi-app-check-dan-verifikasi-live).
