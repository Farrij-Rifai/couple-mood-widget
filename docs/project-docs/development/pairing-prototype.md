# Prototipe Pairing Android

## Description

Prototipe MVP-01 untuk menguji perebutan key, konfirmasi ulang, dan akses sesi dua perangkat.

## Important

Gunakan hanya pada jaringan lokal tepercaya. APK debug mengizinkan HTTP. Aplikasi harus terbuka agar bisa menerima permintaan. Jangan masukkan mood atau catatan pribadi ke pesan uji.

## Table of Contents

- [Scope](#scope)
- [Goals](#goals)
- [Non Goals](#non-goals)
- [Build dan uji otomatis](#build-dan-uji-otomatis)
- [Uji tiga perangkat](#uji-tiga-perangkat)
- [Batas eksperimen](#batas-eksperimen)

## Scope

Prototipe Android Java, relay Node.js, dan pengujian lokal.

## Goals

Membuktikan hanya satu calon pasangan memenangkan key, pemenang bertahan setelah restart, dan akses isi sesi terbatas pada dua perangkat.

## Non Goals

FCM, widget, mood produksi, riwayat, AdMob, rilis Play Store, dan pengiriman latar belakang.

## Build dan uji otomatis

Gunakan JDK 17, Node.js 22 atau lebih baru, serta Android SDK Platform 35 dan Build Tools 35.0.0. Untuk build di mesin lain, arahkan variabel lingkungan `ANDROID_HOME` ke lokasi SDK. Versi minimum Android untuk APK eksperimen adalah 8.0 atau API 26.

```sh
./prototype/test.sh
./prototype/build-apk.sh
```

Build menghasilkan [APK debug](../../../prototype/build/couple-mood-pairing.apk). Artefak build dan toolchain lokal tidak disimpan di Git.

## Uji tiga perangkat

1. Jalankan relay dari mesin yang terhubung ke Wi-Fi yang sama dengan perangkat Android.

   ```sh
   HOST=0.0.0.0 PORT=8787 node prototype/relay/server.mjs
   ```

2. Instal APK pada A, B, dan C. Masukkan alamat relay menggunakan IP lokal mesin, misalnya `http://192.168.1.10:8787`. Ketuk **Pakai alamat relay**.
3. Di A, buat dan salin key. Tempel key yang sama di B dan C, lalu ketuk **Hubungkan Pasangan** sedekat mungkin waktunya. A dan pemenang akan menampilkan **Terhubung**. Perangkat yang kalah menampilkan **Key sudah digunakan** setelah menerima respons.
4. Kirim pesan uji dari A ke pemenang dan sebaliknya. Verifikasi isi pesan hanya terlihat pada perangkat tujuan. Perangkat yang kalah tidak mendapat akses kirim.
5. Untuk skenario offline, buat pairing baru dan tutup A sebelum B mengirim permintaan. B tetap menunggu. Buka kembali A dan periksa bahwa percobaan ulang menyelesaikan pairing.
6. Setelah salah satu perangkat menang, hentikan dan buka kembali A. Verifikasi pasangan lama tetap terhubung dan percobaan berikutnya dari perangkat lain ditolak.
7. Putus pairing pada kedua perangkat. Di A, buat key baru untuk mengulang skenario. Key lama tidak dapat membuat sesi baru.

## Batas eksperimen

Relay memegang referensi koneksi terbuka di memori dan membuang pesan setelah mencoba meneruskannya. Jika penerima belum mendengarkan, relay tidak menyimpan kiriman untuk nanti. HTTP 202 hanya berarti setidaknya satu koneksi lain menerima upaya penerusan. Ia tidak membuktikan perangkat pasangan membuka pesan. ID polling dipakai untuk mencegah gema ke pengirim dan tidak memberi akses sesi.

Prototipe tidak menggantikan verifikasi produksi. Rahasia tersimpan di penyimpanan privat aplikasi, belum menggunakan penyimpanan berbasis Android Keystore. Pesan uji tidak mempunyai proteksi replay produksi dan tidak tersimpan sebagai riwayat. Perilaku FCM, Doze, protokol sesi final, dan runtime Android masih perlu divalidasi.
