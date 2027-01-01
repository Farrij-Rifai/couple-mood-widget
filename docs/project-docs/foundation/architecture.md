# Arsitektur

## Description

Arsitektur Android dengan penyimpanan lokal dan relay stateless.

## Important

Desain MVP memakai FCM langsung per instalasi dan pesan privat dengan Google Tink. Implementasi produksi, tinjauan protokol dan pengujian perangkat masih diperlukan.

## Table of Contents

- [Scope](#scope)
- [Goals](#goals)
- [Non Goals](#non-goals)
- [Komponen](#komponen)
- [Kompatibilitas Android](#kompatibilitas-android)
- [Aturan pairing](#aturan-pairing)
- [Pengiriman dan pemulihan](#pengiriman-dan-pemulihan)
- [Stack dan sesi produksi](#stack-dan-sesi-produksi)
- [Eksperimen pairing](#eksperimen-pairing)

## Scope

Batas komponen, pairing, privasi, dan pengiriman mood.

## Goals

Pairing eksklusif dan transport asinkron tanpa database server.

## Non Goals

Tidak ada penyimpanan akun, anggota, kunci pairing, isi kiriman, atau riwayat pada relay.

## Komponen

- Aplikasi Android mengelola undangan, penyimpanan lokal, widget, dan iklan.
- Relay HTTPS meneruskan pesan ke FCM dengan kredensial server. Jangan simpan isi permintaan atau rahasia dalam log.
- FCM dapat menahan pesan sementara sesuai masa berlaku. Doze dan kondisi jaringan bisa menunda pembaruan.

## Kompatibilitas Android

Target MVP Android 8.0 hingga Android 17 (API 26–37), tanpa maxSdkVersion. Tetapkan minSdk 26 untuk memakai [kanal notifikasi](https://developer.android.com/develop/ui/views/notifications/channels) mood dan reaction pada seluruh versi. Ini sesuai dengan prototipe. [AdMob](https://developers.google.com/admob/android/quick-start) dan [FCM](https://firebase.google.com/docs/cloud-messaging/android/client) mendukung batas ini. Untuk FCM gunakan perangkat dengan Google Play services yang kompatibel atau emulator Google APIs.

Rencana produksi mengikuti [SDK Android 17](https://developer.android.com/about/versions/17/setup-sdk) dengan compileSdk dan targetSdk 37. Mulai API 33, minta [izin notifikasi](https://developer.android.com/develop/ui/views/notifications/notification-permission). Pisahkan pemrosesan data dan pembaruan widget dari izin menampilkan notifikasi. Prototipe LAN masih menargetkan API 34 dan dikompilasi dengan SDK 35. Rentang dukungan perlu dibuktikan lewat pengujian.

## Aturan pairing

1. A membuat key undangan acak. B menempelkannya untuk mengirim permintaan.
2. A menyimpan identitas perangkat pemenang secara atomik sebelum mengirim konfirmasi. Urutan dihitung dari permintaan valid pertama yang tercatat di A.
3. Permintaan ulang dari pemenang dapat memperoleh konfirmasi ulang. Pencatatan bertahan setelah aplikasi atau perangkat dimulai ulang. Permintaan perangkat lain tidak membuat sesi.
4. Saat A belum bisa memproses permintaan, B tetap menunggu. B baru dianggap terhubung setelah konfirmasi otomatis.
5. Key undangan berbeda dari kredensial sesi privat. Sesi terikat pada A dan perangkat pemenang. Mengetahui key undangan atau alamat FCM tidak memberi akses isi sesi atau hak mengirim sebagai pasangan. Gunakan library atau protokol yang sudah teruji.
6. Relay tidak menyimpan daftar pasangan. Eksklusivitas berada pada akses sesi. Key bocor sebelum dipakai dapat diklaim orang lain. A bisa membatalkan undangan dan membuat key baru.
7. Terapkan [batas pairing MVP-01](prd.md#aturan-interaksi). Periksa masa berlaku saat mencatat pemenang pertama. Kedaluwarsa undangan tidak membatalkan pasangan atau konfirmasi ulang pemenang. Jika pengaju membatalkan setelah A mencatat pemenang, A dapat memutus manual.

## Pengiriman dan pemulihan

Saat putus, siapkan pemberitahuan sesi lama sebelum membuang kredensial. Putus lokal segera tanpa menunggu jaringan. Bila pemberitahuan sampai dan sesi masih cocok, putus otomatis di penerima. Jika penerima offline, FCM dapat meneruskan selama TTL 24 jam. Bila pengirim offline atau pesan tidak sampai, pasangan bisa memutus manual. Jangan mengaktifkan kembali antrean lama.

Mood/reaction memakai prioritas FCM tinggi untuk notifikasi pengguna; pesan kontrol tetap normal. Callback FCM menyimpan pesan dan menampilkan notifikasi, lalu menjadwalkan pembaruan Glance lewat WorkManager. Widget mengamati StateFlow agar sesi Glance aktif tidak mempertahankan snapshot lama. Pekerjaan kirim dan pembaruan dari FCM prioritas tinggi meminta expedited work pada API 31+ dengan fallback biasa saat kuota habis. API lama memakai pekerjaan biasa tanpa layanan foreground tambahan. Izin boot memulihkan penjadwalan; izin wake lock disediakan manifest gabungan SDK. Tidak ditambahkan exact alarm, layanan permanen atau permintaan pengecualian baterai langsung. Pengguna dapat membuka pengaturan baterai sistem bila perlu. Lihat [prioritas FCM](https://firebase.google.com/docs/cloud-messaging/android/message-priority) dan [Doze](https://developer.android.com/training/monitoring-device-state/doze-standby).

Simpan semua kiriman offline. Kiriman ulang mempertahankan ID yang sama. Kiriman lama yang valid dapat masuk riwayat tanpa menimpa widget yang sudah lebih baru. Setelah putus pairing, abaikan sesi lama dan bersihkan widget serta antrean lokal. Salinan yang telah diterima HP lain masih mungkin tersimpan. Ganti HP dan instal ulang memerlukan key baru. Pasangan dapat memakai **Kirim Ulang Status** untuk mengisi widget kembali.

## Stack dan sesi produksi

- **Android.** Kotlin, Gradle Kotlin DSL, Jetpack Compose dan Material 3 untuk layar, Glance untuk widget, Room untuk data transaksional, DataStore untuk preferensi, WorkManager untuk pengiriman ulang. Gunakan Firebase Messaging dan Google Mobile Ads untuk banner riwayat.
- **Relay.** TypeScript pada Cloudflare Workers Free dengan Firebase Spark. Gunakan Fetch API untuk FCM HTTP v1, OAuth service account dari Cloudflare Secret dan JOSE/Web Crypto untuk verifikasi Firebase App Check. Play Integrity dipakai pada produksi; build debug memakai debug provider. Batasi ukuran dan laju permintaan. Jangan catat alamat tujuan, isi, key atau token. Relay tanpa database, antrean, atau daftar pasangan.
- **Transport.** Gunakan [Firebase Installation ID (FID)](https://firebase.google.com/docs/cloud-messaging/migrate/tokens-to-fids) tujuan tunggal melalui FCM. Gunakan firebase-messaging 25.1.2 atau lebih baru yang kompatibel. Tunggu callback registrasi sebelum menawarkan pairing. Alamat hanya untuk routing. Kirim data terenkripsi tanpa notifikasi otomatis. Aplikasi memvalidasi pesan sebelum memperbarui Room, widget dan notifikasi lokal.
- **Pustaka.** [Tink Android](https://developers.google.com/tink/setup/java) dengan [HPKE](https://developers.google.com/tink/hybrid) X25519, HKDF-SHA256 dan AES-256-GCM untuk kerahasiaan per pesan, serta [ECDSA P-256](https://developers.google.com/tink/digital-signature) untuk tanda tangan. Buat pasangan kunci terpisah untuk tiap fungsi dan undangan baru. Lindungi keyset privat lokal dengan Android Keystore. Jangan memakai ulang kode kriptografi prototipe.

### Alur sesi v1

1. A membagikan undangan privat berisi versi, ID acak, rahasia sekali pakai, batas waktu, FID A dan kedua kunci publik A. Anggap saluran berbagi undangan sebagai dasar kepercayaan. Jangan tampilkan rahasia dalam log atau notifikasi.
2. B membuat identitas baru. Permintaan memuat ID undangan, rahasia, ID permintaan tetap, FID B dan kedua kunci publik B. B menandatangani lalu mengenkripsi ke A. A memeriksa bukti kepemilikan kunci, undangan dan masa berlaku. Simpan pemenang, ID sesi acak dan ikatan kedua identitas dalam satu transaksi sebelum menjawab.
3. A menandatangani hasil dan mengenkripsi ke pemohon. Ikat hasil ke undangan, ID permintaan dan identitas pemohon. Hanya pemenang memperoleh ID sesi. B memeriksa identitas A dari undangan dan permintaan yang masih aktif sebelum menyimpan sesi. Untuk percobaan ulang yang sama, A mengirim kembali hasil yang tersimpan meski undangan sudah kedaluwarsa. Perangkat lain tidak dapat mengganti pemenang.
4. Setiap pesan sesi memuat versi, jenis, ID sesi, identitas pengirim dan penerima, ID pesan, urutan, waktu serta isi. Tandatangani byte asli lalu enkripsi ke penerima. Verifikasi dengan kunci pasangan yang tersimpan dan cocokkan arah serta sesi sebelum memproses isi. Terapkan deduplikasi dan urutan sesuai [kontrak](../development/api-contract.md). Jangan memakai FID sebagai bukti identitas.
5. Perubahan FID diumumkan lewat pesan sesi bertanda tangan. Jika kedua alamat hilang atau tidak dapat dipulihkan, tawarkan pairing baru. Saat putus, hapus kunci privat sesi setelah menyiapkan pemberitahuan. Bersihkan undangan batal dan jangan pulihkan sesi dari cadangan.

Rancangan protokol aplikasi perlu tinjauan independen sebelum rilis. HPKE per pesan dengan kunci penerima tetap selama sesi tidak menjamin kerahasiaan pesan lama jika kunci privat tersebut kemudian bocor.

## Eksperimen pairing

Prototipe MVP-01 memakai aplikasi Android native Java dan relay HTTP di LAN tepercaya. Relay hanya meneruskan pesan ke permintaan long polling yang sedang terbuka. Relay tidak mempunyai antrean pesan, registrasi anggota, atau penyimpanan persisten. Saat perangkat tujuan tidak sedang mendengarkan, aplikasi dapat mencoba kembali. Transport LAN ini hanya untuk pembuktian, sebab tidak menguji FCM, Doze, atau pengiriman lintas jaringan.

Key undangan mencakup rahasia undangan dan kunci publik A. Prototipe memakai API kriptografi platform untuk enkripsi RSA-OAEP, tanda tangan RSA, dan pesan sesi AES-GCM dengan arah pesan yang divalidasi. A mencatat identitas pemohon dan kredensial sesi sebelum mengirim konfirmasi. Kunci sesi hanya dikirim terenkripsi untuk pemohon yang tercatat. Sesi dipakai untuk membuktikan pertukaran pesan uji. Implementasi eksperimen berbeda dari desain produksi dan belum mendapat tinjauan independen.
