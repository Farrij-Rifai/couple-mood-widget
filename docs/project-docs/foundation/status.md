# Status Proyek

## Description

Sumber status fase dan pekerjaan berikutnya.

## Important

Implementasi MVP Android Kotlin dan relay TypeScript tersedia. APK debug, uji domain dan kontrak relay sudah dibangun serta diuji lokal. File Firebase tersedia. Relay Cloudflare Workers dan Firebase App Check API sudah aktif; secret FCM tersimpan. Alur App Check valid hingga FCM mengembalikan 410 sesuai harapan untuk FID uji tidak terdaftar. Debug token HP, signing rilis dan validasi delivery nyata masih tertunda. Jadwal 2–4 minggu pada konsep merupakan perkiraan awal.

## Table of Contents

- [Scope](#scope)
- [Goals](#goals)
- [Non Goals](#non-goals)
- [Fase MVP](#fase-mvp)
- [Desain final dan validasi](#desain-final-dan-validasi)

## Scope

Tahapan MVP dan validasi yang tersisa.

## Goals

Membedakan fitur yang sudah diimplementasikan, verifikasi lokal, dan pekerjaan sebelum rilis.

## Non Goals

Belum ada tanggal rilis atau estimasi yang dikunci.

## Fase MVP

| Fase | Status | Hasil |
| --- | --- | --- |
| Spesifikasi awal | Selesai | PRD, rancangan teknis, dan kriteria penerimaan tercatat. |
| Pairing v1 | Implementasi dan uji domain tersedia | Pemilihan pemenang atomik, konfirmasi ulang, kedaluwarsa dan pembatalan. Transport FCM per FID belum diuji nyata. |
| Aplikasi dan riwayat | Implementasi tersedia | Compose, empat slot, 16 mood, catatan, reaction, notifikasi terpisah, antrean offline, Room dan penyimpanan terenkripsi. |
| Widget | Implementasi tersedia | Glance 2×2 dan 4×1, keadaan kosong, waktu pembaruan, semua widget diperbarui dan ketukan membuka aplikasi. Tampilan launcher belum diverifikasi. |
| Relay v1 | Uji lokal dan integrasi server live lulus | TypeScript Workers, App Check, OAuth, batas payload, FCM data-only dan pemetaan galat. 13 tes Worker dan 6 tes Node lulus. Sudah dideploy dengan secret FCM; health/validasi/App Check memberi 200/400/403, token valid dengan FID fiktif memberi 410. CPU sampel 2–11 ms; satu sampel melewati nominal Free 10 ms. Delivery HP belum diverifikasi. |
| Iklan dan rilis | Sebagian | Banner riwayat, consent UMP, ID debug uji dan ID rilis dari ID-Admob.md. Firebase tersedia; App Check per HP, signing dan Play Store belum selesai. |

### Implementasi Android 29 Desember 2026

Kode aktif ada di `app/` dan `relay/`. Build debug tidak membutuhkan Firebase: tersedia mode demo berlabel dengan pasangan simulasi di satu HP. Mode demo tidak tersedia pada build rilis. Prototipe LAN di `prototype/` dipertahankan sebagai eksperimen terpisah.

Verifikasi dan perintah terbaru dicatat di [pengujian](../development/testing.md#verifikasi-implementasi-v1). Build rilis sengaja menolak konfigurasi tanpa `google-services.json` dan URL relay HTTPS. Tidak ada kunci signing rilis dalam workspace.

Hasil lokal terakhir: 17 tes domain, 6 tes relay Node dan 13 tes Worker lulus; APK debug, APK uji dan lint berhasil. Tanda tangan serta alignment APK debug valid. Tiga tes instrumentasi belum dijalankan karena emulator API 37 macet saat boot dan QEMU keluar dengan kode 139. Tidak ada hasil uji UI atau widget runtime yang dinyatakan lulus.

### Simulasi lokal 29 Desember 2026

`./prototype/test.sh` lulus. Skrip sementara menjalankan tiga klien Java dengan penyimpanan terpisah melalui relay Node.js di localhost. Dalam 10 putaran dengan klien siap menerima pesan, hanya satu pengaju berhasil. Konfirmasi yang hilang dapat dipulihkan setelah objek pairing A dibuat ulang dari penyimpanan yang sama. Pesan uji dua arah berhasil, klien yang ditolak tidak dapat membaca isinya, dan reset menghasilkan key baru.

Pada percobaan awal, pesan terlewat saat pasangan belum siap. Uji terpisah mengonfirmasi HTTP 202 juga terjadi ketika hanya klien yang ditolak sedang mendengarkan rute. Status ini tidak membuktikan penerimaan oleh pasangan. Simulasi tidak menjalankan APK, siklus hidup Android, atau jaringan Wi-Fi antarperangkat.

## Desain final dan validasi

Aturan MVP-01 hingga MVP-08 dan katalog 16 mood ada di [PRD](prd.md). [Arsitektur](architecture.md#stack-dan-sesi-produksi) menetapkan Kotlin, Compose, Glance, Room, FCM per FID, Tink dan relay TypeScript di Cloudflare Workers Free. [Kontrak v1](../development/api-contract.md) berlaku untuk implementasi produksi.

Berikutnya daftarkan token debug tiap HP, lalu validasi pairing, pengiriman FCM, rotasi alamat, latar belakang dan Doze. Pantau CPU cold request dan beban nyata tanpa menaikkan paket. Lakukan tinjauan protokol sebelum rilis. Minimum API 26, target/compile API 37, tanpa maksimum SDK; ini konfigurasi build dan belum membuktikan kompatibilitas seluruh versi Android. Gunakan emulator dan satu HP bila tersedia, tanpa mensyaratkan tiga HP.
