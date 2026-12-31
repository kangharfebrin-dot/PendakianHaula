# Haula 4.2.0 · Peta, tur dan medan

[82 butir dan bukti uji](status-4.2.0.md) · [Panduan penggunaan](../../PANDUAN.md) · [Riset beserta lisensi](riset-4.2.0.md) · [Verifikasi](../../VERIFIKASI.md)

## Membaca rilis ini

Haula tetap satu aplikasi Android dengan identitas `id.haula.trail` dan kode versi 16. Peta nasional, model elevasi, citra, katalog dan panduan suara ada di dalam paket. GPX hanya diperlukan untuk memasukkan rute pribadi. Aplikasi tidak meminta izin internet. Atribusi tetap dapat dibuka melalui informasi peta.

**99.718.671 byte** atau **99,718671 MB** dalam hitungan desimal. APK 4.1.0 kode 15 berukuran 99.743.247 byte. Perubahan bersih −24.576 byte. Selisih ke batas 100.000.000 byte sebesar 281.329 byte. APK lokal berada di `out/Haula.apk` dan checksum di `out/Haula.apk.sha256`. Salinan lokal, kunci dan aset pembangunan berukuran besar tetap mengikuti pengecualian Git proyek.

| Komponen di dalam APK | 4.1.0 | 4.2.0 | Pemeriksaan |
|---|---:|---:|---|
| Peta vektor Indonesia | 60.902.524 | 60.902.524 | SHA-256 sama dan semua blok dapat dibaca |
| Elevasi dasar | 32.037.796 | 32.037.796 | SHA-256 sama |
| Elevasi koridor | 594.883 | 594.883 | SHA-256 sama dan simpul sesuai sumber |
| Citra satelit | 2.400.257 | 2.400.257 | SHA-256 sama dan 62 gambar dapat dibaca |
| Nama dan posisi 21.193 puncak, setelah kompresi ZIP | 266.026 | 208.078 | Isi TSV dipulihkan per byte dalam urutan semula |
| Nama dan posisi 3.141 tempat, setelah kompresi ZIP | 38.826 | 26.231 | Isi TSV dipulihkan per byte dalam urutan semula |

## Pengalaman sebelum dan sesudah

| Bagian | Perilaku yang ditinjau di 4.1.0 | Penyempurnaan di 4.2.0 |
|---|---|---|
| Peta utama | Kamera dan penerimaan posisi terlalu terkait. Menjelajah manual dapat menghilangkan penanda. | Lokasi diperbarui selama peta aktif dan izin tersedia. Kamera bebas, utara dan arah HP terpisah. Titik yang keluar dari layar digantikan panah tepi. |
| Peta saat diputar dan diperbesar | Saat penyangga gambar berubah ukuran atau tertinggal beberapa tingkat zoom, tepi bisa menjadi kosong. | Hitung ulang cakupan tampilan lama pada skala baru. Gunakan ubin asli tersimpan menurut koordinat, lalu perbarui hanya area yang siap. |
| Lokasi Saya | Menunggu penetapan posisi baru dan berpindah mendadak dari wilayah jauh. | Manfaatkan posisi layak yang tersedia. Tampilkan status dan usia jika lama. Tiba di area tujuan terlebih dahulu kemudian selesaikan gerak pendek. |
| Globe | Momentum dan margin tepi 8,7% sudah ada. Ukuran label bergantung pada gambar dasar. | Orbit gunung, label terpisah pada resolusi layar, pemilihan wilayah dan margin 12,5% per sisi pada tur dekat. |
| Tur | Penerusan indeks sudah ada pada beberapa perpindahan menuju medan. Jalur lain dapat kembali ke titik terdekat atau awal. | Indeks pecahan juga dipertahankan saat kembali dan setelah kamera dilepas. Kursor, arah dan laju dibawa ketika berganti tampilan. Pemutaran dapat dimulai lagi dari titik tersebut. |
| Medan | Batas pratinjau bergerak sekitar 528 piksel. Teks dan jalur ikut diperkecil. | Anggaran adaptif dan gambar vektor terpisah, dengan pemeriksaan kedalaman. Tersedia ikhtisar, drone, sudut mata, sinematik, ikuti dan bebas. |
| Kontrol | Beberapa pilihan dan indikator bersaing dengan ruang peta. | Panel grafis terpusat, akses dari lapisan, tampilan lanskap yang lebih ringkas, tombol kembali di atas dan tombol lokasi yang dapat dijangkau. |

### Peta utama

Nama puncak, penanda tempat, panah jalur, jarak GPX dan titik awal serta akhir digambar terpisah pada skala layar. Setiap titik diproyeksikan ulang mengikuti pusat, sudut dan zoom saat ini. Ketika gambar dasar belum selesai, nama dan angka tetap tegak. Petunjuk jarak dari rute sebelumnya disaring saat berpindah GPX. Nama yang melekat pada gambar dasar, misalnya angka kontur, masih bisa terlihat miring atau kurang tajam sesaat selama putaran cepat.

Gambar dasar dan indikator GPS memiliki siklus sendiri. Titik lokasi dianggap baru di peta ketika bacaan satelit berusia 0–12 detik dan ketelitian yang dilaporkan berada di atas nol hingga 48 m. Posisi visual lama memerlukan koordinat sah, waktu monoton yang masuk akal dan ketelitian hingga 150 m. Rekaman dan navigasi mempunyai penyaring sendiri. Perpindahan kecil penanda dihaluskan di layar. Koordinat asli tetap disimpan oleh perekam.

Peta menyimpan pusat, skala dan sudut kamera utama tanpa waktu GPS dan nama. Ubin bersama hanya berisi gambar dasar. Penanda pribadi dan jejak disusun di lapisan terpisah. Batas memori cadangan adalah nilai terkecil antara 20 MiB dan 1/14 heap maksimum, lalu menyusut saat memori bebas turun. Peta mendahulukan bagian yang terlihat. Ketika ubin dasar masih diproses, pekerja lapisan menyiapkan blok elevasi yang tampak. Dengan cara ini, ubin yang tiba selama perhitungan kontur dapat ikut tergambar tanpa menunggu pengulangan berikutnya. Setelah gambar asli tersedia dan memori mencukupi, peta dapat menyiapkan hingga tiga bagian ke arah gerak. Saat mulai di lokasi baru, peta utama juga dapat menyimpan hingga empat bagian yang cakupannya lebih luas untuk putaran pertama. Keduanya masuk batas memori yang sama. Saat ruang menipis, prioritas khusus tepi dilepas. Mode Hemat meniadakan permintaan prediktif. Peta utama memakai penyangga selebar diagonal jika taksirannya tidak melebihi seperempat batas memori Java dan masih menyisakan lebih dari 84 MiB. Jika ruang terbatas, penyangga biasa diperluas saat peta diputar. Penyangga tampilan ini terpisah dari cadangan ubin. Navigasi tetap bisa menuju wilayah yang belum tersimpan. Membuka wilayah baru tetap membutuhkan pembacaan lokal.

### Globe dan tur

Citra beralih dari dunia ke Indonesia dan ke kawasan gunung sesuai cakupan. Lapisan teks, GPX dan posisi memiliki ukuran layar sendiri. Gerakan membawa sedikit ruang tambahan di luar layar pada zoom dekat. Tur mengikuti arah perjalanan dengan pandangan ke depan dan memperhitungkan tikungan. Pos, grafik dan kursor memakai indeks jalur yang sama. Pemutaran mundur, per segmen, pengulangan dan pilihan waktu asli tidak menambah penghubung pada jeda GPX. Kecepatan awal 0,5× adalah pengali simulasi. Pilihan Asli memakai waktu yang tercatat jika valid.

Peralihan kembali mengikuti berlangsung sekitar 350 ms di peta 2D, 345 ms di globe dan 350 ms pada sudut medan yang mendukungnya. Durasi adalah nilai rancangan. Kamera boleh langsung pindah bila titik tujuan jauh, segmen terputus atau model medan berubah. Posisi kamera dan kursor dibedakan agar garis antarsegmen tidak disalahartikan sebagai jalur. Ada pilihan kembali setelah delapan detik tanpa sentuhan.

### Medan dan grafis

| Kondisi | Kebijakan sisi panjang |
|---|---|
| Ruang terbatas atau hemat | 480 atau 540 piksel. Penyesuaian waktu olah juga dapat memilih 492 atau 600. |
| Normal | 720 piksel |
| Memadai | 900 piksel pada HD atau setelah rangkaian gambar cepat dalam mode otomatis. Ultra mencapai 960. |
| Diam | Hingga 2.048 piksel |
| Diam, dekat dan tersedia ruang | Hingga 2.560 piksel |
| Informasi di atas medan | Vektor pada ukuran layar, diuji terhadap kedalaman proyeksi yang sama |

Batas piksel total, rasio layar dan ruang memori dapat menghasilkan sisi yang lebih pendek. Tiga gambar berturut-turut di atas 36 ms mengurangi beban. Dua belas gambar di bawah 21 ms memberi kesempatan menaikkannya. Tekstur sudut rendah mendapat penyaringan tambahan ketika diam. Cahaya lokal dihitung dari bentuk lereng. Bayangan detail memeriksa penghalang menurut arah matahari. Siluet dibaurkan terhadap langit tanpa mengubah kedalaman.

Program grafis Android dipakai pada kanvas perangkat keras yang mendukungnya untuk proyeksi globe jauh dan penyaringan gambar. Jalur cadangan menggunakan gambar yang dihitung di latar. Geometri medan dan pemeriksaan kedalaman tetap dihitung pada CPU. Untuk bentang dari atas dengan sedikitnya 198.000 piksel, gambar dapat dibagi menjadi dua bidang berdampingan pada perangkat yang memiliki cukup inti prosesor dan ruang memori. Urutan segitiga dan perbandingan kedalaman tiap piksel sama. Kedua bagian selesai sebelum memori dipakai lagi, termasuk saat tugas dibatalkan. Sudut mata dan model dengan dinding tetap diproses berurutan karena memakai titik sementara yang sama. Anggaran gambar tidak mengubah laju perekam, berkas GPX maupun elevasi.

Tampilan HD tidak menambah informasi survei. Atlas berisi satu gambar dunia, delapan bagian regional dan 53 kawasan rinci. Di puncak tercakup, citra berukuran sekitar 20 m per piksel. Di luar cakupan rinci, gunakan keterangan sumber pada layar. Relief tidak menggambarkan kondisi aktual pepohonan atau bangunan. [Batas data dan hak penggunaan](../../SUMBER.md) tetap berlaku.

## Alur lain yang ditinjau

| Halaman | Penyempurnaan dan titik pemeriksaan |
|---|---|
| Beranda dan pencarian | Ikon pintasan dan teks diperbesar. Pencarian nasional bekerja di latar. Saat hasil belum siap, indikator dibedakan dari hasil kosong. |
| Inventaris | Jumlah siap dan perlu diperiksa mengikuti tanggal. Filter memberi jumlah hasil dan cara kembali ke semua barang. |
| Checklist | Status kemasan dapat dibaca oleh layanan aksesibilitas. Tekan nama untuk rincian dan centang untuk menandai barang. Area centang membesar pada mode sarung tangan. |
| Persiapan dan riwayat | Persiapan membuka langsung daftar barang yang masih kurang. Riwayat mengabaikan spasi tepi pada pencarian dan membedakan daftar kosong, favorit kosong dan jurnal kosong. Pengguna dapat mengembalikan seluruh hasil. |
| Statistik dan perekaman | Peran judul, indikator kemajuan dan tombol dibagikan oleh komponen umum. Posisi rekaman yang sudah lama dikenali sebagai posisi terakhir. |
| Keselamatan dan pengaturan | Pesan kesalahan bisa digulir, pilihan tunggal diberi status aktif dan baris sakelar bisa ditekan. Konfirmasi penggantian data tetap diperlukan. |
| Tema dan tata letak | Warna ikon dikelompokkan menurut fungsi. Menu aktif, terang, malam, lebar layar dan ukuran huruf ikut menentukan tampilan. Kontrol cepat tur di globe berada dalam satu baris pada layar mendatar yang cukup lebar. |

Penyempurnaan di luar 82 butir mencakup alur di atas, label ukuran fisik sel Plus Code pada pembesaran tinggi, pemeriksaan dua rilis, pembanding katalog, serta galeri lokal. [Katalog lama](katalog.html) tetap memuat pintasan terdahulu. Satu pintasan bisa memiliki beberapa perbaikan perilaku otomatis.

## Masalah yang ditemukan dan ditangani

- Rotasi disertai perubahan zoom dapat membuka sisi kosong. Perhitungan transformasi dan penyangga tepi diperbaiki. Uji mengambil sampel layar di tengah gerakan, termasuk sebelum ubin rinci selesai. Pengecekan sudut sempat menemukan bagian kosong kecil yang lolos dari pemeriksaan satu layar penuh. Uji berikutnya juga menemukan enam gambar hampir kosong ketika ukuran penyangga berubah pada saat gambar lama selesai. Peta kini mencocokkan ukuran gambar yang telah selesai dengan ruang yang sedang ditampilkan. Ruang putar peta utama disiapkan sejak awal bila memori cukup. Cara ini juga berlaku dalam mode Hemat, karena menunggu putaran pertama sempat memunculkan segitiga kosong di sudut. Mode Hemat tetap mematikan permintaan prediktif. Ketika tata letak akhir mengembalikan ukuran sempit atau ruang memori pulih setelah peta dibuka, Haula memeriksa lagi ukuran pada saat gambar akan ditampilkan.
- Penyangga 863 × 863 pada layar 390 × 750 menempatkan peta di antara dua piksel. Pada pembesaran bulat dengan utara di atas, penyaringan tambahan membuat inti warna jalur menipis. Setiap sisi penyangga kini dibulatkan sesuai dimensi layar sehingga tepinya jatuh tepat di piksel. Uji membandingkan tampilan setelah gaya yang diminta selesai digambar. Pada posisi Merbabu yang sama, jumlah piksel yang cocok dengan warna inti jalur naik dari 20 menjadi 320 setelah ukuran penyangga disesuaikan menjadi 864 × 864. Angka ini memeriksa ketajaman garis pada skenario itu saja. Jumlah jalur di sumber tetap sama.
- Saat menata ulang lingkup gambar kontur, nilai DPI sempat terpakai sebagai ketebalan garis hingga menutupi peta. Skala piksel tampilan kini dipakai secara eksplisit. Uji tetap untuk 160 dan 640 DPI memeriksa bahwa data yang sama dalam bidang gambar yang sama menghasilkan piksel identik ketika hanya metadata DPI berubah.
- Menggeser peta dahulu dapat melepaskan penerima GPS. Penerima sekarang mengikuti izin dan siklus layar, sedangkan gestur hanya mengubah kamera. Pembaruan posisi tidak membuang ubin.
- Bacaan perkiraan pasif yang lebih baru dapat menutupi bacaan satelit yang masih memenuhi syarat. Uji menggunakan dua posisi sintetis berbeda. Usia dan sumber dibedakan agar lokasi lama tidak masuk ke navigasi sebagai posisi baru.
- Arah kompas yang kurang andal perlu dikenali. Kualitas sensor menentukan kapan arah ditampilkan, termasuk ketika peta diputar.
- Berpindah tampilan pada jalur keluar dan kembali yang bertumpuk bisa memindahkan kursor ke sisi lain. Indeks titik pecahan dibawa bersama arah dan pilihan tur. Penanda simulasi dibedakan dari GPS. Arah berbalik dengan benar meskipun segmen hanya 1,5 m.
- Pada layar pendek, kontrol dan label globe dapat menutupi jalur. Lebar dan posisi kontrol sekarang dipertimbangkan saat memilih label dan menata penggeser.
- Gambar medan resolusi tinggi yang terlambat dan pekerjaan cahaya yang dibatalkan tidak boleh menimpa posisi kamera baru. Permintaan digabung dan hasil diperiksa lagi sebelum ditampilkan.

## Pengemasan dan ukuran

Versi pengembangan membaca TSV biasa. Saat membuat rilis, [pengemas lokal](../../scripts/catalog.mjs) menulis kolom HCT1. Selisih koordinat ditulis sebagai bilangan bulat bertanda dalam satuan sepersejuta derajat. Urutan byte rendah dan tinggi dikumpulkan per kolom agar lebih mudah dikompresi. [Pembaca Kotlin](../../app/src/main/java/id/haula/trail/CatalogStream.kt) mengembalikan isi aslinya termasuk Unicode, kolom kosong, urutan data, enam angka desimal dan akhir baris. Pengujian membandingkan semua byte, termasuk pada versi yang telah dimasukkan ke APK.

| Pengukuran A/B kode 4.2.0 | TSV biasa | Katalog padat |
|---|---:|---:|
| Dua entri katalog di ZIP | 304.852 | 234.309 |
| Kode DEX terkompresi | 2.118.495 | 2.119.745 |
| Sisa paket beserta penyelarasan dan tanda tangan | 97.369.052 | 97.364.617 |
| APK bertanda tangan | 99.792.399 | 99.718.671 |

Penghematan awal 51.150 byte adalah hasil simulasi. Pengemasan aktual menghemat 70.543 byte untuk data katalog dan **73.728 byte bersih** untuk seluruh APK 4.2.0. Kode DEX terkompresi bertambah 1.250 byte. Bagian paket lain, termasuk ruang penyelarasan, berkurang 4.435 byte, sehingga penghematan bersih pada pasangan APK ini melebihi selisih data katalog. Perbandingan ini memakai rilis kontrol yang dapat dibuat lagi dengan [Measure-Catalog.ps1](../../scripts/Measure-Catalog.ps1). Perbedaan dua APK Haula antarversi juga mencakup seluruh penambahan fitur.

- Peta, elevasi dasar, koridor dan citra sudah dikemas khusus untuk akses per bagian. Keempat arsip dipertahankan identik agar pembaca dapat langsung mengakses bagian yang dibutuhkan.
- R8, penghapusan sumber daya tak terpakai, ikon vektor dan kompresi ZIP digunakan dalam jalur rilis. Penerangan, atmosfer dan penanda dihitung saat aplikasi berjalan. Data wilayah dan suara tidak dipindahkan ke luar APK.
- Profil lama dapat dipulihkan tanpa bagian grafis. Pengaturan baru yang belum tersimpan memperoleh nilai bawaan. Tidak ada perubahan skema Room. Pemulihan cadangan yang berhasil menghapus ingatan kamera dan kursor tur lokal dari pustaka sebelumnya. Pembaruan biasa tidak menjalankan pemulihan tersebut.

## Bukti cakupan

- Pembandingan 168 aset aplikasi dengan 4.1.0 memeriksa isi setelah diekstrak. Dua katalog yang berubah pengemasan harus kembali sama. Berkas sumber peta lama dan baru dapat dibaca per halaman. Hasil dekompresi peta nasional sepanjang 93.786.558 byte identik.
- Peta memuat 548.676 garis, 7.577.795 titik pembentuk garis dan 602.554 titik lokasi. Perbandingan elevasi menggunakan 548.249 bagian jalur dan 14.606.914 sampel pada simpul serta titik tengah. Pemeriksaan meliputi kesesuaian wilayah, kelompok zoom, air, jalan akses dan titik lokasi.
- Seluruh 6.093 ubin elevasi lolos pemeriksaan isi terhadap format acuan. Ada 62 gambar atlas dalam 2.400.257 byte. Entri atlas, batas geografis dan 53 kawasan puncak diperiksa. Perbandingan juga mencakup sembilan suara dan jenis huruf aplikasi.
- Data sumber tetap memiliki batas resolusi dan cakupan yang sama. Nilai di luar wilayah yang terukur tidak diberi ketelitian tambahan. Citra merekam waktu pengambilan masing-masing.

## Batas verifikasi

[Hasil dan cara mengulang pengujian](../../VERIFIKASI.md) memisahkan uji lokal dari hal yang memerlukan Motorola. Galeri **out/pratinjau-4.2.0/index.html** di komputer memuat 124 gambar, termasuk 115 pasangan yang memiliki nama skenario sama di 4.1.0. Gerakan kamera, waktu pengambilan dan data sintetis dapat berbeda antarversi.

Belum ada pemasangan, pembaruan di atas data pribadi, pengujian sensor atau pengamatan tampilan pada Motorola Edge 60 Fusion untuk versi ini. Kecepatan layar, sentuhan dua jari pada panel asli, kestabilan GPS di vegetasi, ketepatan arah, suhu, baterai, pembacaan di bawah matahari, aksesibilitas dengan pembaca layar dan perekaman berjam-jam saat terkunci masih perlu diperiksa di perangkat. Tidak ada jaminan bahwa semua wilayah yang belum dibuka akan tampil rinci seketika.
