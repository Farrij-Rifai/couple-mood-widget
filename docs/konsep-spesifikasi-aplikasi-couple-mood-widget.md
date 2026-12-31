# Konsep & Spesifikasi: Couple Mood Widget (Tanpa Database + AdMob)

Dokumen ini merangkum konsep, arsitektur teknis, alur UX, dan strategi monetisasi untuk aplikasi **Couple Mood Widget** yang terinspirasi dari tren *Google Play Best of 2026* (*Riley: Emotion & Mood Tracker*), namun dirancang ringan **tanpa database** (penyimpanan lokal + *stateless relay*) dan ramah **AdMob**.

---

## 1. Ringkasan Konsep

* **Tujuan Utama:** Memungkinkan pasangan (atau sahabat) saling berbagi status *mood* melalui pembaruan otomatis pada **Home Screen Widget**.
* **Keunggulan Utama:**
  * Tanpa sistem login/akun yang rumit (cukup salin dan tempel key undangan).
  * **Nol biaya database** (riwayat disimpan lokal di masing-masing perangkat).
  * Tampilan widget ringkas (maksimal 4 slot *mood* aktif) dan rapi di berbagai ukuran layar.
* **Mekanisme Utama:** Widget berfungsi untuk menampilkan status pasangan & pintasan cepat. Saat pengguna ingin mengganti/mengirim *mood*, ketukan pada widget akan mengarahkan pengguna **membuka aplikasi terlebih dahulu**.

---

## 2. Alur Pengguna (UX Flow)

### A. Pairing Pertama Kali (Tanpa Akun)

1. A menekan **Buat Kode Pasangan** lalu menyalin dan membagikan key secara privat.
2. B menempel key di layar **Hubungkan Pasangan**. Aplikasi B mengirim permintaan pairing otomatis.
3. Perangkat A otomatis mengunci pairing untuk perangkat pertama yang permintaan validnya berhasil diproses. A tidak perlu menekan tombol persetujuan.
4. Perangkat yang terpilih menampilkan **Terhubung** setelah konfirmasi otomatis. Perangkat lain yang mencoba key yang sama mendapat **Key sudah digunakan** jika A bisa merespons. Jika A belum bisa merespons, tampilkan **Menunggu perangkat pembuat key** dengan opsi coba lagi.

### B. Interaksi Widget → Aplikasi

* **Di Home Screen Widget (Ukuran `2×2` dan `4×1`):**
  * Menampilkan *mood* terbaru pasangan secara menonjol.
  * Menampilkan pratinjau kecil **4 slot *mood* aktif** milik pengguna.
  * Ketukan di mana saja pada widget langsung membuka layar utama aplikasi.
* **Di Dalam Aplikasi:**
  * Langsung tampil 4 tombol *mood* utama yang siap dikirim dengan sekali *tap*.
  * Pengguna dapat menambahkan catatan singkat sebelum mengirim mood dan memilih reaction untuk mood pasangan.
  * Menampilkan status pengiriman yang jelas (jam pasir, centang hijau, atau silang merah dengan opsi **Coba lagi**, sesuai bagian 7).
  * Pengguna dapat menukar isi **4 slot *mood* aktif** dari katalog *mood* (misal 16–30 pilihan emosi/aktivitas).

### C. Fitur Pendamping (Berbasis Lokal)

* **Riwayat Mini (30 hari):** Kalender warna sederhana yang mencatat *mood* pengguna dan pasangan dari *payload* yang sudah diterima.
* **Setelah MVP:** Ekspor/impor cadangan JSON untuk memindahkan riwayat lokal.

---

## 3. Arsitektur Teknis (Tanpa Database)

Aplikasi menyimpan riwayat mood secara lokal. Relay meneruskan pesan melalui FCM tanpa penyimpanan persisten. Pembatasan Android seperti Doze tetap dapat menunda pesan.

### Alur Pengiriman Payload

Alur FCM Topic berikut merupakan rancangan awal. Transport dan protokol sesi akan ditetapkan setelah verifikasi pairing tiga perangkat pada bagian 8.

```text
[HP A (App)] --(HTTPS POST)--> [Stateless Relay / Worker] --(FCM API)--> [FCM Topic] --> [HP B (Widget Update)]
```

1. **Kirim:** HP A mengirim HTTPS POST ke *endpoint* ringan (misal *Cloudflare Workers* atau *Cloud Functions*) berisi:

   ```json
   {
     "topic_id": "<ID_TOPIK>",
     "encrypted_payload": "<PESAN_TERENKRIPSI>"
   }
   ```
2. **Teruskan Tanpa Simpan:** *Worker* meneruskan *payload* tersebut sebagai **FCM Data Message** menggunakan kredensial *service account* yang aman di sisi server, lalu langsung selesai (tidak menulis ke database).
3. **Terima & Simpan Lokal:**
   * FCM dapat mengirim pesan saat aplikasi HP B berada di latar belakang dan menahan pesan sementara jika HP B sedang offline. Pengiriman bergantung pada kondisi perangkat dan masa berlaku pesan.
   * HP B memvalidasi dan membuka pesan untuk pairing aktif. Isi yang terlindungi memuat ID kiriman, ID pengirim, jenis pesan, waktu, serta data mood atau reaction. Aplikasi mengabaikan kiriman miliknya sendiri dan duplikat, lalu menyimpan pesan yang valid dan memperbarui widget bila relevan.

### Penyimpanan Lokal di Perangkat

| Jenis Data | Lokasi Penyimpanan | Keterangan |
| :--- | :--- | :--- |
| Status undangan, identitas pasangan yang dikunci, empat slot, dan antrean kirim | Penyimpanan internal aplikasi | Kunci pairing harus bertahan setelah aplikasi ditutup atau perangkat dimulai ulang. |
| Rahasia undangan dan kredensial sesi | Penyimpanan aman perangkat | Jangan sertakan dalam cadangan atau log. |
| Riwayat mood (30 hari) | Penyimpanan internal aplikasi | Tetap lokal. Ekspor/impor di luar MVP. |

---

## 4. Strategi Monetisasi AdMob

Karena pengguna berinteraksi dengan cara membuka aplikasi saat ingin mengganti *mood*, penempatan iklan harus menjaga kenyamanan agar tidak memicu *uninstall*.

* **Adaptive Banner:** Tampilkan hanya di layar riwayat. Jika iklan gagal dimuat, sembunyikan banner dan biarkan riwayat tetap bisa dibuka.
* **Di luar MVP:** Rewarded, interstitial, dan app open ads. Alur pembukaan aplikasi dari widget dan pengiriman mood bebas iklan.

---

## 5. Checklist Rilis Google Play Store

* **Keamanan *Key*:** Buat key undangan acak yang sulit ditebak. Key undangan hanya dipakai untuk memulai pairing. Pakai sesi privat yang terikat ke dua perangkat untuk mood, catatan, dan reaction.
* **Penanganan *Offline*:** Jika HP sedang tidak ada internet saat iklan dimuat, sembunyikan *banner* tanpa menampilkan pesan *error* dan izinkan fitur riwayat lokal tetap terbuka.
* **Formulir *Data Safety*:** Tetap deklarasikan data yang ditransmisikan melalui internet (FCM/*relay*) serta *Advertising ID* dari Google Mobile Ads SDK.
* **Test Ads & `app-ads.txt`:** Gunakan *Test Ad Unit ID* selama masa pengembangan dan siapkan halaman developer statis dengan file `app-ads.txt` sebelum rilis.
* **Fallback *Mood* Kosong:** Sediakan tombol *"Kirim Ulang Status"* karena *server* tidak menyimpan status terakhir jika HP pasangan baru *install* ulang.

---

## 6. Roadmap MVP (Target 2–4 Minggu)

1. **Minggu 1:** Buat UI aplikasi (layar *pairing*, layar pilih/kirim 4 *mood*, layar riwayat lokal) + penyimpanan `DataStore` & JSON lokal.
2. **Minggu 2:** Siapkan relay stateless dan FCM. Uji pairing perebutan key dengan tiga perangkat, pemulihan konfirmasi saat koneksi terputus, dan isolasi isi pesan.
3. **Minggu 3:** Bangun *Android AppWidget* (`2×2` dan `4×1`) yang menampilkan *mood* pasangan dan membuka aplikasi saat diketuk.
4. **Minggu 4:** Integrasi AdMob (banner riwayat dengan *test ID*), pengujian *offline*/*Doze Mode*, persiapan ikon/screenshot, dan rilis di Play Store.
---

## 7. Aturan MVP yang Disepakati

Bagian ini memperjelas cakupan MVP dan menggantikan contoh atau pilihan yang bertentangan di bagian sebelumnya. Rincian yang masih perlu diputuskan tercantum di bagian 9.

### Cakupan rilis pertama

* Android, satu pasangan aktif per perangkat, tanpa akun.
* Empat slot mood yang bisa disesuaikan dari katalog, catatan opsional maksimal 100 karakter, dan reaction untuk mood pasangan.
* Widget ukuran `2×2` dan `4×1`. Keduanya membuka layar utama ketika diketuk.
* Riwayat mini lokal selama 30 hari untuk tampilan dan penyimpanan.
* Banner hanya di layar riwayat. Rewarded dan ekspor/impor JSON dijadwalkan setelah MVP.

### Pairing dan batas penyimpanan

* Relay tidak menyimpan akun, undangan, keanggotaan, ID perangkat, mood, catatan, reaction, atau riwayat dalam penyimpanan persisten. Badan permintaan dan rahasia pairing tidak dicatat dalam log. FCM dapat menahan pesan sementara sesuai masa berlaku pesan.
* **Satu key untuk satu pasangan.** Perangkat A menyimpan pemenang secara atomik sebelum mengirim konfirmasi. Urutannya ditentukan oleh permintaan valid pertama yang berhasil dicatat di A, karena jaringan bisa mengubah urutan kedatangan. Jika B dan C mencoba bersamaan, hanya satu permintaan yang bisa menang.
* **Konfirmasi otomatis dan dapat dicoba ulang.** A hanya mengulang konfirmasi untuk perangkat yang sudah tercatat sebagai pemenang. Konfirmasi yang tertunda atau hilang tidak membuka slot untuk perangkat lain. A harus dapat menerima dan memproses permintaan agar pairing selesai. Saat A tidak bisa dihubungi, perangkat pengaju tetap menunggu dan bisa mencoba lagi.
* **Key undangan terpisah dari kredensial sesi.** Mengetahui key undangan atau nama topik FCM tidak cukup untuk membaca atau membuat pesan yang diterima sebagai mood, catatan, atau reaction pasangan. Sesi harus terikat secara terautentikasi pada identitas perangkat A dan perangkat pemenang melalui library atau protokol yang sudah teruji. Perangkat penerima hanya menerima pesan yang valid dari pasangannya. Rincian teknis sesi perlu dibuktikan sebelum dipilih sebagai arsitektur final.
* **Batas perlindungan.** Relay stateless tidak memberlakukan daftar anggota dan tidak membatasi jumlah pelanggan topik. Pembatasan dua perangkat berlaku pada akses sesi di aplikasi. Jika key bocor sebelum dipakai, orang yang mendapatkannya bisa menjadi pemenang. A dapat membatalkan undangan dan membuat key baru.
* **Putus pairing dan ganti HP.** Setelah putus pairing, perangkat ini langsung menghapus mood pasangan dari widget, berhenti memakai sesi lama, dan membatalkan antreannya. Tampilkan pilihan untuk menghapus riwayat pasangan di perangkat ini. Salinan yang sudah diterima di HP pasangan mungkin masih ada. Key lama tidak bisa membuka pairing baru di perangkat A. Ganti HP atau instal ulang memerlukan key baru. Gunakan **Kirim Ulang Status** untuk mengisi widget yang kosong. Server tidak memulihkan riwayat yang terlewat.

### Mood, catatan, dan reaction

* Ketuk salah satu dari empat tombol untuk mengirim mood tanpa catatan. Sediakan kontrol **Tambah catatan** sebelum pengiriman bagi pengguna yang ingin menyertakan teks. Catatan opsional berupa satu baris teks biasa dengan batas **100 karakter**. Tampilkan penghitung karakter. Jika teks melebihi batas, tampilkan pesan dan minta pengguna memendekkannya sebelum mengirim. Jangan memotong catatan secara otomatis.
* Reaction dipilih dari daftar emoji tetap pada mood pasangan. Usulan awal adalah satu reaction aktif per orang per mood. Memilih emoji lain mengganti reaction sebelumnya. Reaction mengacu pada ID mood, bukan pada mood terbaru saat pesan diterima, dan tidak mengubah status utama widget.
* Jika reaction tiba sebelum mood yang dirujuk tersedia di perangkat, simpan sementara secara lokal dan tampilkan setelah mood yang sesuai diterima. Hapus reaction yang tidak pernah menemukan mood rujukannya saat periode riwayat berakhir.
* Catatan dan reaction tampil di aplikasi. Widget menampilkan mood dan waktu pembaruannya. Dengan begitu, catatan tetap berada di aplikasi saat orang lain melihat layar utama HP.

### Status pengiriman

Gunakan ikon ringkas di dekat kiriman. Warna membantu membedakan status, tetapi bentuk ikon juga berbeda dan setiap ikon punya label untuk TalkBack.

| Ikon | Arti | Perilaku |
| --- | --- | --- |
| ⏳ Jam pasir | Menunggu koneksi atau sedang mengirim | Kiriman belum diterima FCM dan tersimpan lokal selama masih menunggu. |
| ✓ Centang hijau | Diterima untuk diteruskan | Relay mengonfirmasi bahwa FCM menerima kiriman. Belum ada konfirmasi penerimaan dari HP pasangan. |
| ✕ Silang merah | Gagal dikirim | Pengguna bisa mengetuk status untuk melihat kesalahan dan memilih **Coba lagi** selama pairing masih aktif. |

* MVP tidak mengirim konfirmasi penerimaan dari HP pasangan. Istilah **Diterima untuk diteruskan** dipakai pada label aksesibilitas dan penjelasan ikon untuk membedakannya dari konfirmasi penerimaan di perangkat.
* Setiap kiriman memiliki ID unik yang tetap sama saat dicoba ulang. Perangkat mengabaikan duplikat. Kiriman mood lama yang tiba belakangan dapat masuk ke riwayat, selama masih dalam masa simpan, tanpa menimpa mood yang lebih baru.
* Simpan semua kiriman offline di antrean lokal, termasuk beberapa mood berturut-turut. Coba kirim otomatis saat koneksi kembali. Riwayat menampilkan semua mood yang berhasil diterima dalam masa simpan, sementara widget mengutamakan mood terbaru. Aplikasi membatalkan antrean milik pairing lama saat pengguna memutuskan pairing. Pengiriman melalui FCM dapat tertunda atau kedaluwarsa, sehingga widget tidak menjanjikan pembaruan seketika.

### Keadaan widget

| Keadaan | Tampilan |
| --- | --- |
| Belum pairing | **Hubungkan pasangan**. Ketuk untuk membuka aplikasi. |
| Sudah pairing, belum menerima mood | **Belum ada mood**. |
| Mood tersedia | Tampilkan emoji, nama mood pasangan, dan waktu pembaruan terakhir. |
| Offline atau pembaruan tertunda | Tetap tampilkan mood dan waktu pembaruan yang terakhir diterima. |
| Pairing diputus di perangkat ini | Kembali ke **Hubungkan pasangan**. |

* Widget `2×2` menampilkan mood pasangan dan waktu pembaruan sebagai informasi utama, dengan pratinjau empat slot jika muat.
* Widget `4×1` memakai susunan horizontal. Bila ruang sempit, urutan prioritasnya adalah mood pasangan, waktu pembaruan, lalu pratinjau empat slot. Tombol kirim dan reaction tersedia di aplikasi.

## 8. Kriteria Penerimaan MVP

- [ ] B menempel key dan pairing selesai tanpa persetujuan manual dari A. Widget dapat membuka aplikasi sebelum dan sesudah pairing.
- [ ] Saat B dan C memakai key yang sama, hanya satu perangkat yang berhasil. Mengulang permintaan perangkat pemenang setelah konfirmasi hilang atau A dimulai ulang tetap menghasilkan pasangan yang sama.
- [ ] Perangkat ketiga yang mengetahui key undangan tidak bisa membaca isi sesi atau mengirim mood dan reaction yang diterima sebagai pesan pasangan.
- [ ] Jika A tidak dapat dihubungi, perangkat pengaju menunggu atau mencoba kembali. Aplikasi tidak menampilkan pairing berhasil sebelum konfirmasi otomatis.
- [ ] Saat putus pairing, mood pasangan hilang dari widget dan antrean sesi lama dibatalkan. Pengguna dapat memilih untuk menghapus riwayat pasangan dari HP ini.
- [ ] Satu ketukan pada tombol mood mengirim mood. Pengguna juga dapat mengirim mood dengan catatan dan memberi reaction pada mood pasangan.
- [ ] Catatan kosong atau sepanjang 100 karakter dapat dikirim. Catatan 101 karakter ditolak dengan pesan yang menjelaskan batasnya.
- [ ] Kiriman saat offline menampilkan jam pasir dan tetap ada setelah aplikasi dibuka ulang. Centang hijau hanya muncul setelah FCM menerima kiriman. Kegagalan menampilkan silang merah dan opsi coba lagi.
- [ ] Beberapa mood yang dikirim saat offline tetap diantrekan. Saat semuanya diterima, riwayat menampilkan seluruh mood tersebut dan widget hanya menampilkan yang terbaru.
- [ ] Menerima kiriman yang sama dua kali menghasilkan satu entri riwayat. Menerima mood lama setelah mood baru tidak mengubah mood terbaru pada widget.
- [ ] Reaction tampil pada mood yang dirujuk meski urutan kedatangannya terbalik. Mengganti reaction tidak menggandakan entri.
- [ ] Widget `2×2` dan `4×1` tetap terbaca saat datanya kosong, saat offline, dan saat ruang terbatas. Keduanya menampilkan keadaan yang benar setelah pairing diputus di perangkat.
- [ ] Relay tidak menyimpan isi kiriman maupun data pairing secara persisten. Perangkat tanpa kredensial sesi tidak bisa membaca isi kiriman.
- [ ] Banner yang gagal dimuat tidak menghalangi kirim mood, pairing, atau akses riwayat.

## 9. Keputusan yang Masih Terbuka

* Masa berlaku key yang belum dipakai. Key yang telah mengunci pasangan tidak bisa dipakai perangkat lain.
* Pilihan protokol sesi dan transport untuk membuktikan bahwa persaingan tiga perangkat, konfirmasi ulang, dan privasi sesi berjalan tanpa penyimpanan persisten di relay.
* Masa simpan pesan di FCM, batas usia antrean lokal, dan waktu tunggu sebelum menawarkan coba lagi.
* Katalog awal, empat mood bawaan, dan emoji reaction bawaan.
* Versi Android minimum dan perangkat uji untuk widget, pairing, serta pengiriman di latar belakang.
