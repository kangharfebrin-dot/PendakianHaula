# Haula 4.3.0 • kode 17

[Hasil 4.3.0](docs/tracking/haula-4.3.0.md) · [105 butir](docs/tracking/status-4.3.0.md) · [Rujukan](docs/tracking/riset-4.3.0.md) · [Panduan](PANDUAN.md)

## Paket yang diperiksa

Satu APK bertanda tangan berukuran **99.681.807 byte** atau **99,681807 MB** desimal. Ukuran 4.2.0 adalah 99.718.671 byte. Selisih −36.864 byte. Tersisa **318.193 byte** sebelum batas 100 MB desimal. Paket id.haula.trail mempertahankan sertifikat dan daftar izin 4.2.0. Manifest tidak mencantumkan android.permission.INTERNET. Peta, elevasi, koridor dan atlas berada di dalam APK.

- SHA-256 untuk 4.3.0 adalah `3823109ba78b594bd8331ac71c7598ad93eea24482b96b5f4a090588aa892ff1`.
- Acuan 4.2.0 kode 16 memiliki SHA-256 `0e48de0c2bc389dbe12030ccb993d5337e0b067af5a0b3919a486f4d65780f60`.
- Tanda tangan, penyelarasan, versi, izin, isi arsip, format katalog dan rekonstruksi ikhtisar nasional diperiksa. Pemeriksaan mencakup 168 aset dan 9 klip suara. Arsip peta Indonesia tetap 60.902.524 byte dan model elevasi tetap 32.037.796 byte. Keduanya identik dengan 4.2.0.

## Pengujian komputer

**382 dari 382 pengujian komputer lulus dalam 56 kelompok.** Seluruh 302 pengujian 4.2.0 lulus kembali, ditambah 80 pengujian baru. Tidak ada pengujian yang dilewati. Android Lint melaporkan 0 kesalahan dan 24 peringatan. Peringatan mencakup target Android, versi pustaka dan penulisan komponen antarmuka. Tidak ada dependensi baru.

Pengujian mencakup penerimaan GPS simulasi, filter gerak, peringatan dan pemusatan ulang saat merekam, jejak lama, ekspor CSV, pemulihan cadangan, peta diputar sambil zoom berbalik arah, Jelajah Bumi, perpindahan tur GPX dan permukaan 3D. Pada 144 bingkai peta tidak ada gambar kosong atau bagian layar kosong di 1.728 bagian yang diperiksa. Median kelima ukuran tur bertekstur membaik. Median peta 2D dan putaran medan lebih lambat di komputer, terutama peta dalam mode Hemat.

Pengujian layar memakai simulasi dengan data buatan. Galeri lokal `out/pratinjau-4.3.0/index.html` berisi 149 gambar, termasuk 124 pasangan dengan 4.2.0. [Petunjuk build dan pemeriksaan](README.md#pengembangan) menjelaskan cara membuat laporan. Hasil uji dan APK dikecualikan dari Git.

## Batas pemeriksaan

Belum ada pemasangan atau uji fisik 4.3.0 pada Motorola. Keakuratan GPS di vegetasi rapat, jalur pulang yang bertumpuk, kemampuan sensor, kinerja GPU, waktu bingkai layar, suhu, daya dan pemulihan ketika layar terkunci tetap perlu diuji pada perangkat. Riwayat lama tidak diubah. Peningkatan versi pada HP yang berisi riwayat pribadi belum divalidasi.

---

## Arsip Haula 4.2.0 • kode 16

[Catatan rilis dan perbandingan](docs/tracking/haula-4.2.0.md) · [Pelacakan 82 butir](docs/tracking/status-4.2.0.md) · [Riset](docs/tracking/riset-4.2.0.md) · [Panduan](PANDUAN.md)

## Paket yang diperiksa

- `out/Haula.apk` berukuran **99.718.671 byte** atau **99,718671 MB** desimal. Acuan 4.1.0 adalah 99.743.247 byte. Perubahan −24.576 byte. Selisih ke 100 MB sebesar 281.329 byte.
- SHA-256 untuk 4.2.0 adalah `0e48de0c2bc389dbe12030ccb993d5337e0b067af5a0b3919a486f4d65780f60`. Acuan 4.1.0 memiliki SHA-256 `a8d271b6cc7c30a235a493ef6b90719a9606b4aee54e1d67e9746e48d381401a`.
- Paket `id.haula.trail` mempertahankan sertifikat dan izin 4.1.0. Kode versi naik dari 15 ke 16. Tanda tangan v3 dan penyelarasan APK lolos. Pemeriksaan kedua berkas dengan `apksigner` untuk tingkat API 28 dan API 36 menemukan satu penandatangan yang sama. Kedua paket tetap mendukung arm64-v8a, armeabi-v7a, x86 dan x86_64 dengan minimum API 28 serta target 36. Tidak ada izin `android.permission.INTERNET`. Pemeriksaan mencakup 168 aset terdahulu, suara dan huruf. Sebanyak 534.607 sampel audio PCM dari sembilan petunjuk suara identik. Keberadaan profil optimasi Android diperiksa terpisah.
- Pembacaan melalui kode Kotlin rilis menghasilkan **93.786.558 byte peta yang sama** dengan SHA-256 `6cd421d5fb6632b5ab67a3e244d128de8f07709ce7ed1dd02d150e8508935e80`. Kedua katalog dapat dikembalikan ke teks yang identik, termasuk 21.193 puncak dan 3.141 tempat. [Rincian aset dan optimasi](docs/tracking/haula-4.2.0.md) mencantumkan perbandingan dengan kontrol bertanda tangan.

## Hasil pengujian komputer

Dari 264 nama uji 4.1.0 pada revisi `d85f031`, 263 tetap memiliki nama yang sama di hasil akhir. Uji lama yang mengabaikan posisi awal Android diganti karena **Lokasi saya** kini diminta memakai posisi terakhir yang memenuhi syarat. Penggantinya `TrailScreenTest.gpsOnMainMapCentersCachedFixKeepsReceiverOnPanAndRestoresAfterSignalLoss` juga menguji geser bebas, kembali mengikuti, hilang sinyal dan pemulihan. Ada 38 pengujian tambahan. Perbandingan nama membantu memeriksa cakupan dan tidak menjamin seluruh perilaku lama bebas regresi.

**302 dari 302 pengujian lulus** dalam 43 kelompok. Tidak ada kegagalan, kesalahan atau uji yang dilewati. Gradle bekerja dengan cache lokal. Uji antarmuka menggunakan Robolectric API 34 dengan data sintetis. Android Lint mencatat **0 kesalahan dan 24 peringatan**. Rinciannya meliputi 14 saran posisi parameter Modifier pada Compose, enam pemberitahuan versi dependensi dan masing-masing satu terkait pemeriksaan versi Android, target API, ruang penyimpanan serta penggunaan KTX. Dependensi dan target Android tidak diganti. Angka peringatan ini khusus Android Lint. Kompiler juga masih mencatat penggunaan sejumlah API lama. Paket pengujian Android berhasil dibuat, tanpa pemasangan.

| Pemeriksaan | Hasil dan batas pengukuran |
|---|---|
| Peta | Peta awal, tanpa lokasi, lokasi pertama, pergeseran saat GPS aktif, kembali mengikuti, ganti gaya, rotasi, cubit, layar mendatar dan pembacaan detail. Masing-masing mode Otomatis dan Hemat menjalani 3 rangkaian × 24 gerak cepat. Total **0 dari 144 gambar kosong dan 0 dari 1.728 bagian kosong**. Pemeriksaan titik setiap 5 piksel pada bagian dalam layar 390 × 750 menemukan paling banyak 4 dari 10.080 titik dengan warna latar persis atau transparan dalam satu gambar. Rangkaian terpanjang yang serupa warna latar mencapai 7 titik. Bidang persegi terluas 3 × 3 titik. Warna lereng dan huruf terang juga dapat mendekati warna latar. |
| GPS | Penerima tiruan memperbarui titik setelah peta digeser. GPS yang valid didahulukan atas posisi pasif yang lebih baru. Menonaktifkan dan mengaktifkan kembali penyedia tiruan mempertahankan status posisi terakhir, kemudian memperbarui titik. Tidak memulai rekaman. |
| Globe | 62 gambar atlas terbaca sesuai batasnya. Proyeksi, gerakan melintasi bujur 180°, wilayah dengan dan tanpa citra puncak, momentum, orbit, GPS, kendali tur dan perpindahan tampilan diperiksa. Program grafis dikompilasi di lingkungan uji. Kanvas perangkat lunak memeriksa gambar cadangan. |
| Tur | GPX pendek, 50.000 titik, tikungan, titik berimpit, dua segmen, maju dan mundur, jeda di pos, pemilihan laju, waktu asli, kursor antarhalaman, teks dan grafik. Simulasi waktu satu jam menguji jam pemutaran, tanpa menunggu satu jam pemutaran nyata. |
| Medan | Sampel lintas lima wilayah, pembacaan permukaan, kedalaman, proyeksi GPX, dua tingkat bayangan dan tanpa bayangan, kontur, cahaya, rotasi, ukuran adaptif dan pemulihan sesudah pembatalan. Pemeriksaan dekat mencapai 1151 × 2560 piksel. |
| Cakupan | 548.676 garis, 7.577.795 simpul, 602.554 titik lokasi. Ketinggian sama pada 14.606.914 sampel, tanpa titik kosong dalam uji ini. Semua 399.310.848 nilai pada 6.093 bagian medan cocok dengan acuan HDE3. Pembacaan sampel zoom 14 mencakup 1.972 ubin. |
| Penyimpanan | Profil tanpa opsi grafis, inventaris, checklist yang sudah dicentang, rencana, jejak GPS, GPX terputus, penanda dan lampiran tiruan melalui Room serta cadangan. Kamera utama bertahan saat dibuat ulang. Pemulihan data mengabaikan simpanan kamera yang terlambat. |
| Antarmuka | Pemeriksa [report-42.mjs](scripts/report-42.mjs) mencocokkan 82 kode dengan berkas sumber dan nama pengujian yang lulus. 124 pratinjau, 115 pasangan lama dan baru. Galeri berada di `out/pratinjau-4.2.0/index.html`. |

### Perbaikan yang diperiksa kembali

Rangkaian pertama setelah pemisahan simbol peta melaporkan empat kegagalan dalam 298 pengujian. Bagian sudut peta terbuka pada putaran awal mode Hemat. Uji gerakan lama mengharapkan pembesaran penyangga meskipun ruang putar sudah terisi sejak awal. Uji Plus Code bergantung pada variasi warna titik yang kini digambar tajam. Pembandingan jalur menunjukkan penyaringan setengah piksel pada pembesaran bulat.

Peta utama sekarang menggunakan anggaran memori yang sama untuk menghitung ruang putar dasar di kedua mode, sementara mode Hemat menonaktifkan permintaan prediktif. Uji menilai kecukupan ukuran, kestabilan, keselarasan piksel dan hasil ketukan. Label ukuran sel memakai sisi geografis sel itu sendiri. Uji gaya peta menunggu pertukaran gambar yang sesuai dan tetap mensyaratkan setidaknya 60 piksel sorotan tambahan. Rangkaian terarah lulus 28 dari 28 sebelum pengulangan lengkap.

Pengulangan berikutnya mencatat 300 dari 301 uji lulus. Garis dan kontur terlihat, tetapi mode Otomatis sempat mencapai 64 titik sampel berwarna latar dalam satu bingkai. Sekarang persiapan geometri elevasi dilakukan selagi pekerja ubin membaca peta. Ubin yang tersedia setelah persiapan dapat langsung dipakai pada bingkai yang sama. Pemeriksaan piksel juga menyimpan citra yang paling dekat dengan ambang kegagalan. Tiga pengulangan terarah setelah perubahan ini lulus berturut-turut. Tiga sesi itu masing-masing meluluskan 29, 5 dan 5 pengujian, termasuk skenario yang diulang. Dalam tiga sesi itu diperiksa **432 gambar** saat kedua mode digerakkan, **5.184 bagian layar** dan maksimum 4 titik berwarna latar pada satu gambar. Tidak terdapat gambar atau bagian kosong. Hasil tersebut terpisah dari jumlah uji unik dan tabel rangkaian lengkap di atas.

Pada rangkaian gabungan berikutnya, dua uji mendapati penyangga sempit sebelum memulai urutan gerakan. Pemeriksaan kini juga terjadi saat menampilkan gambar, sesudah tata letak awal atau setelah ruang memori tersedia lagi. Uji tambahan membuat penyangga sengaja menyempit, memeriksa gambar transisi dan memastikan kamera serta sorotan kembali identik.

### Pengukuran di komputer

Angka berikut menunjukkan durasi dalam milidetik. Durasi diukur dengan jam monoton di komputer pengembang. P95 berarti 95% sampel selesai dalam waktu tersebut atau lebih cepat. P99 membantu melihat sampel yang paling lambat. Beban proses lain dan pemanasan mesin Java memengaruhi pengukuran.

| Skenario dan ukuran | Sampel | Median | P95 | P99 |
|---|---:|---:|---:|---:|
| Rotasi medan tanpa foto 312 × 480 | 120 | 14,42 | 15,63 | 19,94 |
| Tur bercitra 215 × 480 | 100 | 16,44 | 19,86 | 21,78 |
| Tur bercitra 242 × 540 | 100 | 18,09 | 20,20 | 22,17 |
| Tur bercitra, satu pekerja 323 × 720 | 100 | 27,86 | 31,58 | 32,22 |
| Tur bercitra 323 × 720 | 100 | 16,03 | 19,85 | 22,48 |
| Tur bercitra, satu pekerja 404 × 900 | 100 | 39,13 | 42,40 | 44,03 |
| Tur bercitra 404 × 900 | 100 | 21,68 | 25,83 | 29,66 |
| Tur bercitra, satu pekerja 431 × 960 | 100 | 43,31 | 46,23 | 47,65 |
| Tur bercitra 431 × 960 | 100 | 23,80 | 26,25 | 31,23 |
| Peta bergerak, Hemat 390 × 750 | 72 | 25,92 | 40,03 | 44,93 |
| Peta bergerak, Otomatis 390 × 750 | 72 | 23,94 | 38,61 | 40,55 |

- **Peta** mengukur penerapan posisi kamera sampai selesainya panggilan gambar aplikasi dalam simulasi Android. Waktu tunggu sensor sentuh, komposisi layar, jeda setelah gambar dan penyelesaian ubin lokal tidak termasuk.
- **Tur dengan citra** memakai medan asli, foto, bayangan, kontur, GPX dan simbol terpisah di area Merbabu. Setelah 16 pemanasan pada setiap ukuran, 100 posisi diukur. Untuk 720, 900 dan 960 piksel, versi satu pekerja dan versi yang membagi lebar gambar memakai posisi serta ukuran yang sama. Semua hasil permukaan dibandingkan per piksel. Penanda dan lapisan vektor juga dicocokkan pada setiap gambar ke-20. Seluruh hasil perbandingan piksel identik. Pada ukuran 431 × 960 waktu median turun sekitar 45% dari 43,31 menjadi 23,80 ms. Pembanding ini adalah mode satu pekerja pada kode 4.2.0 dalam sesi dan data yang sama. Pengukuran tidak membandingkan FPS dua versi aplikasi di HP.
- **Memori** selama rangkaian tur dengan citra mencapai 268 MiB pada heap JVM pengujian. Nilai mencakup kelas dan pengujian lain yang masih ada dalam proses serta alokasi untuk pembanding. Ini tidak mengukur memori grafis atau konsumsi RAM APK pada HP.
- **Medan diam** pada 1151 × 2560 membutuhkan 143,47 ms dalam satu uji lereng. Uji terpisah pada 1401 × 1826 memerlukan 240,26 ms. Ukuran piksel menunjukkan resolusi gambar yang dihasilkan. Ketelitian lapangan tetap mengikuti data sumber.
- **Pembacaan peta** dari paket rilis disimulasikan oleh [BenchMap.java](scripts/BenchMap.java) menggunakan arsip di RAM. Dalam delapan putaran sesudah dua pemanasan, 3.000 blok berkelompok memerlukan 52 pembacaan halaman dan median 29,94 ms di 4.1.0 serta 30,01 ms di 4.2.0. Untuk 300 blok tersebar, hasilnya 316 pembacaan dan 233,12 ms serta 233,11 ms. Halaman kedua arsip berukuran 128 KiB. Selisih waktu yang kecil tidak membuktikan percepatan pembaca.
- **Statistik di aplikasi** dapat diaktifkan selama lima menit. Tujuh kategori memisahkan peta, globe, tur globe, jelajah, rekaman, medan dan tur medan. Pengukuran membedakan bingkai Android, gambar baru dari mesin peta, waktu detail serta waktu sentuhan sampai panggilan gambar. Untuk peta 2D, waktu dihitung hingga pertukaran gambar yang benar-benar ditampilkan. Pekerjaan untuk lokasi yang diganti tidak ditambahkan ke waktu detail lokasi berikutnya. Laporan tidak menyimpan koordinat.

### Batas dan pemeriksaan perangkat yang masih terbuka

Tanpa pemasangan atau uji Motorola untuk 4.2.0. Pemeriksaan berkas mendukung pembaruan di tempat. Isi penyimpanan HP tidak diakses. Inventaris, GPX dan riwayat pribadi sesudah pembaruan nyata belum diperiksa.

- Perlu mengukur waktu respons, P95, P99, persentase bingkai terlambat, frekuensi gambar medan baru dan penggunaan memori HP. Sasaran 60 FPS untuk peta dan indikator, 45–60 FPS untuk globe dan 30–60 FPS untuk medan **belum terukur pada perangkat**.
- Perlu pengamatan visual pada layar fisik untuk menilai kedipan singkat, respons putaran dua jari, kecerahan siang dan malam, keterbacaan dengan huruf besar, pembaca layar serta perbedaan GPU. Nol gambar kosong pada sampel komputer hanya berlaku pada skenario yang diuji.
- Uji GPS di hutan rapat dan ruang tertutup, kompas, tekanan udara, jadwal pengingat, suara, haptik, kamera eksternal, panas, baterai, layar terkunci, pemulihan saat daya habis dan perjalanan panjang memerlukan perangkat.
- [Perintah pengujian, pengemasan dan perbandingan](README.md#pengembangan) dapat diulang di komputer yang sudah disiapkan.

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

## Verifikasi paket dan data

Identitas paket `id.haula.trail`, sertifikat penandatangan dan daftar izin cocok dengan APK 3.5.0. Izin `android.permission.INTERNET` tidak diminta. Tidak ada pustaka atau data peta tambahan yang perlu dipasang.

| Pemeriksaan | Hasil |
| --- | --- |
| Artefak | `out/Haula.apk`, satu APK rilis bertanda tangan. SHA-256 dicatat di `out/Haula.apk.sha256` |
| SHA-256 rilis | `bbe288311ff6f46933a27f7106d5e8efd4b8ae88703a833678618bf96de93d0c` |
| Acuan | Haula 3.5.0 kode 13, SHA-256 `3db31a926fe72b179bf82cf5ee2cde5d17e7be293ff86cc152d72561f485ac69` |
| Integritas aplikasi | Pemeriksaan tanda tangan dan penyelarasan ZIP lulus. Isi 167 aset cocok dengan acuan. Pemeriksaan juga mencakup sembilan audio FLAC serta font |
| Pencarian pada rilis | Seluruh 73 judul fitur H dan S ditemukan di dalam program setelah pemadatan. Uji perilaku dijalankan pada versi uji di komputer |
| Aset geografis | `indonesia.map` (60.902.524 byte), `terrain.bin` (32.037.796 byte) dan `corridors.bin` (594.883 byte) mempunyai SHA-256 yang sama di kedua rilis. Akses langsung dari APK dipertahankan |
| Peta terbuka | 93.786.558 byte hasil dekompresi identik. SHA-256 `6cd421d5fb6632b5ab67a3e244d128de8f07709ce7ed1dd02d150e8508935e80` |
| Pembacaan peta di komputer | Median 3.000 blok dari 29,85 ms (3.5.0) menjadi 30,74 ms (4.0.0). Median 300 blok dari 232,32 ms menjadi 232,35 ms. Jumlah pembacaan halaman sama, masing-masing 52 dan 316. Kedua arsip ada di RAM. Angka ini tidak mengukur waktu gambar di HP |
| Pemeriksaan sumber | 548.676 garis, 7.577.795 titik pembentuk garis dan 602.554 lokasi. Cakupan merujuk peta ringkas bawaan |
| Elevasi jalur | 14.606.914 pembacaan pada titik jalur dan tengah ruas sama dengan data acuan pengujian. Terdapat data elevasi pada seluruh sampel uji |
| Pratinjau | 94 tampilan pada galeri lokal `out/pratinjau-4.0.0/index.html`, data perjalanan simulasi di atas peta bawaan |

## Yang diuji di komputer

- Build Gradle offline menggunakan perangkat pengembangan dan cache yang tersedia. Tugas `testDebugUnitTest`, `lintDebug`, `assembleDebugAndroidTest` dan `assembleRelease` selesai. Tugas pembuatan APK pengujian tidak menjalankan tes di perangkat fisik.
- Validasi unit dan layar memakai peta nasional pada build pengujian. Termasuk pergeseran dan pemutaran kamera, posisi sebelum dan sesudah mencari titik, rekan virtual, sketsa pada setapak serta penolakan akses terbatas, pilihan GPX cadangan, sinkronisasi tampilan datar dan medan di 55% jarak, profil melintang, perbandingan tiga GPX dengan pergantian jarak dan persentase berulang, filter frekuensi, anggota regu dan bekal.
- Simulasi layanan selama enam jam memeriksa jeda, pergantian GPX, mulai ulang, 726 titik diterima dan 256 titik terakhir pada salinan terpisah. Salinan juga diuji dengan tulis ulang, baca ulang, penghapusan dan isi rusak. Arsip utama menyimpan seluruh titik yang diterima.
- Uji batas pengingat memeriksa sebelum, tepat dan sesudah jadwal serta pengulangan. Pada simulasi penerima Android, pemberitahuan muncul tanpa nama rencana, jadwal kedua dipertahankan dan konfirmasi menutup pengingat. Uji QR memeriksa pilihan isi, pembacaan ulang matriks dan kedua blok paritas. Arsip versi lama tanpa kolom baru dibaca dengan nilai awal yang kompatibel. Uji logistik meliputi kuantitas, satuan, stok, waktu tumpang tindih, barang terkunci dan beban yang belum diketahui.
- Pemeriksaan tambahan menggunakan `scripts/verify-trails.mjs`, `scripts/compare-trails.mjs`, `scripts/Release.ps1 -SkipBuild` dan `scripts/Compare-Release.ps1 -MeasureMap`. Data pribadi HP tidak dipakai.

## Batas bukti

Tidak ada pemasangan atau pengujian fisik 4.0.0 di Motorola. Perlu pengukuran lapangan untuk GPS di vegetasi rapat, waktu kunci satelit, ketepatan arah dan simpang, getaran, akurasi bayangan, frame rate dan suhu saat memutar dua peta, daya sepanjang hari, pengingat Android saat layar mati, mulai ulang perangkat, serta pemulihan setelah kehabisan daya. Pemindaian QR dengan kamera eksternal dan pembaruan langsung pada HP yang menyimpan arsip pengguna belum diuji. Tidak semua kombinasi 121 pintasan diuji lewat sentuhan. Hasil perbandingan dengan kode sumber 3.5.0 menunjukkan bahwa semua 48 kode lama tetap mengarah ke layar sebelumnya. Uji indeks fitur memeriksa nama, pencarian, keunikan dan tujuan. Pengujian layar mengutamakan alur yang berubah.

---

# Haula 3.5.0 • kode 13

[Petunjuk per fitur](docs/tracking/peta-gps-3.5.0.md) · [Katalog](RENCANA-FITUR.md) · [Riset dan lisensi](docs/tracking/RISET.md)

**97,146 MB** (97.146.321 byte). Turun 44.990 byte (0,046%) dari 3.4.0 kode 12 (97.191.311 byte).

**192 dari 192 uji komputer lulus** dalam 30 kelompok, tanpa uji yang dilewati. Android Lint mencatat 0 kesalahan dan 32 peringatan. Simulasi komputer memakai data buatan dan peta nasional. Belum ada pemasangan 3.5.0 atau pengujian fisik di Motorola. GPS di bawah vegetasi, penguncian layar, pemulihan setelah boot, kelancaran dan penggunaan daya selama perjalanan masih perlu diukur.

## Hasil rilis

- APK lokal `out/Haula.apk` • `id.haula.trail` • kode 13. Tanda tangan, penyelarasan ZIP, kesamaan sertifikat dan izin dengan kode 12 diperiksa. Tidak ada izin INTERNET.
- SHA-256 APK akhir `3db31a926fe72b179bf82cf5ee2cde5d17e7be293ff86cc152d72561f485ac69`. Acuan kode 12 `95ae0faf41d6546b788ed4d1675715930259ec31bc2ca7894ab0e49c7eacf144`.
- Peta dikemas dari 61.610.476 ke 60.902.524 byte. Pengujian ulang membandingkan 93.786.558 byte identik sesudah dibuka, SHA-256 `6cd421d5fb6632b5ab67a3e244d128de8f07709ce7ed1dd02d150e8508935e80`. Sumber nasional diperiksa melalui `scripts/verify-trails.mjs`.
- Model dasar 32.037.796 byte tetap. Lapisan koridor terpisah 594.883 byte menambahkan 1.504 blok di sekitar 53 puncak. Uji sumber memeriksa sampel dan sambungan terhadap berkas HGT lokal.
- 79 gambar uji tersimpan di `out/pratinjau-3.5.0/index.html`. APK pengujian Android juga berhasil dibuat. Tidak dijalankan di HP atau emulator.

## Yang diperiksa di komputer

| Area | Cakupan |
| --- | --- |
| Rekaman dan cadangan | Pemulihan layanan, pembacaan ulang, jeda, pengingat dengan batas keluar, pengujian atribut lama dan pemulihan cadangan sintetis dengan atribut baru. Data pribadi di HP tidak diakses. |
| GPS dan daya | Menit tanpa posisi, sebaran, posisi bergerak, kondisi langit manual, klasifikasi daya, penolakan selang saat pengisian dan data tidak memadai. |
| Antarmuka dan navigasi | Lima tab berwarna, pencarian, pemilihan rencana dan jalur, tampilan kecil dan mendatar, posisi Plus Code, peta dua jejak, penjelajahan, lepas dan ikuti lagi pada pemutaran 3D. |
| Data jalur | Kesesuaian peta, koridor, ruas tanpa penanda air, batas hari berulang, kunjungan pos, penyamaran GPX dan pembagian jarak sepatu. |
| Kinerja | Perhitungan P95, batas waktu gambar, skala pratinjau otomatis dan pemakaian gambar cadangan. Nilai simulasi tidak menyatakan kecepatan Motorola. |

Lihat [perintah untuk mengulang pemeriksaan](README.md#pengembangan).

# Arsip Haula 3.4.0 • kode 12

[Perubahan per fitur](docs/tracking/peta-gps-3.4.0.md)

**97,191 MB** (97.191.311 byte). Turun 98.304 byte (0,101%) dari 3.3.0 kode 11.

**163 dari 163 uji komputer lulus**, tanpa uji yang dilewati. Android Lint mencatat 0 kesalahan dan 31 peringatan. Pengujian antarmuka memakai data simulasi dan peta Indonesia di komputer.

## Pemeriksaan rilis

| Pemeriksaan | Hasil |
| --- | --- |
| Identitas | id.haula.trail · versi 3.4.0 · kode 12 |
| SHA-256 APK | **95ae0faf41d6546b788ed4d1675715930259ec31bc2ca7894ab0e49c7eacf144** |
| APK 3.3.0 → 3.4.0 | 97.289.615 → 97.191.311 byte |
| Peta nasional | 61.610.476 byte, identik, tetap dapat dibaca langsung |
| Medan | 32.037.796 byte, identik, tetap dapat dibaca langsung |
| Integritas | 166 aset diperiksa, 9 klip FLAC dan font sama |
| Pembaruan | Sertifikat sama, izin sama, tanpa izin INTERNET. Skema Room tidak berubah |
| Paket uji | Berhasil dibuat tanpa instalasi |

Kompresi tambahan hanya berlaku pada entri ZIP yang sudah dikompresi. Pemeriksaan membandingkan isi tiap entri, tanda tangan kedua APK, izin dan penyelarasan. Peta dan elevasi tetap disimpan tanpa kompresi ZIP. Pembaca Kotlin memverifikasi kecocokan 93.786.558 byte peta setelah dekompresi. Detail geografis tidak dikurangi untuk mencapai ukuran ini.

## Bukti di komputer

- Pemeriksaan **data nasional** pada 548.249 bagian jalur membandingkan 7.577.795 titik serta titik tengah antarsampel. Seluruh 14.606.914 hasil elevasi cocok dengan data acuan tanpa sampel kosong. Ini mengukur konsistensi arsip, sedangkan ketepatan terhadap kondisi lapangan perlu diuji tersendiri.
- Selama **pemutaran**, kamera mengikuti posisi yang diinterpolasi untuk simulasi maupun putar ulang. Saat digeser, kamera tetap di tempat pilihan dan jarak pemutaran terus bertambah. Pemeriksaan meliputi kembali ke indikator, jeda eksplisit, kecepatan, layar penuh dan pergantian segmen. Riwayat dan GPX sumber diperiksa sesudahnya.
- Uji **peta** mencakup penggunaan ulang bagian gambar saat memperkecil peta, pengisian area kosong, penggunaan tombol informasi, peta malam, rotasi dan pemisahan pembaruan GPS dari lapisan dasar. Setelah kamera kembali mengikuti indikator pada layar penuh, pemeriksaan kolom tepi kiri dan kanan menemukan 47 dan 22 dari 650 piksel mendekati warna latar. Saat putar ulang, nilainya 1 dan 5 dari 298 piksel. Warna medan yang mirip latar juga dapat terhitung. Tidak terlihat pita kosong pada kedua contoh akhir.
- Pada halaman Peta, simulasi **GPS Android** memakai posisi simpanan lalu pembacaan baru, menampilkan akurasi dan membuka Diagnostik tanpa membuat rekaman. Pada dashboard, skenario sintetis mencakup goyangan, posisi kedaluwarsa, pemulihan, geser manual dan kembali mengikuti saat merekam. Warna titik diperiksa di piksel posisi hasil pembacaan. Tidak ada koordinat pribadi dalam bahan uji.
- Uji **Bentang 3D** membandingkan tinggi di pusat dengan pembaca elevasi dan hasil render di lima wilayah. Uji lain memeriksa jalur yang melintasi batas area, celah antarsegmen, akses privat, aliran air dan setapak nyata, pergantian Ikhtisar, zoom, kontur dan lereng. Sampel pengukuran terpisah di komputer menghasilkan median 25,6 ms untuk sembilan pratinjau sesudah dua pemanasan. Satu gambar 1.401 × 1.826 piksel selesai dalam 197,4 ms. Pada pengujian bersamaan dengan build, median pratinjau 35,4 ms dan satu gambar akhir 254,6 ms. Perbedaan beban komputer memengaruhi waktu. Angka ini mengukur pemrosesan gambar di komputer. FPS di HP masih perlu diukur.

## Batas

Pembaruan dari 3.3.0 ke 3.4.0 berhasil dipasang di Motorola Edge 60 Fusion. SHA-256 APK terpasang cocok dengan berkas rilis. Waktu pemasangan pertama dan direktori data aplikasi tetap sama. Isi data pengguna tidak diperiksa. Pengujian fitur di HP belum dilakukan. Kelancaran peta, ketepatan GPS di bawah vegetasi, perekaman saat layar terkunci dan konsumsi baterai masih perlu diukur. Medan menggunakan sampel elevasi wilayah dan pewarnaan menurut tinggi atau lereng. Tidak ada citra satelit baru. Area yang belum pernah dibuka masih dapat membutuhkan waktu baca. Uji tidak menjamin seluruh gerakan di setiap perangkat bebas jeda.

# Arsip Haula 3.3.0 • kode 11

Galeri lokal 3.3.0 di `out/pratinjau-3.3.0/index.html` · [35 fitur](docs/tracking/katalog.html)

**97,290 MB** (97.289.615 byte). Turun 335.863 byte (0,344%) dari 3.2.1 kode 10.

**153 dari 153 tes komputer lulus dalam satu putaran penuh**. Lint mencatat 0 kesalahan dan 31 peringatan. Pengujian Android menggunakan data simulasi di komputer.

## Pengujian versi 3.3.0

- APK rilis lokal 3.3.0 kode 11 memakai paket id.haula.trail. SHA-256 **0f315c3ece31ac72900c4b1cc5462834d37f4fbaa17bd0415fee7277c66673f8**. Pembanding 3.2.1 kode 10 sebesar 97.625.478 byte, SHA-256 266abe45fcf9c847312cebeb5cc8e995f9d0d9f4a6bdebca945ea681e3483a56.
- Tanda tangan, kesamaan sertifikat, izin, penyelarasan ZIP, font dan 166 aset diperiksa memakai [Release.ps1](scripts/Release.ps1) dan [Compare-Release.ps1](scripts/Compare-Release.ps1). Peta 61.610.476 byte dan medan 32.037.796 byte tetap sama. Tidak ada izin INTERNET. Skema Room tidak berubah.
- Sembilan WAV 1.069.610 byte dikemas menjadi FLAC 636.585 byte. Seluruh 534.607 sampel PCM cocok saat didekode kembali menggunakan pemeriksa lokal dan dekoder bawaan Windows. Pengurangan bersih APK sudah memperhitungkan tambahan kode.
- Uji nasional membandingkan 7.577.795 titik dan 7.029.119 titik tengah dari 548.249 bagian jalur. Total 14.606.914 pembacaan elevasi tanpa titik hilang. Pemeriksaan jalur juga diuji dengan ubin nasional.
- Gradle dijalankan offline dengan fullMapTest dan hostUi. Uji pembanding tiga jalur sempat gagal saat tab Progres belum terlihat. Setelah memperbaiki pengguliran dalam tes, semua 153 kasus lulus bersama dalam 4 menit 13 detik, tanpa kegagalan atau kasus yang dilewati. Seluruh 48 gambar dihasilkan kembali.
- Uji layar termasuk geser bebas, putar sambil memperbesar, zoom satu tangan, 80 sampel sentuhan dalam satu bingkai, tema AMOLED, pemutaran, perbandingan rentang, interval pengingat dan pemulihan cadangan data sintetis. Pada pengujian terakhir, median waktu render sembilan pratinjau lereng di komputer mencapai 16,43 ms. Gambar akhir 1.151 × 2.560 piksel memerlukan 129,50 ms untuk dirender. Angka ini tidak mencakup seluruh proses penayangan di layar dan tidak menunjukkan FPS HP.
- Paket uji Android hanya dibangun. APK rilis kemudian dipasang sebagai pembaruan lewat USB dari 3.2.1 kode 10 ke 3.3.0 kode 11. Android melaporkan pemasangan berhasil dan waktu instalasi pertama tetap sama. Aplikasi tidak dibuka dan isi data pengguna tidak diperiksa.

## Belum diuji pada perangkat

Isi riwayat setelah pembaruan dari 3.2.1, penerimaan GPS di vegetasi dan ruang tertutup, sensor fisik, audio FLAC, pemberitahuan dan getaran, layar terkunci, pemulihan setelah HP dimulai ulang, konsumsi baterai, memori dan laju bingkai Motorola. Tanda akses dan titik air di peta memerlukan konfirmasi di lapangan.

---

# Haula 3.2.1 • Hasil verifikasi 29 Desember 2026

[APK arsip 3.2.1](.local/previous/Haula-3.2.1-code10.apk) · [40 gambar uji](out/pratinjau-3.2.1/index.html)

**97,625 MB** (97.625.478 byte). Berkurang 96.408 byte (0,099%) dari [3.2.0 kode 9](.local/previous/Haula-3.2.0-code9.apk).

## Identitas dan isi

| Bagian | 3.2.0 kode 9 | 3.2.1 kode 10 |
| --- | ---: | ---: |
| APK bertanda tangan | 97.721.886 | 97.625.478 |
| Peta Indonesia | 61.610.476 | 61.610.476 |
| Medan | 32.037.796 | 32.037.796 |
| DEX terkompresi | 1.726.759 | 1.754.474 |
| Font di dalam APK | 176.288 | 79.125 |

Semua angka dinyatakan dalam byte. Peta dan medan tetap dapat dibaca secara acak. Pengecilan sumber daya rilis aktif dan font yang sama dikompresi tanpa kehilangan isi. Sembilan berkas audio diverifikasi terpisah. Pemeriksaan membandingkan 166 aset nonprofil, sertifikat, izin, penyelarasan dan hash. Paket tetap `id.haula.trail`, SDK minimum 28, target 36. Manifest tidak memiliki izin INTERNET. Tidak ada dependensi atau migrasi basis data baru.

SHA-256 APK 3.2.1 adalah `266abe45fcf9c847312cebeb5cc8e995f9d0d9f4a6bdebca945ea681e3483a56`.

### Kesetaraan data

Pemeriksa Kotlin membuka dua arsip HMP1 128 KiB. Setelah dekompresi, seluruh 93.786.558 byte peta cocok dengan SHA-256 `6cd421d5fb6632b5ab67a3e244d128de8f07709ce7ed1dd02d150e8508935e80`. Pada uji lokal dengan arsip di RAM, median waktu untuk 3.000 blok adalah 29,75 ms pada versi lama dan 29,91 ms pada versi baru. Untuk 300 blok tersebar hasilnya 227,96 dan 228,33 ms. Pengukuran ini hanya mencakup pembacaan arsip di komputer.

## Pengujian di komputer

**119 pengujian komputer lulus**, 0 gagal, 0 dilewati. Lint mencatat 0 kesalahan dan 31 peringatan. Tidak ada pemasangan USB, perubahan pengaturan HP atau uji GPS fisik pada versi ini.

- 79 pengujian logika lokal, 30 pengujian Android melalui Robolectric API 34 dan 10 pengujian pada data nasional. Paket uji perangkat berhasil dikompilasi. Skrip pemeriksa jalur lokal membaca 1.899.366 blok dan menghitung 7.577.795 titik geometri serta 602.554 rekaman titik lokasi.
- Waktu simulasi diuji pada 24, 30, 60, 90, 120 dan 144 Hz dengan kepadatan hingga 100.001 titik, termasuk pergantian laju, waktu tersendat, titik ganda, titik ujung pecahan dan celah. Pada uji layar, posisi mengikuti 15 sampel waktu berturut-turut. Angka ini menguji logika gerak dengan jam terkontrol dan tidak mengukur FPS pada HP.
- Uji sentuhan menggabungkan pan, cubit dan putar, pergantian jari, ketukan setelah rotasi, tombol utara, klik aksesibilitas, pembesaran satu tangan, tampilan mendatar dan pemulihan kamera. Cakupan piksel diuji setelah pemuatan dengan memperhitungkan pembulatan RGB_565. Penanda tangga dan jembatan diuji di dua tingkat zoom, dua palet serta sambungan dua ubin sintetis.
- Medan 3D diuji dalam mode biasa, layar penuh dan mendatar. Contoh [gambar HD](out/pratinjau-3.2.1/medan-hd.png) memakai 1.488 × 1.720 piksel dan medan 284 × 284 sel. Uji dengan dan tanpa kontur mengubah 568.155 piksel dan mempertahankan 6.262 piksel inti garis GPX. Dua segmen tetap terpisah. Pembatalan render, pemulihan sudut, batas memori gambar dan ketajaman setelah pergeseran diuji.
- Katalog pengembangan berada di luar paket. 502 tautan lokal beserta filter, pencarian, pembukaan rincian dan reset diuji secara terprogram. Tampilan di peramban belum ditinjau secara visual.
- Perintah untuk mengulang build dan pengujian tersedia di [README](README.md). Pengujian menggunakan aset, perangkat pengembangan dan dependensi yang sudah tersedia. Rujukan eksternal hanya dibaca.

## Belum diuji pada 3.2.1

Perlu perangkat fisik untuk mengukur waktu bingkai, kelancaran layar 120 Hz, suhu, baterai, tekanan memori, pemutaran panjang serta cakupan sentuhan dan TalkBack. Penerimaan GNSS nyata di vegetasi rapat, perekaman saat terkunci dan ketepatan medan di lapangan belum diuji. Kecepatan visual tidak mengubah titik GPS asli. Resolusi gambar tidak meningkatkan ketelitian sumber elevasi. Pembaruan langsung di atas instalasi pengguna belum dijalankan. Kecocokan paket, sertifikat dan skema tidak membuktikan keberadaan setiap catatan di HP. [Pengujian Motorola yang terdahulu](UJI-MOTOROLA-3.2.0.md) memakai versi 3.2.0.

---

## Arsip Haula 3.2.0 • Hasil verifikasi 28 Desember 2026

[APK bertanda tangan](.local/previous/Haula-3.2.0-code9.apk) · [SHA-256](.local/previous/Haula-3.2.0-code9.apk.sha256) · [Galeri 32 tampilan](out/pratinjau-3.2.0/index.html) · [Daftar pengujian](out/pratinjau-3.2.0/hasil-uji.html) · [Panduan](PANDUAN.md) · [Fitur](FITUR.md) · [Rujukan dan lisensi](SUMBER.md)

## Hasil rilis

**97,72 MB atau 97.721.886 byte**. Hemat 225.280 byte (0,230%) terhadap [Haula 3.1.0 kode 8](.local/previous/Haula-3.1.0-code8.apk), yaitu APK yang tersedia di awal pekerjaan. MB menggunakan 1.000.000 byte. Angka ini mengukur berkas pemasang bertanda tangan, di luar ruang instalasi dan penyimpanan pribadi.

| Bagian di dalam APK | 3.1.0 kode 8 (byte) | 3.2.0 kode 9 (byte) | Selisih (byte) |
| --- | ---: | ---: | ---: |
| Peta HMP1 | 61.918.402 | 61.610.476 | −307.926 |
| Medan HDE4 | 32.037.796 | 32.037.796 | 0 |
| DEX terkompresi | 1.648.995 | 1.726.759 | +77.764 |
| Aset lain, sumber daya, struktur ZIP dan tanda tangan | 2.341.973 | 2.346.855 | +4.882 |
| **Total** | **97.947.166** | **97.721.886** | **−225.280** |

- Nama paket `id.haula.trail`, SDK minimum 28, target 36, versi 3.2.0 kode 9. Verifikasi tanda tangan dan penyelarasan lulus. Sertifikat rilis dan daftar izin sama dengan 3.1.0. Tidak ada izin `android.permission.INTERNET`.
- SHA-256 rilis 3.2.0 adalah `8e6a6ad1c031b38657ae6b7f57140ffe32d3325d3fe3a7bbcfef43a2b92ac5b5`. Acuan 3.1.0 adalah `f4b43bcb0bb50fa8b99945ceb46b662e58baccbb402f8f0b2998341d0030fac0`.
- [Pembanding APK](scripts/Compare-Release.ps1) memeriksa 166 aset. Peta dan medan diperiksa terhadap hash rilis. Aset lain, font dan sembilan suara lokal dipertahankan. Tidak ada paket peta kedua atau berkas kredensial dan basis data yang terdeteksi oleh pemeriksaan nama entri.
- Skema Room versi 1, model, pengelola penyimpanan, kode pencadangan, parser GPX, manifest dan daftar dependensi sama dengan salinan awal. Uji Room dan pemulihan memakai data sintetis. APK sebelumnya disimpan terpisah. Tidak dilakukan perubahan pada HP atau akun.

## Perbaikan peta dan rincian jalur

1. Sebelum perbaikan, gerakan jari vertikal 82 piksel di pratinjau menggeser pusat kotak peta dari y=243 ke y=177. Posisi geografis berpindah 0 m. Setelah perbaikan, pada layar uji 390 × 820, pusat kotak bertahan di y=263 dan kamera bergerak sekitar 388 m pada zoom uji. Tinggi pratinjau ikut berubah. Angka sebelum dan sesudah dibandingkan dari pergeseran dalam tiap pengujian.
2. [Uji sentuhan](app/src/hostUi/java/id/haula/trail/TrailScreenTest.kt) mencakup geser vertikal dan horizontal, akhir gestur dan pembatalan, gulir halaman di luar peta, ketuk garis GPX, zoom dua jari, pengembalian tampilan dan pemulihan kamera saat berpindah halaman. Posisi baru dalam simulasi rekaman tidak menarik kembali peta yang sudah digeser. Tombol ikuti memusatkan kembali peta.
3. Dalam penjelajah, perpindahan ke layar penuh mempertahankan tampilan Mapsforge dan dimensi penyangga gambar. Uji memeriksa dimensi dan pusat peta. Galeri berasal dari tampilan aplikasi dengan grafis native dan Robolectric API 34 di komputer. Uji tidak mengukur seluruh bingkai selama transisi.
4. Pengujian mencakup potongan yang dimulai dan berakhir di tengah garis panjang, segmen terputus, titik berulang, elevasi kosong, tanjakan, belokan, jeda dan zona waktu, riwayat berisi sampel GPS yang ditolak, kontrol arah, alat tanpa izin GPS, serta indeks sintetis 150.000 titik. [Pengujian proyeksi](app/src/test/java/id/haula/trail/ProjectedTrackTest.kt) memeriksa arah balik, garis terputus, blok di luar layar dan patok pada GPX jarang dan rapat.
5. [Indeks tampilan](app/src/main/java/id/haula/trail/ProjectedTrack.kt) mengelompokkan proyeksi per 128 titik. Blok yang tidak memotong layar dilewati. Titik, tikungan, batas segmen dan elevasi asli tidak dikurangi.
6. Uji layar membaca [GPX simulasi](app/src/test/resources/Simulasi-Penjelajah.gpx) dengan parser aplikasi. Ada 181 titik, dua segmen, lima tanjakan dan dua penanda sintetis. [Uji ekspor dan impor ulang](app/src/test/java/id/haula/trail/RouteIndexTest.kt) membandingkan setiap titik dan data isi penanda. Waktu pembuatan dan ID lokal berada di luar format GPX. Konfirmasi menyimpan S2 menampilkan satu penanda. Salinan berisi 69 titik dan “Batu besar”. Ruas 500 m pertama tidak memuat penanda. Jalur sumber tetap sama di kedua uji. Pengujian membaca berkas lokal tanpa melalui pemilih berkas Android di HP. Contoh tidak masuk dalam APK.

## Pengecilan tanpa pengurangan peta

- [Pembuat arsip](scripts/trail-map.mjs) mencoba kompresi zlib tingkat 9 dengan tiga pilihan memori per blok dan menyimpan aliran terkecil. [Pembaca](app/src/main/java/id/haula/trail/MapPages.kt) mendukung 64 dan 128 KiB. Cache isi tetap sekitar 3 MiB. Ada 716 blok baru. Batas ini hanya mencakup halaman peta terurai.
- [Perbandingan kedua peta](scripts/compare-trails.mjs) pada aset yang diekstrak langsung dari kedua APK bertanda tangan memeriksa panjang dan seluruh **93.786.558 byte** setelah dekompresi. SHA-256 identik `6cd421d5fb6632b5ab67a3e244d128de8f07709ce7ed1dd02d150e8508935e80`. Medan tidak diganti. SHA-256 peta terkemas dan medan tersimpan di [trail.sha256](scripts/trail.sha256).
- Pemeriksaan sumber nasional dan acuan 2.1 mencakup 1.899.366 blok, 602.554 rekaman titik lokasi dan 7.577.795 titik geometri. Perbandingan dengan 3.0.0 mempertahankan 545.875 rekaman garis lama beserta 81.278 tambahan dari 3.1.0 dalam 7.606 blok. Ini hitungan rekaman dengan pengulangan ubin. Tidak ada penambahan data geografis baru pada 3.2.0.
- [Uji nasional](app/src/fullMapTest/java/id/haula/trail/NationalDataTest.kt) memeriksa titik dan tengah sisi jalur terhadap medan pembanding, termasuk 548.249 bagian jalur. Terdapat 14.606.914 pemeriksaan elevasi. Uji lain membandingkan setiap sampel medan ringkas dengan data acuan, pembacaan bersamaan, zoom, aliran air, akses dan kerusakan arsip.
- Pengukuran pada komputer memakai [pembaca Kotlin yang sama](scripts/BenchMap.java) dari build rilis sebelum optimasi Android. Kedua peta diambil dari APK dan disimpan di RAM. Pembaca menghasilkan isi identik, termasuk saat permintaan melintasi batas blok. Dengan cache isi 3 MiB yang kosong saat awal setiap putaran, dua pemanasan dan delapan pengukuran bergantian, median 3.000 akses berkelompok berubah dari 20,69 menjadi 29,63 milidetik (66 menjadi 52 pembacaan halaman). Untuk 300 lompatan berjauhan, median berubah dari 145,82 menjadi 226,65 milidetik (419 menjadi 316 pembacaan). Blok lebih besar menambah sekitar 0,27 milidetik per lompatan pada pengujian ini. Pengukuran mencakup dekompresi, penyalinan dan pengecekan isi. Kecepatan penyimpanan HP, penggambaran layar dan kelancaran geser pada perangkat nyata belum diukur. Setelah `assembleRelease`, jalankan `./scripts/Compare-Release.ps1 -MeasureMap` untuk mengulang.

## Hasil uji komputer dan batasnya

- Gradle 8.14.8 berjalan dengan `--offline`, JDK 21 dan SDK yang sudah ada. 98 pengujian lulus, 0 gagal, 0 galat, 0 dilewati. Rinciannya 67 pengujian unit, 10 pengujian nasional dan 21 pengujian host. Android Lint pada debug menghasilkan 0 galat dan 31 peringatan, sama jumlahnya dengan catatan 3.1.0. Peringatan mencakup 9 terkait versi SDK, alat dan dependensi, 14 konvensi parameter Compose, 6 saran KTX, 1 penggunaan ruang penyimpanan dan 1 batas API sumber daya. Pemeriksaan rilis juga lulus. Tidak dipasang alat atau dependensi baru.
- Pengujian UI memakai data contoh dalam ruang aplikasi uji, dengan tampilan 320 × 520, 320 × 600, 390 × 820 dan 740 × 360. Kode uji perangkat berhasil dikompilasi. Tidak ada APK yang dipasang ke perangkat atau emulator.
- **Belum diuji langsung** pada Motorola Edge 60 Fusion untuk versi ini, termasuk pembaruan di atas instalasi pribadi, kelancaran fling panjang, respons zoom nyata, rotasi dengan sensor, keterbacaan di luar ruangan, GPS di gedung dan vegetasi rapat, layar terkunci, daya selama pendakian, akurasi klinometer, kompas, dan dukungan barometer. Uji lama pada perangkat di arsip berikut tidak membuktikan perilaku rilis ini.
- Peta, estimasi waktu, simulasi arah, perkiraan cahaya dan titik air tetap perlu dipadukan dengan informasi kondisi lapangan. Aplikasi tidak mengambil cuaca, status jalur atau izin dari internet, tidak menghitung jalur aman otomatis dan tidak menghubungi siapa pun.

## Arsip Haula 3.1.0 • Verifikasi 28 Desember 2026

[APK Haula 3.1.0](.local/previous/Haula-3.1.0-code8.apk) • Kode 8 • `id.haula.trail` • [SHA-256](.local/previous/Haula-3.1.0-code8.apk.sha256) • [Pratinjau lokal](out/pratinjau-3.1.0/index.html)

### Ukuran berkas rilis

Pengukuran membandingkan kedua APK yang sudah ditandatangani. Satu MB desimal berarti 1.000.000 byte. Kolom DEX menunjukkan besar kode saat tersimpan di APK.

| Komponen dalam byte | 3.0.0 kode 7 | 3.1.0 kode 8 | Perubahan |
| --- | ---: | ---: | ---: |
| Peta Indonesia | 57.306.337 | 61.918.402 | +4.612.065 |
| Medan | 35.899.990 | 32.037.796 | −3.862.194 |
| DEX | 3.216.548 | 1.648.995 | −1.567.553 |
| Lainnya, termasuk tanda tangan dan penyelarasan | 2.347.587 | 2.341.973 | −5.614 |
| **Seluruh APK** | **98.770.462** | **97.947.166** | **−823.296** |

Hasil akhir **97,95 MB**, berkurang **0,83%**. Pengemasan DEX menggunakan opsi bawaan plugin Android. Android bisa memerlukan ruang tambahan dan waktu untuk menyiapkan kode saat pemasangan. Ukuran aplikasi setelah instalasi, penggunaan RAM, waktu buka awal dan konsumsi baterai belum diukur di HP.

- SHA-256 versi 3.1.0 kode 8 adalah `f4b43bcb0bb50fa8b99945ceb46b662e58baccbb402f8f0b2998341d0030fac0`.
- Acuan versi 3.0.0 kode 7 disimpan di [arsip lokal](.local/previous/Haula-3.0.0-code7.apk) dengan SHA-256 `dd00aad1be87684e1c2967550caf6838962bb96450276cb9288314669266eb61`.
- [Pemeriksaan rilis](scripts/Compare-Release.ps1) memverifikasi kedua tanda tangan, sertifikat pembaruan yang sama, penyelarasan APK, paket, versi dan izin yang tidak berubah. Tidak ada izin `INTERNET`. Pemeriksaan mencakup 166 aset termasuk peta dan medan, keberadaan profil DEX, kesamaan font dan sembilan berkas suara. Kedua berkas geografi dapat dibaca langsung dari APK.
- Tidak ada dependensi atau izin baru. Skema Room `id.haula.trail.TrailDb/1.json` identik dengan salinan awal. Seluruh pengujian dijalankan di komputer menggunakan data lokal atau sintetis, tanpa memasang apa pun ke HP.

### Apa yang bertambah di peta

[Perbandingan dua arsip HMP1](scripts/compare-trails.mjs) menguraikan arsip lama dan baru serta memeriksa hash versi terkemas dan terurai. Seluruh **1.899.366 blok** ditinjau. Kamus, latar hingga zoom 11, penanda perairan, **602.554 rekaman POI** dan **545.875 rekaman objek lama** tetap cocok. Untuk tiap blok dan tingkat zoom, setiap rekaman lama ditemukan dengan isi dan urutan yang sama.

- Ada **81.278 rekaman tambahan** di **7.606 blok**. Rinciannya 37.676 rekaman anak sungai dan 43.602 rekaman jalan kecil. Sebanyak 742 dari tambahan ini memiliki tag jembatan. Hitungan menyertakan pengulangan antarblok, sehingga tidak mewakili jumlah jalan atau sungai unik.
- [Pemeriksa data asli](scripts/verify-trails.mjs) lulus terhadap sumber nasional dan peta 2.1.0. Dari 627.153 rekaman akhir terdapat 536.312 rekaman yang dilindungi untuk pendakian dan 9.563 objek penunjang lama. Sebanyak 530.377 rekaman dengan tag jalur utama sudah termasuk dalam jumlah yang dilindungi.
- Pembaca peta diuji pada sampel **1.972 ubin zoom 14** sekitar 220 gunung. Pembandingan dengan peta sumber mencakup 6.640 rekaman anak sungai dan 10.570 rekaman akses. Pada sampel label, 124 representasi katalog ganda dikeluarkan dari lapisan gambar dasar dan 59 rekaman lain tetap tampil di data gambar. Pembacaan POI asli tidak berubah.
- Arsip peta terurai menjadi 93.786.558 byte dalam 1.432 halaman. [Pembuatan ulang lokal](scripts/Build-Trails.ps1) dari salinan sumber menghasilkan hash identik untuk peta terurai, peta terkemas, indeks pelindung elevasi, data HDE3 dan HDE4. [Hash rilis](scripts/trail.sha256) diperiksa lagi pada aset APK.

### Medan dan kinerja

- [Pengujian data nasional](app/src/fullMapTest/java/id/haula/trail/NationalDataTest.kt) membandingkan **399.310.848** sampel dari **6.093 ubin**. Seluruh nilai HDE4 hasil pembacaan sama persis dengan HDE3 dari 3.0.0. Pengujian kerusakan data juga memeriksa penolakan blok terpotong atau berubah dan pembacaan ulang blok sehat.
- Sebanyak 16.802.780 sel terlindungi cocok dengan sumber medan sebelum pemadatan 3.0.0. Pemeriksaan elevasi jalur meliputi 7.577.795 titik dan 7.029.119 titik tengah ruas. Seluruh 14.606.914 pembacaan tersedia dan cocok.
- Dalam satu putaran JVM di komputer ini, jumlah waktu baca dan penguraian 6.093 ubin adalah 6.154 ms untuk HDE3 dan 10.166 ms untuk HDE4, atau sekitar 1,01 dan 1,67 ms per ubin. Ini mengukur pembacaan saat ubin belum tersedia dalam cache, termasuk biaya penguraian. Hasil bergantung pada komputer dan beban proses lain. Penghematan ukuran dibayar dengan waktu penguraian yang lebih lama.

### Hasil pengujian komputer

Dengan cache dependensi yang tersedia, Gradle 8.14.8 berjalan memakai `--offline -PfullMapTest=true -PhostUi=true`. Tugas `testDebugUnitTest`, `lintDebug`, `assembleRelease` dan `assembleDebugAndroidTest` berhasil. **72 dari 72 tes lulus** di 15 kelas. Tidak ada tes dilewati. Versi sebelumnya mencatat 45 tes. Lint Android menemukan **0 kesalahan dan 31 peringatan**. Jumlah dan kategori peringatan sama dengan acuan. Terdapat 14 temuan penempatan parameter Modifier, 6 saran ekstensi KTX, 9 pemberitahuan terkait versi perkakas, dependensi atau target API, satu pemeriksaan versi SDK yang tidak lagi diperlukan dan satu catatan perhitungan ruang penyimpanan.

| Cakupan | Yang diperiksa |
| --- | --- |
| Peta dan GPX | Baca nasional, ketahanan arsip, perbesaran, pergantian lapisan, penegasan garis, tampilan siang dan malam, titik berdekatan, label, impor dan ekspor GPX, jeda antarsegmen, elevasi yang kosong. |
| Pengukuran | Jarak, arah, batal, ulang, titik ganda, batas sampel profil, penyimpanan sketsa terpisah dan kecocokan GPX semula. |
| Lokasi dekat jalur | Jarak sepanjang garis, jarak tegak lurus, jalur bolak-balik, celah GPX, pemilihan radius, pembukaan hasil di peta serta kembali dari alat ukur. |
| Persiapan | Persediaan, aturan, zona tas, urut berat, stok dan kedaluwarsa, tunda, centang, batal dan rencana yang berlangsung beberapa hari. |
| GPS | Batas kedaluwarsa posisi, sinyal multiband, pemulihan, jeda, layar mati simulasi dan enam jam waktu layanan simulasi. Data berasal dari pengujian lokal. |
| Data lama | [Tes pemulihan](app/src/hostUi/java/id/haula/trail/LocalDataTest.kt) memakai JSON sintetis tanpa kolom baru, penyimpanan Room, pencadangan dan pemulihan ZIP terenkripsi. Dibandingkan profil, inventaris, checklist yang sudah dicentang, rencana, rute tersegmentasi, rekaman beserta sampel, penanda serta isi berkas lampiran sintetis. |

[Uji UI](app/src/hostUi/java/id/haula/trail/TrailScreenTest.kt) menggunakan Robolectric API 34 dengan grafis native, area 320 × 520, 320 × 600, 390 × 820 dan 740 × 360 dp. Pemeriksaan membandingkan warna garis saat penegasan aktif dan mati serta menunggu bingkai peta stabil. Posisi enam tombol pada peta dari detail GPX diperiksa sebelum, selama dan setelah layar penuh. [Galeri](out/pratinjau-3.1.0/index.html) berisi 15 gambar hasil render, terpisah dari paket aplikasi. Seluruh 15 PNG identik pada dua putaran uji terakhir.

### Batas pengujian

- **Versi 3.1.0 belum dipasang atau dijalankan di HP.** Pemasangan di atas data pribadi asli, migrasi di Android 17, pengujian instrumen, pembacaan GPX lewat pemilih berkas Android serta tampilan pada Motorola belum dicoba. Paket pengujian perangkat hanya dikompilasi.
- Belum ada pengukuran GPS fisik di bawah vegetasi rapat, di dalam ruangan atau saat berjalan dengan layar terkunci. Sensor, alarm, suara, pemulihan setelah sistem mematikan proses dan ketahanan baterai di perangkat asli belum diverifikasi. Perubahan status sinyal tidak meningkatkan kemampuan antena.
- Uji host tidak bisa memastikan kelancaran gambar saat peta digeser, diputar, diperbesar cepat atau dipakai lama di GPU HP. Belum ada audit pembaca layar dan semua ukuran huruf.
- Data peta memakai sumber lokal yang sama. Detail tambahan terbatas pada blok terpilih. Periksa akses, perubahan jalur, air dan kondisi lapangan secara mandiri. Sketsa dan pencarian sekitar jalur tidak menghasilkan rute jalan otomatis. [Panduan penggunaan](PANDUAN.md) dan [asal data beserta lisensi](SUMBER.md) menjelaskan cakupan ini.

---

## Arsip Haula 3.0.0 • Uji Motorola dan pembaruan GPS

[APK rilis](.local/previous/Haula-3.0.0-code7.apk) versi 3.0.0 kode 7, paket `id.haula.trail`, **98.770.462 byte** atau 98,77 MB desimal. [SHA-256](.local/previous/Haula-3.0.0-code7.apk.sha256) `dd00aad1be87684e1c2967550caf6838962bb96450276cb9288314669266eb61`. Peta, elevasi dan seluruh fitur offline tetap satu paket. Sertifikat sama dengan rilis sebelumnya, verifikasi tanda tangan dan penyelarasan lulus, tanpa izin INTERNET. Sumber rujukan GPS dan batasan fisik tercantum di [SUMBER.md](SUMBER.md).

## Pemeriksaan pada Motorola Edge 60 Fusion • Android 17

- Pemasangan 3.0.0 kode 6 melalui USB berhasil langsung dari versi 2.0.1. Tanda tangan, waktu instalasi awal dan lokasi direktori data tetap sama. Hash APK pada HP cocok dengan APK kode 6. Aplikasi utama dibuka dan merender tampilan. Isi pribadi tidak dibaca.
- Kode 6 diuji melalui paket QA terpisah dengan peta dan medan yang sama. Dua belas tes instrumentasi lulus dalam satu rangkaian. Uji meliputi tampilan 37 tujuan navigasi memakai data contoh, pencarian, peralatan, checklist, logistik, biaya, simulasi tas, layar penuh, kunci sentuh, mode malam, kompas, ekspor GPX/CSV/PNG, pembacaan data medan, 3D dan pemulihan cadangan lokal. Dua tes tambahan lulus untuk impor foto sintetis, pemutaran sembilan klip pada volume pemutar nol, ketersediaan LED belakang dan pola SOS. Sinyal SOS tidak dipancarkan.
- Layar privat pada HP menguji kestabilan peta dalam 12 kondisi termasuk perpindahan zoom 11–12, pergeseran peta, posisi simulasi, rotasi 45° dan 137°, kembali ke utara dan tema gelap. Seusai tampilan stabil, 0 penggambaran ulang tambahan terdeteksi saat data tidak berubah. Sensor akselerometer, magnetometer, vektor rotasi serta giroskop menghasilkan data. Android tidak melaporkan sensor tekanan pada unit ini.
- Saat pengujian awal, halaman Diagnostik memerlukan dukungan peluncur izin pada layar privat dan notifikasi perekaman memerlukan tujuan untuk membuka aplikasi uji. Kedua masalah tersebut diperbaiki dalam konfigurasi uji. Pengujian diulang. Tidak ada perubahan izin aplikasi utama untuk pengujian.
- Pada kode 6, uji GPS asli dengan layar menyala menerima satu posisi. Mulai, jeda, lanjut, akhiri, serta simpan berhasil. Percobaan berikutnya selama 106 detik menyertakan periode layar terkunci. Layanan tetap aktif dan menahan wake lock, tetapi tidak ada pembacaan posisi selama percobaan itu. Uji penerimaan posisi saat terkunci gagal.
- Kode 7 meminta pembaruan per detik saat pencarian. Uji GPS asli memverifikasi interval awal dan jeda, lanjut serta akhiri. Selama 77 detik dengan layar menyala tidak ada posisi yang diterima. Hasilnya 0 sampel mentah dan 0 titik ditolak. Tes yang mensyaratkan penerimaan posisi gagal. Penerimaan di ruangan atau vegetasi rapat belum terbukti membaik.
- Di kode 7, tiga tes antarmuka dan dua tes alur menyeluruh lulus, termasuk 37 halaman dan ekspor. USB terputus di tengah pengujian peta.
- Lokasi dikembalikan ke kondisi awal nonaktif setelah tes. Pada 28 Desember 2026, setelah USB tersambung kembali, kode 7 berhasil dipasang sebagai pembaruan kode 6. SHA-256 APK terpasang cocok dengan rilis. Waktu instalasi pertama serta identitas direktori data pengguna utama tetap sama. Isi data pribadi tidak diperiksa. Kedua paket uji `id.haula.trail.qa` dan `id.haula.trail.qa.test` dihapus. ADB mengonfirmasi paket utama dan aktivitas peluncur tetap terdaftar. Tidak ada pengujian GPS tambahan saat pemasangan ini.
- Hasil di HP tidak mengukur akurasi absolut dalam hutan atau ruangan, gerak selama perjalanan panjang, ketahanan baterai, maupun pemulihan setelah reboot fisik. Pemeriksaan layar memastikan halaman bisa dibuka, belum mencakup setiap kemungkinan pilihan dan kombinasi perangkat.

## Verifikasi kode 7

- Gradle `assembleRelease --offline` berhasil. Build debug dengan `-PfullMapTest=true -PhostUi=true` dan pemeriksaan `testDebugUnitTest lintDebug` berhasil. Semua 45 tes komputer lulus tanpa ada yang dilewati. Android lint melaporkan 0 kesalahan dan 31 peringatan. `apksigner`, `zipalign`, perbandingan 166 aset dan sembilan klip suara lulus.
- Permintaan GPS saat pencarian awal dan pemulihan dapat dipercepat sampai satu detik. Indikator satelit, warna oranye untuk posisi terakhir dan batas waktu pratinjau membantu membedakan pencarian dari posisi baru. Lokasi dari cache hanya untuk pratinjau. Rincian ada dalam [panduan GPS](PANDUAN.md).
- Hash peta dan medan sama dengan kode 6 di bawah. Arsip kode 6 tersimpan di `.local/previous/Haula-3.0.0-code6.apk`.

## Arsip pemeriksaan kode 6 sebelum pengujian USB

[Haula kode 6](.local/previous/Haula-3.0.0-code6.apk) berukuran **98.770.462 byte** (98,77 MB desimal). Batas rilis 100.000.000 byte berlaku setelah penandatanganan. Selisih terhadap APK 2.1.0 berukuran 496.578.078 byte adalah 397.807.616 byte (80,11%). Ukuran instalasi, cache dan data pemilik di HP akan berbeda.

- Paket `id.haula.trail`, kode versi 6. [SHA-256](.local/previous/Haula-3.0.0-code6.apk.sha256) `737b2eb7f6eaa4cee3ec6133bbafcebae739e6cfd912b4a5ead1124fd778bd20`. Tanda tangan dan penyelarasan 16 KiB lulus pemeriksaan. Sertifikat dan daftar izin sama dengan 2.1.0. Manifest akhir tidak meminta izin INTERNET.
- Aset peta 57.306.337 byte dan medan 35.899.990 byte cocok dengan hash acuan pada saat itu. Keduanya berada di APK dan mendukung akses langsung. Pemeriksaan 166 aset serta sembilan klip suara lulus. Indeks 21.193 nama puncak, 3.141 titik pendukung dan ikhtisar tetap ada. Aset pengguna tidak ditambahkan ke berkas instalasi.
- `node scripts/verify-trails.mjs` serta `node scripts/verify-trails.mjs --compare-v2` menguji sumber nasional dan hasil versi 2.1.0. Rentang wilayah dan kelompok zoom 0–11 utuh. Di 1.899.366 blok detail, data 602.554 rekaman titik dan 536.312 rekaman jalur yang dikenali identik sampai ke setiap byte, termasuk koordinat, tag, urutan dan zoom asal. Di antaranya terdapat 530.377 rekaman kategori `path`, `track`, `steps`, `footway` atau `bridleway`. Hitungan mencakup pengulangan antarblok, sehingga jumlah jalur unik tidak diketahui.
- Mulai zoom 12, latar memakai tingkat 11 di bawah jalur dan titik detail. Jalan lokal, gedung, sungai dan unsur latar lain berkurang. Jalur akses yang hanya diberi label jalan umum di sumber bisa tidak muncul. Lihat [aturan pemilihan](SUMBER.md).
- [Uji nasional](app/src/fullMapTest/java/id/haula/trail/NationalDataTest.kt) membuka 1.349 halaman terkompresi, mencocokkan hash peta virtual, menguji pembacaan serentak serta 208 kombinasi dari 26 lokasi dan delapan zoom. Semua 6.093 ubin medan dan 399.310.848 sampel dibandingkan dengan model lama. Seluruh 16.802.780 sampel yang dilindungi sama persis. Di luar area perlindungan, batas selisih per sampel terhadap model lama adalah 45 m pada zoom 10 dan 14 m pada zoom 12. Angka tersebut tidak mengukur kesalahan terhadap medan asli.
- Mapsforge membaca 548.249 bagian dari 536.312 rekaman jalur. Uji arsip menonaktifkan sementara penyaringan berdasarkan batas tampilan agar bagian yang melintasi tepi blok ikut dihitung. Pada 7.577.795 titik garis dan 7.029.119 titik tengah ruas, pembaca elevasi Haula mengembalikan nilai yang sama dengan model sebelumnya. Dari 14.606.914 pemeriksaan ini, tidak ada yang kehilangan nilai. Penyaringan tampilan saat aplikasi digunakan tetap aktif.
- `gradle -PhostUi=true -PfullMapTest=true testDebugUnitTest assembleRelease lintDebug assembleDebugAndroidTest --continue --offline` berhasil. 42 tes komputer lulus tanpa ada yang dilewati. Lint Android melaporkan 0 kesalahan dan 31 peringatan. Pengujian antarmuka dan layanan rekaman memakai Robolectric. Uji GPX mencakup segmen terpisah, waktu, ketinggian valid dan pengisian ketinggian yang hilang.
- Motorola tidak terdeteksi oleh ADB. APK 3.0.0 belum dipasang dan belum diuji di HP. Kelancaran peta saat digeser dan diputar, kedipan layar, daya tahan baterai, sensor, GPS layar terkunci dan pembaruan dengan data pribadi masih memerlukan pemeriksaan fisik.

## Arsip Haula 2.1.0

- APK bertanda tangan [Haula-2.1.0.apk](.local/previous/Haula-2.1.0.apk) berukuran **496.578.078 byte**. Batas rilis 500.000.000 byte. Ukuran sebelumnya 1.985.097.246 byte. Penghematan 1.488.519.168 byte atau 74,98%. Angka ini berlaku untuk file APK. Ruang instalasi dan data pengguna berbeda.
- Paket `id.haula.trail`, versionCode 5. [SHA-256](.local/previous/Haula-2.1.0.apk.sha256) `8bdc1b7e5ca7fad17985e5ea755a54ef6d865d549c29ab97fc89fb6323e46026`. Pemeriksaan apksigner dan zipalign 16 KiB lulus. Tanda tangan pembaruan cocok dengan rilis 1.x dan 2.0.1 dan izin sama dengan versi 2.0.1. Manifest tidak meminta izin INTERNET.
- Dua entri aset nasional di APK cocok dengan [hash rilis](scripts/compact.sha256) dan dapat diakses melalui offset berkas. Peta 402.931.845 byte, elevasi 88.082.057 byte, sisanya 5.564.176 byte. Data lokal lain yang diperiksa, termasuk indeks 21.193 nama puncak, 3.141 titik kegiatan luar ruang, peta ikhtisar dan sembilan klip WAV, tetap tersedia. Profil optimasi kode Android dibangun ulang.
- `node scripts/verify-map.mjs` membandingkan sumber dan hasil pengemasan. Dua kelompok zoom terbawah tetap identik. Dari 1.899.366 blok detail, 56.055 blok disunting dengan menyaring 45.266.391 rekaman poligon bangunan generik tanpa identitas. Seluruh 602.554 rekaman POI dan 6.463.580 rekaman jalan, termasuk 530.377 rekaman kategori jalur, tetap ada. Hitungan ini mencakup pengulangan objek antarblok peta. Urutan dan isi data yang dipertahankan cocok hingga tiap byte.
- `scripts/compact-terrain.mjs` memverifikasi hasil kompresi semua 6.093 ubin. Sebanyak 399.310.848 sampel tetap sama pada resolusi asli. Tidak ada pemotongan wilayah maupun penurunan tingkat zoom.
- Gradle `-PhostUi=true -PfullMapTest=true assembleRelease testDebugUnitTest lintDebug --offline` berhasil. Android lint melaporkan 0 kesalahan dan 31 peringatan.
- Pengujian akhir `-PhostUi=true -PfullMapTest=true testDebugUnitTest --offline` selesai dengan 38 dari 38 tes lulus, tanpa tes dilewati. Pengujian memakai komputer tanpa emulator. Pembaca APK memverifikasi 9.675 blok terkompresi, seluruh sampel medan, dan 182 kombinasi dari 26 lokasi serta tujuh tingkat perbesaran. Hash peta virtual sama dengan hasil pemrosesan sumber. Pengujian layanan GPS dan UI menggunakan Robolectric.
- Belum dipasang pada Motorola untuk versi 2.1.0. USB tidak terdeteksi saat pengecekan. Kelancaran saat menggeser dan memutar peta, kedipan, daya tahan baterai, dan hasil di lapangan belum diverifikasi pada HP.

## Haula 2.0.0 • 23 Desember 2026

- APK rilis saat itu berukuran 1.985.080.862 byte. Nama paket `id.haula.trail`, versionCode 3. SHA-256 `7ceae71cd84117f6048fe05721144ef62d199c95a0a8056458f1bd81e7fe0d5a`.
- Build Gradle dengan `-PhostUi=true testDebugUnitTest assembleRelease lintDebug --continue --offline` berhasil. Android lint melaporkan 0 kesalahan dan 33 peringatan. Hasil zipalign dan verifikasi tanda tangan lulus. Sertifikat sama dengan rilis 1.x.
- Izin INTERNET tidak tercantum dalam manifest APK. Izin CAMERA untuk LED diminta saat menyalakan senter atau SOS. Hash peta Indonesia, data medan, tampilan nasional, indeks puncak, titik pendakian dan sembilan klip suara di APK cocok dengan berkas sumber.
- 29 dari 29 tes komputer lulus pada pengujian akhir tanpa emulator. Ini termasuk tes layar darurat, sakelar suara, simulasi tas, mode layar penuh, rotasi dan lapisan peta. Simulasi antarmuka tidak menguji sensor fisik. Tes layanan mencakup pemulihan layanan, jeda, keluar jalur, panduan pulang, enam jam virtual dengan sampel buatan tiap 30 detik, pengingat dan pembacaan kembali 726 titik termasuk bagian awal. Tes tambahan memeriksa migrasi JSON lama, pilihan carrier, penggunaan alat, GPS adaptif, pengingat, posisi waypoint dan perkiraan waktu matahari.
- Setelah USB disambungkan kembali pada 23 Desember 2026, Motorola Edge 60 Fusion berhasil diperbarui dari 1.0.1 ke 2.0.0 melalui ADB tanpa mencopot aplikasi. Android melaporkan versionCode 3 dan waktu pemasangan pertama tetap sama. SHA-256 APK terpasang cocok dengan rilis. Paket uji tidak terpasang. Fitur versi ini belum diuji langsung pada HP. Hasil simulasi tidak membuktikan durasi baterai, keandalan saat layar terkunci, suara di perangkat, LED, respons kompas, akurasi di medan atau hilangnya kedipan saat rotasi peta. Uji perangkat versi sebelumnya hanya berlaku pada versi tersebut.

## Haula 1.0.1 • 23 Desember 2026

- APK rilis saat itu berukuran 1.983.908.902 byte, paket `id.haula.trail`, kode versi 2. Verifikasi apksigner, zipalign, izin tanpa INTERNET dan [SHA-256](.local/previous/Haula-3.2.0-code9.apk.sha256) lulus. Sertifikat cocok dengan versi 1.0.0. Isi peta, medan, ikhtisar, daftar puncak dan lokasi dalam APK cocok dengan kelima berkas sumber.
- Pada 1.0.0, peta yang didiamkan di tingkat zoom 9 pada emulator beresolusi 1220 × 2712 masih menghasilkan 86 bingkai tambahan selama enam detik. Sebagian area peta terlihat kosong bergantian. Mapsforge memakai buffer persegi untuk rotasi, sedangkan cache hanya berkapasitas 42 potongan. Haula kini memakai buffer persegi panjang dan kapasitas yang mengikuti jumlah potongan yang perlu ditampilkan.
- Pada Motorola Edge 60 Fusion Android 17, salinan uji terpisah memakai layar privat Android 1220 × 2712 dengan peta nasional lengkap. Setelah stabil, tidak ada gambar ulang tambahan selama 1,2 detik per kondisi pada tampilan nasional, zoom 9, sesudah digeser, medan Lawu, tombol perbesaran dan perubahan penanda posisi sintetis. Pengukuran sebelum dan sesudah memakai perangkat, durasi dan penghitung yang berbeda.
- Delapan dari sembilan tes perangkat lulus, termasuk render peta, medan 3D, GPX, cadangan, inventaris, pengeluaran, pencarian koordinat dan lokasi. Satu tes menu lapisan gagal pada jendela dialog di layar privat. Menu kemudian dipindah ke panel dalam aplikasi. Koneksi USB dilepas sebelum tes perangkat terakhir. Uji ulang panel ini lulus di komputer dengan Robolectric, termasuk perubahan lapisan, diagnostik dan cadangan. Tes perangkat tidak membaca data pribadi Haula dan tidak mengubah penyedia GPS.
- Seluruh 21 tes komputer lulus dengan perintah `.\gradlew.bat -PhostUi=true testDebugUnitTest`. Ini mencakup 19 tes unit, satu tes antarmuka dan satu tes layanan GPS. Simulasi di komputer memakai jam dan lokasi sintetis. Perekaman memisahkan celah saat jeda, mendeteksi keluar jalur, mengalihkan panduan saat pulang, mempertahankan titik balik setelah layanan dihidupkan kembali, tetap dijeda saat diam 140 detik, dan menyimpan hasil ke basis data.
- Android lint mencatat 0 kesalahan dan 33 peringatan. Pengujian GPS di medan sungguhan, ketahanan baterai dan pemasangan rilis 1.0.1 pada HP masih perlu dikonfirmasi.

## Riwayat versi 1.0.0

- APK 1.0.0 berukuran 1.983.892.518 byte. Pemeriksaan SHA-256, verifikasi tanda tangan dan zipalign lulus. Manifest tanpa izin INTERNET.
- Lima aset dalam APK cocok dengan hash sumber lokal. Peta Indonesia 1.852.193.034 byte, medan 6.093 tile termasuk detail 220 area puncak, 21.193 puncak bernama dan 3.141 lokasi pendukung. Jumlah titik peta tidak menunjukkan jumlah jalur resmi.
- 13 tes unit dan 6 tes instrumentasi debug lulus. Android lint mencatat 0 kesalahan dan 33 peringatan. Uji GPS simulasi pada emulator mencakup layar mati, peringatan keluar jalur dan melanjutkan sesi setelah proses dihentikan.
- APK rilis terpasang dan berjalan pada emulator Android 14 dalam mode pesawat. [Beranda](out/preview/home.png), [pencarian](out/preview/gunung.png), [Lawu](out/preview/lawu.png), [kontur dan jalur](out/preview/detail.png), [medan 3D](out/preview/medan.png) serta [GPX simulasi 26 titik dan dua waypoint](out/preview/gpx.png) tampil.
- Aplikasi 1.0.0 terpasang dan terbuka di Motorola Edge 60 Fusion. Gunakan [panduan](PANDUAN.md) untuk uji singkat di tempat yang dikenal sebelum mengandalkannya di gunung.
