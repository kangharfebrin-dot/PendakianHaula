# Pelacakan pendakian di Haula 4.3.0

[105 penyempurnaan](docs/tracking/status-4.3.0.md) · [Hasil rilis](docs/tracking/haula-4.3.0.md) · [Panduan](PANDUAN.md)

Prioritas pengujian berikutnya di perangkat adalah kestabilan GPS pada jalur pergi dan pulang yang bertumpuk, lama penerimaan di bawah vegetasi, selisih konsumsi baterai, kelancaran kamera saat merekam, peralihan detail saat HP hangat serta kompatibilitas GPU. Simulasi komputer dan status tiap butir dicatat terpisah agar batas hasil uji terlihat.

## Riwayat 4.2.0

[Status 82 penyempurnaan](docs/tracking/status-4.2.0.md) · [Perbandingan dengan 4.1.0](docs/tracking/haula-4.2.0.md) · [Panduan](PANDUAN.md)

Versi 4.2.0 mencakup peta 2D, Jelajahi Bumi, Tur GPX, Medan 3D serta pengaturan grafis dan performa. Kode pengembangan baru merujuk ke baris pemeriksaan per fitur. Nomor pintasan lama pada **Cari fitur** tetap dapat digunakan.

[Daftar implementasi dan cakupan H01–H66 beserta S01–S07](docs/tracking/haula-4.0.0.md) · [Pengujian](VERIFIKASI.md) · [Rujukan riset](docs/tracking/RISET.md)

[Pintasan E01–E07](docs/tracking/haula-4.1.0.md) meliputi globe, lapisan citra, tur GPX dan tinjauan persiapan. Pengujian lapangan masih diperlukan untuk menilai akurasi penerima Motorola, kinerja saat tur panjang dan konsumsi daya.

Status 4.0.0 membedakan fitur yang dapat dipakai dari pengukuran fisik di medan nyata. Hasil pengujian komputer tidak menetapkan akurasi GPS, frekuensi gambar atau daya tahan baterai pada perangkat tertentu.

## Katalog dasar sampai versi 3.5.0

[Pembaruan 3.5.0 dan pengujian lapangan](docs/tracking/peta-gps-3.5.0.md) · [Pembaruan 3.4.0](docs/tracking/peta-gps-3.4.0.md)

Di Beranda dan Saya, gunakan **Cari fitur**. Tulis istilah sehari-hari atau nomor dari katalog ini. Dua butir masih berstatus sebagian karena pengujian fisik belum dilakukan. Delapan prioritas lanjutan peta dan GPS dibahas terpisah dalam pembaruan 3.5.0.

[**Buka katalog interaktif**](docs/tracking/katalog.html) · [Riset dan lisensi](docs/tracking/RISET.md) · [Fitur yang sudah tersedia](FITUR.md) · [Uji Motorola](UJI-MOTOROLA-3.2.0.md)

**10 prioritas dan 25 tambahan** ditinjau ulang untuk kode 13. Baca catatan setiap nomor untuk mengetahui alur yang tersedia, pengujian di komputer dan bagian yang masih memerlukan uji lapangan. Rancangan dan kriteria penerimaan di bawah catatan merupakan acuan pengujian. [Hasil aktual tersedia di sini](VERIFIKASI.md).

<a id="kelancaran"></a>
## Kelancaran dan presisi untuk seluruh fitur

Kriteria ini berlaku juga untuk fitur berikutnya. Periksa perubahan menggunakan data simulasi, lalu catat terpisah hasil perangkat asli.

- **Peta** — Kombinasikan pan, zoom, putaran, pergantian jari dan pembatalan gestur. Hitung kembali posisi di bawah jari. Sasaran galat proyeksi di layar kurang dari satu piksel pada area uji, termasuk setelah rotasi atau pemulihan kamera. Ukur interaksi GPS secara terpisah.
- **Pemutaran** — Uji waktu tampilan pada 24, 30, 60, 90, 120 dan 144 Hz, termasuk ketika frame tertunda. Jeda harus membekukan pilihan. Kursor peta dan grafik harus mengikuti jarak yang sama tanpa melintasi celah rekaman.
- **Layar** — Periksa potret, lanskap, layar penuh, teks yang terbaca dan ruang bagi kontrol. Uji peta langsung serta piksel di layar setelah ubin selesai dimuat. Ulangi dalam mode malam. Ukur waktu bingkai di HP sebelum menyatakan tingkat kelancaran perangkat.
- **Medan** — Pisahkan resolusi gambar, jarak sampel dan interval kontur. Bandingkan posisi garis sebelum dan sesudah perubahan tampilan. Jangan menyimpulkan ketelitian survei atau menulis elevasi hasil render ke GPX pengguna.
- **Data** — Tolak posisi GPS lama sebagai posisi terkini. Pertahankan GPX, batas segmen, sumber waktu dan data mentah. Hindari mengubah sensor, cadangan atau data pribadi selama uji.
- **Distribusi** — Proses memakai data lokal. Periksa izin jaringan, identitas aplikasi, sertifikat, ukuran APK dan isi aset. Catat perbedaan terhadap versi terakhir beserta batas pengujian.

## Mulai dari mana

1. Buka Diagnostik untuk memeriksa penerimaan GPS [P01](#p01) dan rata-rata bacaan [B01](#b01).
2. Impor GPX, periksa duplikat [B16](#b16), telaah batas akses [B12](#b12) dan lihat perpotongan air [B13](#b13). Gunakan Medan 3D [P06](#p06) untuk melihat sudut lereng.
3. Saat merekam, susun angka utama [P10](#p10) dan pilih interval laporan [B23](#b23). Sesudahnya periksa jeda dan kualitas rekaman [P02](#p02), lalu buat salinan GPX tersamar jika perlu [B17](#b17).

**Perkiraan pekerjaan** — *Ringan* berfokus pada satu alur dengan data yang sudah ada. *Sedang* memerlukan koordinasi beberapa bagian atau pengujian perangkat. *Besar* melibatkan pencocokan spasial, analisis lintas sesi, atau pengujian pemulihan. Ini perkiraan awal, bukan ukuran byte atau jadwal.

## Sepuluh prioritas utama

[P01 Uji penerima](#p01) · [P02 Kualitas jejak](#p02) · [P03 Pergi dan pulang](#p03) · [P04 Waktu di pos](#p04) · [P05 Laju pribadi](#p05) · [P06 Medan 3D](#p06) · [P07 Lintas hari](#p07) · [P08 Waktu kembali](#p08) · [P09 Pulihkan rekaman](#p09) · [P10 Dasbor pribadi](#p10)

<a id="p01"></a>
### P01 · Perbaikan dan diagnosis GPS Motorola

**Sebagian di 3.5.0** — Di Diagnostik, aktifkan Baca posisi sekarang. Jalankan uji 60 detik saat diam di tempat terbuka dan tertutup. Simpan perbandingan tanpa koordinat. Penyesuaian opsional hanya memengaruhi kamera. Perlu verifikasi lapangan di Motorola.

[ReceiverPanel.kt](app/src/main/java/id/haula/trail/ReceiverPanel.kt) · [ReceiverCheck.kt](app/src/main/java/id/haula/trail/ReceiverCheck.kt)

**Tujuan**

Temukan pada tahap mana posisi berhenti tersedia. Simpan ringkasan uji tanpa koordinat.

Pisahkan waktu mulai pencarian, status satelit, titik Android, alasan penolakan, dan titik yang benar-benar tersimpan. Tambahkan uji diam terhadap acuan yang diketahui.

**Uji penerimaan** — Uji langit terbuka dan area tertutup. Jika tidak ada sampel, tampilkan “belum mendapat posisi” dan biarkan jarak tetap nol.

*Sedang* · [TrackService.kt](app/src/main/java/id/haula/trail/TrackService.kt) · [Acquisition.kt](app/src/main/java/id/haula/trail/Acquisition.kt) · [SignalStatus.kt](app/src/main/java/id/haula/trail/SignalStatus.kt) · [Sensors.kt](app/src/main/java/id/haula/trail/Sensors.kt)

Rujukan [G01](docs/tracking/RISET.md#g01) · [G02](docs/tracking/RISET.md#g02) · [D11](docs/tracking/RISET.md#d11) · [D12](docs/tracking/RISET.md#d12) · [D13](docs/tracking/RISET.md#d13)

<a id="p02"></a>
### P02 · Peta kualitas sinyal GPS sepanjang perjalanan

**Tersedia di 3.5.0** — Lihat kualitas sepanjang jejak di Jelajahi rekaman. Di laporan Sinyal & daya, bandingkan gerak, kondisi langit dan konsumsi daya. Kondisi langit hanya tersedia bila diberi label saat merekam.

[RouteDetail.kt](app/src/main/java/id/haula/trail/RouteDetail.kt) · [LogPanels.kt](app/src/main/java/id/haula/trail/LogPanels.kt)

**Tujuan**

Tandai mutu posisi per ruas memakai akurasi yang dilaporkan dan umur sampel. Tampilkan kualitas sinyal satelit sebagai data terpisah bila tersedia.

Rekaman lama punya akurasi dan waktu. Data satelit historis tidak tersedia. Mulai dari akurasi posisi dan celah rekaman.

**Uji penerimaan** — Putuskan garis saat data terputus. Sediakan pola selain warna dan kategori “tidak diketahui”.

*Sedang* · [Storage.kt](app/src/main/java/id/haula/trail/Storage.kt) · [History.kt](app/src/main/java/id/haula/trail/History.kt) · [MapEngine.kt](app/src/main/java/id/haula/trail/MapEngine.kt) · [SignalStatus.kt](app/src/main/java/id/haula/trail/SignalStatus.kt)

Rujukan [G01](docs/tracking/RISET.md#g01) · [D11](docs/tracking/RISET.md#d11) · [D13](docs/tracking/RISET.md#d13)

<a id="p03"></a>
### P03 · Navigasi jalur naik dan turun yang bertumpuk

**Tersedia di 3.3.0** — Kemajuan sebelumnya dan arah gerak membantu memilih lintasan pergi atau pulang. Pilih kilometer alternatif pada kartu Jalur bertumpuk ketika ada dua kandidat.

[GeoTools.kt](app/src/main/java/id/haula/trail/GeoTools.kt) · [TrackService.kt](app/src/main/java/id/haula/trail/TrackService.kt)

**Tujuan**

Gunakan urutan titik, arah dan riwayat gerak untuk membedakan perjalanan pergi dan pulang pada lintasan yang sama.

Gunakan kecocokan sebelumnya, urutan segmen dan arah gerak. Pastikan perjalanan pulang tidak melompat ke jalur naik yang berimpit.

**Uji penerimaan** — Lewati pos yang sama dua kali. Pos berikutnya benar pada kedua arah. Saat ragu, tawarkan pilihan arah manual.

*Besar* · [GeoTools.kt](app/src/main/java/id/haula/trail/GeoTools.kt) · [TrackService.kt](app/src/main/java/id/haula/trail/TrackService.kt) · [FieldTools.kt](app/src/main/java/id/haula/trail/FieldTools.kt) · [Navigation.kt](app/src/main/java/id/haula/trail/Navigation.kt)

Usulan berdasarkan kebutuhan pribadi dan perilaku Haula. Rujukan [D18](docs/tracking/RISET.md#d18)

<a id="p04"></a>
### P04 · Pencatatan waktu tiba dan berangkat dari setiap pos secara otomatis

**Tersedia di 3.5.0** — Analisis rekaman → Pos memperkirakan masuk hingga 30 m dan keluar setelah 55 m. Koreksi tidak mengubah GPS. Statistik saat merekam menampilkan sampai tiga pos berikut dalam satu segmen GPX.

[LogStudy.kt](app/src/main/java/id/haula/trail/LogStudy.kt) · [LogPanels.kt](app/src/main/java/id/haula/trail/LogPanels.kt)

**Tujuan**

Kembangkan pengingat mendekati pos menjadi catatan kunjungan yang dapat disunting.

Beri jarak masuk dan keluar yang berbeda, waktu tunggu, serta status ragu untuk data GPS yang jarang. Simpan catatan kunjungan terpisah dari waypoint.

**Uji penerimaan** — Diam di batas area pos tidak menghasilkan kedatangan ganda. Kunjungan ulang tetap tercatat dan bisa dikoreksi.

*Sedang* · [TrackService.kt](app/src/main/java/id/haula/trail/TrackService.kt) · [FieldTools.kt](app/src/main/java/id/haula/trail/FieldTools.kt) · [Models.kt](app/src/main/java/id/haula/trail/Models.kt) · [History.kt](app/src/main/java/id/haula/trail/History.kt)

Rujukan [D04](docs/tracking/RISET.md#d04)

<a id="p05"></a>
### P05 · Estimasi waktu berdasarkan kemampuan mendakimu sendiri

**Tersedia di 3.5.0** — Pilih laju pribadi di Waktu. Titik pilihan di profil dapat menjadi batas hari. Per tahap, periksa jarak, kenaikan, jeda, waktu tiba dan selisih terhadap terbenam. Ketersediaan tempat bermalam perlu dipastikan sendiri.

[LogStudy.kt](app/src/main/java/id/haula/trail/LogStudy.kt) · [LogPanels.kt](app/src/main/java/id/haula/trail/LogPanels.kt)

**Tujuan**

Pelajari laju jalan dari rekaman pribadi menurut kemiringan, arah dan waktu istirahat. Tampilkan banyaknya contoh pendukung.

Gunakan perjalanan selesai yang waktu dan elevasinya memadai. Abaikan jeda dan perjalanan ganda saat menghitung pola laju.

**Uji penerimaan** — Jika data belum cukup, pakai pengaturan laju manual. Bandingkan perkiraan dengan waktu aktual dari perjalanan yang tidak dipakai untuk menghitung laju.

*Besar* · [RouteTiming.kt](app/src/main/java/id/haula/trail/RouteTiming.kt) · [RouteSchedule.kt](app/src/main/java/id/haula/trail/RouteSchedule.kt) · [History.kt](app/src/main/java/id/haula/trail/History.kt) · [FieldTools.kt](app/src/main/java/id/haula/trail/FieldTools.kt)

Rujukan [G15](docs/tracking/RISET.md#g15) · [D08](docs/tracking/RISET.md#d08)

<a id="p06"></a>
### P06 · Peta kemiringan medan dan peningkatan tampilan 3D

**Tersedia di 3.5.0** — Medan 3D mengikuti posisi di GPX atau rekaman dan menautkannya dengan grafik. Geser untuk melihat sekitar, lalu tekan bidik untuk kembali. Lereng permukaan berbeda dari lereng sepanjang jalur. Lapisan kerapatan membedakan sampel wilayah, detail dan koridor terpilih.

[TerrainScene.kt](app/src/main/java/id/haula/trail/TerrainScene.kt) · [TerrainCamera.kt](app/src/main/java/id/haula/trail/TerrainCamera.kt) · [TerrainView.kt](app/src/main/java/id/haula/trail/TerrainView.kt)

**Tujuan**

Hitung kemiringan permukaan dari data medan bawaan dan sinkronkan sorotan dengan profil serta peta 3D.

Hitung per ubin sesuai resolusi sumber dan batasi ukuran cache. Gunakan indeks jalur yang sama untuk memilih titik di peta 3D dan grafik.

**Uji penerimaan** — Bedakan kemiringan lereng dari kemiringan sepanjang GPX. Tandai area tanpa data dan hindari ketelitian semu saat diperbesar.

*Besar* · [TerrainGrid.kt](app/src/main/java/id/haula/trail/TerrainGrid.kt) · [TerrainScene.kt](app/src/main/java/id/haula/trail/TerrainScene.kt) · [TerrainView.kt](app/src/main/java/id/haula/trail/TerrainView.kt) · [Relief.kt](app/src/main/java/id/haula/trail/Relief.kt) · [RouteIndex.kt](app/src/main/java/id/haula/trail/RouteIndex.kt)

Rujukan [D07](docs/tracking/RISET.md#d07) · [D08](docs/tracking/RISET.md#d08)

<a id="p07"></a>
### P07 · Tracking pendakian beberapa hari

**Tersedia di 3.5.0** — Analisis per hari mengelompokkan sesi dengan rencana yang sama. Untuk menyusun perjalanan baru, gunakan Waktu dan pilih akhir tiap tahap pada grafik. Rencana ini terpisah dari rekaman aktual.

[LogStudy.kt](app/src/main/java/id/haula/trail/LogStudy.kt) · [LogPanels.kt](app/src/main/java/id/haula/trail/LogPanels.kt)

**Tujuan**

Satukan sesi jalan, istirahat dan bermalam dalam satu perjalanan dengan laporan per hari.

Kelompokkan beberapa sesi dengan identitas perjalanan yang sama. Pisahkan rekap harian dari data titik asli.

**Uji penerimaan** — Uji lintas tengah malam dan buka ulang saat kemah. Jeda tidak menambah jarak dan jejak antarsesi tidak tersambung otomatis.

*Besar* · [Models.kt](app/src/main/java/id/haula/trail/Models.kt) · [Storage.kt](app/src/main/java/id/haula/trail/Storage.kt) · [Journey.kt](app/src/main/java/id/haula/trail/Journey.kt) · [TrackService.kt](app/src/main/java/id/haula/trail/TrackService.kt) · [History.kt](app/src/main/java/id/haula/trail/History.kt) · [Backup.kt](app/src/main/java/id/haula/trail/Backup.kt)

Rujukan [D06](docs/tracking/RISET.md#d06)

<a id="p08"></a>
### P08 · Perhitungan waktu putar balik dinamis

**Tersedia di 3.3.0** — Statistik → Simulasi waktu kembali memakai jejak keluar utuh, batas tiba pilihan atau terbenam yang lebih awal, waktu istirahat dan cadangan. Alarm hanya diganti setelah konfirmasi.

[DashboardTools.kt](app/src/main/java/id/haula/trail/DashboardTools.kt)

**Tujuan**

Bandingkan waktu pulang dari posisi terkini dengan target tiba, sisa cahaya dan cadangan pilihan pengguna.

Tampilkan usulan batas baru disertai panjang rute pulang, waktu istirahat dan asumsi. Minta konfirmasi sebelum mengubah alarm yang dipasang.

**Uji penerimaan** — Pertahankan alarm manual. Jika rute pulang terputus atau posisi sudah usang, jelaskan mengapa perkiraan belum tersedia.

*Sedang* · [RouteTiming.kt](app/src/main/java/id/haula/trail/RouteTiming.kt) · [Safety.kt](app/src/main/java/id/haula/trail/Safety.kt) · [FieldTools.kt](app/src/main/java/id/haula/trail/FieldTools.kt) · [TrackService.kt](app/src/main/java/id/haula/trail/TrackService.kt)

Usulan berdasarkan kebutuhan pribadi dan perilaku Haula. Rujukan [D19](docs/tracking/RISET.md#d19)

<a id="p09"></a>
### P09 · Pemulihan rekaman ketika aplikasi berhenti mendadak

**Sebagian di 3.5.0** — Saat perekam terhenti, periksa posisi terakhir, jeda dan waktu GPS. Simpan GPX sebelum lanjut jika perlu. Bacaan ulang dengan waktu GPS terakhir dilewati. Pemulihan layanan dan boot disimulasikan. Uji fisik masih diperlukan.

[DashboardTools.kt](app/src/main/java/id/haula/trail/DashboardTools.kt) · [TrackService.kt](app/src/main/java/id/haula/trail/TrackService.kt)

**Tujuan**

Perluas pemulihan yang ada dengan pratinjau titik terakhir yang tersimpan, status jeda, durasi hilang dan pilihan lanjut atau akhiri.

Gunakan titik terakhir yang sudah masuk penyimpanan dan status sesi yang tercatat. Uji proses mati dan pemulihan cadangan pada data sintetis.

**Uji penerimaan** — Simulasikan proses terhenti dan HP menyala ulang. Rekaman sebelumnya utuh, tanpa titik ganda atau garis melintasi celah.

*Besar* · [Storage.kt](app/src/main/java/id/haula/trail/Storage.kt) · [MainActivity.kt](app/src/main/java/id/haula/trail/MainActivity.kt) · [TrackService.kt](app/src/main/java/id/haula/trail/TrackService.kt) · [Backup.kt](app/src/main/java/id/haula/trail/Backup.kt)

Usulan berdasarkan kebutuhan pribadi dan perilaku Haula. Rujukan [D20](docs/tracking/RISET.md#d20)

<a id="p10"></a>
### P10 · Dashboard tracking yang bisa kamu susun sendiri

**Tersedia di 3.5.0** — Buka Pengaturan atau Statistik saat merekam. Atur tiga angka dan pilih format Ringkas, Besar atau Fokus untuk tiap mode GPS. Mode yang belum disunting tetap menggunakan susunan lama.

[DashboardTools.kt](app/src/main/java/id/haula/trail/DashboardTools.kt) · [Tracking.kt](app/src/main/java/id/haula/trail/Tracking.kt)

**Tujuan**

Pilih angka yang ditampilkan, urutan, ukuran dan tata letak untuk tiap mode jalan.

Sediakan urutan kartu per profil jalan. Jika tidak ada pilihan, pertahankan tampilan yang sudah dipakai.

**Uji penerimaan** — Uji layar kecil dan mendatar. Kualitas posisi, jeda dan kendali berhenti tetap dapat dijangkau. Sediakan pengaturan ulang.

*Sedang* · [Tracking.kt](app/src/main/java/id/haula/trail/Tracking.kt) · [Models.kt](app/src/main/java/id/haula/trail/Models.kt) · [Personal.kt](app/src/main/java/id/haula/trail/Personal.kt)

Rujukan [D05](docs/tracking/RISET.md#d05)

## Dua puluh lima tambahan dari riset

Beberapa tambahan memperinci ide sebelumnya, misalnya jarak pemakaian sepatu dan privasi ekspor. Setiap usulan memiliki contoh perilaku yang bisa diuji. Tautan berkas menunjukkan titik awal pemeriksaan saat implementasi.

<a id="b01"></a>
### B01 · Tandai pos dari beberapa bacaan GPS

**Tersedia di 3.5.0** — Diagnostik mengharuskan lima bacaan stabil atau lebih selama sedikitnya empat detik. Periksa umur bacaan, sebaran dan selisih dari acuan pilihan. Konfirmasikan penanda secara manual.

[ReceiverCheck.kt](app/src/main/java/id/haula/trail/ReceiverCheck.kt) · [ReceiverPanel.kt](app/src/main/java/id/haula/trail/ReceiverPanel.kt)

**Tujuan**

Saat berhenti di pos atau lokasi kemah, ambil beberapa sampel sebelum menyimpan satu penanda. Tampilkan jumlah, sebaran dan umur sampel.

Ambil posisi segar selama pengguna diam. Tampilkan perkiraan pusat dan sebaran. Simpan setelah konfirmasi, tanpa menambah jarak atau mengubah jejak.

**Uji penerimaan** — Tanpa posisi, tombol simpan hasil otomatis tetap nonaktif. Satu bacaan tidak disebut rata-rata. Sebaran kecil tidak berarti posisi pasti akurat.

*Sedang* · [LocationSearch.kt](app/src/main/java/id/haula/trail/LocationSearch.kt) · [Acquisition.kt](app/src/main/java/id/haula/trail/Acquisition.kt) · [Routes.kt](app/src/main/java/id/haula/trail/Routes.kt) · [SignalStatus.kt](app/src/main/java/id/haula/trail/SignalStatus.kt)

Rujukan [D01](docs/tracking/RISET.md#d01) · [G02](docs/tracking/RISET.md#g02) · [D13](docs/tracking/RISET.md#d13)

<a id="b02"></a>
### B02 · Tinjau titik GPS yang tersaring

**Tersedia di 3.3.0** — Analisis rekaman → GPS memperlihatkan alasan titik tersaring dan simulasi akurasi 10, 25 atau 48 m. Simulasi tidak mengganti filter rekaman atau ekspor asli.

[LogPanels.kt](app/src/main/java/id/haula/trail/LogPanels.kt)

**Tujuan**

Ketuk lonjakan pada riwayat untuk melihat waktu, perkiraan akurasi, kecepatan dan alasan penyaringan.

Baca sampel lokal yang tersedia dan sediakan perbandingan jejak tersimpan dengan simulasi ambang lain. Batasi simulasi pada laporan.

**Uji penerimaan** — Mengubah ambang pratinjau tidak mengubah sampel asli, total perjalanan, filter saat merekam, atau ekspor standar. Periode tanpa data terlihat sebagai celah.

*Sedang* · [Storage.kt](app/src/main/java/id/haula/trail/Storage.kt) · [History.kt](app/src/main/java/id/haula/trail/History.kt) · [RouteChart.kt](app/src/main/java/id/haula/trail/RouteChart.kt) · [TrackService.kt](app/src/main/java/id/haula/trail/TrackService.kt)

Rujukan [D02](docs/tracking/RISET.md#d02) · [G01](docs/tracking/RISET.md#g01)

<a id="b03"></a>
### B03 · Catat lokasi terakhir ada sinyal seluler

**Tersedia di 3.5.0** — Tekan Tandai sinyal seluler di sini saat ada posisi terkini. Waktu posisi ditampilkan di daftar dan detail penanda. Tidak ada pemantauan SIM atau jaminan cakupan.

[Tracking.kt](app/src/main/java/id/haula/trail/Tracking.kt) · [Routes.kt](app/src/main/java/id/haula/trail/Routes.kt)

**Tujuan**

Saat masih mendapat sinyal telepon, tekan satu tombol untuk menandai tempat dan jamnya. Ini berguna saat kembali menyusuri jalur yang sama.

Gunakan penanda pribadi bertanggal dan konfirmasi manual. Jika GPS usang, minta lokasi dari peta. Tidak perlu membaca status kartu SIM.

**Uji penerimaan** — Saat sinyal seluler hilang, penanda tetap dapat dibuka offline. Tulis waktu pengamatan dan jangan menyatakan sinyal masih tersedia sekarang.

*Ringan* · [Tracking.kt](app/src/main/java/id/haula/trail/Tracking.kt) · [Models.kt](app/src/main/java/id/haula/trail/Models.kt) · [Routes.kt](app/src/main/java/id/haula/trail/Routes.kt) · [MapUI.kt](app/src/main/java/id/haula/trail/MapUI.kt)

Rujukan [G03](docs/tracking/RISET.md#g03)

<a id="b04"></a>
### B04 · Peringatan saat dekat titik pribadi

**Tersedia di 3.5.0** — Tentukan tujuan pribadi dan radius 50, 100, 200 atau 500 m. Dua bacaan akurat diperlukan. Pengulangan opsional membutuhkan dua bacaan di luar batas yang lebih lebar, jeda minimal lima menit dan dua bacaan saat masuk lagi.

[DashboardTools.kt](app/src/main/java/id/haula/trail/DashboardTools.kt) · [TrackService.kt](app/src/main/java/id/haula/trail/TrackService.kt)

**Tujuan**

Pilih penanda pribadi yang ingin diingatkan, misalnya simpang atau lokasi air, meski sedang merekam tanpa GPX.

Selama rekaman aktif gunakan posisi segar, radius pilihan, dan batas keluar yang lebih besar dari batas masuk. Sediakan mode satu kali dan jeda ulang.

**Uji penerimaan** — Jangan bunyikan peringatan berulang saat posisi melompat di batas radius. Peringatan menunjukkan kedekatan garis lurus, bukan akses ke lokasi.

*Sedang* · [TrackService.kt](app/src/main/java/id/haula/trail/TrackService.kt) · [FieldTools.kt](app/src/main/java/id/haula/trail/FieldTools.kt) · [Safety.kt](app/src/main/java/id/haula/trail/Safety.kt) · [Models.kt](app/src/main/java/id/haula/trail/Models.kt)

Rujukan [D04](docs/tracking/RISET.md#d04)

<a id="b05"></a>
### B05 · Plus Code lengkap untuk lokasi

**Tersedia di 3.5.0** — Pencarian koordinat menampilkan batas dan pusat sel Plus Code lengkap. Kode panjang dipertahankan saat disalin dari pencarian. Kode pendek tanpa acuan wilayah ditolak. Menyalin kode memerlukan ketukan pengguna.

[PlusCode.kt](app/src/main/java/id/haula/trail/PlusCode.kt) · [MapSearch.kt](app/src/main/java/id/haula/trail/MapSearch.kt)

**Tujuan**

Ketik kode lokasi lengkap untuk melihat kotak area di peta atau salin kode lokasi pos tanpa layanan pencarian alamat.

Konversi lokal dua arah berdasarkan spesifikasi. Tampilkan batas area dan pusatnya. Versi awal menolak kode pendek yang tidak punya acuan.

**Uji penerimaan** — Uji contoh standar, titik di batas sel dan kode salah. Konversi balik harus menghasilkan area yang memuat titik awal. Jangan menyalin ke papan klip tanpa tindakan pengguna.

*Ringan* · [MapSearch.kt](app/src/main/java/id/haula/trail/MapSearch.kt) · [FieldKit.kt](app/src/main/java/id/haula/trail/FieldKit.kt) · [GeoTools.kt](app/src/main/java/id/haula/trail/GeoTools.kt)

Rujukan [G08](docs/tracking/RISET.md#g08)

<a id="b06"></a>
### B06 · Pos langsung di grafik elevasi

**Tersedia di 3.3.0** — Pos di grafik elevasi dapat dipilih. Saat menelusuri satu ruas, penanda ikut disaring berdasarkan jarak dan segmen GPX.

[RouteChart.kt](app/src/main/java/id/haula/trail/RouteChart.kt) · [RoutePanels.kt](app/src/main/java/id/haula/trail/RoutePanels.kt)

**Tujuan**

Lihat posisi tiap pos pada profil. Ketuk tanda pos untuk memeriksa jarak, elevasi, dan letaknya di peta.

Gunakan proyeksi pos yang sudah dihitung untuk tab Pos. Gambar tanda berdasarkan jarak dan segmen, lalu kelompokkan label yang bertumpuk.

**Uji penerimaan** — Pada GPX simulasi, Pos Cemara berada di S1 dan Batu besar di S2. Ketika S2 diperbesar, hanya penanda S2 yang aktif. Ketukan memindahkan kursor yang sama di peta.

*Ringan* · [RouteChart.kt](app/src/main/java/id/haula/trail/RouteChart.kt) · [RouteExplorer.kt](app/src/main/java/id/haula/trail/RouteExplorer.kt) · [Navigation.kt](app/src/main/java/id/haula/trail/Navigation.kt) · [FieldTools.kt](app/src/main/java/id/haula/trail/FieldTools.kt)

Rujukan [G13](docs/tracking/RISET.md#g13) · [G15](docs/tracking/RISET.md#g15)

<a id="b07"></a>
### B07 · Ruas otomatis antarpos dan perubahan lereng

**Tersedia di 3.3.0** — Tab Ruas membagi lintasan menurut pos atau perubahan lereng. Batas segmen GPX tetap dipisahkan.

[RouteDetail.kt](app/src/main/java/id/haula/trail/RouteDetail.kt) · [RoutePanels.kt](app/src/main/java/id/haula/trail/RoutePanels.kt)

**Tujuan**

Pilih pembagian dari pos ke pos atau dari satu perubahan lereng ke perubahan berikutnya, selain jarak tetap yang sudah ada.

Tambahkan pilihan ke tab Ruas. Gunakan batas segmen GPX sebagai pemisah wajib. Abaikan lonjakan kecil saat membentuk ruas dari perubahan lereng.

**Uji penerimaan** — Jumlah panjang semua ruas sama dengan panjang jalur valid. Pos yang berjauhan di dua sisi celah tidak pernah diberi waktu lintas penghubung.

*Sedang* · [RouteIndex.kt](app/src/main/java/id/haula/trail/RouteIndex.kt) · [RoutePanels.kt](app/src/main/java/id/haula/trail/RoutePanels.kt) · [FieldTools.kt](app/src/main/java/id/haula/trail/FieldTools.kt)

Rujukan [G15](docs/tracking/RISET.md#g15) · [D08](docs/tracking/RISET.md#d08)

<a id="b08"></a>
### B08 · Bandingkan profil beberapa alternatif

**Tersedia di 3.3.0** — Bandingkan dua atau tiga profil berdasarkan jarak atau progres relatif. Sembunyikan garis dengan tombol per jalur dan sorot bagian yang sama pada sumbu pilihan untuk melihat jarak serta kenaikannya.

[RouteCopiesUI.kt](app/src/main/java/id/haula/trail/RouteCopiesUI.kt)

**Tujuan**

Bandingkan dua atau tiga rute menuju puncak pada satu grafik. Pilih sumbu kilometer atau persentase progres.

Perluas perbandingan dua jalur yang ada. Beri warna dan pola tiap rute, legenda yang bisa dimatikan, serta pilihan menyorot ruas. Jangan menganggap persentase sama berarti posisi geografis sama.

**Uji penerimaan** — Uji jalur berbeda panjang dan elevasi yang kosong. Sumbu persentase tidak mengubah jarak, profil asli, atau estimasi waktu.

*Sedang* · [Routes.kt](app/src/main/java/id/haula/trail/Routes.kt) · [RouteChart.kt](app/src/main/java/id/haula/trail/RouteChart.kt) · [RouteIndex.kt](app/src/main/java/id/haula/trail/RouteIndex.kt) · [MapUI.kt](app/src/main/java/id/haula/trail/MapUI.kt)

Rujukan [G12](docs/tracking/RISET.md#g12)

<a id="b09"></a>
### B09 · Sunting titik di tengah sketsa

**Tersedia di 3.5.0** — Tekan lama di dekat titik atau pilih ikon pensil. Gunakan pembesar bidikan saat perlu. Pindahkan, sisipkan, hapus atau batalkan perubahan. Fitur pembesar masih perlu diperiksa pada perangkat fisik.

[Measure.kt](app/src/main/java/id/haula/trail/Measure.kt) · [MeasureScreen.kt](app/src/main/java/id/haula/trail/MeasureScreen.kt)

**Tujuan**

Geser, sisipkan, atau hapus satu titik yang salah tanpa membatalkan seluruh sketsa. Pembesar membantu saat jari menutupi peta.

Masuk ke mode sunting melalui tekan lama. Selama titik dipilih, tunjukkan pembesar dan tombol selesai. Di luar mode ini, geser harus tetap menggerakkan peta.

**Uji penerimaan** — Pindahkan titik kedua dari lima, batalkan lalu ulangi. Empat titik lain tidak berubah. Setelah selesai, geser dan cubit peta berfungsi seperti semula.

*Sedang* · [Measure.kt](app/src/main/java/id/haula/trail/Measure.kt) · [MeasureScreen.kt](app/src/main/java/id/haula/trail/MeasureScreen.kt) · [MapEngine.kt](app/src/main/java/id/haula/trail/MapEngine.kt)

Rujukan [G05](docs/tracking/RISET.md#g05)

<a id="b10"></a>
### B10 · Gabung GPX tanpa menyambung celah

**Tersedia di 3.3.0** — Gabungkan dua atau tiga jalur sebagai salinan baru. Urutan, penanda dan batas segmen dipertahankan. Jarak antarsumber tidak ditambahkan.

[TrailCopies.kt](app/src/main/java/id/haula/trail/TrailCopies.kt) · [RouteCopiesUI.kt](app/src/main/java/id/haula/trail/RouteCopiesUI.kt)

**Tujuan**

Satukan file jalur naik, menuju kemah, dan pulang sebagai satu salinan multi-segmen. Atur urutannya sebelum menyimpan.

Pertahankan semua penanda, waktu, elevasi dan penanda awal segmen. Periksa batas jumlah titik termasuk waypoint agar salinan dapat diimpor kembali.

**Uji penerimaan** — Gabungkan dua ujung yang jauh, ekspor lalu impor ulang. Jarak perpindahan yang tidak direkam tidak ikut dihitung. Jika batas terlampaui, hentikan tanpa memotong titik.

*Sedang* · [Gpx.kt](app/src/main/java/id/haula/trail/Gpx.kt) · [Routes.kt](app/src/main/java/id/haula/trail/Routes.kt) · [RouteIndex.kt](app/src/main/java/id/haula/trail/RouteIndex.kt) · [Models.kt](app/src/main/java/id/haula/trail/Models.kt)

Rujukan [D06](docs/tracking/RISET.md#d06) · [G12](docs/tracking/RISET.md#g12)

<a id="b11"></a>
### B11 · Bedakan tangga dan jembatan di peta

**Tersedia di 3.3.0** — Lihat simbol tangga dan jembatan jika atribut tersedia. Perbesar untuk memeriksa penanda ruas dengan lebih jelas.

[MapEngine.kt](app/src/main/java/id/haula/trail/MapEngine.kt)

**Tujuan**

Pada zoom dekat, kenali tangga melalui garis berpalang dan jembatan melalui garis ganda. Ketuk untuk melihat atribut peta.

Baca atribut garis dari ubin yang sudah dimuat. Pertahankan prioritas garis GPX dan batas penyorotan privat. Gunakan gaya yang tetap terbaca pada mode malam.

**Uji penerimaan** — Uji ubin bersebelahan, putaran dan dua tingkat zoom. Hindari label ganda pada sambungan ubin. Gambar harus berhenti berubah setelah interaksi selesai.

*Sedang* · [TrailLines.kt](app/src/main/java/id/haula/trail/TrailLines.kt) · [MapSymbols.kt](app/src/main/java/id/haula/trail/MapSymbols.kt) · [MapEngine.kt](app/src/main/java/id/haula/trail/MapEngine.kt) · [NationalMap.kt](app/src/main/java/id/haula/trail/NationalMap.kt)

Rujukan [G10](docs/tracking/RISET.md#g10) · [G11](docs/tracking/RISET.md#g11) · [D16](docs/tracking/RISET.md#d16) · [D17](docs/tracking/RISET.md#d17)

<a id="b12"></a>
### B12 · Periksa batas akses di dekat GPX

**Tersedia di 3.3.0** — Periksa jalur menandai batas akses di sekitar GPX. Jarak antarjalan yang dekat dapat menghasilkan kandidat keliru. Selalu cek ketentuan pengelola.

[TrailSurvey.kt](app/src/main/java/id/haula/trail/TrailSurvey.kt) · [SurveyPanel.kt](app/src/main/java/id/haula/trail/SurveyPanel.kt)

**Tujuan**

Tampilkan ruas sekitar GPX yang ditandai privat atau akses khusus tujuan. Bedakan atribut yang terpetakan dari izin pendakian aktual.

Penyorotan Haula sudah melewati garis privat. Tambahkan panel inspeksi dan tanda khusus tanpa membuat ruas itu tampak sebagai jalur yang disarankan.

**Uji penerimaan** — Jika jalan privat sejajar dengan GPX, jangan menyatakan pengguna melewatinya tanpa kecocokan yang jelas. Sediakan status “akses tidak diketahui” saat data kosong.

*Sedang* · [TrailLines.kt](app/src/main/java/id/haula/trail/TrailLines.kt) · [NationalMap.kt](app/src/main/java/id/haula/trail/NationalMap.kt) · [RouteExplorer.kt](app/src/main/java/id/haula/trail/RouteExplorer.kt) · [AlongRoute.kt](app/src/main/java/id/haula/trail/AlongRoute.kt)

Rujukan [G11](docs/tracking/RISET.md#g11) · [D14](docs/tracking/RISET.md#d14)

<a id="b13"></a>
### B13 · Tinjau perpotongan jalur dan anak sungai

**Tersedia di 3.3.0** — Deteksi perpotongan dengan aliran air hanya pada garis GPX yang tersambung. Kandidat jembatan di sekitarnya belum membuktikan adanya penyeberangan yang dapat dipakai.

[TrailSurvey.kt](app/src/main/java/id/haula/trail/TrailSurvey.kt) · [SurveyPanel.kt](app/src/main/java/id/haula/trail/SurveyPanel.kt)

**Tujuan**

Sebelum berangkat, lihat calon perpotongan GPX dengan garis anak sungai. Ketuk satu lokasi untuk melihat peta di sekitarnya.

Periksa hanya ubin di sekitar jalur. Gabungkan hasil di tepi ubin dan tampilkan informasi jembatan jika atributnya berkaitan. Cakupan aliran air tidak merata.

**Uji penerimaan** — Lewati celah GPX dan dua garis yang sekadar berdekatan. Tanpa atribut jembatan, tampilkan “jembatan belum diketahui”. Jangan menyimpulkan debit, kelayakan menyeberang atau ketersediaan air.

*Besar* · [NationalMap.kt](app/src/main/java/id/haula/trail/NationalMap.kt) · [TrailLines.kt](app/src/main/java/id/haula/trail/TrailLines.kt) · [RouteIndex.kt](app/src/main/java/id/haula/trail/RouteIndex.kt) · [AlongRoute.kt](app/src/main/java/id/haula/trail/AlongRoute.kt)

Rujukan [G11](docs/tracking/RISET.md#g11) · [D17](docs/tracking/RISET.md#d17)

<a id="b14"></a>
### B14 · Lingkar jarak dari pusat peta

**Tersedia di 3.3.0** — Aktifkan lingkar jarak di Lapisan peta untuk membaca jarak garis lurus dari pusat peta.

[MapEngine.kt](app/src/main/java/id/haula/trail/MapEngine.kt)

**Tujuan**

Tampilkan cincin jarak dari posisi pilihan, misalnya 100, 250 dan 500 meter, ketika mencari lokasi sekitar pos atau kemah.

Tambahkan lingkaran opsional pada bidikan pusat peta. Skala mengikuti lintang dan zoom. Bedakan jarak lurus dari jarak menyusuri GPX.

**Uji penerimaan** — Bandingkan satu titik pada cincin dengan alat Ukur pada beberapa skala. Ukuran tetap sesuai setelah rotasi dan pusat peta tidak kembali ke GPS saat digeser.

*Ringan* · [MapEngine.kt](app/src/main/java/id/haula/trail/MapEngine.kt) · [MapProbe.kt](app/src/main/java/id/haula/trail/MapProbe.kt) · [GeoTools.kt](app/src/main/java/id/haula/trail/GeoTools.kt) · [Measure.kt](app/src/main/java/id/haula/trail/Measure.kt)

Rujukan [D03](docs/tracking/RISET.md#d03)

<a id="b15"></a>
### B15 · Arah hadap lereng di titik bidik

**Tersedia di 3.5.0** — Gunakan Periksa pusat peta → Baca titik pada Jelajahi jalur untuk melihat lereng, arah turun dan jarak sampel. Lapisan kerapatan juga tersedia di peta utama. Kerapatan bukan jaminan akurasi.

[FieldSlope.kt](app/src/main/java/id/haula/trail/FieldSlope.kt) · [MapProbe.kt](app/src/main/java/id/haula/trail/MapProbe.kt)

**Tujuan**

Lihat arah perkiraan turunnya permukaan tanah di satu titik, beserta jarak antarsampel medan.

Hitung arah penurunan dari elevasi titik sekitar pusat. Bedakan arah lereng dari arah kompas HP dan arah jalan. Tidak perlu menambah ubin nasional.

**Uji penerimaan** — Uji permukaan miring ke timur, lereng datar dan batas data. Jika sampel tidak cukup atau hampir datar, tampilkan “arah belum dapat ditentukan”.

*Sedang* · [TerrainGrid.kt](app/src/main/java/id/haula/trail/TerrainGrid.kt) · [MapProbe.kt](app/src/main/java/id/haula/trail/MapProbe.kt) · [FieldKit.kt](app/src/main/java/id/haula/trail/FieldKit.kt) · [TerrainScene.kt](app/src/main/java/id/haula/trail/TerrainScene.kt)

Rujukan [D07](docs/tracking/RISET.md#d07) · [D08](docs/tracking/RISET.md#d08)

<a id="b16"></a>
### B16 · Peringatan GPX ganda saat impor

**Tersedia di 3.3.0** — Impor membandingkan geometri dan batas segmen. Jika sama, pilih memakai yang lama atau menyimpan salinan. Tidak ada penimpaan otomatis.

[TrailCopies.kt](app/src/main/java/id/haula/trail/TrailCopies.kt) · [RouteCopiesUI.kt](app/src/main/java/id/haula/trail/RouteCopiesUI.kt)

**Tujuan**

Kenali berkas yang sudah pernah disimpan meski nama filenya berubah. Tawarkan buka jalur yang ada atau simpan salinan.

Bandingkan urutan koordinat, awal segmen, waktu dan atribut penting. Gunakan identitas ekspor jika tersedia, lalu periksa isi dan perbedaan waypoint.

**Uji penerimaan** — File identik yang diganti nama memicu peringatan. Arah terbalik, waktu baru atau pos tambahan tidak boleh ditimpa maupun disatukan diam-diam.

*Ringan* · [Gpx.kt](app/src/main/java/id/haula/trail/Gpx.kt) · [MainActivity.kt](app/src/main/java/id/haula/trail/MainActivity.kt) · [Routes.kt](app/src/main/java/id/haula/trail/Routes.kt) · [Models.kt](app/src/main/java/id/haula/trail/Models.kt)

Rujukan [G09](docs/tracking/RISET.md#g09)

<a id="b17"></a>
### B17 · Zona privasi sebelum ekspor GPX

**Tersedia di 3.5.0** — Pratinjau ekspor tersamar menyembunyikan awal dan akhir serta sampai empat zona pilihan. Ruas yang mungkin melintasi lingkaran ikut dibuang. Salinan tidak memuat waktu, nama asli, catatan dan waypoint. Periksa bagian tersisa sebelum membagikannya.

[TrailCopies.kt](app/src/main/java/id/haula/trail/TrailCopies.kt) · [RouteCopiesUI.kt](app/src/main/java/id/haula/trail/RouteCopiesUI.kt)

**Tujuan**

Tentukan area pribadi berbentuk lingkaran. Lihat bagian yang akan dihapus dari salinan GPX. Pengguna juga bisa memilih menyembunyikan waktu dan catatan.

Periksa juga garis yang melintasi area walau kedua ujungnya di luar. Pisahkan segmen dan hapus waypoint sensitif dari salinan. Jangan sertakan pusat zona atau nama sensitif dalam metadata.

**Uji penerimaan** — Buka ulang salinan uji. Tidak ada titik, garis penghubung, waypoint, atau teks yang dipilih untuk disembunyikan. Jika semua titik hilang, batalkan ekspor. File asli tetap utuh.

*Sedang* · [Gpx.kt](app/src/main/java/id/haula/trail/Gpx.kt) · [History.kt](app/src/main/java/id/haula/trail/History.kt) · [Routes.kt](app/src/main/java/id/haula/trail/Routes.kt) · [MapUI.kt](app/src/main/java/id/haula/trail/MapUI.kt)

Rujukan [G14](docs/tracking/RISET.md#g14)

<a id="b18"></a>
### B18 · Kelompok penanda per gunung

**Tersedia di 3.3.0** — Beri nama kelompok ketika menyimpan titik. Saring di daftar dan lapisan peta. Tujuan aktif dan penanda GPX tidak hilang karena filter kelompok.

[Routes.kt](app/src/main/java/id/haula/trail/Routes.kt) · [MapUI.kt](app/src/main/java/id/haula/trail/MapUI.kt)

**Tujuan**

Kelompokkan pos, tempat parkir dan titik lain per gunung atau perjalanan. Tampilkan satu kelompok tanpa menghapus sisanya.

Gunakan identitas penanda untuk keanggotaan kelompok. Mulai dengan pengelompokan yang sudah dapat diturunkan dari perjalanan, lalu simpan pilihan pribadi sebagai data opsional.

**Uji penerimaan** — Menonaktifkan satu kelompok tidak menghilangkan tujuan navigasi aktif. Cadangan lama tetap terbaca dan penanda tanpa kelompok tetap terlihat.

*Ringan* · [Models.kt](app/src/main/java/id/haula/trail/Models.kt) · [Routes.kt](app/src/main/java/id/haula/trail/Routes.kt) · [MapUI.kt](app/src/main/java/id/haula/trail/MapUI.kt) · [Backup.kt](app/src/main/java/id/haula/trail/Backup.kt)

Rujukan [G04](docs/tracking/RISET.md#g04)

<a id="b19"></a>
### B19 · Putar ulang dua pendakian bersamaan

**Tersedia di 3.5.0** — Analisis rekaman → Dua jejak menampilkan penanda A dan B pada satu peta. Waktu relatif, laju putar dan sertakan jeda dapat diatur. Titik terakhir ditahan saat satu rekaman selesai. Penanda disembunyikan di dalam celah waktu.

[LogStudy.kt](app/src/main/java/id/haula/trail/LogStudy.kt) · [LogPanels.kt](app/src/main/java/id/haula/trail/LogPanels.kt)

**Tujuan**

Bandingkan dua rekaman di jalur yang sama, dimulai dari menit nol. Lihat bagian ketika waktu perjalanan mulai berbeda.

Gunakan waktu relatif pada setiap rekaman. Sediakan pilihan untuk menyertakan jeda. Informasi yang hilang tidak diisi dengan posisi rekaan.

**Uji penerimaan** — Uji durasi berbeda dan satu rekaman yang terputus. Penanda berhenti pada titik terakhir tiap sesi. Jika tidak ada waktu yang valid, nonaktifkan pemutaran berdasarkan waktu.

*Sedang* · [History.kt](app/src/main/java/id/haula/trail/History.kt) · [MapEngine.kt](app/src/main/java/id/haula/trail/MapEngine.kt) · [RouteChart.kt](app/src/main/java/id/haula/trail/RouteChart.kt) · [RouteIndex.kt](app/src/main/java/id/haula/trail/RouteIndex.kt)

Rujukan [G16](docs/tracking/RISET.md#g16)

<a id="b20"></a>
### B20 · Perkirakan tinggi objek dengan klinometer

**Tersedia di 3.3.0** — Alat lapangan → Sensor menghitung estimasi dari jarak datar serta sudut atas dan bawah. Sudut mendekati tegak ditolak.

[FieldSensors.kt](app/src/main/java/id/haula/trail/FieldSensors.kt) · [FieldSlope.kt](app/src/main/java/id/haula/trail/FieldSlope.kt)

**Tujuan**

Masukkan jarak mendatar dan ukur sudut ke dasar serta puncak objek. Lihat sketsa sederhana dan perkiraan tinggi.

Klinometer sekarang hanya menampilkan besar kemiringan HP. Tambahkan acuan arah bidik beserta tanda atas dan bawah, lalu tahan dua bacaan. Sediakan masukan manual.

**Uji penerimaan** — Uji objek virtual dengan sudut atas 45°, dasar 0° dan jarak 10 m. Hasil mendekati 10 m. Tolak jarak nol dan sudut sangat dekat vertikal.

*Sedang* · [FieldSensors.kt](app/src/main/java/id/haula/trail/FieldSensors.kt) · [FieldMath.kt](app/src/main/java/id/haula/trail/FieldMath.kt) · [FieldKit.kt](app/src/main/java/id/haula/trail/FieldKit.kt)

Rujukan [G07](docs/tracking/RISET.md#g07)

<a id="b21"></a>
### B21 · Mode salin jalur ke kertas

**Tersedia di 3.3.0** — Salin peta ke kertas menyediakan lapisan yang disederhanakan, skala, utara di atas dan kunci sentuh. Kembali untuk menutup tampilan.

[SurveyPanel.kt](app/src/main/java/id/haula/trail/SurveyPanel.kt) · [MapGestures.kt](app/src/main/java/id/haula/trail/MapGestures.kt)

**Tujuan**

Bekukan tampilan peta dengan lintasan, utara, skala dan pos pilihan untuk memudahkan pembuatan sketsa cadangan di kertas.

Sediakan gaya garis kontras dan kunci gerakan peta sementara. Tetap tampilkan atribusi sumber serta cara keluar. Tidak perlu mengubah kecerahan sistem.

**Uji penerimaan** — Sentuhan biasa tidak menggeser peta dalam mode salin. Tombol kembali mengembalikan kamera dan semua lapisan. Rekaman aktif tetap berjalan.

*Ringan* · [MapUI.kt](app/src/main/java/id/haula/trail/MapUI.kt) · [MapEngine.kt](app/src/main/java/id/haula/trail/MapEngine.kt) · [MapCamera.kt](app/src/main/java/id/haula/trail/MapCamera.kt)

Rujukan [G06](docs/tracking/RISET.md#g06)

<a id="b22"></a>
### B22 · Kilometer per pasang sepatu

**Tersedia di 3.5.0** — Pada Laporan, pilih sepatu yang digunakan. Bila berganti, pilih pasangan kedua dan tentukan kilometer pergantian. Total tiap pasang diperbarui tanpa menambah panjang rekaman. Pembagian dapat dibatalkan.

[SeasonLog.kt](app/src/main/java/id/haula/trail/SeasonLog.kt)

**Tujuan**

Setelah perjalanan, pilih sepatu yang benar-benar dipakai. Lihat total kilometer dan atur jarak pengingat pemeriksaan tiap pasang.

Kaitkan ID alat pada daftar bawaan dengan pemakaian yang dikonfirmasi di jurnal. Tambahkan opsi pembagian jarak bila berganti sepatu. Pertahankan pengingat hari dan jumlah penggunaan yang sudah ada.

**Uji penerimaan** — Menyunting jurnal dua kali tidak menggandakan jarak. Sepatu cadangan yang tidak dipakai tidak memperoleh kilometer. Riwayat tetap terbaca meski nama barang diubah.

*Sedang* · [Models.kt](app/src/main/java/id/haula/trail/Models.kt) · [History.kt](app/src/main/java/id/haula/trail/History.kt) · [Gear.kt](app/src/main/java/id/haula/trail/Gear.kt) · [Loadout.kt](app/src/main/java/id/haula/trail/Loadout.kt)

Rujukan [D09](docs/tracking/RISET.md#d09) · [D10](docs/tracking/RISET.md#d10)

<a id="b23"></a>
### B23 · Ringkasan perjalanan berkala

**Tersedia di 3.3.0** — Pengingat perjalanan → Ringkasan otomatis memicu laporan lokal per jarak atau waktu aktif. Waktu bergerak, jarak, pendakian dan baterai terlihat di Statistik. Getaran opsional. Tanpa pembacaan angka lewat suara.

[ProgressReport.kt](app/src/main/java/id/haula/trail/ProgressReport.kt) · [Safety.kt](app/src/main/java/id/haula/trail/Safety.kt) · [TrackService.kt](app/src/main/java/id/haula/trail/TrackService.kt)

**Tujuan**

Setiap jarak atau durasi yang dipilih, dapatkan ringkasan jarak, waktu bergerak, total naik dan baterai tanpa membuka menu statistik.

Awali dengan notifikasi lokal dan getaran pilihan pengguna. Pembacaan angka dengan suara hanya jika suara bahasa Indonesia tersedia sepenuhnya offline. Gunakan layanan rekam yang ada.

**Uji penerimaan** — Jeda tidak memicu laporan ganda. Tidak ada unduhan suara. Jika notifikasi ditolak, tampilkan status dalam aplikasi dan jangan menjanjikan pesan saat layar terkunci.

*Sedang* · [FieldTools.kt](app/src/main/java/id/haula/trail/FieldTools.kt) · [TrackService.kt](app/src/main/java/id/haula/trail/TrackService.kt) · [Personal.kt](app/src/main/java/id/haula/trail/Personal.kt) · [Tracking.kt](app/src/main/java/id/haula/trail/Tracking.kt)

Rujukan [D05](docs/tracking/RISET.md#d05)

<a id="b24"></a>
### B24 · Tindak lanjuti rencana yang sudah lewat

**Tersedia di 3.3.0** — Beranda menampilkan rencana lewat tanggal. Lihat laporan terkait, tautkan rekaman bebas dengan konfirmasi, jadwalkan ulang atau arsipkan. Checklist dan stok tetap.

[SeasonLog.kt](app/src/main/java/id/haula/trail/SeasonLog.kt)

**Tujuan**

Saat membuka beranda, tautkan rencana lewat tanggal ke rekaman terkait, jadwal ulang, atau tandai batal.

Tawarkan pasangan berdasarkan identitas rencana yang tercatat. Untuk rekaman bebas, tampilkan pilihan manual. Jaga riwayat dan isi checklist asli.

**Uji penerimaan** — Dua rencana di tanggal yang sama tidak boleh digabung otomatis. Membatalkan rencana tidak mengurangi stok dan tidak mengubah riwayat penggunaan barang.

*Ringan* · [Home.kt](app/src/main/java/id/haula/trail/Home.kt) · [Planning.kt](app/src/main/java/id/haula/trail/Planning.kt) · [Models.kt](app/src/main/java/id/haula/trail/Models.kt) · [History.kt](app/src/main/java/id/haula/trail/History.kt)

Rujukan [G17](docs/tracking/RISET.md#g17)

<a id="b25"></a>
### B25 · Ringkasan jenis jalur dan data yang belum diketahui

**Tersedia di 3.3.0** — Rincian jarak menurut tipe jalan memperhitungkan arah, kedekatan dan panjang tiap bagian. Ruas tidak cocok tetap masuk kategori belum diketahui. Batas pemeriksaan ditandai.

[TrailSurvey.kt](app/src/main/java/id/haula/trail/TrailSurvey.kt) · [SurveyPanel.kt](app/src/main/java/id/haula/trail/SurveyPanel.kt)

**Tujuan**

Tinjau bagian GPX yang cocok dengan jalan setapak, tangga, atau jalur kendaraan. Sertakan panjang yang belum dapat dikenali.

Hitung menurut panjang ruas yang cocok, bukan jumlah ubin. Tampilkan tracktype hanya jika ada pada garis terkait. Jangan mengubahnya menjadi skor kesulitan pendakian.

**Uji penerimaan** — Uji dua jalan sejajar, persilangan dan segmen kosong. Panjang kategori termasuk “tidak diketahui” harus sama dengan panjang GPX valid. Atribut yang hilang tidak diberi nilai bawaan.

*Besar* · [NationalMap.kt](app/src/main/java/id/haula/trail/NationalMap.kt) · [TrailLines.kt](app/src/main/java/id/haula/trail/TrailLines.kt) · [RouteIndex.kt](app/src/main/java/id/haula/trail/RouteIndex.kt) · [RoutePanels.kt](app/src/main/java/id/haula/trail/RoutePanels.kt)

Rujukan [G10](docs/tracking/RISET.md#g10) · [G11](docs/tracking/RISET.md#g11) · [D15](docs/tracking/RISET.md#d15)

---

[Kembali ke prioritas](#sepuluh-prioritas-utama) · [Lihat hasil pemeriksaan peta dan sumber](docs/tracking/RISET.md)
