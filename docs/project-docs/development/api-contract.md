# Kontrak API dan Pesan

## Description

Perilaku relay dan bentuk pesan logis untuk MVP.

## Important

Kontrak perilaku aktif. Kontrak produksi v1. Prototipe HTTP LAN masih memakai protokol eksperimen.

## Table of Contents

- [Scope](#scope)
- [Goals](#goals)
- [Non Goals](#non-goals)
- [Permintaan relay](#permintaan-relay)
- [Pesan logis](#pesan-logis)
- [Validasi dan urutan](#validasi-dan-urutan)

## Scope

Undangan, konfirmasi, mood, reaction, dan kegagalan pengiriman.

## Goals

Memisahkan data untuk routing dari isi privat yang dibaca perangkat.

## Non Goals

Tidak ada endpoint akun, riwayat, atau sinkronisasi cloud.

## Permintaan relay

Gunakan HTTPS `POST /v1/messages` dengan header `X-Firebase-AppCheck` dan JSON berisi `v` (1), `fid` tujuan, `ttlSeconds` (1–86400) dan `payload` (ciphertext Base64url tanpa padding). Gunakan JSON UTF-8 untuk pesan privat sesuai [alur sesi](../foundation/architecture.md#alur-sesi-v1). Tanda tangani byte JSON persis seperti dikirim dan bungkus byte serta tanda tangan sebelum enkripsi. Untuk FCM gunakan data string `v` dan `payload` tanpa collapse key. Batasi total data FCM [4096 byte](https://firebase.google.com/docs/cloud-messaging/error-codes). Jangan potong catatan.

Balas 200 setelah FCM menerima permintaan. Tolak format atau ukuran salah (400/413), bukti aplikasi tidak valid (403) dan alamat yang sudah tidak terdaftar (410). Untuk 429, 5xx atau timeout gunakan jeda bertahap, hormati Retry-After dan pertahankan ID. Jangan mengulang kesalahan permanen tanpa perbaikan.

Field opsional `priority` menerima `normal` atau `high`; tanpa field ini tetap `normal` agar klien lama kompatibel. Android mengirim `high` untuk mood/reaction yang menghasilkan notifikasi pengguna, dan `normal` untuk pesan kontrol. Prioritas diteruskan ke konfigurasi Android FCM tanpa mengubah payload privat. Perubahan ini perlu dideploy ke relay aktif. Prioritas tinggi mengurangi penundaan Doze, tetapi tidak menjamin pengiriman instan.

Relay meneruskan pesan tanpa menyimpannya. Respons sukses berarti FCM menerima pesan. Jika relay tidak dapat memastikan pengiriman, percobaan ulang pada klien tetap memakai ID kiriman yang sama.

## Pesan logis

| Jenis | Data atau makna |
| --- | --- |
| Permintaan pairing | Identitas undangan dan perangkat pengaju diperlukan agar A dapat memilih satu perangkat. |
| Hasil pairing | Konfirmasi untuk perangkat pemenang atau indikasi key sudah dipakai. Jika tidak ada respons, pengaju menunggu dan dapat mencoba lagi. |
| Mood | ID kiriman, identitas pengirim, waktu, ID mood, dan catatan opsional maksimal 100 karakter. |
| Reaction | ID kiriman, identitas pengirim, waktu, ID kiriman mood yang dirujuk, dan emoji atau operasi hapus. |
| Perubahan alamat | FID baru hanya berlaku bagi sesi aktif dan urutan perubahan alamat terbaru. |
| Putus pairing | Beri tahu pasangan untuk menutup sesi yang sesuai. Abaikan pemberitahuan sesi lama. |

## Validasi dan urutan

Gunakan TTL FCM 24 jam untuk mood, reaction dan pemberitahuan putus. Batas antrean lokal dihitung terpisah. Setiap perubahan memiliki ID unik dan nomor urut naik per pengirim dalam sesi, tersimpan melewati restart. Pertahankan keduanya saat mencoba ulang. Gunakan urutan untuk memilih mood widget dan reaction terbaru per mood, termasuk penghapusan, meski jam perangkat berbeda. Mood lama yang valid tetap masuk riwayat. Abaikan reaction pada mood kedaluwarsa. HTTP 202 relay LAN tidak membuktikan penerimaan oleh FCM atau pasangan.

Perangkat memvalidasi identitas pasangan dan sesi sebelum menampilkan kiriman. Abaikan pesan sendiri, duplikat, serta pesan sesi lama. Simpan sementara reaction yang datang sebelum mood rujukannya dan hapus ketika masa simpan berakhir bila rujukan tidak pernah tersedia.
