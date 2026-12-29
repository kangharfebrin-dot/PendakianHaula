# Haula 3.4.0 • kode 12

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
