# Haula 4.3.0 · Peta dan rekaman pendakian

[Pelacakan 105 butir](status-4.3.0.md) · [Panduan](../../PANDUAN.md) · [Pemeriksaan](../../VERIFIKASI.md) · [Rujukan teknis](riset-4.3.0.md) · [Sumber dan lisensi](../../SUMBER.md)

## Menyiapkan dan meninjau pendakian

| Kebutuhan | Langkah di Haula | Batas hasil |
| --- | --- | --- |
| Memeriksa jalur sebelum berangkat | **Jelajahi jalur → angka kecepatan → Kendali tur**. Tandai A lalu B pada segmen yang sama. Coba arah balik dan tur adaptif. | Kecepatan simulasi dapat disesuaikan. **Asli** mengikuti waktu di GPX yang memiliki cap waktu. |
| Melihat sisi lain punggungan | Buka **Medan 3D**, pilih kamera, tahan titik pada lereng, lalu buka **Potongan melintang** atau **Bandingkan permukaan**. | Kemiringan dan arah berasal dari sampel elevasi. Tepi jurang yang lebih kecil dari jarak sampel bisa tidak terlihat. |
| Menjaga orientasi saat mencari lokasi | Tekan **Lokasi saya**. Geser untuk melihat sekitar dan tekan lagi untuk kembali. Gunakan **Langit dan sinyal** pada diagnostik GPS. | Ikon posisi terakhir dan petunjuk langkah diberi tanda terpisah. Sketsa langkah tidak ikut dihitung sebagai posisi GPS. |
| Meninjau rekaman | Bandingkan **Laju stabil** dan **Antartitik** di laporan. Pilih **Analisis rekaman → GPS → Bandingkan dengan setapak peta**. | Selisih dari setapak terdekat mengukur perbedaan dua sumber. Setapak sesungguhnya bisa belum tergambar atau berada di cabang lain. |
| Membandingkan beberapa gunung | Di **Jelajahi Bumi**, tambahkan hingga delapan gunung ke tur dan simpan sudut kamera. | Tersedia 40 favorit lokal. Citra yang lebih rinci terbatas pada 53 area gunung. |
| Mengurangi gangguan di lapangan | Atur posisi tombol, kontras, transparansi dan waktu sembunyi di **Peta dan grafis → Kontrol**. Geser urutan angka sesuai mode perjalanan. | Pengaturan tampilan dan profil kinerja berlaku di dalam Haula. |

## Cara membaca informasi GPS

- **Awal rekaman.** Perekam dapat menunggu sebentar untuk memastikan posisi pertama yang lemah atau bergerak tidak wajar. Bacaan yang disaring tetap tersedia untuk ditinjau. Ketelitian dari HP adalah perkiraan perangkat.
- **Bergerak perlahan.** Gerak yang belum cukup jauh untuk menambah simpul dapat memperbarui penunjuk dan laju. Deteksi langkah menyesuaikan ambang gerak. Bacaan GPS yang datang terlambat tidak memakai langkah dari masa sesudah pengukuran.
- **Posisi tertahan.** Pengulangan koordinat saat diam dapat terjadi secara wajar. Bila langkah atau laju yang meyakinkan terus terdeteksi di koordinat yang sama, Haula menandai posisi terakhir dan menghentikan panduan dari bacaan tersebut. Arah dan jarak tidak dilanjutkan dengan titik rekaan.
- **Putus sinyal.** Jika posisi yang dapat dipakai terputus lebih dari tiga menit dan perpindahannya melebihi batas yang mengikuti akurasi, Haula membuat segmen baru. Batas waktu juga memperhitungkan interval GPS. Jeda pengguna tetap memisahkan segmen.
- **Ketinggian.** Haula menggunakan ketinggian terhadap muka laut bila tersedia, memperhalus lonjakan vertikal dan menggunakan barometer sesuai dukungan perangkat. Pengganti dari model elevasi diberi tanda estimasi. Sumber dan waktu pengukuran yang berbeda dapat menghasilkan angka berbeda.
- **Laporan lama.** Grafik stabil memakai jendela waktu, mengabaikan lonjakan saat akuisisi yang langsung mereda dan berhenti pada jeda panjang. Pilihan antartitik memperlihatkan perubahan per pasangan. Buka **Rincian waktu dan laju** untuk membandingkan rata-rata berdasarkan waktu bergerak, aktif dan keseluruhan. Jeda dan celah juga meliputi gerak pelan serta durasi tanpa titik. Perubahan tampilan tidak menulis ulang jarak, waktu, koordinat atau elevasi lama.
- **Ekspor lokal.** Ekspor CSV tetap tersedia saat semua bacaan tersaring. Delapan kolom asli dipertahankan. Lintang selatan dan elevasi negatif dapat dibaca kembali sebagai angka tanpa melepas tanda petik tambahan. File memuat waktu dan lokasi asli.
- **Perbandingan peta.** Haula mencari garis terdekat dalam 75 m, tanpa menempelkan titik ke garis itu. Angka di atas 25 m dipakai untuk memilih bagian yang perlu dilihat. Untuk rekaman panjang, hingga 2.400 sampel mencakup awal dan akhir. Titik tanpa acuan atau yang terlewat karena batas kerja dilaporkan terpisah. Acuan geometri tidak menentukan hak akses.

Untuk **Gunung Andong di Magelang**, [Pariwisata Jawa Tengah](https://visitjawatengah.jatengprov.go.id/id/artikel/gagal-move-on-mendaki-gunung-andong) mencantumkan ketinggian 1.726 m dan membedakan puncak Andong, Makam, Jiwa dan Alap-alap. Di titik katalog Andong, model bawaan menghasilkan sekitar 1.712 m. Perbedaan ini ditampilkan berdampingan. Tidak ada penambahan tetap 14 m ke profil, penggantian elevasi GPX, atau pemindahan penanda. Entri lain bernama Andong tetap terpisah.

## Perubahan tampilan dan kinerja

- Sebelum memuat detail tambahan, Haula memprioritaskan area yang sudah terlihat. Pada saat zoom berubah, garis yang sudah terbaca dapat ditampilkan sementara hingga dua tingkat dari skala asal. Data asli pada skala tujuan selalu didahulukan, termasuk ketika tidak ada setapak. Peta nasional dibaca menjadi potongan sesuai kebutuhan memori. Pembesaran tetap bisa membutuhkan pembacaan lokal. Bila belum ada ubin di pinggir layar, tampilan dapat memakai relief asli yang sudah terbaca. Permintaan detail di area itu tetap berjalan. Peta mempertahankan label peringatan GPS ketika digeser dan mengalokasikan ruang terpisah untuk penunjuk kisi elevasi.
- Kursor tur dapat bergerak saat peta digeser. Menggeser angka kecepatan hanya berlaku di tombol itu. Tombol pergantian tampilan membawa status pemutaran, arah, kecepatan, kursor dan bagian ulang. Masuk latar belakang tetap menjeda tur.
- Globe menyesuaikan sumber, cahaya dan ukuran tekstur dengan wilayah, skala dan dukungan perangkat. Ketersediaan foto tidak bertambah dengan memperbesar gambar. Kemiringan kamera merupakan perspektif virtual.
- Medan memakai elevasi yang sama saat beralih sudut kamera, meninjau lintasan dan membandingkan permukaan. Gambar diam dapat mencapai sisi panjang 3.072 piksel pada kondisi yang mendukung. Tampilan bergerak menyesuaikan resolusi untuk menjaga kelancaran. Uji OpenGL ES bersifat pilihan dan terpisah dari penggambaran medan utama.
- Pekerjaan gambar dibatasi ketika merekam, kehabisan ruang memori atau perangkat memanas. Pengukuran lokal bisa mencakup bingkai terlambat, memori dan waktu GPU jika tersedia. Data tersebut tidak dikirim keluar perangkat.

## Rilis dan data

Satu APK bertanda tangan berukuran **99.681.807 byte** atau **99,681807 MB** desimal. Ukuran 4.2.0 adalah 99.718.671 byte. Selisih −36.864 byte. Tersisa **318.193 byte** sebelum batas 100 MB desimal. Paket id.haula.trail mempertahankan sertifikat dan daftar izin 4.2.0. Manifest tidak mencantumkan android.permission.INTERNET. Peta, elevasi, koridor dan atlas berada di dalam APK.

Pemeriksaan mencakup 168 aset dan 9 klip suara. Arsip peta Indonesia tetap 60.902.524 byte dan model elevasi tetap 32.037.796 byte. Keduanya identik dengan 4.2.0.

Ikhtisar nasional menyusut dari 317.998 menjadi 180.275 byte di dalam APK. Seluruh 725 poligon dan 48.537 titik dapat direkonstruksi tanpa perubahan. Penghematan pada entri ikhtisar mencapai 137.723 byte. Kode DEX terkompresi bertambah 87.630 byte. Selisih ukuran akhir juga mencakup bagian APK lainnya dan penyelarasan.

Pemeriksaan arsip jalur menghitung 536.312 objek yang dilindungi dari penyederhanaan dan 7.577.795 simpul. Atlas lokal tetap berisi 62 gambar, 53 area puncak dan 70 tampilan. Resolusi sumber citra tidak bertambah.

SHA-256 APK 4.3.0 • `3823109ba78b594bd8331ac71c7598ad93eea24482b96b5f4a090588aa892ff1`

## Hasil pengujian

382 dari 382 pengujian komputer lulus dalam 56 kelompok. Seluruh 302 pengujian 4.2.0 lulus kembali, ditambah 80 pengujian baru. Tidak ada pengujian yang dilewati. Android Lint melaporkan 0 kesalahan dan 24 peringatan.

Pengujian mencakup penerimaan GPS simulasi, filter gerak, peringatan dan pemusatan ulang saat merekam, jejak lama, ekspor CSV, pemulihan cadangan, peta diputar sambil zoom berbalik arah, Jelajah Bumi, perpindahan tur GPX dan permukaan 3D. Pada 144 bingkai peta tidak ada gambar kosong atau bagian layar kosong di 1.728 bagian yang diperiksa. Median kelima ukuran tur bertekstur membaik. Median peta 2D dan putaran medan lebih lambat di komputer, terutama peta dalam mode Hemat.

### Kelancaran gambar di komputer\n\nEmpat skenario gerak dijalankan pada kedua versi di komputer yang sama. Acuan 4.2.0 memakai uji tersendiri. Angka 4.3.0 diambil langsung dari rangkaian uji akhir. Waktu disajikan dalam milidetik. Semakin kecil semakin cepat. Nilai positif di kolom selisih berarti median 4.3.0 lebih lambat. P95 menunjukkan batas waktu yang mencakup sekitar 95% sampel.\n\n| Tampilan | Piksel | Sampel | Median 4.2 | Median 4.3 | Selisih | P95 4.2 | P95 4.3 |\n|---|---:|---:|---:|---:|---:|---:|---:|\n| Peta 2D · Otomatis | 390 × 750 | 72 | 32,00 | 32,32 | +0,32 | 52,37 | 56,52 |\n| Peta 2D · Hemat | 390 × 750 | 72 | 25,75 | 67,07 | +41,32 | 43,09 | 187,53 |\n| Medan 3D · Putaran | 312 × 480 | 120 | 13,71 | 18,47 | +4,76 | 21,79 | 20,51 |\n| Medan bercitra · Tur | 215 × 480 | 100 | 17,24 | 16,01 | -1,23 | 23,84 | 20,22 |\n| Medan bercitra · Tur | 242 × 540 | 100 | 19,17 | 12,36 | -6,81 | 22,40 | 18,35 |\n| Medan bercitra · Tur | 323 × 720 | 100 | 14,70 | 13,47 | -1,23 | 17,62 | 15,66 |\n| Medan bercitra · Tur | 404 × 900 | 100 | 20,77 | 19,32 | -1,45 | 24,25 | 23,65 |\n| Medan bercitra · Tur | 431 × 960 | 100 | 22,96 | 20,88 | -2,08 | 28,27 | 26,33 |\n\nPada uji peta 4.3.0 terdapat 0 gambar kosong dari 144 bingkai dan 0 bagian kosong dari 1.728 bagian layar. Skenario meliputi geser cepat, putar dan pembalikan arah zoom. Hasil medan juga dibandingkan per piksel antara penggambaran tunggal dan paralel. Angka tertinggi pemakaian memori Java yang disampel saat tur adalah 332 MiB pada proses uji di komputer.\n\nPeta 2D mengukur perubahan kamera dan gambar ke kanvas perangkat lunak. Tur mengukur pembuatan permukaan bertekstur oleh CPU. Beban komputer dapat berbeda antarpercobaan. Angka ini belum mengukur penyajian bingkai di HP.

## Batas verifikasi

Belum ada pemasangan atau uji fisik 4.3.0 pada Motorola. Keakuratan GPS di vegetasi rapat, jalur pulang yang bertumpuk, kemampuan sensor, kinerja GPU, waktu bingkai layar, suhu, daya dan pemulihan ketika layar terkunci tetap perlu diuji pada perangkat. Riwayat lama tidak diubah. Peningkatan versi pada HP yang berisi riwayat pribadi belum divalidasi.

Panduan pengujian dan salinan layar simulasi tidak memuat rekaman pribadi. Hasil pengujian sintetis tidak menetapkan besar galat GPS pada pendakian tertentu.
