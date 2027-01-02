# Panduan Operasi Rilis

## Description

Persiapan rilis dan diagnosis masalah operasional MVP.

## Important

APK release 1.1.4 (6), ID AdMob produksi, sudah disiapkan untuk pengujian dua HP; gunakan [panduan utama](../../PANDUAN-TESTING-2-HP-DAN-FIREBASE.md). Sertifikat Firebase dan kebijakan sideload sudah diverifikasi melalui API. Delivery HP, attestation perangkat dan prosedur rollback belum diuji.

## Table of Contents

- [Scope](#scope)
- [Goals](#goals)
- [Non Goals](#non-goals)
- [Sebelum rilis](#sebelum-rilis)
- [Diagnosis](#diagnosis)

## Scope

Checklist sebelum rilis serta diagnosis pairing, FCM, dan iklan.

## Goals

Memisahkan insiden jaringan, relay, dan perangkat tanpa mencatat isi mood.

## Non Goals

Tidak menyediakan perintah deployment atau pemulihan yang belum dapat dijalankan.

## Sebelum rilis

- Jalankan [matriks pengujian](../development/testing.md) pada perangkat nyata.
- Ambil ID produksi dari [ID-Admob.md](../../ID-Admob.md). Gunakan App ID (baris pertama dengan pemisah `~`) untuk konfigurasi aplikasi, Banner untuk layar riwayat, dan Rewarded untuk tambahan kuota yang dipilih pengguna. Native tidak diaktifkan. Verifikasi callback reward, iklan ditutup, gagal muat dan consent pada perangkat sebelum rilis.
- Gunakan iklan uji selama pengembangan. Sebelum rilis, verifikasi konfigurasi AdMob, app-ads.txt, kebijakan privasi, dan deklarasi Data Safety sesuai data yang benar-benar ditangani.
- Pastikan kredensial relay tidak ikut dalam aplikasi. Verifikasi log tidak merekam key, badan permintaan, atau isi pesan.
- Gunakan Firebase Spark dan Cloudflare Workers Free sesuai preferensi biaya pengguna. Verifikasi service account hanya memiliki izin FCM yang diperlukan, secret disimpan di Workers Secrets, App Check aktif, serta pemakaian request dan CPU sesuai batas Free. Catat URL Worker, versi deployment, penanggung jawab dan langkah rollback setelah lingkungan tersedia.

## Diagnosis

- **Konfigurasi server terakhir.** Worker `couplemood-relay` di `https://couplemood-relay.muh-farrijrifai.workers.dev`, versi `b52701f0-db9c-4374-920d-eb76ac030ef1`. Secret FCM tersimpan dan App Check API aktif. Token valid dengan FID fiktif menghasilkan 410 sesuai harapan; ini bukan bukti delivery HP.
- **503 saat pengiriman.** Transport memakai pembungkus global `fetch`, karena pemanggilan sebagai metode kelas menyebabkan kegagalan pada Workers. Log aman hanya mencatat kategori `relay_app_check_unavailable`, `relay_oauth_rejected`, `relay_fcm_unavailable` atau `relay_runtime_failure`, tanpa kredensial dan isi pesan. Periksa kategori melalui tail sementara, tanpa menyimpan header request.
- **Batas CPU Free.** Empat sampel valid: 11, 2, 4, 2 ms, tanpa exception. Satu sampel melewati nominal 10 ms; pantau cold request dan Error 1102. Jangan menaikkan paket otomatis. Kelulusan sampel ini tidak menjamin ketahanan seluruh beban.
- **Pairing menunggu.** Periksa apakah perangkat A dapat menerima dan memproses permintaan. Jangan gunakan konfirmasi FCM sebagai bukti pairing selesai.
- **Widget belum berubah.** Periksa waktu mood yang terakhir diterima, kondisi perangkat, respons relay, dan masa berlaku pengiriman. Gunakan **Kirim Ulang Status** setelah pairing ulang bila diperlukan.
- **Banner tidak muncul.** Periksa konfigurasi iklan uji dan koneksi. Riwayat tetap bisa dibuka.
