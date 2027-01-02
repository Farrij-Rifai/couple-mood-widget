# Panduan testing release Couple Mood dengan dua HP

Panduan utama ini memakai **satu APK release yang sama pada HP A dan HP B**, komunikasi internet nyata, serta Firebase App Check **Play Integrity**. Tidak ada langkah pengambilan token debug atau pendaftaran UUID setiap HP. Konfigurasi Firebase dan Worker yang sudah ada dipertahankan.

## 1. File yang digunakan dan urutan singkat

| Item | Nilai |
| --- | --- |
| APK tunggal | [`app/build/outputs/apk/release/app-release.apk`](../app/build/outputs/apk/release/app-release.apk) |
| Nama aplikasi | Couple Mood |
| Package | `id.couplemood` |
| Versi | `1.1.6`, versionCode `8` |
| Build dan pemeriksaan | [`scripts/siapkan-rilis.command`](../scripts/siapkan-rilis.command) |
| Installer USB opsional | [`scripts/pasang-testing.command`](../scripts/pasang-testing.command) |
| App Check release | Play Integrity |
| Iklan pada APK saat ini | **ID AdMob produksi milikmu**; keamanan release/Play Integrity |

Urutan pekerjaan:

1. SHA-256 dan kebijakan sideload sudah didaftarkan melalui API; pemilik memeriksa pengaitan Play Integrity di bagian 3 jika belum selesai.
2. Pasang APK release yang sama pada dua HP.
3. Buka kedua aplikasi dengan internet aktif.
4. HP A membuat key pasangan; HP B menempel key dan menghubungkan.
5. Setelah keduanya Terhubung, izinkan notifikasi dan tambahkan widget.
6. Uji pengiriman dua arah, background, kuota dan iklan sesuai bagian 6–9.

Folder `build/testing` dan aplikasi `id.couplemood.demo` lama sudah dihentikan. Tidak perlu menyalin APK ke folder lain dalam repository. APK debug yang mungkin tersisa dalam keluaran build adalah artefak pengembangan, bukan APK panduan ini.

## 2. Identitas dan hasil audit konfigurasi

| Konfigurasi | Nilai yang digunakan |
| --- | --- |
| Firebase Project ID | `couple-mood-widget` |
| Firebase Project Number | `1069766752012` |
| Firebase Android App ID | `1:1069766752012:android:3da25eb36cff90cbacfb29` |
| Android package | `id.couplemood` |
| Worker | `couplemood-relay` |
| URL dasar | `https://couplemood-relay.muh-farrijrifai.workers.dev` |
| Pesan | `POST /v1/messages` |
| Health | `GET /health` |
| Secret Worker | `FIREBASE_SERVICE_ACCOUNT_JSON` |

Konfigurasi lokal `app/google-services.json` cocok dengan identitas tersebut. Gradle mengambil URL dari `gradle.properties`. Tidak ada perubahan arsitektur backend: data/pairing tetap lokal, Worker menjadi relay stateless, FCM HTTP v1 mengirim data ke instalasi tujuan.

Provider terpisah berdasarkan source set:

- `app/src/release/.../AppCheckProvider.kt`: **PlayIntegrityAppCheckProviderFactory**.
- `app/src/debug/.../AppCheckProvider.kt`: provider debug khusus pengembangan.
- Dependensi `firebase-appcheck-debug` hanya `debugImplementation`.
- Release menolak konfigurasi Firebase, relay HTTPS, atau signing yang belum lengkap. APK release tidak mengaktifkan mode demo.
- Manifest mematikan backup aplikasi dan cleartext HTTP; service penerima FCM tidak diekspor.

Bedakan identitas berikut:

| Identitas | Fungsi | Diisi pengguna? |
| --- | --- | --- |
| FID | Alamat/identitas instalasi Firebase untuk FCM SDK yang digunakan | Otomatis |
| Key `cm1.` | Undangan privat untuk pairing dua instalasi | Salin dari A ke B dalam aplikasi |
| SHA-256 sertifikat signing | Firebase mengenali sertifikat APK release | Pemilik mendaftarkan sekali di Console |
| Token App Check | Bukti attestation permintaan ke Worker | Dibuat SDK otomatis |
| UUID debug App Check | Fasilitas build debug | Tidak digunakan APK release ini |
| Service account JSON | Kredensial server FCM HTTP v1 | Hanya Cloudflare Secret |

Catatan UUID debug yang sudah kamu simpan tidak perlu diubah, disalin, atau dimasukkan ke APK untuk pengujian release ini.

## 3. Firebase App Check untuk APK manual

**Langkah ini dilakukan pemilik proyek, bukan masing-masing pengguna HP.** APK yang baru ditandatangani tidak otomatis mendaftarkan sertifikatnya ke Firebase. Pada 1 Januari 2027, konfigurasi jarak jauh berhasil diperiksa melalui API Firebase: sertifikat release ditambahkan tanpa menghapus sertifikat lama, kebijakan sideload disimpan, lalu keduanya dibaca ulang untuk verifikasi. Langkah Console di bawah menjadi referensi pemeriksaan/pemulihan; tidak perlu mengulang pendaftaran jika nilainya sudah sama.

### 3.1 Daftarkan sertifikat release yang benar

SHA-256 publik keystore release yang disiapkan pada 1 Januari 2027:

```text
A5:E1:37:F7:57:A2:03:BB:CB:E0:D5:A3:3B:5F:50:8F:C4:30:79:76:C6:A1:F3:20:7F:44:65:D9:3E:76:11:42
```

1. Buka [pengaturan proyek Firebase](https://console.firebase.google.com/project/couple-mood-widget/settings/general).
2. Pilih aplikasi Android dengan package **id.couplemood**; cocokkan App ID pada tabel bagian 2.
3. Pada bagian fingerprint sertifikat, tambahkan **SHA-256 di atas**, lalu simpan. Pertahankan fingerprint sah yang sudah ada.
4. Buka [App Check](https://console.firebase.google.com/project/couple-mood-widget/appcheck).
5. Pilih aplikasi Android yang sama, lalu periksa provider **Play Integrity** dan fingerprint release tersebut. Daftarkan/perbarui konfigurasi jika belum ada.
6. SHA-256 adalah data publik sertifikat. Jangan menempelkan password, isi keystore atau service account ke kolom fingerprint.

Verifikasi fingerprint lokal kapan saja tanpa mencetak password:

```sh
./scripts/siapkan-rilis.command --prepare-only
```

Perintah tersebut memakai kunci yang sama dan tidak membangkitkan kunci pengganti jika konfigurasi sudah ada. Jika nanti APK didistribusikan melalui Play App Signing, periksa juga **app signing certificate** dari Play Console; sertifikat yang menandatangani APK di HP bisa berbeda dari upload key lokal.

### 3.2 Pilih kebijakan distribusi luar Google Play

Play Integrity mendukung distribusi di luar Play. Namun kebijakan bawaan yang mewajibkan `PLAY_RECOGNIZED` akan menolak aplikasi yang belum dipublikasikan di Play. Menandatangani APK sebagai release saja tidak mengubah verdict ini.

Untuk **distribusi eksklusif di luar Google Play**, rekomendasi resmi Firebase adalah:

| Pengaturan lanjutan Play Integrity App Check | Nilai untuk APK manual |
| --- | --- |
| Require `PLAY_RECOGNIZED` | Tidak diwajibkan |
| Require `LICENSED` | Tidak diwajibkan |
| Minimum acceptable device integrity | **Device integrity** (`MEETS_DEVICE_INTEGRITY`) |

Konfigurasi tersebut sudah diterapkan melalui API: `appIntegrity.allowUnrecognizedVersion=true`, `deviceIntegrity.minDeviceRecognitionLevel=MEETS_DEVICE_INTEGRITY`, dan lisensi tidak diwajibkan. TTL token yang sudah ada (7 hari) dipertahankan. Buka konfigurasi Play Integrity aplikasi di App Check untuk memeriksa kesesuaiannya dengan saluran distribusi sebenarnya. **App Check dan validasi token Worker tetap aktif**; jangan mengubah relay agar menerima token kosong/tidak valid. Ini adalah kebijakan saluran sideload resmi, dengan pemeriksaan integritas perangkat tetap disyaratkan.

Apabila aplikasi ini juga sudah diterbitkan di Google Play, jangan mengubah kebijakan produksi secara sembarang. Cocokkan skenario distribusi dengan tabel resmi Firebase. Alternatif pengujian kebijakan Play sepenuhnya adalah memasang aplikasi melalui jalur testing Google Play yang sesuai, dengan sertifikat distribusi Play yang terdaftar.

Rujukan: [Play Integrity provider, termasuk tabel distribusi dan advanced settings](https://firebase.google.com/docs/app-check/android/play-integrity-provider).

### 3.3 Periksa pengaitan Play Integrity

Status pengaitan di Play Console belum dapat diverifikasi melalui API Firebase ini. Panduan Firebase mengarahkan pemilik ke **Google Play Console → aplikasi → App integrity → Play Integrity API → Link Cloud project**, lalu mengaitkan proyek Firebase yang sama, yaitu `couple-mood-widget`. Periksa pengaitan ini pada proyek yang sudah ada; jangan membuat proyek baru atau menambahkan layanan berbayar untuk menggantikannya.

Gunakan HP dengan Google Play services yang aktif/diperbarui, sertifikasi perangkat yang sesuai, serta tanggal/jam otomatis. Root, bootloader terbuka, ROM tertentu atau perangkat tanpa layanan Google dapat gagal memenuhi Device integrity. Jangan menurunkan persyaratan ke perangkat tidak tepercaya untuk memaksa kelulusan.

Setelah menyimpan konfigurasi, buka ulang aplikasi dengan internet aktif dan mulai pairing. Perubahan Console dapat membutuhkan waktu berlaku. Jika gagal, lihat kategori permintaan App Check dan error perangkat, bukan mencoba token debug. Keberhasilan attestation kedua HP tetap harus dibuktikan dengan pengujian nyata.

### 3.4 FCM dan Cloudflare yang sudah tersedia

Tidak perlu membuat ulang Worker atau mengunggah service account lagi jika konfigurasi yang ada benar. Periksa hanya jika ada kegagalan:

1. Firebase Cloud Messaging API untuk proyek tersebut aktif.
2. Worker menggunakan identitas proyek pada tabel bagian 2.
3. Secret bernama tepat **FIREBASE_SERVICE_ACCOUNT_JSON**, berisi kredensial server yang sudah disiapkan. Jangan mencetak nilainya untuk pemeriksaan.
4. Service account memiliki izin FCM yang diperlukan. Jangan memperluas IAM ke Owner/Editor hanya untuk mengatasi error tanpa diagnosis.
5. `/v1/messages` tetap memvalidasi ukuran/format request serta header App Check. Payload dan sesi pasangan diperiksa di perangkat; Worker v1 tidak menyimpan registry pasangan.

Pemeriksaan health tanpa kredensial:

```sh
curl --fail --show-error https://couplemood-relay.muh-farrijrifai.workers.dev/health
```

HTTP 200 health membuktikan endpoint hidup, belum membuktikan App Check, OAuth, FCM, atau penerimaan HP. Tidak ada deployment backend yang dilakukan hanya karena membangun APK release. Pengaturan prioritas FCM `high` pada sumber relay lokal berlaku di layanan setelah versi itu memang terdeploy.

## 4. Signing dan membuat ulang APK

### 4.1 Build satu perintah

Dari root repository, jalankan:

```sh
./scripts/siapkan-rilis.command
```

Script memeriksa signing, mencetak SHA-256 publik, lalu menjalankan `assembleRelease`, `lintRelease` dan `testDebugUnitTest`. Task unit test yang tersedia di konfigurasi AGP ini bernama debug; tes tersebut menguji domain bersama seperti pairing, antrean dan kuota. Kode provider dan resource release tetap dikompilasi melalui `assembleRelease`.

Hasil selalu berada di **app/build/outputs/apk/release/app-release.apk**. Tunggu build berhasil sebelum membagikan APK; file lama mungkin masih ada jika build baru gagal.

APK 1.1.6 yang disiapkan sekarang memakai **ID AdMob produksi** melalui perintah di bawah. Default script tanpa flag tetap menggunakan **unit iklan uji Google** dalam build release. Ini menjaga keamanan Play Integrity sekaligus menghindari interaksi pengujian dengan iklan produksi. Untuk distribusi sebenarnya, sesudah penyiapan AdMob selesai:

```sh
./scripts/siapkan-rilis.command --production-ads
```

Perintah itu memperbarui APK di lokasi sama. Jangan mengganti ke iklan produksi untuk sekadar menguji callback reward. Consent UMP tetap dijalankan pada keduanya.

### 4.2 Lokasi dan cadangan signing

Urutan pembacaan konfigurasi:

1. Environment `COUPLE_SIGNING_STORE_FILE`, `COUPLE_SIGNING_STORE_PASSWORD`, `COUPLE_SIGNING_KEY_ALIAS`, `COUPLE_SIGNING_KEY_PASSWORD`.
2. File eksternal `~/.config/couple-mood/signing.properties`, bila sudah tersedia.
3. File lokal `.local-signing/keystore.properties`.

Pada komputer ini signing baru disimpan di `.local-signing/couple-mood-release.p12` dan `.local-signing/keystore.properties`. Direktori memiliki izin 700, kedua file 600, dan diabaikan Git. Kunci tidak dimasukkan ke APK. Script tidak menimpa kunci yang sudah tersedia dan berhenti bila konfigurasi lama tidak lengkap atau keystore hilang.

**Cadangkan kedua file secara privat dan terenkripsi sebelum membersihkan workspace atau berpindah komputer.** Kehilangan kunci dapat membuat APK berikutnya tidak bisa memperbarui instalasi sekarang. `.gitignore` mencegah pelacakan Git, tetapi bukan pengganti backup/keamanan komputer. Jangan kirim folder signing, password atau service account bersama APK.

## 5. Memasang pada dua HP fisik

### 5.1 Persiapan

- Gunakan Android 8.0/API 26 atau lebih baru pada kedua HP.
- Sambungkan internet; disarankan coba Wi-Fi pada A dan data seluler pada B untuk membuktikan pengiriman melalui internet.
- Aktifkan tanggal dan jam otomatis.
- Pastikan Google Play services berfungsi dan perangkat memenuhi konfigurasi integritas bagian 3.
- Pakai **file APK yang sama** pada kedua HP.

### 5.2 Instalasi manual tanpa komputer

1. Transfer `app-release.apk` secara pribadi ke A dan B.
2. Pada masing-masing HP, buka file dan izinkan pemasangan dari aplikasi pengirim/file manager sesuai dialog Android.
3. Selesaikan pemasangan, buka **Couple Mood**, dan cocokkan versi **1.1.6** di pengaturan aplikasi.
4. Tidak perlu USB debugging, ADB, memasukkan FID, atau mendaftarkan token per perangkat.

### 5.3 Installer USB opsional

Jika memakai komputer dan dua kabel:

```sh
./scripts/pasang-testing.command HP_A_SERIAL
./scripts/pasang-testing.command HP_B_SERIAL
```

Serial perangkat dapat dilihat melalui `adb devices`. Installer tanpa argumen memilih satu perangkat siap secara otomatis; jika ada beberapa, meminta serial tujuan. Script hanya memasang APK release dengan `install -r`, tanpa mencopot aplikasi atau menggandakan file APK.

### 5.4 Jika sertifikat berbeda dari aplikasi lama

`INSTALL_FAILED_UPDATE_INCOMPATIBLE` atau pesan paket bertentangan biasanya berarti APK lama ditandatangani kunci lain, misalnya debug. Android tidak mengizinkan data aplikasi yang sama diambil alih sertifikat berbeda.

- Jika instalasi lama memang memakai keystore release milikmu yang masih ada, gunakan kembali kunci tersebut; jangan membuat kunci baru.
- Jika berpindah dari APK debug ke release baru ini, amankan informasi yang diperlukan terlebih dahulu. Aplikasi tidak menyediakan ekspor/pemulihan seluruh data.
- Mencopot aplikasi lama **menghapus data lokal, riwayat, pairing dan kuota instalasi itu**. Lakukan secara sadar jika datanya memang boleh hilang, lalu pasang release dan pairing ulang pada kedua HP.
- Installer tidak melakukan uninstall otomatis.
- Aplikasi **Couple Mood Demo** (`id.couplemood.demo`) lama adalah package berbeda. Pastikan widget dan aplikasi yang dibuka berasal dari **Couple Mood** (`id.couplemood`).

## 6. Pairing dan mood dua arah

### 6.1 HP A membuat undangan

1. Buka aplikasi A, tunggu status instalasi siap dan tombol **Buat key pasangan** aktif.
2. Ketuk **Buat key pasangan**, lalu **Salin key privat**.
3. Kirim key lengkap kepada pemilik HP B melalui saluran pribadi.
4. Biarkan kedua HP online. Undangan berlaku 24 jam; membuat key baru membatalkan undangan sebelumnya.

Key berbentuk `cm1.` yang cukup panjang adalah undangan aplikasi yang dipertahankan dari arsitektur sekarang, bukan UUID App Check. QR/short code server tidak ditambahkan pada pekerjaan persiapan release ini.

### 6.2 HP B menghubungkan

1. Di B, tempel key lengkap ke **Tempel key pasangan**.
2. Ketuk **Hubungkan pasangan**.
3. Tunggu konfirmasi otomatis dari A. Jika dibutuhkan, tombol **Coba lagi** tersedia setelah 30 detik.
4. Pastikan **kedua HP** menampilkan **Terhubung**. Tidak perlu mengetik identitas instalasi lewat ADB.
5. Pada dialog Android 13+, izinkan notifikasi di kedua HP. Periksa pula sakelar mood/reaction di pengaturan Couple Mood.
6. Tutup dan buka ulang aplikasi; keduanya harus tetap Terhubung tanpa pairing ulang.

Jika A terhubung tetapi B masih menunggu, periksa pengiriman konfirmasi dari A dan App Check A sebelum membuat undangan baru. Status berhasil diteruskan relay belum berarti pesan telah diterima/dibaca HP tujuan.

### 6.3 Pengiriman pertama dan balasan

1. Biarkan B terbuka pada tab Mood.
2. Di A pilih mood dan kirim catatan pendek yang mudah dikenali.
3. Catat waktu A mengirim; periksa riwayat A, kartu pasangan/riwayat B dan notifikasi B.
4. Balas dengan mood berbeda dari B ke A, lalu periksa penerimaan A.
5. Tambahkan/ganti/hapus reaction terhadap mood pasangan. Reaction tidak memakai kuota mood.
6. Buka ulang aplikasi untuk memeriksa penyimpanan mood, pairing dan riwayat.

Satu mood baru memakai satu kuota. **Kirim Ulang Status** membuat mood baru dan memakai kuota; tombol retry pada pesan gagal dengan ID yang sama tidak mengurangi kuota lagi. Periksa ID/waktu riwayat bila menguji retry agar tidak menganggap kiriman baru sebagai duplikat.

## 7. Kuota dua kali per 30 menit dan rewarded

Kuota dihitung **per instalasi/per pengirim** dan tersimpan lokal. Menerima mood tidak memakai kuota. Perhitungan mengikuti jam perangkat; ini bukan rate limiter global di Worker.

Contoh untuk A:

| Waktu/tindakan | Sisa | Harapan |
| --- | --- | --- |
| Sebelum kiriman pertama | 2 | Periode belum dimulai |
| 10.00 kirim mood pertama | 1 | Timer menuju 10.30 langsung berjalan |
| 10.10 kirim mood kedua | 0 | Timer tetap menuju 10.30 |
| 10.15 selesai menonton rewarded | 2 bonus | Satu hadiah +2 pada periode ini |
| Kirim dua mood bonus | 0 | Tidak bisa menumpuk hadiah kedua |
| 10.30 periode berakhir | 2 dasar | Bonus tersisa gugur; hadiah periode baru tersedia saat syarat terpenuhi |
| 10.35 kirim mood baru | 1 | Periode baru menuju 11.05 |

Langkah uji:

1. Setelah pairing, lihat kartu **Sisa kuota mood** sebelum mengirim.
2. Kirim satu mood; pastikan sisa 1 dan hitung mundur sudah bergerak. Tidak perlu menghabiskan kuota agar timer dimulai.
3. Tutup/buka aplikasi. Sisa dan akhir periode harus tetap sama.
4. Habiskan kiriman dasar kedua, lalu coba kirim lagi: harus dibatasi.
5. Pilih rewarded ketika tersedia dan selesaikan iklan: sisa bertambah tepat 2.
6. Setelah dua bonus dipakai, pastikan tidak ada hadiah kedua dalam periode sama.
7. Tunggu batas waktu sebenarnya untuk menguji reset; jangan ubah jam perangkat sebagai alur pengujian normal.
8. Ulangi pemeriksaan di B secara terpisah; jam mulai B mengikuti kiriman pertama B sendiri.

Uji iklan tambahan pada periode/perangkat terpisah jika kuota habis: iklan ditutup sebelum hadiah tidak memberi bonus; gagal muat tidak memberi bonus; callback hadiah yang sah hanya sekali. Jika iklan selesai setelah periode asal berakhir, hadiah periode lama tidak dibawa ke periode baru. Ketersediaan iklan bergantung koneksi, SDK, consent dan respons layanan.

## 8. Widget, notifikasi dan background

Lakukan bergantian dengan A sebagai pengirim/B sebagai penerima, lalu balik perannya. Hemat kuota: gunakan dua mood dasar dan dua bonus untuk skenario berbeda atau lanjut pada periode berikutnya. Reaction dapat dipakai untuk menguji notifikasi tambahan.

| Kondisi penerima | Tindakan | Pemeriksaan |
| --- | --- | --- |
| Aplikasi terbuka | Pasangan kirim mood pertama | Kartu, riwayat, notifikasi dan widget berubah |
| Di layar utama | Pasangan kirim mood kedua | Notifikasi dan widget berubah tanpa membuka aplikasi |
| Layar terkunci | Kirim mood bonus | Catat keterlambatan dan isi notifikasi sesuai pengaturan privasi Android |
| Koneksi terputus lalu pulih | Kirim satu mood, pulihkan internet | Antrean/penerimaan pulih; riwayat tidak berlipat akibat retry |
| Setelah reboot dan unlock | Tunggu internet, kirim pada periode tersedia | Pairing tersimpan, notifikasi/widget kembali berfungsi |

Tambahkan widget dari pemilih widget Android: coba kedua ukuran, beberapa instance, wallpaper terang dan gelap. Latar tetap hitam dengan opacity sekitar 80%. Teks mood/catatan harus terbaca dan mood terbaru konsisten dengan aplikasi. Catat waktu kirim, waktu notifikasi, waktu widget berubah dan waktu membuka aplikasi jika pembaruan baru terjadi sesudah dibuka.

Periksa pada masing-masing HP:

1. **Pengaturan Android → Aplikasi → Couple Mood → Notifikasi**: izinkan notifikasi dan channel mood/reaction yang ingin diuji.
2. **Pengaturan Couple Mood**: sakelar notifikasi mood dan reaction aktif.
3. **Baterai aplikasi**: izinkan aktivitas background sesuai menu Android/OEM. Pengaturan aplikasi menyediakan tautan ke pengaturan sistem.
4. Pada OEM tertentu, periksa auto-start, pembatasan data background dan mode hemat daya. Nama menu berbeda tiap merek.
5. Awali uji dengan konfigurasi normal, lalu bandingkan dengan pembatasan baterai dilonggarkan agar hasilnya jelas.

Aplikasi menggunakan FCM, WorkManager, izin notifikasi, jaringan dan penerimaan boot; tidak memerlukan service foreground terus-menerus, exact alarm atau permintaan pengecualian baterai otomatis. Prioritas tinggi FCM membantu pesan yang terlihat pengguna, tetapi Android/FCM/OEM tetap menentukan jadwal. Swipe dari recent apps dan **Force stop** adalah kondisi berbeda. Setelah force-stop, buka aplikasi lagi sebelum menguji penerimaan normal. Tidak ada janji penerimaan instan pada semua kondisi Android.

## 9. Troubleshooting

| Gejala | Periksa |
| --- | --- |
| Tombol Buat key belum aktif | Perbarui ke 1.1.2 (4), lihat status pendaftaran di kartu pairing. Jika gagal, periksa internet/Google Play services lalu ketuk **Coba daftarkan perangkat lagi**. Versi sebelumnya kehilangan flag FCM FID pada manifest. |
| Pairing menunggu | Kedua HP online, key lengkap/belum kedaluwarsa, App Check kedua pengirim, retry setelah 30 detik |
| App Check gagal/HTTP 403 | SHA-256 cocok dengan APK, provider Play Integrity, pengaitan proyek dan kebijakan sideload bagian 3; jangan pakai token debug |
| APK release terpasang tetapi request ditolak | Instalasi berhasil tidak membuktikan Play Integrity berhasil; lihat metrik App Check/error aman |
| HTTP 410 | FCM menolak alamat instalasi tujuan; periksa instalasi ulang/pairing lama |
| HTTP 429 atau 5xx/timeout | Tunggu retry/backoff, periksa health dan kategori error relay; jangan menekan kirim berkali-kali |
| Notifikasi hilang tetapi mood masuk | Izin sistem, channel, sakelar aplikasi, DND dan pengaturan privasi layar kunci |
| Widget baru berubah saat aplikasi dibuka | Bandingkan waktu FCM masuk, pembatasan background dan widget yang dipasang dari package benar |
| Kuota/timer tidak terlihat | Pastikan versi 1.1.2 package id.couplemood dan sudah Terhubung; jangan membuka aplikasi demo lama |
| Iklan tidak tersedia | Internet, consent UMP, unit iklan uji dan error SDK; identitas App Check bukan ID test device AdMob |
| Pembaruan APK ditolak | Signing berbeda; baca bagian 5.4 sebelum menghapus aplikasi/data |

Untuk diagnosis, bagikan kategori error, status HTTP, versi APK/Android dan waktu kejadian. Jangan menyertakan key pairing, token App Check, service account, keystore, password, payload privat atau isi mood pribadi. Health 200 dan tes unit lulus tidak cukup untuk menyimpulkan delivery sukses.

## 10. Lembar hasil dua HP

```text
Tanggal:
Versi APK: 1.1.6 (8)
Lokasi APK: app/build/outputs/apk/release/app-release.apk
SHA-256 sertifikat sesuai panduan: ya/tidak
SHA-256 file APK (opsional):
Firebase fingerprint dan kebijakan sideload diperiksa: ya/tidak

HP A: merek/model, Android, jaringan, izin notifikasi, mode baterai
HP B: merek/model, Android, jaringan, izin notifikasi, mode baterai
Pairing A/B Terhubung:
Restart aplikasi tetap Terhubung:
A → B: waktu kirim / notifikasi / widget / tampil aplikasi
B → A: waktu kirim / notifikasi / widget / tampil aplikasi
Timer dimulai setelah kiriman pertama A/B:
Batas 2 dasar dan satu reward +2 A/B:
Reset 30 menit / sisa bonus tidak ditumpuk:
Reaction dan riwayat:
Background / layar terkunci / jaringan pulih / reboot:
Error yang masih ada (tanpa rahasia):
```

SHA-256 release serta kebijakan App Check jarak jauh sudah terverifikasi melalui API. Bagian yang **belum terbukti**: pengaitan Play Console, attestation Play Integrity pada kedua HP, pairing/delivery FCM internet nyata, efektivitas notifikasi/widget dalam Doze dan pembatasan OEM, callback iklan nyata, serta kompatibilitas seluruh versi Android. Hasil build dan pemeriksaan artefak dicatat di [dokumen pengujian](project-docs/development/testing.md).

Rujukan: [Firebase Play Integrity](https://firebase.google.com/docs/app-check/android/play-integrity-provider), [verifikasi App Check pada backend khusus](https://firebase.google.com/docs/app-check/custom-resource-backend), [FCM Android](https://firebase.google.com/docs/cloud-messaging/android/client), [signing Android](https://developer.android.com/studio/publish/app-signing).

## 11. Hasil pemeriksaan ulang versi 1.1.1 (3)

APK di bagian 1 sudah diperbarui dengan perbaikan hasil pemeriksaan berikut. Gunakan APK terbaru yang sama pada A dan B. Jika keduanya sudah memakai release 1.1.0 dari keystore yang sama, pembaruan ini dapat dipasang tanpa mencopot aplikasi; data lokal dan pairing dipertahankan.

| Bagian | Status pemeriksaan kode/otomatis | Pemeriksaan dua HP yang masih diperlukan |
| --- | --- | --- |
| Identitas dan pairing | FID otomatis, key privat, retry/persistensi; pesan sebelum konfirmasi sekarang ditahan sementara lalu diproses setelah konfirmasi valid | Pairing internet nyata dan attestation kedua HP |
| Mood/reaction/riwayat | Katalog, catatan, sesi, deduplikasi, urutan pesan dan retensi diuji | Tampilan dan interaksi nyata |
| Kuota | 2 dasar/jam, timer setelah kiriman pertama, satu reward +2, tidak ditumpuk, restart/retry diuji | Hitung mundur dan reset pada HP |
| Iklan | UMP dan callback earned reward dipertahankan; APK memakai unit uji | Selesai, ditutup, gagal muat dan rotasi saat iklan |
| Notifikasi | Izin/channel/sakelar tetap tersedia; pesan mood lama tidak mengganti kabar terbaru | Izin Android, DND, lockscreen dan background |
| Widget | Hitam alpha 0,86, dua ukuran, StateFlow dan WorkManager; render tidak menahan antrean kirim | Launcher, beberapa widget, wallpaper dan Doze |
| Background | FCM dan pekerjaan retry/boot dipertahankan; tanpa service terus-menerus | Pembatasan OEM, jaringan pulih, reboot dan force-stop |
| Release | Signature/sertifikat sama, non-debuggable, Play Integrity, tanpa Debug Provider/berkas kredensial dalam APK | Verdict Play Integrity perangkat dan pengaitan Play Console |
| Worker aktif | 21 tes relay lokal lulus; kontrak v1 dipertahankan | Versi deployment/prioritas FCM aktif belum dapat dicocokkan karena sesi Cloudflare tidak terautentikasi |

Total **52 tes otomatis lulus** (31 domain + 21 relay), build release serta lint tanpa error. Hasil tersebut tidak membuktikan aplikasi bebas seluruh bug atau menggantikan pengujian dua HP. Log dan rincian regresi ada di [catatan pengujian](project-docs/development/testing.md#pemeriksaan-ulang-dan-perbaikan-111-3--1-januari-2027).

Tambahkan skenario pairing berikut: segera setelah HP A menampilkan Terhubung, kirim mood pertama sebelum HP B selesai memperbarui status. Setelah B Terhubung, mood tersebut harus muncul sekali di riwayat/widget. Urutan kedatangan FCM tidak bisa dipaksa lewat UI biasa; tes domain sudah memeriksa urutan terbalik dan restart pada kondisi ini.


## 12. Perbaikan tombol Buat key — versi 1.1.2 (4)

Versi sebelumnya memanggil FCM `register()` tetapi belum memasang metadata `firebase_messaging_installation_id_enabled=true`. SDK menolak API tersebut saat flag tidak aktif. Callback `onRegistered()` tidak mengisi FID lokal, sehingga syarat tombol `state.ready` tetap false. Ini bug konfigurasi aplikasi; tidak perlu menambah token debug atau membuat ulang backend.

APK 1.1.2 menambahkan flag FID, menangani hasil/gagal pendaftaran, batas tunggu 45 detik untuk status UI, dan tombol **Coba daftarkan perangkat lagi**. Pendaftaran tetap memakai Firebase/FCM asli. Jika percobaan gagal karena koneksi atau layanan Google, alasan umum ditampilkan di kartu pairing; pengguna dapat mencoba kembali. Tombol Buat key tetap menunggu FID hasil pendaftaran yang sah.

Pasang pembaruan APK pada A dan B tanpa uninstall karena keystore release tidak berubah. Buka dengan internet dan Google Play services aktif, tunggu status pendaftaran selesai, lalu buat key. Jika tetap gagal, catat teks status pendaftaran yang tampil. Keberhasilan pendaftaran FCM berbeda dari kelulusan App Check yang baru diperlukan saat pengiriman ke relay; Play Integrity tetap aktif.

Rujukan API: [FirebaseMessaging.register() dan flag FID](https://firebase.google.com/docs/reference/android/com/google/firebase/messaging/FirebaseMessaging#register()), [penyiapan klien FCM](https://firebase.google.com/docs/cloud-messaging/android/client).


## 13. AdMob produksi aktif — versi 1.1.3 (5)

APK pada lokasi tunggal bagian 1 sekarang memakai ID dari catatan AdMob milikmu:

| Konfigurasi | Nilai |
| --- | --- |
| AdMob App ID di manifest | `ca-app-pub-3575766394070384~9587622387` |
| Banner pada Riwayat | `ca-app-pub-3575766394070384/6781495649` |
| Rewarded video | `ca-app-pub-3575766394070384/7180950892` |

Native tidak diaktifkan karena belum ada penempatan native dalam desain sekarang. ID iklan bersifat konfigurasi publik, berbeda dari token debug Firebase atau kredensial server.

### Pasang dan lihat penempatan iklan

1. Perbarui kedua HP memakai `app/build/outputs/apk/release/app-release.apk` versi **1.1.6 (8)**, tanpa uninstall. Signing sama dengan release sebelumnya.
2. Buka aplikasi dengan internet aktif. Jika UMP perlu menampilkan persetujuan privasi, selesaikan sesuai pilihanmu. Aplikasi hanya meminta iklan jika `canRequestAds()` mengizinkan.
3. Buka tab **Riwayat** dan gulir ke bagian bawah untuk banner. Banner tidak dipasang pada layar pairing atau tab Mood.
4. Untuk rewarded, kirim dua mood dasar sampai kuota habis, lalu tekan **Tonton iklan · +2 kiriman**. Iklan ini tidak muncul otomatis saat aplikasi dibuka.
5. Selesaikan rewarded untuk memperoleh tambahan dua kiriman. Menutup iklan lebih awal atau gagal memuat tidak memberi tambahan. Batas satu hadiah per periode tetap berlaku.
6. Jika gagal, catat jenis iklan, teks dan kode yang tampil. Banner menyediakan **Coba muat iklan lagi**; kegagalan consent menyediakan **Coba siapkan iklan lagi**. Tidak perlu mengubah Firebase atau Worker untuk mengatasi penayangan AdMob.

Kode gagal muat dari domain Google Ads yang umum:

| Kode | Arti umum / langkah |
| --- | --- |
| 1 | Permintaan/konfigurasi ditolak; cocokkan App ID, Ad Unit ID, jenis unit dan aplikasi di AdMob |
| 2 | Gangguan jaringan; periksa internet, VPN, Private DNS atau pemblokir iklan yang kamu gunakan |
| 3 | No fill: belum ada iklan yang dapat ditayangkan; bukan bukti ID salah |
| Lainnya | Catat kode dan pesan SDK untuk diagnosis lebih lanjut |

Jika iklan tetap gagal, buka **Pengaturan → Diagnosis iklan → Salin diagnosis iklan** setelah mencoba banner atau rewarded. Kirim teks diagnosis tersebut untuk memeriksa format, unit, pesan asli SDK dan Response ID. Diagnosis berada di memori proses dan kegagalan tiap format dihapus saat format itu berhasil dimuat. Jika komputer tersedia, gunakan Logcat dengan tag `CoupleMoodAds`. Log ini mencatat domain/kode/pesan error SDK iklan atau consent; jangan ikut membagikan log FCM atau informasi pairing pribadi. Kode error consent dan kode error iklan berasal dari API berbeda; jangan menafsirkannya sebagai kategori yang sama.

### Pengaturan dashboard yang perlu dipastikan pemilik

Status dashboard **belum diverifikasi** pada sesi ini. Jangan membuat ulang aplikasi/unit yang sudah benar. Periksa aplikasi `id.couplemood` di akun pemilik ID di atas:

1. **Apps → Couple Mood → App settings**: AdMob App ID sesuai tabel dan aplikasi Android yang benar.
2. **Ad units**: unit banner berjenis Banner dan unit rewarded berjenis Rewarded, dengan ID yang sama seperti tabel. Unit baru bisa memerlukan waktu tersedia; panduan Google menyarankan menunggu hingga sekitar satu jam untuk kasus publisher data belum ditemukan.
3. **App readiness / All apps**: lihat status siap, sedang ditinjau, membutuhkan tindakan atau tidak disetujui. Lengkapi tindakan yang ditampilkan AdMob. APK sideload yang terpasang tidak otomatis membuat aplikasi lolos review AdMob.
4. Untuk app readiness review, Google mensyaratkan aplikasi dipublikasikan serta ditautkan ke listing pada store yang didukung. Jika aplikasi masih unpublished, periksa ketentuan dan status penayangan yang diberikan dashboard; jangan menganggap ID produksi menjamin adanya iklan.
5. **Privacy & messaging**: periksa konfigurasi pesan untuk aplikasi dan wilayah pengguna sesuai kebutuhan. Kode sudah menjalankan UMP dan menyediakan **Pilihan privasi iklan** saat diwajibkan; kode tidak memaksa persetujuan atau mengabaikan kegagalannya.
6. **Policy center**, status akun, verifikasi aplikasi/app-ads.txt atau permintaan lain yang muncul: selesaikan sesuai petunjuk dashboard. Jangan mengubah batas/kebijakan hanya untuk memaksa pengisian iklan.

Untuk pengujian berulang dengan ID produksi, daftarkan HP sebagai **test device** melalui AdMob sesuai dokumentasi. Jangan menekan iklan produksi untuk mencoba klik. Ini terpisah dari Debug App Check dan tidak mengubah keamanan Firebase. Jika hanya ingin menguji callback iklan tanpa bergantung pada kesiapan produksi, bangun dengan unit Google uji:

```sh
./scripts/siapkan-rilis.command
```

Untuk membangun kembali APK produksi yang tersedia sekarang:

```sh
./scripts/siapkan-rilis.command --production-ads
```

Keduanya memperbarui lokasi APK yang sama, sehingga selalu periksa mode iklan pada output build sebelum membagikan file.

Rujukan resmi: [UMP dan canRequestAds](https://developers.google.com/admob/android/privacy), [rewarded Android](https://developers.google.com/admob/android/rewarded), [diagnosis kegagalan muat](https://developers.google.com/admob/android/ad-load-errors), [app readiness](https://support.google.com/admob/answer/10564477?hl=en), [masalah onboarding/unit baru](https://support.google.com/admob/answer/9905175?hl=en), dan [test devices](https://developers.google.com/admob/android/test-ads).


## 14. Perubahan 1.1.4 (6): 30 menit, widget, dan regresi iklan

**Aturan aktif:** dua mood dasar per **30 menit sejak kiriman pertama**. Saat kuota habis, satu rewarded ad boleh memberi dua mood tambahan. Maksimal empat mood dalam satu periode, tanpa penumpukan. Kiriman kedua, retry, atau iklan tidak memulai ulang hitung mundur. Sisa bonus berakhir bersama periode. Catatan bagian 11–13 merekam versi terdahulu; durasi yang berlaku sekarang adalah 30 menit.

Update dapat dipasang tanpa uninstall. Jika APK lama masih menyimpan deadline 60 menit, aplikasi mempertahankan waktu kiriman pertama lalu menghitung deadline baru menjadi 30 menit. Contoh: mood pertama 10.00, deadline lama 11.00; setelah update deadline menjadi 10.30. Jika sekarang sudah lewat 10.30, kuota dasar langsung pulih. Jumlah bonus dan status hadiah tetap dijaga sampai batas periode baru; migrasi tidak memberi hadiah tambahan. Pairing dan riwayat tidak dihapus.

Widget menggunakan hitam dengan opacity **80%** (sebelumnya 86%). Teks/emoji tetap terang. Tambahkan kedua ukuran widget, uji wallpaper terang/gelap dan beberapa widget sekaligus. Pembaruan visual launcher masih perlu diperiksa pada HP.

Pengujian otomatis iklan menggunakan controller yang sama dengan aplikasi dan pengganti SDK khusus tes; APK tetap menggunakan Google Mobile Ads/UMP asli. Skenario mencakup:

- Consent berhasil/gagal, cached consent saat koneksi gagal, penolakan akses iklan, pembatalan Activity serta perubahan pilihan privasi.
- Permintaan rewarded ganda dicegah, hasil muat hanya ditampilkan sekali, gagal muat dapat dicoba kembali.
- Gagal tampil atau ditutup tanpa earned reward tidak memberi kuota. Callback earned reward duplikat hanya diproses sekali.
- Jika periode berakhir atau consent berubah selama pemuatan, iklan tidak ditampilkan. Hadiah dari periode lama tidak menambah kuota periode baru.
- Callback dismissal lama tidak mengubah status pemuatan iklan baru. SDK mediasi yang mengirim earned sesudah dismissal tetap didukung.

**Batas verifikasi:** uji controller dan build tidak membuktikan iklan AdMob dari internet benar-benar dimuat/tampil. Satu HP dengan Google Play services dan test ads/test device masih diperlukan untuk membuktikan banner, fullscreen rewarded, consent dan callback SDK secara nyata. Jangan mencoba klik iklan produksi sebagai pengujian. Ikuti penempatan dan langkah diagnosis di bagian 13.

Build 1.1.4 mempertahankan ID rewarded produksi `ca-app-pub-3575766394070384/7180950892`. File catatan sekarang juga memuat entri `.../6182019401`; pilihan pengganti sudah ditanyakan dan belum diterapkan pada APK ini. File catatan milikmu tidak diubah.

Hasil otomatis versi ini: **73 tes lulus**, build release dan lint tanpa error. Tidak ada HP terhubung selama verifikasi, sehingga penayangan iklan jaringan dan penampilan widget pada launcher tetap perlu diuji. Pasang pembaruan tanpa uninstall, periksa versi **1.1.4**, lalu uji reset tepat 30 menit, dua ukuran widget, banner di Riwayat dan rewarded setelah kuota dasar habis. Coba tutup iklan uji sebelum earned dan selesaikan iklan uji berikutnya; hanya yang memperoleh earned reward boleh menambah kuota.


## 15. Diagnosis no fill — 1.1.5 (7)

Kode 3 dari domain Google Mobile Ads saat **load** berarti permintaan berhasil tetapi tidak ada inventori iklan yang dikembalikan ([definisi SDK Google](https://developers.google.com/android/reference/com/google/android/gms/ads/AdRequest#ERROR_CODE_NO_FILL)). Kode numerik dari provider lain atau saat **show** mempunyai arti berbeda. Jangan menyimpulkan bahwa mengganti unit, Firebase atau sertifikat akan mengatasi no fill.

Versi ini mengganti banner 320×50 tetap menjadi large anchored adaptive banner sesuai lebar ruang yang tersedia, dengan tinggi dari SDK dan pembaruan ukuran saat orientasi berubah. Pola ukuran mengikuti [panduan banner Google](https://developers.google.com/admob/android/banner/anchored-adaptive). Ini memperbaiki pemilihan ukuran, bukan jaminan fill rate.

Menu **Pengaturan → Diagnosis iklan** menunjukkan mode ID produksi/unit uji dan kegagalan per format. Tombol salin menyertakan versi aplikasi/SDK, status izin request consent, unit yang benar-benar dipakai, domain/kode/pesan SDK, Response ID dan error adapter bila tersedia. Kredensial adapter, response extras, data mood dan key pairing tidak disertakan. Banner dan rewarded sama-sama melaporkan kegagalan; keberhasilan satu format tidak menghapus kegagalan format lainnya.

Bila tetap no fill, periksa **All apps → status aplikasi**, kaitan listing store, verifikasi aplikasi/app-ads.txt serta **Policy center** di akun pemilik. Google mensyaratkan listing pada store yang didukung dan konfigurasi tautan yang sesuai untuk review kesiapan aplikasi ([panduan app readiness](https://support.google.com/admob/answer/10564477?hl=en)). Status dashboard belum diperiksa pada sesi ini. Unit produksi tetap mengikuti tabel bagian 13, termasuk rewarded `.../7180950892`; tidak ada pergantian diam-diam ke unit lain atau iklan uji.

Gunakan perintah build tanpa `--production-ads` hanya bila sengaja ingin memeriksa integrasi dengan unit Google uji; perintah itu menimpa APK tunggal pada path yang sama. Bangun kembali dengan `--production-ads` untuk mengembalikan artefak produksi. Instal sebagai update tanpa uninstall agar pairing dan riwayat tetap tersimpan.


## 16. Proses pairing dan tombol widget — 1.1.6 (8)

Setelah menempel key dan menekan **Hubungkan pasangan**, aplikasi langsung menampilkan loading **Memeriksa key dan menyiapkan koneksi…**. Tahap berikutnya membedakan permintaan yang masih diantrekan/dikirim dan permintaan yang sudah diterima relay tetapi menunggu konfirmasi otomatis HP pembuat key. Tombol dan isian dikunci agar permintaan tidak tertimpa. Key tidak valid menampilkan error di kartu pairing, bukan loading tanpa akhir.

Setelah 30 detik belum ada konfirmasi, spinner berhenti dan tersedia **Coba lagi** atau **Batalkan pairing**. Ini status tertunda, bukan bukti pasangan menolak: konfirmasi terlambat tetap diterima selama belum dibatalkan. Retry memakai permintaan yang sama dan memulai ulang tunggu 30 detik. Kegagalan kirim permanen dan key sudah dipakai ditampilkan secara terpisah. Tahap antre/menunggu/gagal bersumber dari snapshot lokal, sehingga kembali terlihat setelah aplikasi dibuka ulang. Setelah berhasil, kartu mood pasangan dengan status **Terhubung** menggantikan kartu pairing.

Buka **Pengaturan → Tambahkan Widget**, pilih **Persegi · 2×2** atau **Memanjang · 4×1**, lalu konfirmasikan dialog Android/launcher. Izin pemasangan berada di launcher; respons API hanya berarti permintaan diterima, bukan widget sudah dipasang. Menutup dialog tanpa konfirmasi tidak dianggap berhasil. Pada launcher yang tidak mendukung, aplikasi menampilkan cara tekan lama layar utama → Widget → Couple Mood. Tombol ini dapat dipakai sebelum pairing; widget menampilkan ajakan menghubungkan pasangan.

Uji perangkat yang diperlukan: key salah, pairing online, offline/timeout, retry, pembatalan dan hasil terlambat; rotasi/restart saat menunggu; pilih kedua ukuran widget; batalkan dialog pemilih maupun dialog launcher; coba launcher tanpa dukungan pin.
