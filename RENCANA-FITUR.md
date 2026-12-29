# Rencana fitur tracking Haula

[**Buka katalog interaktif**](docs/tracking/katalog.html) · [Riset dan lisensi](docs/tracking/RISET.md) · [Fitur yang sudah tersedia](FITUR.md) · [Uji Motorola](UJI-MOTOROLA-3.2.0.md)

29 Desember 2026 WIB · Acuan Haula 3.2.0, kode 9 · **10 prioritas dan 25 usulan tambahan**. Status di bawah diperbarui untuk **3.2.1**. Tiga usulan tersedia dan dua lainnya baru terpenuhi sebagian. Nomor P01–P10 mengikuti urutan sepuluh fitur yang diminta untuk disimpan. Nomor B01–B25 memudahkan pencarian dan tidak mengubah urutan itu.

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

1. **Selidiki GPS terlebih dahulu.** Pada dua uji Motorola, tidak ada titik mentah yang diterima. [P01](#p01) memisahkan pencarian satelit dari penerimaan posisi dan proses penyaringan. [P02](#p02) dan [B01](#b01) bisa memanfaatkan hasilnya setelah ada sampel.
2. **Perbaiki pratinjau jalur secara terpisah.** [B06](#b06) menempatkan pos di profil, [B09](#b09) memudahkan koreksi sketsa, dan [B11](#b11) membedakan tangga serta jembatan. B06 dan B11 telah masuk ke 3.2.1. B09 masih direncanakan.
3. **Cegah berkas ganda.** [B16](#b16) cocok untuk alur impor GPX pribadi. Lanjutkan ke [B10](#b10) dan [B17](#b17) setelah pengujian ekspor dan impor ulang memastikan data sumber tetap utuh.

Tetap gunakan satu APK offline dengan cakupan peta Indonesia. Pertahankan data lama dan seluruh titik GPX. Ukur APK bertanda tangan dan lakukan pengecilan ukuran pada tahap akhir. Riset ini tidak menetapkan versi atau tanggal rilis.

**Perkiraan pekerjaan** — *Ringan* berfokus pada satu alur dengan data yang sudah ada. *Sedang* memerlukan koordinasi beberapa bagian atau pengujian perangkat. *Besar* melibatkan pencocokan spasial, analisis lintas sesi, atau pengujian pemulihan. Ini perkiraan awal, bukan ukuran byte atau jadwal.

## Sepuluh prioritas utama

[P01 Uji penerima](#p01) · [P02 Kualitas jejak](#p02) · [P03 Pergi dan pulang](#p03) · [P04 Waktu di pos](#p04) · [P05 Laju pribadi](#p05) · [P06 Medan 3D](#p06) · [P07 Lintas hari](#p07) · [P08 Waktu kembali](#p08) · [P09 Pulihkan rekaman](#p09) · [P10 Dasbor pribadi](#p10)

<a id="p01"></a>
### P01 · Perbaikan dan diagnosis GPS Motorola

Temukan pada tahap mana posisi berhenti tersedia. Simpan ringkasan uji tanpa koordinat.

Pisahkan waktu mulai pencarian, status satelit, titik Android, alasan penolakan, dan titik yang benar-benar tersimpan. Tambahkan uji diam terhadap acuan yang diketahui.

**Uji penerimaan** — Uji langit terbuka dan area tertutup. Jika tidak ada sampel, tampilkan “belum mendapat posisi” dan biarkan jarak tetap nol.

*Sedang* · [TrackService.kt](app/src/main/java/id/haula/trail/TrackService.kt) · [Acquisition.kt](app/src/main/java/id/haula/trail/Acquisition.kt) · [SignalStatus.kt](app/src/main/java/id/haula/trail/SignalStatus.kt) · [Sensors.kt](app/src/main/java/id/haula/trail/Sensors.kt)

Rujukan [G01](docs/tracking/RISET.md#g01) · [G02](docs/tracking/RISET.md#g02) · [D11](docs/tracking/RISET.md#d11) · [D12](docs/tracking/RISET.md#d12) · [D13](docs/tracking/RISET.md#d13)

<a id="p02"></a>
### P02 · Peta kualitas sinyal GPS sepanjang perjalanan

Tandai mutu posisi per ruas memakai akurasi yang dilaporkan dan umur sampel. Tampilkan kualitas sinyal satelit sebagai data terpisah bila tersedia.

Rekaman lama punya akurasi dan waktu. Data satelit historis tidak tersedia. Mulai dari akurasi posisi dan celah rekaman.

**Uji penerimaan** — Putuskan garis saat data terputus. Sediakan pola selain warna dan kategori “tidak diketahui”.

*Sedang* · [Storage.kt](app/src/main/java/id/haula/trail/Storage.kt) · [History.kt](app/src/main/java/id/haula/trail/History.kt) · [MapEngine.kt](app/src/main/java/id/haula/trail/MapEngine.kt) · [SignalStatus.kt](app/src/main/java/id/haula/trail/SignalStatus.kt)

Rujukan [G01](docs/tracking/RISET.md#g01) · [D11](docs/tracking/RISET.md#d11) · [D13](docs/tracking/RISET.md#d13)

<a id="p03"></a>
### P03 · Navigasi jalur naik dan turun yang bertumpuk

Gunakan urutan titik, arah dan riwayat gerak untuk membedakan perjalanan pergi dan pulang pada lintasan yang sama.

Gunakan kecocokan sebelumnya, urutan segmen dan arah gerak. Pastikan perjalanan pulang tidak melompat ke jalur naik yang berimpit.

**Uji penerimaan** — Lewati pos yang sama dua kali. Pos berikutnya benar pada kedua arah. Saat ragu, tawarkan pilihan arah manual.

*Besar* · [GeoTools.kt](app/src/main/java/id/haula/trail/GeoTools.kt) · [TrackService.kt](app/src/main/java/id/haula/trail/TrackService.kt) · [FieldTools.kt](app/src/main/java/id/haula/trail/FieldTools.kt) · [Navigation.kt](app/src/main/java/id/haula/trail/Navigation.kt)

Usulan berdasarkan kebutuhan pribadi dan perilaku Haula. Rujukan [D18](docs/tracking/RISET.md#d18)

<a id="p04"></a>
### P04 · Pencatatan waktu tiba dan berangkat dari setiap pos secara otomatis

Kembangkan pengingat mendekati pos menjadi catatan kunjungan yang dapat disunting.

Beri jarak masuk dan keluar yang berbeda, waktu tunggu, serta status ragu untuk data GPS yang jarang. Simpan catatan kunjungan terpisah dari waypoint.

**Uji penerimaan** — Diam di batas area pos tidak menghasilkan kedatangan ganda. Kunjungan ulang tetap tercatat dan bisa dikoreksi.

*Sedang* · [TrackService.kt](app/src/main/java/id/haula/trail/TrackService.kt) · [FieldTools.kt](app/src/main/java/id/haula/trail/FieldTools.kt) · [Models.kt](app/src/main/java/id/haula/trail/Models.kt) · [History.kt](app/src/main/java/id/haula/trail/History.kt)

Rujukan [D04](docs/tracking/RISET.md#d04)

<a id="p05"></a>
### P05 · Estimasi waktu berdasarkan kemampuan mendakimu sendiri

Pelajari laju jalan dari rekaman pribadi menurut kemiringan, arah dan waktu istirahat. Tampilkan banyaknya contoh pendukung.

Gunakan perjalanan selesai yang waktu dan elevasinya memadai. Abaikan jeda dan perjalanan ganda saat menghitung pola laju.

**Uji penerimaan** — Jika data belum cukup, pakai pengaturan laju manual. Bandingkan perkiraan dengan waktu aktual dari perjalanan yang tidak dipakai untuk menghitung laju.

*Besar* · [RouteTiming.kt](app/src/main/java/id/haula/trail/RouteTiming.kt) · [RouteSchedule.kt](app/src/main/java/id/haula/trail/RouteSchedule.kt) · [History.kt](app/src/main/java/id/haula/trail/History.kt) · [FieldTools.kt](app/src/main/java/id/haula/trail/FieldTools.kt)

Rujukan [G15](docs/tracking/RISET.md#g15) · [D08](docs/tracking/RISET.md#d08)

<a id="p06"></a>
### P06 · Peta kemiringan medan dan peningkatan tampilan 3D

**Sebagian di 3.2.1** — Medan 3D HD, garis kontur, profil dan gestur sudah ditambahkan. Lapisan kemiringan medan 2D serta verifikasi perangkat masih terbuka.

Hitung kemiringan permukaan dari data medan bawaan dan sinkronkan sorotan dengan profil serta peta 3D.

Hitung per ubin sesuai resolusi sumber dan batasi ukuran cache. Gunakan indeks jalur yang sama untuk memilih titik di peta 3D dan grafik.

**Uji penerimaan** — Bedakan kemiringan lereng dari kemiringan sepanjang GPX. Tandai area tanpa data dan hindari ketelitian semu saat diperbesar.

*Besar* · [TerrainGrid.kt](app/src/main/java/id/haula/trail/TerrainGrid.kt) · [TerrainScene.kt](app/src/main/java/id/haula/trail/TerrainScene.kt) · [TerrainView.kt](app/src/main/java/id/haula/trail/TerrainView.kt) · [Relief.kt](app/src/main/java/id/haula/trail/Relief.kt) · [RouteIndex.kt](app/src/main/java/id/haula/trail/RouteIndex.kt)

Rujukan [D07](docs/tracking/RISET.md#d07) · [D08](docs/tracking/RISET.md#d08)

<a id="p07"></a>
### P07 · Tracking pendakian beberapa hari

Satukan sesi jalan, istirahat dan bermalam dalam satu perjalanan dengan laporan per hari.

Kelompokkan beberapa sesi dengan identitas perjalanan yang sama. Pisahkan rekap harian dari data titik asli.

**Uji penerimaan** — Uji lintas tengah malam dan buka ulang saat kemah. Jeda tidak menambah jarak dan jejak antarsesi tidak tersambung otomatis.

*Besar* · [Models.kt](app/src/main/java/id/haula/trail/Models.kt) · [Storage.kt](app/src/main/java/id/haula/trail/Storage.kt) · [Journey.kt](app/src/main/java/id/haula/trail/Journey.kt) · [TrackService.kt](app/src/main/java/id/haula/trail/TrackService.kt) · [History.kt](app/src/main/java/id/haula/trail/History.kt) · [Backup.kt](app/src/main/java/id/haula/trail/Backup.kt)

Rujukan [D06](docs/tracking/RISET.md#d06)

<a id="p08"></a>
### P08 · Perhitungan waktu putar balik dinamis

Bandingkan waktu pulang dari posisi terkini dengan target tiba, sisa cahaya dan cadangan pilihan pengguna.

Tampilkan usulan batas baru disertai panjang rute pulang, waktu istirahat dan asumsi. Minta konfirmasi sebelum mengubah alarm yang dipasang.

**Uji penerimaan** — Pertahankan alarm manual. Jika rute pulang terputus atau posisi sudah usang, jelaskan mengapa perkiraan belum tersedia.

*Sedang* · [RouteTiming.kt](app/src/main/java/id/haula/trail/RouteTiming.kt) · [Safety.kt](app/src/main/java/id/haula/trail/Safety.kt) · [FieldTools.kt](app/src/main/java/id/haula/trail/FieldTools.kt) · [TrackService.kt](app/src/main/java/id/haula/trail/TrackService.kt)

Usulan berdasarkan kebutuhan pribadi dan perilaku Haula. Rujukan [D19](docs/tracking/RISET.md#d19)

<a id="p09"></a>
### P09 · Pemulihan rekaman ketika aplikasi berhenti mendadak

Perluas pemulihan yang ada dengan pratinjau titik terakhir yang tersimpan, status jeda, durasi hilang dan pilihan lanjut atau akhiri.

Gunakan titik terakhir yang sudah masuk penyimpanan dan status sesi yang tercatat. Uji proses mati dan pemulihan cadangan pada data sintetis.

**Uji penerimaan** — Simulasikan proses terhenti dan HP menyala ulang. Rekaman sebelumnya utuh, tanpa titik ganda atau garis melintasi celah.

*Besar* · [Storage.kt](app/src/main/java/id/haula/trail/Storage.kt) · [MainActivity.kt](app/src/main/java/id/haula/trail/MainActivity.kt) · [TrackService.kt](app/src/main/java/id/haula/trail/TrackService.kt) · [Backup.kt](app/src/main/java/id/haula/trail/Backup.kt)

Usulan berdasarkan kebutuhan pribadi dan perilaku Haula. Rujukan [D20](docs/tracking/RISET.md#d20)

<a id="p10"></a>
### P10 · Dashboard tracking yang bisa kamu susun sendiri

Pilih angka yang ditampilkan, urutan, ukuran dan tata letak untuk tiap mode jalan.

Sediakan urutan kartu per profil jalan. Jika tidak ada pilihan, pertahankan tampilan yang sudah dipakai.

**Uji penerimaan** — Uji layar kecil dan mendatar. Kualitas posisi, jeda dan kendali berhenti tetap dapat dijangkau. Sediakan pengaturan ulang.

*Sedang* · [Tracking.kt](app/src/main/java/id/haula/trail/Tracking.kt) · [Models.kt](app/src/main/java/id/haula/trail/Models.kt) · [Personal.kt](app/src/main/java/id/haula/trail/Personal.kt)

Rujukan [D05](docs/tracking/RISET.md#d05)

## Dua puluh lima tambahan dari riset

Beberapa tambahan memperinci ide sebelumnya, misalnya jarak pemakaian sepatu dan privasi ekspor. Setiap usulan memiliki contoh perilaku yang bisa diuji. Tautan berkas menunjukkan titik awal pemeriksaan saat implementasi.

<a id="b01"></a>
### B01 · Tandai pos dari beberapa bacaan GPS

Saat berhenti di pos atau lokasi kemah, ambil beberapa sampel sebelum menyimpan satu penanda. Tampilkan jumlah, sebaran dan umur sampel.

Ambil posisi segar selama pengguna diam. Tampilkan perkiraan pusat dan sebaran. Simpan setelah konfirmasi, tanpa menambah jarak atau mengubah jejak.

**Uji penerimaan** — Tanpa posisi, tombol simpan hasil otomatis tetap nonaktif. Satu bacaan tidak disebut rata-rata. Sebaran kecil tidak berarti posisi pasti akurat.

*Sedang* · [LocationSearch.kt](app/src/main/java/id/haula/trail/LocationSearch.kt) · [Acquisition.kt](app/src/main/java/id/haula/trail/Acquisition.kt) · [Routes.kt](app/src/main/java/id/haula/trail/Routes.kt) · [SignalStatus.kt](app/src/main/java/id/haula/trail/SignalStatus.kt)

Rujukan [D01](docs/tracking/RISET.md#d01) · [G02](docs/tracking/RISET.md#g02) · [D13](docs/tracking/RISET.md#d13)

<a id="b02"></a>
### B02 · Tinjau titik GPS yang tersaring

Ketuk lonjakan pada riwayat untuk melihat waktu, perkiraan akurasi, kecepatan dan alasan penyaringan.

Baca sampel lokal yang tersedia dan sediakan perbandingan jejak tersimpan dengan simulasi ambang lain. Batasi simulasi pada laporan.

**Uji penerimaan** — Mengubah ambang pratinjau tidak mengubah sampel asli, total perjalanan, filter saat merekam, atau ekspor standar. Periode tanpa data terlihat sebagai celah.

*Sedang* · [Storage.kt](app/src/main/java/id/haula/trail/Storage.kt) · [History.kt](app/src/main/java/id/haula/trail/History.kt) · [RouteChart.kt](app/src/main/java/id/haula/trail/RouteChart.kt) · [TrackService.kt](app/src/main/java/id/haula/trail/TrackService.kt)

Rujukan [D02](docs/tracking/RISET.md#d02) · [G01](docs/tracking/RISET.md#g01)

<a id="b03"></a>
### B03 · Catat lokasi terakhir ada sinyal seluler

Saat masih mendapat sinyal telepon, tekan satu tombol untuk menandai tempat dan jamnya. Ini berguna saat kembali menyusuri jalur yang sama.

Gunakan penanda pribadi bertanggal dan konfirmasi manual. Jika GPS usang, minta lokasi dari peta. Tidak perlu membaca status kartu SIM.

**Uji penerimaan** — Saat sinyal seluler hilang, penanda tetap dapat dibuka offline. Tulis waktu pengamatan dan jangan menyatakan sinyal masih tersedia sekarang.

*Ringan* · [Tracking.kt](app/src/main/java/id/haula/trail/Tracking.kt) · [Models.kt](app/src/main/java/id/haula/trail/Models.kt) · [Routes.kt](app/src/main/java/id/haula/trail/Routes.kt) · [MapUI.kt](app/src/main/java/id/haula/trail/MapUI.kt)

Rujukan [G03](docs/tracking/RISET.md#g03)

<a id="b04"></a>
### B04 · Peringatan saat dekat titik pribadi

Pilih penanda pribadi yang ingin diingatkan, misalnya simpang atau lokasi air, meski sedang merekam tanpa GPX.

Selama rekaman aktif gunakan posisi segar, radius pilihan, dan batas keluar yang lebih besar dari batas masuk. Sediakan mode satu kali dan jeda ulang.

**Uji penerimaan** — Jangan bunyikan peringatan berulang saat posisi melompat di batas radius. Peringatan menunjukkan kedekatan garis lurus, bukan akses ke lokasi.

*Sedang* · [TrackService.kt](app/src/main/java/id/haula/trail/TrackService.kt) · [FieldTools.kt](app/src/main/java/id/haula/trail/FieldTools.kt) · [Safety.kt](app/src/main/java/id/haula/trail/Safety.kt) · [Models.kt](app/src/main/java/id/haula/trail/Models.kt)

Rujukan [D04](docs/tracking/RISET.md#d04)

<a id="b05"></a>
### B05 · Plus Code lengkap untuk lokasi

Ketik kode lokasi lengkap untuk melihat kotak area di peta atau salin kode lokasi pos tanpa layanan pencarian alamat.

Konversi lokal dua arah berdasarkan spesifikasi. Tampilkan batas area dan pusatnya. Versi awal menolak kode pendek yang tidak punya acuan.

**Uji penerimaan** — Uji contoh standar, titik di batas sel dan kode salah. Konversi balik harus menghasilkan area yang memuat titik awal. Jangan menyalin ke papan klip tanpa tindakan pengguna.

*Ringan* · [MapSearch.kt](app/src/main/java/id/haula/trail/MapSearch.kt) · [FieldKit.kt](app/src/main/java/id/haula/trail/FieldKit.kt) · [GeoTools.kt](app/src/main/java/id/haula/trail/GeoTools.kt)

Rujukan [G08](docs/tracking/RISET.md#g08)

<a id="b06"></a>
### B06 · Pos langsung di grafik elevasi

**Tersedia di 3.2.1** — Profil Jelajahi Jalur menampilkan penanda pos dan tombol nama pos. Ketukan memindahkan pilihan di peta. Ruas menyaring pos menurut segmen dan jarak.

Lihat posisi tiap pos pada profil. Ketuk tanda pos untuk memeriksa jarak, elevasi, dan letaknya di peta.

Gunakan proyeksi pos yang sudah dihitung untuk tab Pos. Gambar tanda berdasarkan jarak dan segmen, lalu kelompokkan label yang bertumpuk.

**Uji penerimaan** — Pada GPX simulasi, Pos Cemara berada di S1 dan Batu besar di S2. Ketika S2 diperbesar, hanya penanda S2 yang aktif. Ketukan memindahkan kursor yang sama di peta.

*Ringan* · [RouteChart.kt](app/src/main/java/id/haula/trail/RouteChart.kt) · [RouteExplorer.kt](app/src/main/java/id/haula/trail/RouteExplorer.kt) · [Navigation.kt](app/src/main/java/id/haula/trail/Navigation.kt) · [FieldTools.kt](app/src/main/java/id/haula/trail/FieldTools.kt)

Rujukan [G13](docs/tracking/RISET.md#g13) · [G15](docs/tracking/RISET.md#g15)

<a id="b07"></a>
### B07 · Ruas otomatis antarpos dan perubahan lereng

Pilih pembagian dari pos ke pos atau dari satu perubahan lereng ke perubahan berikutnya, selain jarak tetap yang sudah ada.

Tambahkan pilihan ke tab Ruas. Gunakan batas segmen GPX sebagai pemisah wajib. Abaikan lonjakan kecil saat membentuk ruas dari perubahan lereng.

**Uji penerimaan** — Jumlah panjang semua ruas sama dengan panjang jalur valid. Pos yang berjauhan di dua sisi celah tidak pernah diberi waktu lintas penghubung.

*Sedang* · [RouteIndex.kt](app/src/main/java/id/haula/trail/RouteIndex.kt) · [RoutePanels.kt](app/src/main/java/id/haula/trail/RoutePanels.kt) · [FieldTools.kt](app/src/main/java/id/haula/trail/FieldTools.kt)

Rujukan [G15](docs/tracking/RISET.md#g15) · [D08](docs/tracking/RISET.md#d08)

<a id="b08"></a>
### B08 · Bandingkan profil beberapa alternatif

Bandingkan dua atau tiga rute menuju puncak pada satu grafik. Pilih sumbu kilometer atau persentase progres.

Perluas perbandingan dua jalur yang ada. Beri warna dan pola tiap rute, legenda yang bisa dimatikan, serta pilihan menyorot ruas. Jangan menganggap persentase sama berarti posisi geografis sama.

**Uji penerimaan** — Uji jalur berbeda panjang dan elevasi yang kosong. Sumbu persentase tidak mengubah jarak, profil asli, atau estimasi waktu.

*Sedang* · [Routes.kt](app/src/main/java/id/haula/trail/Routes.kt) · [RouteChart.kt](app/src/main/java/id/haula/trail/RouteChart.kt) · [RouteIndex.kt](app/src/main/java/id/haula/trail/RouteIndex.kt) · [MapUI.kt](app/src/main/java/id/haula/trail/MapUI.kt)

Rujukan [G12](docs/tracking/RISET.md#g12)

<a id="b09"></a>
### B09 · Sunting titik di tengah sketsa

Geser, sisipkan, atau hapus satu titik yang salah tanpa membatalkan seluruh sketsa. Pembesar membantu saat jari menutupi peta.

Masuk ke mode sunting melalui tekan lama. Selama titik dipilih, tunjukkan pembesar dan tombol selesai. Di luar mode ini, geser harus tetap menggerakkan peta.

**Uji penerimaan** — Pindahkan titik kedua dari lima, batalkan lalu ulangi. Empat titik lain tidak berubah. Setelah selesai, geser dan cubit peta berfungsi seperti semula.

*Sedang* · [Measure.kt](app/src/main/java/id/haula/trail/Measure.kt) · [MeasureScreen.kt](app/src/main/java/id/haula/trail/MeasureScreen.kt) · [MapEngine.kt](app/src/main/java/id/haula/trail/MapEngine.kt)

Rujukan [G05](docs/tracking/RISET.md#g05)

<a id="b10"></a>
### B10 · Gabung GPX tanpa menyambung celah

Satukan file jalur naik, menuju kemah, dan pulang sebagai satu salinan multi-segmen. Atur urutannya sebelum menyimpan.

Pertahankan semua penanda, waktu, elevasi dan penanda awal segmen. Periksa batas jumlah titik termasuk waypoint agar salinan dapat diimpor kembali.

**Uji penerimaan** — Gabungkan dua ujung yang jauh, ekspor lalu impor ulang. Jarak perpindahan yang tidak direkam tidak ikut dihitung. Jika batas terlampaui, hentikan tanpa memotong titik.

*Sedang* · [Gpx.kt](app/src/main/java/id/haula/trail/Gpx.kt) · [Routes.kt](app/src/main/java/id/haula/trail/Routes.kt) · [RouteIndex.kt](app/src/main/java/id/haula/trail/RouteIndex.kt) · [Models.kt](app/src/main/java/id/haula/trail/Models.kt)

Rujukan [D06](docs/tracking/RISET.md#d06) · [G12](docs/tracking/RISET.md#g12)

<a id="b11"></a>
### B11 · Bedakan tangga dan jembatan di peta

**Tersedia di 3.2.1** — Pada z16–19 dan pembesaran akhir z20, tangga memakai palang dan jembatan memakai garis ganda. Ketukan dekat atribut menampilkan keterangannya jika garis tidak didahului pilihan GPX atau penanda.

Pada zoom dekat, kenali tangga melalui garis berpalang dan jembatan melalui garis ganda. Ketuk untuk melihat atribut peta.

Baca atribut garis dari ubin yang sudah dimuat. Pertahankan prioritas garis GPX dan batas penyorotan privat. Gunakan gaya yang tetap terbaca pada mode malam.

**Uji penerimaan** — Uji ubin bersebelahan, putaran dan dua tingkat zoom. Hindari label ganda pada sambungan ubin. Gambar harus berhenti berubah setelah interaksi selesai.

*Sedang* · [TrailLines.kt](app/src/main/java/id/haula/trail/TrailLines.kt) · [MapSymbols.kt](app/src/main/java/id/haula/trail/MapSymbols.kt) · [MapEngine.kt](app/src/main/java/id/haula/trail/MapEngine.kt) · [NationalMap.kt](app/src/main/java/id/haula/trail/NationalMap.kt)

Rujukan [G10](docs/tracking/RISET.md#g10) · [G11](docs/tracking/RISET.md#g11) · [D16](docs/tracking/RISET.md#d16) · [D17](docs/tracking/RISET.md#d17)

<a id="b12"></a>
### B12 · Periksa batas akses di dekat GPX

**Sebagian di 3.2.1** — Ketuk dekat ruas untuk melihat tanda privat, larangan atau akses khusus tujuan jika tersedia. Pemeriksaan otomatis sepanjang GPX masih direncanakan.

Tampilkan ruas sekitar GPX yang ditandai privat atau akses khusus tujuan. Bedakan atribut yang terpetakan dari izin pendakian aktual.

Penyorotan Haula sudah melewati garis privat. Tambahkan panel inspeksi dan tanda khusus tanpa membuat ruas itu tampak sebagai jalur yang disarankan.

**Uji penerimaan** — Jika jalan privat sejajar dengan GPX, jangan menyatakan pengguna melewatinya tanpa kecocokan yang jelas. Sediakan status “akses tidak diketahui” saat data kosong.

*Sedang* · [TrailLines.kt](app/src/main/java/id/haula/trail/TrailLines.kt) · [NationalMap.kt](app/src/main/java/id/haula/trail/NationalMap.kt) · [RouteExplorer.kt](app/src/main/java/id/haula/trail/RouteExplorer.kt) · [AlongRoute.kt](app/src/main/java/id/haula/trail/AlongRoute.kt)

Rujukan [G11](docs/tracking/RISET.md#g11) · [D14](docs/tracking/RISET.md#d14)

<a id="b13"></a>
### B13 · Tinjau perpotongan jalur dan anak sungai

Sebelum berangkat, lihat calon perpotongan GPX dengan garis anak sungai. Ketuk satu lokasi untuk melihat peta di sekitarnya.

Periksa hanya ubin di sekitar jalur. Gabungkan hasil di tepi ubin dan tampilkan informasi jembatan jika atributnya berkaitan. Cakupan aliran air tidak merata.

**Uji penerimaan** — Lewati celah GPX dan dua garis yang sekadar berdekatan. Tanpa atribut jembatan, tampilkan “jembatan belum diketahui”. Jangan menyimpulkan debit, kelayakan menyeberang atau ketersediaan air.

*Besar* · [NationalMap.kt](app/src/main/java/id/haula/trail/NationalMap.kt) · [TrailLines.kt](app/src/main/java/id/haula/trail/TrailLines.kt) · [RouteIndex.kt](app/src/main/java/id/haula/trail/RouteIndex.kt) · [AlongRoute.kt](app/src/main/java/id/haula/trail/AlongRoute.kt)

Rujukan [G11](docs/tracking/RISET.md#g11) · [D17](docs/tracking/RISET.md#d17)

<a id="b14"></a>
### B14 · Lingkar jarak dari pusat peta

**Tersedia di 3.2.1** — Aktifkan Lingkar jarak di Lapisan peta. Dua lingkaran muncul dari z11 dan mengikuti skala di pusat peta.

Tampilkan cincin jarak dari posisi pilihan, misalnya 100, 250 dan 500 meter, ketika mencari lokasi sekitar pos atau kemah.

Tambahkan lingkaran opsional pada bidikan pusat peta. Skala mengikuti lintang dan zoom. Bedakan jarak lurus dari jarak menyusuri GPX.

**Uji penerimaan** — Bandingkan satu titik pada cincin dengan alat Ukur pada beberapa skala. Ukuran tetap sesuai setelah rotasi dan pusat peta tidak kembali ke GPS saat digeser.

*Ringan* · [MapEngine.kt](app/src/main/java/id/haula/trail/MapEngine.kt) · [MapProbe.kt](app/src/main/java/id/haula/trail/MapProbe.kt) · [GeoTools.kt](app/src/main/java/id/haula/trail/GeoTools.kt) · [Measure.kt](app/src/main/java/id/haula/trail/Measure.kt)

Rujukan [D03](docs/tracking/RISET.md#d03)

<a id="b15"></a>
### B15 · Arah hadap lereng di titik bidik

Lihat arah perkiraan turunnya permukaan tanah di satu titik, beserta jarak antarsampel medan.

Hitung arah penurunan dari elevasi titik sekitar pusat. Bedakan arah lereng dari arah kompas HP dan arah jalan. Tidak perlu menambah ubin nasional.

**Uji penerimaan** — Uji permukaan miring ke timur, lereng datar dan batas data. Jika sampel tidak cukup atau hampir datar, tampilkan “arah belum dapat ditentukan”.

*Sedang* · [TerrainGrid.kt](app/src/main/java/id/haula/trail/TerrainGrid.kt) · [MapProbe.kt](app/src/main/java/id/haula/trail/MapProbe.kt) · [FieldKit.kt](app/src/main/java/id/haula/trail/FieldKit.kt) · [TerrainScene.kt](app/src/main/java/id/haula/trail/TerrainScene.kt)

Rujukan [D07](docs/tracking/RISET.md#d07) · [D08](docs/tracking/RISET.md#d08)

<a id="b16"></a>
### B16 · Peringatan GPX ganda saat impor

Kenali berkas yang sudah pernah disimpan meski nama filenya berubah. Tawarkan buka jalur yang ada atau simpan salinan.

Bandingkan urutan koordinat, awal segmen, waktu dan atribut penting. Gunakan identitas ekspor jika tersedia, lalu periksa isi dan perbedaan waypoint.

**Uji penerimaan** — File identik yang diganti nama memicu peringatan. Arah terbalik, waktu baru atau pos tambahan tidak boleh ditimpa maupun disatukan diam-diam.

*Ringan* · [Gpx.kt](app/src/main/java/id/haula/trail/Gpx.kt) · [MainActivity.kt](app/src/main/java/id/haula/trail/MainActivity.kt) · [Routes.kt](app/src/main/java/id/haula/trail/Routes.kt) · [Models.kt](app/src/main/java/id/haula/trail/Models.kt)

Rujukan [G09](docs/tracking/RISET.md#g09)

<a id="b17"></a>
### B17 · Zona privasi sebelum ekspor GPX

Tentukan area pribadi berbentuk lingkaran. Lihat bagian yang akan dihapus dari salinan GPX. Pengguna juga bisa memilih menyembunyikan waktu dan catatan.

Periksa juga garis yang melintasi area walau kedua ujungnya di luar. Pisahkan segmen dan hapus waypoint sensitif dari salinan. Jangan sertakan pusat zona atau nama sensitif dalam metadata.

**Uji penerimaan** — Buka ulang salinan uji. Tidak ada titik, garis penghubung, waypoint, atau teks yang dipilih untuk disembunyikan. Jika semua titik hilang, batalkan ekspor. File asli tetap utuh.

*Sedang* · [Gpx.kt](app/src/main/java/id/haula/trail/Gpx.kt) · [History.kt](app/src/main/java/id/haula/trail/History.kt) · [Routes.kt](app/src/main/java/id/haula/trail/Routes.kt) · [MapUI.kt](app/src/main/java/id/haula/trail/MapUI.kt)

Rujukan [G14](docs/tracking/RISET.md#g14)

<a id="b18"></a>
### B18 · Kelompok penanda per gunung

Kelompokkan pos, tempat parkir dan titik lain per gunung atau perjalanan. Tampilkan satu kelompok tanpa menghapus sisanya.

Gunakan identitas penanda untuk keanggotaan kelompok. Mulai dengan pengelompokan yang sudah dapat diturunkan dari perjalanan, lalu simpan pilihan pribadi sebagai data opsional.

**Uji penerimaan** — Menonaktifkan satu kelompok tidak menghilangkan tujuan navigasi aktif. Cadangan lama tetap terbaca dan penanda tanpa kelompok tetap terlihat.

*Ringan* · [Models.kt](app/src/main/java/id/haula/trail/Models.kt) · [Routes.kt](app/src/main/java/id/haula/trail/Routes.kt) · [MapUI.kt](app/src/main/java/id/haula/trail/MapUI.kt) · [Backup.kt](app/src/main/java/id/haula/trail/Backup.kt)

Rujukan [G04](docs/tracking/RISET.md#g04)

<a id="b19"></a>
### B19 · Putar ulang dua pendakian bersamaan

Bandingkan dua rekaman di jalur yang sama, dimulai dari menit nol. Lihat bagian ketika waktu perjalanan mulai berbeda.

Gunakan waktu relatif pada setiap rekaman. Sediakan pilihan untuk menyertakan jeda. Informasi yang hilang tidak diisi dengan posisi rekaan.

**Uji penerimaan** — Uji durasi berbeda dan satu rekaman yang terputus. Penanda berhenti pada titik terakhir tiap sesi. Jika tidak ada waktu yang valid, nonaktifkan pemutaran berdasarkan waktu.

*Sedang* · [History.kt](app/src/main/java/id/haula/trail/History.kt) · [MapEngine.kt](app/src/main/java/id/haula/trail/MapEngine.kt) · [RouteChart.kt](app/src/main/java/id/haula/trail/RouteChart.kt) · [RouteIndex.kt](app/src/main/java/id/haula/trail/RouteIndex.kt)

Rujukan [G16](docs/tracking/RISET.md#g16)

<a id="b20"></a>
### B20 · Perkirakan tinggi objek dengan klinometer

Masukkan jarak mendatar dan ukur sudut ke dasar serta puncak objek. Lihat sketsa sederhana dan perkiraan tinggi.

Klinometer sekarang hanya menampilkan besar kemiringan HP. Tambahkan acuan arah bidik beserta tanda atas dan bawah, lalu tahan dua bacaan. Sediakan masukan manual.

**Uji penerimaan** — Uji objek virtual dengan sudut atas 45°, dasar 0° dan jarak 10 m. Hasil mendekati 10 m. Tolak jarak nol dan sudut sangat dekat vertikal.

*Sedang* · [FieldSensors.kt](app/src/main/java/id/haula/trail/FieldSensors.kt) · [FieldMath.kt](app/src/main/java/id/haula/trail/FieldMath.kt) · [FieldKit.kt](app/src/main/java/id/haula/trail/FieldKit.kt)

Rujukan [G07](docs/tracking/RISET.md#g07)

<a id="b21"></a>
### B21 · Mode salin jalur ke kertas

Bekukan tampilan peta dengan lintasan, utara, skala dan pos pilihan untuk memudahkan pembuatan sketsa cadangan di kertas.

Sediakan gaya garis kontras dan kunci gerakan peta sementara. Tetap tampilkan atribusi sumber serta cara keluar. Tidak perlu mengubah kecerahan sistem.

**Uji penerimaan** — Sentuhan biasa tidak menggeser peta dalam mode salin. Tombol kembali mengembalikan kamera dan semua lapisan. Rekaman aktif tetap berjalan.

*Ringan* · [MapUI.kt](app/src/main/java/id/haula/trail/MapUI.kt) · [MapEngine.kt](app/src/main/java/id/haula/trail/MapEngine.kt) · [MapCamera.kt](app/src/main/java/id/haula/trail/MapCamera.kt)

Rujukan [G06](docs/tracking/RISET.md#g06)

<a id="b22"></a>
### B22 · Kilometer per pasang sepatu

Setelah perjalanan, pilih sepatu yang benar-benar dipakai. Lihat total kilometer dan atur jarak pengingat pemeriksaan tiap pasang.

Kaitkan ID alat pada daftar bawaan dengan pemakaian yang dikonfirmasi di jurnal. Tambahkan opsi pembagian jarak bila berganti sepatu. Pertahankan pengingat hari dan jumlah penggunaan yang sudah ada.

**Uji penerimaan** — Menyunting jurnal dua kali tidak menggandakan jarak. Sepatu cadangan yang tidak dipakai tidak memperoleh kilometer. Riwayat tetap terbaca meski nama barang diubah.

*Sedang* · [Models.kt](app/src/main/java/id/haula/trail/Models.kt) · [History.kt](app/src/main/java/id/haula/trail/History.kt) · [Gear.kt](app/src/main/java/id/haula/trail/Gear.kt) · [Loadout.kt](app/src/main/java/id/haula/trail/Loadout.kt)

Rujukan [D09](docs/tracking/RISET.md#d09) · [D10](docs/tracking/RISET.md#d10)

<a id="b23"></a>
### B23 · Ringkasan perjalanan berkala

Setiap jarak atau durasi yang dipilih, dapatkan ringkasan jarak, waktu bergerak, total naik dan baterai tanpa membuka menu statistik.

Awali dengan notifikasi lokal dan getaran pilihan pengguna. Pembacaan angka dengan suara hanya jika suara bahasa Indonesia tersedia sepenuhnya offline. Gunakan layanan rekam yang ada.

**Uji penerimaan** — Jeda tidak memicu laporan ganda. Tidak ada unduhan suara. Jika notifikasi ditolak, tampilkan status dalam aplikasi dan jangan menjanjikan pesan saat layar terkunci.

*Sedang* · [FieldTools.kt](app/src/main/java/id/haula/trail/FieldTools.kt) · [TrackService.kt](app/src/main/java/id/haula/trail/TrackService.kt) · [Personal.kt](app/src/main/java/id/haula/trail/Personal.kt) · [Tracking.kt](app/src/main/java/id/haula/trail/Tracking.kt)

Rujukan [D05](docs/tracking/RISET.md#d05)

<a id="b24"></a>
### B24 · Tindak lanjuti rencana yang sudah lewat

Saat membuka beranda, tautkan rencana lewat tanggal ke rekaman terkait, jadwal ulang, atau tandai batal.

Tawarkan pasangan berdasarkan identitas rencana yang tercatat. Untuk rekaman bebas, tampilkan pilihan manual. Jaga riwayat dan isi checklist asli.

**Uji penerimaan** — Dua rencana di tanggal yang sama tidak boleh digabung otomatis. Membatalkan rencana tidak mengurangi stok dan tidak mengubah riwayat penggunaan barang.

*Ringan* · [Home.kt](app/src/main/java/id/haula/trail/Home.kt) · [Planning.kt](app/src/main/java/id/haula/trail/Planning.kt) · [Models.kt](app/src/main/java/id/haula/trail/Models.kt) · [History.kt](app/src/main/java/id/haula/trail/History.kt)

Rujukan [G17](docs/tracking/RISET.md#g17)

<a id="b25"></a>
### B25 · Ringkasan jenis jalur dan data yang belum diketahui

Tinjau bagian GPX yang cocok dengan jalan setapak, tangga, atau jalur kendaraan. Sertakan panjang yang belum dapat dikenali.

Hitung menurut panjang ruas yang cocok, bukan jumlah ubin. Tampilkan tracktype hanya jika ada pada garis terkait. Jangan mengubahnya menjadi skor kesulitan pendakian.

**Uji penerimaan** — Uji dua jalan sejajar, persilangan dan segmen kosong. Panjang kategori termasuk “tidak diketahui” harus sama dengan panjang GPX valid. Atribut yang hilang tidak diberi nilai bawaan.

*Besar* · [NationalMap.kt](app/src/main/java/id/haula/trail/NationalMap.kt) · [TrailLines.kt](app/src/main/java/id/haula/trail/TrailLines.kt) · [RouteIndex.kt](app/src/main/java/id/haula/trail/RouteIndex.kt) · [RoutePanels.kt](app/src/main/java/id/haula/trail/RoutePanels.kt)

Rujukan [G10](docs/tracking/RISET.md#g10) · [G11](docs/tracking/RISET.md#g11) · [D15](docs/tracking/RISET.md#d15)

---

[Kembali ke prioritas](#sepuluh-prioritas-utama) · [Lihat hasil pemeriksaan peta dan sumber](docs/tracking/RISET.md)
