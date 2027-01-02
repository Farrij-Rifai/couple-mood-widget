# PRD Couple Mood Widget

## Description

Dua orang dapat saling berbagi mood lewat aplikasi dan melihat mood terbaru pasangan dari layar utama Android.

## Important

Satu pasangan aktif per perangkat, tanpa akun. Server relay tanpa penyimpanan persisten dan riwayat tetap lokal.

## Table of Contents

- [Scope](#scope)
- [Goals](#goals)
- [Non Goals](#non-goals)
- [Kebutuhan MVP](#kebutuhan-mvp)
- [Aturan interaksi](#aturan-interaksi)
- [Katalog mood MVP](#katalog-mood-mvp)
- [Kriteria penerimaan](#kriteria-penerimaan)

## Scope

MVP untuk pasangan atau sahabat yang ingin berbagi kabar singkat.

## Goals

Pairing sederhana, pengiriman dengan sedikit ketukan, dan widget yang tetap berguna ketika jaringan terputus.

## Non Goals

Web, iOS, grup, konfirmasi penerimaan dari pasangan, cadangan cloud, ekspor/impor JSON, interstitial, dan app open ads di luar MVP.

## Kebutuhan MVP

| ID | Kebutuhan |
| --- | --- |
| MVP-01 | A membuat dan membagikan key privat. B menempel key. Perangkat pertama dengan permintaan valid yang berhasil dicatat A otomatis menjadi pasangan. A tidak perlu memberi persetujuan manual. Percobaan perangkat ketiga dengan key yang sama tidak dapat membentuk sesi. |
| MVP-02 | Pengguna bisa mengirim mood dengan satu ketukan pada salah satu dari empat slot. Slot bisa disesuaikan dari katalog. Catatan opsional, satu baris, maksimal 100 karakter. |
| MVP-03 | Pengguna bisa memberi reaction emoji pada mood tertentu milik pasangan. Catatan dan reaction hanya tampil di aplikasi. Satu reaction aktif per orang per mood dapat diganti atau dihapus. |
| MVP-04 | Pengiriman menampilkan jam pasir, centang hijau, atau silang merah. Centang hijau menandakan FCM menerima kiriman untuk diteruskan. Perangkat pasangan belum mengonfirmasi penerimaan. Kiriman offline disimpan lokal untuk dicoba lagi. |
| MVP-05 | Widget Android ukuran `2×2` dan `4×1` menampilkan mood pasangan dan waktu pembaruan terakhir. Ketukan membuka layar utama. |
| MVP-06 | Riwayat lokal 30 hari memuat mood sendiri dan mood pasangan yang diterima. Saat putus pairing, kosongkan widget segera, batalkan antrean lama, dan tawarkan penghapusan riwayat pasangan di HP ini. |
| MVP-07 | Banner hanya tampil di layar riwayat. Riwayat tetap tersedia bila iklan tidak dapat dimuat. |
| MVP-08 | Notifikasi mood dan reaction pasangan dapat diatur terpisah. Sembunyikan catatan. Ketukan membuka aplikasi. Penolakan izin tidak menghalangi aplikasi atau widget. |

## Aturan interaksi

- **MVP-01.** Key yang belum dipakai berlaku 24 jam. Membuat key baru membatalkan yang lama. Tolak key sendiri dan format salah. Selama terhubung, blokir pembuatan dan penggunaan undangan lain. Tawarkan coba lagi setelah 30 detik tanpa jawaban. Pembatalan menghapus permintaan lokal dan mengabaikan konfirmasi terlambat.
- **MVP-02.** Slot awal 😊 Senang, 😢 Sedih, 😠 Kesal, 🥰 Kangen. Keempat slot harus berbeda. Mood yang sama boleh dikirim lagi setelah jeda satu detik untuk mencegah ketukan ganda. Perubahan slot tidak mengubah riwayat. Anggap catatan berisi spasi saja kosong. Mood terkirim tidak bisa diedit atau ditarik.
- **Kuota MVP-02 dan MVP-07.** Dua kiriman dasar per periode 30 menit, dihitung sejak kiriman pertama walaupun kuota belum habis. Setelah kuota habis, satu rewarded ad dapat memberi dua kiriman tambahan hanya melalui callback earned reward. Maksimal empat mood dalam satu periode; hadiah tidak dapat diklaim ulang atau ditumpuk. Di batas waktu, kuota dasar kembali dua, sisa bonus dihapus, dan periode baru dimulai saat mood berikutnya dibuat. Kuota bertahan setelah restart, hapus riwayat dan pairing ulang. Retry ID lama tidak memakai kuota lagi; Kirim Ulang Status memakai kuota baru. Reaction dan pesan kontrol tidak memakai kuota. Pembatas ini berlaku lokal per instalasi dan menggunakan waktu perangkat.
- **MVP-03.** Pilih ❤️ 😂 😢 😮 🤗 👍 hanya pada mood pasangan yang belum kedaluwarsa. Emoji berbeda mengganti reaction, emoji sama menghapusnya. Simpan perubahan offline dan terapkan perubahan terbaru menurut nomor urut, termasuk penghapusan. Reaction tidak mengubah widget.
- **MVP-04.** Simpan semua kiriman offline. Saat koneksi pulih, kirim otomatis dengan jeda percobaan ulang bertahap untuk gangguan sementara. Setelah 24 jam, hentikan percobaan otomatis dan tawarkan kirim ulang selama sesi aktif. Lihat [kontrak pengiriman](../development/api-contract.md).
- **MVP-05.** Sinkronkan semua widget. Pulihkan mood terakhir setelah restart atau pemasangan ulang widget. Melepas widget tidak memutus pairing. Tetap tampilkan mood beserta waktu setelah 24 jam, lalu tampilkan **Belum ada mood** saat usia mencapai 30 hari.
- **MVP-06.** Putus sepihak langsung berlaku lokal, termasuk ketika pasangan menghapus aplikasi. Upayakan pemberitahuan ke pasangan melalui FCM. Bila tidak sampai, pasangan dapat memutus manual. Pisahkan riwayat antar-sesi. Bersihkan riwayat otomatis 30 hari sejak kiriman. Penghapusan manual hanya berlaku lokal dan tidak memutus pairing. Riwayat tidak dipulihkan setelah instal ulang.

## Katalog mood MVP

Katalog v1 memiliki 16 pilihan. Empat entri pertama mengisi slot awal sesuai urutan. Kirim ID stabil agar perubahan pilihan slot tidak mengubah arti pesan lama.

| ID | Tampilan | ID | Tampilan |
| --- | --- | --- | --- |
| 01 | 😊 Senang | 09 | 😌 Tenang |
| 02 | 😢 Sedih | 10 | 😟 Cemas |
| 03 | 😠 Kesal | 11 | 😴 Ngantuk |
| 04 | 🥰 Kangen | 12 | 😔 Kecewa |
| 05 | 😍 Jatuh cinta | 13 | 🤒 Sakit |
| 06 | 🤩 Antusias | 14 | 😐 Biasa saja |
| 07 | 😆 Terhibur | 15 | 😳 Malu |
| 08 | 😩 Lelah | 16 | 🤗 Ingin dipeluk |

Gunakan dua digit sebagai string. Pertahankan ID yang sama pada pesan, riwayat, dan widget. Lihat [arsitektur](architecture.md) untuk keputusan teknis.

## Kriteria penerimaan

Setiap kebutuhan dipetakan ke skenario dalam [matriks pengujian](../development/testing.md).
