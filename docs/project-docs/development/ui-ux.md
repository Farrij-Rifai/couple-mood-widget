# UI dan UX

## Description

Perilaku layar aplikasi dan widget Android.

## Important

Catatan dan reaction hanya tampil di aplikasi. Warna ikon status disertai bentuk yang berbeda dan label TalkBack.

## Table of Contents

- [Scope](#scope)
- [Goals](#goals)
- [Non Goals](#non-goals)
- [Acuan visual](#acuan-visual)
- [Alur layar](#alur-layar)
- [Status pengiriman](#status-pengiriman)
- [Widget](#widget)

## Scope

Pairing, layar utama, riwayat, widget, dan iklan.

## Goals

Membuat kirim mood cepat dan status mudah dipahami.

## Non Goals

Widget tidak mengirim mood langsung. Iklan tidak tampil pada alur pairing atau kirim.

## Acuan visual

- [Contoh widget](../../images_file/contoh_widget.png). Gunakan kartu gelap bersudut membulat, teks terang, emoji besar dan cincin keemasan untuk menonjolkan mood. Widget tetap mengutamakan mood pasangan dan waktu pembaruan. Terapkan gaya kolom catatan dan aksen ungu pada kontrol di aplikasi.
- [Contoh notifikasi](../../images_file/contoh_notifikasi.png). Utamakan emoji, judul singkat dan waktu dengan teks pendukung yang lebih redup. Ikuti tata letak sistem Android dan jaga privasi catatan.

Gambar menjadi acuan visual. Nama proyek tetap Couple Mood Widget. Pertahankan empat slot, pengiriman dari aplikasi dan notifikasi mood serta reaction sesuai [PRD](../foundation/prd.md). Pengingat harian dan pemilih mood di notifikasi tidak termasuk MVP.

## Alur layar

- **Pairing.** A membuat dan menyalin key. B menempel key lalu menunggu konfirmasi otomatis. Tampilkan **Key sudah digunakan** bila A mengembalikan penolakan. Jika belum ada respons, tampilkan **Menunggu perangkat pembuat key** dan tawarkan **Coba lagi** setelah 30 detik. Sediakan pembatalan.
- **Layar utama.** Tampilkan empat tombol mood yang bisa diganti. Ketukan langsung mengirim tanpa catatan. **Tambah catatan** membuka opsi satu baris dengan penghitung 100 karakter. Jangan potong teks otomatis. Tolak kiriman di atas batas dan jelaskan cara memperbaikinya.
- **Riwayat.** Tampilkan riwayat lokal 30 hari dan reaction pada mood yang sesuai. Banner berada hanya di layar ini dan disembunyikan jika gagal dimuat.
- **Putus pairing.** Tawarkan penghapusan riwayat pasangan di perangkat ini. Widget langsung kembali ke keadaan belum pairing.
- **Notifikasi.** Sediakan sakelar mood dan reaction terpisah. Ketukan membuka aplikasi. Jangan tampilkan catatan. Hormati izin sistem tanpa menghalangi widget atau aplikasi.

## Status pengiriman

Beri setiap ikon label TalkBack. Gunakan “Diterima untuk diteruskan” untuk centang hijau.

| Ikon | Arti |
| --- | --- |
| ⏳ Jam pasir | Menunggu koneksi atau sedang mengirim. |
| ✓ Centang hijau | FCM menerima kiriman untuk diteruskan. |
| ✕ Silang merah | Pengiriman gagal. Pengguna dapat membuka detail dan mencoba lagi. |

## Widget

Semua ukuran membuka layar utama saat diketuk. Tampilkan **Hubungkan pasangan** sebelum pairing, **Belum ada mood** setelah pairing tanpa mood, dan emoji, nama mood, serta waktu pembaruan setelah menerima mood. Saat offline, pertahankan informasi yang terakhir diterima. Ukuran 4×1 memakai susunan horizontal. Pada kedua ukuran, pratinjau empat slot hanya muncul jika ruang cukup.

Latar kedua widget berwarna hitam dengan opacity 86%; teks dan emoji tetap penuh agar mudah dibaca. Layar utama menampilkan kuota dasar/bonus dan hitung mundur pemulihan. Saat habis, pengguna bisa memilih rewarded ad untuk +2 kiriman, sekali per periode; kegagalan iklan tidak mengubah kuota. Izin notifikasi Android 13+ diminta setelah pairing; pengaturan juga menyediakan akses notifikasi sistem dan pembatasan baterai.
