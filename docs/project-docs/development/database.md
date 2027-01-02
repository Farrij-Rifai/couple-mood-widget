# Penyimpanan Data

## Description

Model data lokal untuk MVP tanpa database server.

## Important

Jangan memasukkan kredensial sesi atau rahasia undangan dalam cadangan atau log.

## Table of Contents

- [Scope](#scope)
- [Goals](#goals)
- [Non Goals](#non-goals)
- [Data dan siklus hidup](#data-dan-siklus-hidup)
- [Pilihan implementasi](#pilihan-implementasi)

## Scope

Data perangkat, umur simpan, dan putus pairing.

## Goals

Menjaga riwayat lokal dan mencegah pairing ganda setelah restart.

## Non Goals

Tidak ada database server, ekspor/impor JSON, atau pemulihan dari server pada MVP.

## Data dan siklus hidup

| Data | Aturan |
| --- | --- |
| Undangan dan pasangan | Simpan status, identitas perangkat pemenang, dan status key secara atomik. Key yang dipakai tidak membuka pairing lain. |
| Rahasia perangkat | Simpan key undangan dan kredensial sesi secara aman. Ganti HP atau instal ulang membutuhkan pairing baru. |
| Preferensi | Simpan empat slot unik dan preferensi notifikasi mood serta reaction secara terpisah. |
| Antrean | Simpan kiriman dan ID-nya melewati pembukaan ulang aplikasi. Hapus antrean sesi lama ketika putus pairing. Setelah 24 jam sejak masuk antrean, tandai gagal dan tawarkan kirim ulang manual dengan ID sama selama sesi aktif. |
| Riwayat | Pisahkan sesi. Hapus otomatis 30 hari sejak kiriman, termasuk seluruh reaction saat mood induk dihapus. Hapus manual hanya lokal tanpa memutus pairing. Jangan pulihkan riwayat setelah instal ulang. Deduplicasi berdasarkan ID kiriman. Tawarkan penghapusan riwayat pasangan saat putus pairing. |
| Widget | Simpan mood pasangan terbaru yang diterima dan waktu pembaruan serta nomor urutnya. Bagikan keadaan ini ke seluruh widget hingga mood berusia 30 hari. Bersihkan ketika pairing diputus di perangkat ini. |

## Pilihan implementasi

Room menyimpan undangan, pasangan, nomor urut, riwayat, antrean dan penanda deduplikasi. Gunakan transaksi saat memilih pemenang dan saat mengalokasikan urutan bersama ID kiriman. Simpan perubahan reaction terakhir termasuk penghapusan sampai mood induk kedaluwarsa. Gunakan migrasi skema eksplisit yang diuji tanpa menghapus database. DataStore menyimpan preferensi. Widget membaca status terbaru dari data lokal. Lindungi keyset privat sesuai [arsitektur](../foundation/architecture.md#stack-dan-sesi-produksi). Kecualikan data aplikasi dari backup cloud dan transfer perangkat.

## Implementasi v1

Snapshot keadaan domain disimpan sebagai satu baris Room terenkripsi Android Keystore. Transaksi mencakup pasangan, nomor urut, riwayat, deduplikasi dan outbox agar perubahan tetap atomik. DataStore menyimpan pilihan slot serta sakelar notifikasi. Mode demo debug menyimulasikan pasangan pada perangkat yang sama dan tidak mengirim FCM. Mode ini selalu diberi label.

Snapshot juga menyimpan sisa kuota dasar/bonus, waktu akhir periode dan penanda reward sudah diklaim. Pembuatan mood, outbox dan pengurangan kuota disimpan bersama. Putus pairing dan hapus riwayat tidak menghapus kuota. Klaim reward mengikat waktu akhir periode; callback duplikat atau dari periode yang sudah berakhir diabaikan. Kuota lama yang belum tercatat dimulai saat mood pertama setelah pembaruan dibuat.

Hitung batas 100 karakter dengan Unicode code point. Tolak baris baru. Usia antrean 24 jam dihitung sejak percobaan manual terakhir, sementara ID, isi dan nomor urut pesan tetap. Riwayat dibersihkan berdasarkan waktu kiriman, dengan waktu masa depan dibatasi ke waktu penerimaan lokal untuk perhitungan masa simpan. Penghapusan manual riwayat tidak menghapus deduplikasi dan nomor urut widget.

Pada versi 1.1.1, snapshot menyertakan `pairInbox` untuk paket sesi yang tiba mendahului konfirmasi pairing. Buffer ini hanya menerima paket host undangan yang diverifikasi, maksimal 32 paket dan 24 jam, serta tetap berada dalam snapshot terenkripsi yang sama. Konfirmasi valid memproses lalu menghapus buffer; undangan baru, pembatalan dan putus pasangan juga menghapusnya. Tidak ada perubahan schema Room maupun kontrak pesan relay.


Versi 1.1.4 menyimpan `moodQuota.periodMillis=1800000`. Snapshot lama tanpa field ini dianggap memakai periode 3600000 ms; deadline dinormalisasi dari waktu awal kiriman menjadi 30 menit. Sisa dasar/bonus serta status reward dipertahankan sampai deadline baru; bila terlewati, aturan reset normal berlaku. Tidak ada perubahan schema Room.
