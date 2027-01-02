# Haula 4.3.0 · Pilih alat sesuai kebutuhan

[Lihat status 105 penyempurnaan](docs/tracking/status-4.3.0.md) · [Panduan 4.3.0](PANDUAN.md) · [Perbandingan rilis](docs/tracking/haula-4.3.0.md)

**Peta** memisahkan posisi GPS dari gerakan kamera. **Jelajahi jalur** menghubungkan grafik, globe dan medan pada kursor yang sama. **Peta dan grafis** di Pengaturan mengatur kualitas visual, kamera awal, laju tur dan pengukuran kelancaran. Perubahan pada cache, ketelitian gambar, kursor, penggunaan daya dan pembacaan aset bekerja melalui alat yang sudah tersedia. Daftar rilis memakai penomoran tersendiri.

[Peta, GPX dan persiapan 4.1.0](docs/tracking/haula-4.1.0.md) · [Daftar 73 pengembangan 4.0.0](docs/tracking/haula-4.0.0.md) · [Petunjuk lapangan](PANDUAN.md) · [Pemeriksaan versi](VERIFIKASI.md)

**Cari fitur** memuat 128 pintasan lokal yang juga dapat dicari berdasarkan kegunaan. E01–E06 membuka globe, citra gunung, lapisan 2D, tekstur 3D, cakupan dan tur. E07 memeriksa persiapan. Gunakan ikon bintang untuk menyematkan alat ke beranda. H01–H10 menyoroti peta dan simpang, H11–H18 penerimaan GPS, H19–H28 medan, H29–H38 orientasi dan pemulihan, H39–H46 riwayat pribadi, H47–H56 peralatan, H57–H66 interaksi di lapangan. S01–S07 melengkapi persiapan, air, akses, GPX cadangan, waktu, frekuensi, garis pandang dan pengingat. Beberapa kode membuka alat bersama dan sebagian mengatur perilaku otomatis.

## Katalog sebelumnya pada 3.5.0

Buka [katalog interaktif](docs/tracking/katalog.html), [panduan 3.5.0](PANDUAN.md) atau [hasil uji](VERIFIKASI.md). Setiap entri katalog memuat letak kode, pertimbangan penggunaan dan batas pengujian.

[Ringkasan fitur baru dan keterbatasannya](docs/tracking/peta-gps-3.5.0.md). Pada 3.5.0, Beranda dan Saya menyediakan **Cari fitur** untuk menemukan 48 pintasan lokal. Jumlah ini termasuk 35 butir katalog dan pintasan yang saling terkait.

| Tujuan | Tempat membuka |
| --- | --- |
| Membagi hari di jalur | Jelajahi jalur → Waktu → Bagi perjalanan per hari |
| Meninjau jarak tanpa penanda air | Detail jalur → Jarak antarpenanda air |
| Menyiapkan batas memberi kabar | Detail rencana → Kartu untuk kontak |
| Mengikuti pemutaran GPX di medan | Medan 3D → Putar 3D |
| Melihat resolusi sumber | Peta → Lapisan peta → Kerapatan elevasi |
| Menguji posisi dan waktu gambar | Saya → Diagnostik perangkat |
| Membandingkan daya dan kondisi | Laporan → Analisis rekaman → Sinyal & daya |
| Menyembunyikan area sebelum berbagi | Ekspor GPX tersamar → Pratinjau & zona tambahan |
| Melihat sudut dan warna lereng | Medan 3D → Warna lereng |
| Memutar jalur perlahan | Jelajahi jalur → Profil → Kecepatan putar → 0,25× |
| Mencari penyeberangan, tangga dan akses khusus | Detail jalur → Periksa jalur |
| Menyorot bagian dari dua atau tiga jalur | Bandingkan jalur → Progres atau Jarak → Bandingkan ruas |
| Memeriksa penerima tanpa menyimpan posisi | Diagnostik → Baca posisi sekarang |
| Menentukan kapan sebaiknya berbalik | Rekam → Statistik → Simulasi waktu kembali |
| Memperoleh pembaruan berkala | Pengingat perjalanan → Ringkasan otomatis |
| Memeriksa titik tersaring atau kunjungan | Laporan → Analisis rekaman |
| Meninjau sesi lintas hari dan membandingkan rekaman | Analisis rekaman → Per hari atau Dua jejak |
| Memotong kedua ujung sebelum berbagi | Ekspor GPX tersamar |

## Peta dan penelusuran

[Perubahan per fitur dari 3.3.0](docs/tracking/peta-gps-3.4.0.md) meliputi kamera pemutaran, gerak peta, GPS dan **Bentang** 3D. Gunakan **Ikhtisar** untuk tampilan potongan medan dan **Detail peta** untuk sungai serta setapak pada Bentang.

| Kebutuhan | Fitur |
| --- | --- |
| Periksa belokan | Cubit, putar dan geser bersamaan di peta 2D. Ketuk panah merah untuk kembali ke utara. |
| Tentukan posisi pos | Ketuk penanda di profil elevasi atau nama pos. Geser peta saat memutar untuk melihat sekitar. Pilih **Ikuti** untuk kembali. Pemilihan titik menjeda simulasi. |
| Ikuti perjalanan secara visual | Pilih laju dari 0,1× hingga 12× di Jelajahi jalur dan Riwayat. Pilih **Asli** untuk mengikuti waktu yang valid pada GPX. Segmen terputus tetap terpisah. |
| Periksa area sekitar | Pilih Lingkar jarak di Lapisan peta. Perbesar untuk melihat tangga dan jembatan bertanda. |
| Lihat kontur dan GPX | Buka Medan 3D, perbesar hingga 8×, lalu berhenti sejenak hingga HD muncul. Pilih garis kontur atau atur skala tinggi. |

[Panduan gerakan](PANDUAN.md) · [Hasil uji dan galeri lokal](VERIFIKASI.md) · [Rencana 10 prioritas dan 25 tambahan](RENCANA-FITUR.md)

Haula bekerja dari satu APK dan penyimpanan lokal. Jalur dapat diimpor dari GPX, digambar sendiri atau berasal dari rekaman di HP. Tidak diperlukan akun, koneksi, atau pengunduhan peta tambahan.

## Sebelum berangkat

| Kebutuhan | Buka | Yang tersedia dan batasnya |
| --- | --- | --- |
| Memilih wilayah | Peta, Cari, Gunung | Peta nasional, puncak, lokasi terdekat, penanda, dan pencarian koordinat. Kelengkapan nama dan akses bergantung pada sumber. |
| Menyiapkan lintasan | Peta → Koleksi | Impor GPX, sketsa, favorit, pencarian nama pos dan catatan, pengurutan, perbandingan dua jalur, salinan arah balik, ekspor. Sketsa menghubungkan titik langsung. |
| Meninjau seluruh jalur | Detail jalur → Jelajahi jalur | Peta bebas digeser, profil terhubung ke peta, penanda jarak, panah arah, titik tertinggi, titik terendah, simulasi, layar penuh. |
| Meninjau satu bagian | Ruas atau Tanjakan | Per 500 m, 1 km, 5 km, setiap segmen GPX, setiap tanjakan atau batas pilihan sendiri. Ruas dapat disimpan sebagai jalur baru. |
| Menilai medan | Peta → Lapisan, Medan 3D | Kontur perkiraan, bayangan relief, lereng GPX, mode malam, jalur setapak, anak sungai dan jalan kecil pada wilayah yang memiliki data. |
| Menemukan tempat istirahat | Detail jalur → Lokasi dekat jalur atau Jelajahi jalur → Pos | Pos, titik air, basecamp, kemah, shelter, penanda pribadi dan jarak dari jalur. Periksa akses serta kondisi di lapangan. |
| Menyusun jadwal | Jelajahi jalur → Waktu | Kecepatan datar, tambahan tiap 100 m naik, jeda, tanggal, WIB/WITA/WIT, waktu sampai pos dan tujuan, terbenam, draf rencana. |
| Menyiapkan barang | Peralatan → Rencana → Checklist | Inventaris, stok, berat, volume, pilihan barang, pemilik, kondisi, pengingat pemeriksaan, checklist khusus, simulasi isi tas, zona kemas dan konfirmasi per barang. |
| Mengatur perjalanan | Rencana | Templat, peserta, hari, aturan setempat, menu, biaya, anggaran, catatan, jadwal dan persiapan. Aturan dan harga tidak diperbarui dari internet. |
| Menjaga data | Saya → Cadangan lokal | Simpan salinan sendiri. Selesaikan rekaman sebelum melakukan pemulihan. |

## Saat berjalan

| Kebutuhan | Buka | Yang tersedia dan batasnya |
| --- | --- | --- |
| Mencatat jejak | Rekam | Perekaman dengan atau tanpa GPX, mode GPS, jeda dan lanjut, status satelit, estimasi daya, kunci sentuh, pengingat lokal. Membutuhkan izin lokasi untuk rekaman nyata. |
| Mengikuti jalur | Rekam → Peta atau Elevasi | Posisi terbaru atau posisi terakhir berlabel, jarak ke jalur, peringatan melenceng, pos berikut, sisa segmen, tanjakan dan bentuk belokan. Geser peta untuk memutus pemusatan otomatis. |
| Memeriksa titik di luar jalur | Jelajahi jalur → Periksa pusat peta | Bidik lokasi, pilih Baca titik. Lihat koordinat, estimasi elevasi, jarak, arah, beda tinggi dan proyeksi terdekat. Jarak garis lurus tidak menjamin jalan tembus. |
| Orientasi tanpa sinyal data | Alat lapangan → Arah, Puncak | Kompas, azimut balik, proyeksi koordinat, jarak dan arah puncak terdekat. Posisi dari acuan manual dapat digunakan tanpa GPS. |
| Menilai waktu terang | Alat lapangan → Cahaya | Fajar, terbit, terbenam, senja dan lama siang. Medan dan cuaca dapat mengubah cahaya yang tersedia. |
| Membaca sensor | Alat lapangan → Sensor | Sudut bidang HP dan perubahan tekanan bila sensor mendukung. Selisih tekanan juga dipengaruhi ketinggian. |
| Menandai tempat | Tekan lama di peta | Simpan nama, jenis, koordinat, catatan dan foto. Jadikan penanda tujuan dalam rekaman. |
| Mengikuti jejak pulang | Rekam → Kembali lewat jejak | Jejak yang sudah direkam menjadi acuan balik. Periksa batas segmen dan lokasi terakhir yang masih diketahui. |
| Membuka informasi darurat | Darurat | Koordinat, catatan medis, kontak dan senter SOS lokal bila didukung. Senter tidak memanggil atau menghubungi petugas. |

## Setelah selesai

| Kebutuhan | Buka | Yang tersedia dan batasnya |
| --- | --- | --- |
| Mengevaluasi jejak | Riwayat & jurnal → Laporan | Bandingkan jejak aktual dan rencana, jelajahi ulang titik yang diterima, putar ulang, lihat medan 3D. |
| Mengevaluasi barang | Laporan → Evaluasi barang & stok | Pemakaian, stok yang dikonfirmasi, cuaca aktual, foto, penilaian, catatan untuk pendakian berikutnya. |
| Mendokumentasikan pendakian | Laporan → Ekspor lokal | GPX, CSV GPS mentah dan kartu PNG ditulis ke berkas pilihan sendiri. Berkas dapat memuat koordinat. |
| Meninjau perkembangan | Saya → Statistik pribadi | Kalender, capaian, puncak dan biaya sesuai data yang telah dicatat. |

## Cakupan

- Status penutupan jalur, izin, kuota, harga, lalu lintas dan cuaca waktu nyata memerlukan informasi baru dari luar APK. Haula menyediakan ruang pencatatan manual.
- Tidak ada pelacakan orang lain, obrolan, sinkronisasi awan, siaran lokasi atau pengiriman SOS otomatis. Pengguna mengendalikan berkas dan tindakan berbagi sendiri.
- Penelusuran hanya memakai geometri yang tersedia. Haula tidak menghitung lintasan otomatis melalui jaringan jalan, tidak memastikan izin melintas, dan tidak memperkirakan keterlihatan puncak dengan kamera.
- Data peta nasional menyimpan pilihan unsur untuk pendakian. Tidak ada citra satelit atau seluruh bangunan Indonesia. Titik GPX dan detail jalur dalam arsip 3.1.0 dipertahankan pada rilis ini.
- GPS tetap memerlukan penerimaan satelit. Di bangunan, lembah dan vegetasi rapat, pembacaan dapat terlambat atau tidak tersedia. Selalu bedakan posisi GPS baru, posisi terakhir, titik pilihan, dan pusat peta.

Lihat [cara penggunaan](PANDUAN.md), [asal data dan rujukan pengembangan](SUMBER.md), serta [hasil dan batas pengujian](VERIFIKASI.md).
