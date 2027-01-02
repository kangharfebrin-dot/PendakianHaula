# Haula 4.3.0 • kode 17

[Catatan rilis](docs/tracking/haula-4.3.0.md) · [Daftar 105 butir](docs/tracking/status-4.3.0.md) · [Verifikasi](VERIFIKASI.md) · [Panduan](PANDUAN.md)

- Peta mendahulukan area terlihat, memakai ulang geometri saat zoom dan menjaga label ketinggian tetap tegak. Kursor lokasi, kamera dan jejak tersimpan bekerja terpisah.
- Perekam membedakan fase awal, gerak kecil, koordinat yang berulang saat ada bukti gerak dan sela sinyal. Laporan membandingkan grafik laju, sela pengukuran dan jarak ke setapak terdekat.
- Tur GPX membawa kursor dan status pemutaran saat berganti tampilan. Tersedia pengulangan A–B, mundur, favorit dan laju adaptif. Globe dan medan memakai kembali data geografis yang sama.
- Periksa titik dan penampang melintang di Medan 3D, bandingkan permukaan atau ubah sudut kamera. Tombol, kontras, transparansi dan angka dasbor dapat diatur di HP.

Satu APK bertanda tangan berukuran **99.681.807 byte** atau **99,681807 MB** desimal. Ukuran 4.2.0 adalah 99.718.671 byte. Selisih −36.864 byte. Tersisa **318.193 byte** sebelum batas 100 MB desimal.

382 dari 382 pengujian komputer lulus dalam 56 kelompok. Seluruh 302 pengujian 4.2.0 lulus kembali, ditambah 80 pengujian baru. Tidak ada pengujian yang dilewati. Android Lint melaporkan 0 kesalahan dan 24 peringatan.

Belum ada pemasangan atau uji fisik 4.3.0 pada Motorola. Keakuratan GPS di vegetasi rapat, jalur pulang yang bertumpuk, kemampuan sensor, kinerja GPU, waktu bingkai layar, suhu, daya dan pemulihan ketika layar terkunci tetap perlu diuji pada perangkat. Riwayat lama tidak diubah. Peningkatan versi pada HP yang berisi riwayat pribadi belum divalidasi.

---

## Arsip Haula 4.2.0 • kode 16

[Perubahan dan ukuran](docs/tracking/haula-4.2.0.md) · [82 butir](docs/tracking/status-4.2.0.md) · [Verifikasi](VERIFIKASI.md) · [Petunjuk pemakaian](PANDUAN.md)

- Peta tetap menerima posisi saat kamera dilepas. Posisi baru yang layak diutamakan, posisi lama diberi usia, arah keluar layar diwakili panah dan pusat peta utama disimpan di HP.
- Tampilan baru mengikuti cakupan ubin yang sudah ada selama pergeseran, pembesaran dan rotasi. Gambar dasar disimpan terpisah dari titik pribadi. Saat daya atau memori terbatas, permintaan tambahan dikurangi.
- Tur membawa indeks pecahan, arah, laju dan pilihan segmen saat berganti tampilan. Kamera, grafik dan informasi pos menyesuaikan titik tersebut. Jelajah Bumi dapat mengitari puncak. Medan menyesuaikan resolusi terhadap waktu olah dan kondisi perangkat.
- Halaman grafis menyatukan pengaturan visual dan pengukuran lokal. Kontrol tur mendatar, kontras, pilihan yang aktif, target sentuh, hasil pencarian dan jalan pintas ke barang yang belum dikemas ikut ditinjau.
- Katalog nama dipadatkan tanpa mengubah koordinat. Peta, elevasi, koridor dan citra cocok dengan 4.1.0. Rilis bertanda tangan **99.718.671 byte**. Selisih ke batas 100 MB sebesar 281.329 byte.
- **302 pengujian komputer lulus** di 43 kelompok. Nol gambar kosong dalam 144 pengambilan saat bergerak di mode Otomatis dan Hemat. Android Lint melaporkan 0 kesalahan dan 24 peringatan. Galeri lokal mencakup 124 tampilan simulasi.
- Belum ada instalasi, perubahan izin atau uji fisik Motorola untuk rilis ini. FPS nyata, GPS hutan atau gedung, panas, daya, kestabilan saat terkunci dan pemeriksaan data pribadi setelah pembaruan masih memerlukan perangkat.

---

# Haula 4.1.0 • kode 15

[Panduan dan cakupan](docs/tracking/haula-4.1.0.md) · [Katalog interaktif](docs/tracking/katalog.html) · [Riset dan lisensi](docs/tracking/RISET.md)

**99,743 MB** (99.743.247 byte). Bertambah 2.482.238 byte (2,55%) dari 4.0.0 kode 14 (97.261.009 byte). Tersisa 256.753 byte sebelum batas 100 MB desimal. Identitas paket `id.haula.trail`, sertifikat penandatangan dan daftar izin cocok dengan 4.0.0. Manifest tidak meminta `android.permission.INTERNET`. Tidak diperlukan berkas tambahan untuk menggunakan peta, citra, suara atau medan.

SHA-256 untuk `out/Haula.apk`

`a8d271b6cc7c30a235a493ef6b90719a9606b4aee54e1d67e9746e48d381401a`

**264 dari 264 pengujian komputer lulus** dalam 41 kelompok tanpa uji dilewati. Android Lint mencatat 0 kesalahan dan 30 peringatan.

- Seluruh 167 aset isi aplikasi dari APK 4.0.0 memiliki panjang dan SHA-256 yang sama. Tambahan satu arsip `earth.bin` sebesar 2.400.257 byte. Pengukuran memakai APK bertanda tangan, termasuk data dan kode dalam satu paket.
- `node scripts/verify-earth.mjs` memeriksa batas geografis dan ukuran 62 gambar JPEG. Pengolahan ulang 70 rekaman sumber untuk 53 area dan pengemasan JPEG dari cache lokal cocok per byte. SHA-256 atlas `ca824a4dcf5f5fec9e6a8bce09e13e57b0db3a699c7b0b74fdbb587157398cc5`.
- Pemeriksaan arsip peta setelah dekompresi membandingkan 93.786.558 byte. SHA-256 sama dengan acuan, `6cd421d5fb6632b5ab67a3e244d128de8f07709ce7ed1dd02d150e8508935e80`. Pemeriksaan isi jalur mencatat 548.676 garis, 7.577.795 verteks dan 602.554 titik lokasi.
- Pengujian logika dan layar Android API 34 di komputer memakai data simulasi. Skenario mencakup proyeksi dan rotasi, sentuhan, foto pada 2D dan 3D, relief tanpa foto, jeda GPX, tur lepas dan ikuti, pemeriksaan persiapan, pergantian jalur, favorit dan GPS. Galeri lokal menyimpan 112 pratinjau.
- Pengujian layar memakai varian debug. APK rilis diperiksa sebagai berkas. Belum ada instalasi, pemutakhiran dengan data pengguna atau pengujian langsung pada Motorola. Kelancaran saat bergerak, GPS di bawah vegetasi, baterai, suhu dan perekaman jangka panjang saat layar mati masih perlu diuji di lapangan.

## Riwayat Haula 4.0.0 • kode 14

[Petunjuk 4.0.0](docs/tracking/haula-4.0.0.md) · [Katalog interaktif](docs/tracking/katalog.html) · [Riset dan lisensi](docs/tracking/RISET.md)

**97,261 MB** (97.261.009 byte). Naik 114.688 byte (0,118%) dari 3.5.0 kode 13 (97.146.321 byte). Sisa ruang terhadap batas 100.000.000 byte sebesar 2.738.991 byte.

**233 dari 233 pengujian komputer lulus** dalam 36 kelompok tanpa uji dilewati. Android Lint mencatat 0 kesalahan dan 32 peringatan.

## Perubahan 4.0.0

- **Navigasi** menampilkan simpang, pemeriksaan GPX dan pilihan mengikuti setapak saat menyimpan sketsa. Pengguna dapat beralih ke GPX jalur keluar tanpa mengubah rencana utama atau membuat rekaman baru.
- **Medan** mendukung dua tampilan dengan indikator yang sama, kamera terbang, sudut mata, kontur, potongan melintang, simulasi cahaya dan perkiraan penghalang arah puncak.
- **Rekaman** memisahkan posisi terkini, titik andal dan titik sesuai jalur. Ada pengingat lokal, latihan, QR dengan pilihan isi dan salinan darurat. Aplikasi tidak mengirim pesan atau lokasi otomatis.
- **Persiapan dan riwayat** menghubungkan alat, regu, stok, berat sisa, jurnal, waktu tiap ruas dan peta frekuensi. Grafik perbandingan memanfaatkan kembali garis yang sama saat beralih antara jarak dan persentase. **Cari fitur** memuat 121 pintasan, termasuk 48 pintasan lama dan 73 kode pengembangan yang dapat membuka alat bersama.

Identitas paket `id.haula.trail`, sertifikat penandatangan dan daftar izin cocok dengan APK 3.5.0. Izin `android.permission.INTERNET` tidak diminta. Tidak ada pustaka atau data peta tambahan yang perlu dipasang.

Tidak ada pemasangan atau pengujian fisik 4.0.0 di Motorola. Perlu pengukuran lapangan untuk GPS di vegetasi rapat, waktu kunci satelit, ketepatan arah dan simpang, getaran, akurasi bayangan, frame rate dan suhu saat memutar dua peta, daya sepanjang hari, pengingat Android saat layar mati, mulai ulang perangkat, serta pemulihan setelah kehabisan daya. Pemindaian QR dengan kamera eksternal dan pembaruan langsung pada HP yang menyimpan arsip pengguna belum diuji.

[Periksa hasil dan bukti rilis](VERIFIKASI.md).

---

# Haula 3.5.0 • kode 13

[Petunjuk per fitur](docs/tracking/peta-gps-3.5.0.md) · [Katalog](RENCANA-FITUR.md) · [Riset dan lisensi](docs/tracking/RISET.md)

**97,146 MB** (97.146.321 byte). Turun 44.990 byte (0,046%) dari 3.4.0 kode 12 (97.191.311 byte).

**192 dari 192 uji komputer lulus** dalam 30 kelompok, tanpa uji yang dilewati. Android Lint mencatat 0 kesalahan dan 32 peringatan. Simulasi komputer memakai data buatan dan peta nasional. Belum ada pemasangan 3.5.0 atau pengujian fisik di Motorola. GPS di bawah vegetasi, penguncian layar, pemulihan setelah boot, kelancaran dan penggunaan daya selama perjalanan masih perlu diukur.

Pencarian 48 pintasan terhubung ke alur yang sudah ada. Perubahan utama mencakup simulasi medan 3D, kerapatan elevasi, jadwal bermalam, dua jejak, zona privasi, pengukuran GPS dan daya. Tidak ada dependensi baru, perubahan skema Room atau izin jaringan. [Hasil dan batas pemeriksaan](VERIFIKASI.md).

# Arsip Haula 3.4.0 • kode 12

[Perubahan per fitur](docs/tracking/peta-gps-3.4.0.md)

**97,191 MB** (97.191.311 byte). Turun 98.304 byte (0,101%) dari 3.3.0 kode 11.

**163 dari 163 uji komputer lulus**, tanpa uji yang dilewati. Android Lint mencatat 0 kesalahan dan 31 peringatan. Pengujian antarmuka memakai data simulasi dan peta Indonesia di komputer.

- **Pemutaran dan riwayat** mengikuti indikator sejak awal. Panah menunjukkan arah di dalam segmen yang sama. Geser atau putar peta untuk melihat sekitar selama simulasi. Tekan **Ikuti** untuk kembali.
- **Peta** menggunakan ulang gambar dasar yang sudah tersedia ketika berganti skala atau halaman. Pembaruan titik GPS, lingkaran akurasi dan indikator putar dipisahkan dari gambar dasar. Tekan tombol informasi untuk melihat sumber.
- **Bentang 3D** menampilkan perspektif berdasarkan elevasi wilayah. Lihat setapak, aliran air, puncak dan penanda yang tersedia. Skala tinggi awal 1×. **Ikhtisar** mempertahankan tampilan potongan medan.
- **GPS** membedakan posisi terakhir dari posisi baru. Kamera mengabaikan gerakan kecil sesuai ketidakpastian posisi dan skala peta. Perekam mempertahankan data dan penyaringan yang ada.

Pembaruan dari 3.3.0 ke 3.4.0 berhasil dipasang di Motorola Edge 60 Fusion. Pengujian fitur di HP belum dilakukan. Kelancaran peta, ketepatan GPS di bawah vegetasi, perekaman saat layar terkunci dan konsumsi baterai masih perlu diukur. [Hasil verifikasi](VERIFIKASI.md).

# Arsip Haula 3.3.0 • kode 11

Galeri lokal 3.3.0 di `out/pratinjau-3.3.0/index.html` · [35 fitur](docs/tracking/katalog.html)

**97,290 MB** (97.289.615 byte). Turun 335.863 byte (0,344%) dari 3.2.1 kode 10.

**153 dari 153 tes komputer lulus dalam satu putaran penuh**. Lint mencatat 0 kesalahan dan 31 peringatan. Pengujian Android menggunakan data simulasi di komputer.

- **Detail jalur** memberi jarak pada ikon katalog saat peta diperkecil. Warna profil membedakan turunan, landai, tanjakan dan terjal. Kecepatan pemutaran mulai 0,25×. Pembaruan kamera sentuh digabung menurut bingkai layar.
- **Medan 3D** menampilkan elevasi atau sudut lereng dengan garis GPX kontras. Setelah gerakan berhenti, gambar dapat mencapai 2.560 piksel pada sisi panjang ketika diperbesar di perangkat yang memadai.
- **GPX** mendukung perbandingan tiga profil dengan pilihan rentang, pembagian otomatis, sketsa yang bisa diedit, pemeriksaan akses dan aliran air, deteksi duplikat, gabung jalur dan ekspor tersamar.
- **Perjalanan** dilengkapi diagnostik GPS, titik rata-rata, kelompok penanda, statistik yang dapat disusun, simulasi waktu balik, ringkasan berkala, analisis kunjungan, sesi lintas hari, perbandingan dua rekaman dan kilometer sepatu.

[Katalog fitur](RENCANA-FITUR.md) mencakup 33 entri tersedia, termasuk fitur terdahulu, dan dua yang masih memerlukan verifikasi perangkat. Baca [panduan](PANDUAN.md) dan [batasan data](SUMBER.md).

---

# Haula 3.2.1 • kode 10

[APK arsip 3.2.1](.local/previous/Haula-3.2.1-code10.apk) · [40 gambar uji](out/pratinjau-3.2.1/index.html)

**97,625 MB** (97.625.478 byte). Berkurang 96.408 byte (0,099%) dari [3.2.0 kode 9](.local/previous/Haula-3.2.0-code9.apk).

- Gerakan peta bebas dengan satu atau dua jari, fokus sentuh tetap, putaran bersama zoom, skala pecahan, tombol utara dan pemulihan kamera. Penanda puncak dan nama pos Haula tegak setelah gerakan selesai. Lapisan tambahan menampilkan lingkar jarak, tangga dan jembatan bila tercatat.
- Pemutaran berbasis jarak mengikuti waktu bingkai. Play, jeda dan pilihan kecepatan tersedia pada profil dan layar penuh. Pos terlihat di grafik. Riwayat melukis garis yang sudah dilalui tanpa menyalin seluruh rekaman setiap langkah.
- Medan 3D berskala 0,6× sampai 8× dengan pergeseran, layar penuh, kisi adaptif, gambar HD dan kontur 10 sampai 200 meter. Tampilan dari titik pilihan mempertahankan jalur di area tersebut.
- [Katalog 35 fitur](docs/tracking/katalog.html) dan [riset sumber](docs/tracking/RISET.md) berada di luar APK. B06, B11 dan B14 telah diterapkan. P06 dan B12 terpenuhi sebagian. Lihat [status dan kriteria pengujian](RENCANA-FITUR.md).

**119 pengujian komputer lulus**, 0 gagal, 0 dilewati. Lint mencatat 0 kesalahan dan 31 peringatan. Tidak ada pemasangan USB, perubahan pengaturan HP atau uji GPS fisik pada versi ini. [Hasil lengkap](VERIFIKASI.md)

## Arsip Haula 3.2.0 • kode 9

[APK rilis](.local/previous/Haula-3.2.0-code9.apk) • **97,72 MB** (97.721.886 byte) • [SHA-256](.local/previous/Haula-3.2.0-code9.apk.sha256) • [Galeri lokal](out/pratinjau-3.2.0/index.html)

Perbandingan dengan [3.1.0 kode 8](.local/previous/Haula-3.1.0-code8.apk) menunjukkan penghematan bersih 225.280 byte (0,230%). Peta setelah dekompresi identik dan aset medan tidak berubah. APK tetap memakai `id.haula.trail`, sertifikat yang sama dan izin yang sama tanpa INTERNET. Tidak ada pemasangan ke HP dalam pengembangan ini.

- Gestur pratinjau dipisahkan dari gulir halaman. Uji sentuhan mencakup geser dua sumbu, ketuk garis, perbesar dengan dua jari, kembalikan seluruh rute, pemulihan kamera dan simulasi GPS yang diperbarui.
- Penjelajah GPX dan laporan rekaman memakai peta dengan grafik, sorotan ruas, tanjakan, penanda jarak, pos, perkiraan belokan dan simulasi waktu. Draf dan potongan memakai objek terpisah dari jalur sumber.
- Konfirmasi simpan memuat jumlah penanda setelah selesai mencocokkannya dengan jalur. [Contoh GPX](app/src/test/resources/Simulasi-Penjelajah.gpx) dipakai langsung dalam uji layar. Jangan gunakan lintasan simulasi untuk navigasi.
- Alat lapangan menggunakan koordinat lokal, katalog puncak dan sensor perangkat bila tersedia. Tidak ada jaringan, pustaka atau izin baru.
- 98 pengujian komputer lulus. Lint mencatat 0 kesalahan dan 31 peringatan. Sensor, daya, layar terkunci, GPS di bawah pepohonan dan pembaruan di perangkat nyata belum diuji untuk rilis ini.

Lihat [daftar fitur](FITUR.md), [cara memakai Haula](PANDUAN.md), [referensi dan lisensi](SUMBER.md), serta [laporan verifikasi](VERIFIKASI.md).

## Arsip Haula 3.1.0 • kode 8

[APK rilis](.local/previous/Haula-3.1.0-code8.apk) • **97,95 MB** (97.947.166 byte) • [SHA-256](.local/previous/Haula-3.1.0-code8.apk.sha256) • [Galeri](out/pratinjau-3.1.0/index.html)

Dibandingkan [3.0.0 kode 7](.local/previous/Haula-3.0.0-code7.apk), ukuran turun 823.296 byte. Paket `id.haula.trail`, sertifikat, izin Android dan skema Room tetap sama. Pengujian menggunakan komputer dan data contoh. **Tidak ada pemasangan ke perangkat pada tahap ini.**

- Peta kini memuat 81.278 rekaman tambahan untuk anak sungai dan akses kecil. Seluruh rekaman lama dan nilai medan 3.0.0 dipertahankan.
- Alat ukur, profil elevasi sketsa, lokasi dekat GPX, legenda, kendali layar pendek, panduan kemas dan status posisi terakhir tersedia secara offline.
- Semua 72 tes komputer lulus. Lint Android mencatat 0 kesalahan dan 31 peringatan. Uji lapangan, pemasangan di HP, pengujian GPU, konsumsi baterai dan ruang setelah pemasangan masih terbuka.

Lihat [hasil perbandingan dan batas uji](VERIFIKASI.md), [panduan](PANDUAN.md) dan [sumber serta lisensi](SUMBER.md).

---

## Arsip Haula 3.0.0 • kode 7

[APK rilis](.local/previous/Haula-3.0.0-code7.apk) berukuran **98,77 MB**. Paket `id.haula.trail` memakai tanda tangan pembaruan yang sama. [Checksum](.local/previous/Haula-3.0.0-code7.apk.sha256) sudah diperiksa. Peta nasional, jalur, medan dan suara tetap satu paket tanpa izin internet. Versi 3.0.0 kode 6 dicadangkan di `.local/previous/Haula-3.0.0-code6.apk`.

Haula 3.0.0 kode 7 sudah terpasang melalui USB di Motorola Edge 60 Fusion pada 28 Desember 2026 sebagai pembaruan dari kode 6. SHA-256 APK di HP cocok dengan berkas rilis. Kedua paket uji sudah dihapus dan hanya paket utama Haula yang tersisa.

Kode 7 meliputi pencarian GPS satu detik saat mulai dan pemulihan sinyal, penanda posisi terakhir pada peta serta jumlah satelit di Diagnostik. Semua 45 tes komputer lulus, lint Android 0 kesalahan dan 31 peringatan. Pada HP, satu titik GPS diterima pada uji pertama kode 6. Percobaan berikutnya yang mencakup layar terkunci dan uji kode 7 tidak memperoleh posisi. Perlu pengujian bergerak di luar ruangan dan di bawah vegetasi rapat.

Lihat [hasil dan batas uji](VERIFIKASI.md), [panduan](PANDUAN.md) dan [rujukan GPS](SUMBER.md).
