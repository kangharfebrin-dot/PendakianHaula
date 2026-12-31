# Riset fitur pendakian Haula

[Riset dan lisensi 4.2.0](riset-4.2.0.md) · [Katalog interaktif](katalog.html) · [Rencana dan kriteria uji](../../RENCANA-FITUR.md) · [Fitur tersedia pada 4.2.0](../../FITUR.md)

## Haula 4.1.0 • Citra dan navigasi

**NASA Earth Observatory.** Blue Marble Next Generation untuk Agustus 2004 menggunakan [komposit dasar](https://science.nasa.gov/earth/earth-observatory/blue-marble-next-generation/base-map/) dan [versi dengan topografi dan batimetri](https://science.nasa.gov/earth/earth-observatory/blue-marble-next-generation/base-topography-bathymetry/). Kredit MODIS kepada Reto Stöckli dan tim NASA. Haula memperkecil, memotong dan memadukan lapisan tersebut untuk tampilan pribadi. [Pedoman penggunaan NASA](https://www.nasa.gov/nasa-brand-center/images-and-media/) berlaku. Tidak ada logo atau pernyataan dukungan NASA.

**Contains modified Copernicus Sentinel data 2023–2025.** Sumber [Sentinel-2 L2A melalui AWS](https://registry.opendata.aws/sentinel-2-l2a-cogs/) dengan katalog Earth Search. Komposit warna tampak dipilih menggunakan klasifikasi piksel, diproyeksikan ulang, digabung lintas tanggal bila perlu dan dikompresi. Tampilan mengangkat warna gelap. Citra bisa memuat awan dan perubahan musiman. [Ketentuan Copernicus](https://dataspace.copernicus.eu/terms-and-conditions) dan [pemberitahuan hukum Sentinel](https://sentinels.copernicus.eu/documents/247904/690755/Sentinel_Data_Legal_Notice) menjelaskan ketentuan penggunaan dan atribusi. Tanggal pada daftar mengacu pada identitas rekaman sumber. Satu rekaman bisa digunakan di lebih dari satu gunung.

**Navigasi.** [Panduan Google Earth](https://support.google.com/earth/answer/148186?hl=en) dipakai sebagai contoh gerakan dan orientasi. Pembacaan repositori dibatasi pada referensi konsep [Cesium](https://github.com/CesiumGS/cesium) untuk globe dan pemilihan permukaan (Apache 2.0), [WorldWind Android](https://github.com/NASAWorldWind/WorldWindAndroid) untuk visualisasi geografis (NASA Open Source Agreement 1.3) dan [MapLibre Native](https://github.com/maplibre/maplibre-native) untuk lapisan dan kamera (BSD 2-Clause). Kode globe, proyeksi, pengolah gambar geografis dan pengendali Haula ditulis di proyek ini. Tidak ada kode, ubin Google, API Google atau pustaka dari referensi ini yang ditambahkan. Lisensi lama untuk sumber peta dan perangkat lunak tetap berlaku.

## Rujukan Haula 4.0.0

[Katalog dan batas penggunaan 4.0.0](haula-4.0.0.md) menjelaskan penerapan di Haula. Rujukan proyek lain dibaca untuk memahami alur dan batas teknis. Implementasi Kotlin ditulis di proyek Haula. Tidak ada sumber, paket, aset atau layanan dari proyek-proyek ini yang ditambahkan atau dijalankan.

| Rujukan | Lisensi yang diperiksa pada repositori | Keputusan untuk Haula |
| --- | --- | --- |
| [BRouter](https://github.com/abrensch/brouter/blob/master/README.md) | [MIT](https://github.com/abrensch/brouter/blob/master/LICENSE) | Hitung koneksi lokal dari setapak yang sudah tersedia. Batasi ukuran pencarian dan hentikan bila graf tidak lengkap. |
| [Kettenblatt](https://github.com/nils-fl/kettenblatt/blob/main/README.md) | [Apache 2.0](https://github.com/nils-fl/kettenblatt/blob/main/LICENSE) | Tampilkan simpang di depan sepanjang GPX dan berikan pola getar berbeda di lapangan. Peta dan analisis memakai data lokal. |
| [gpxsolar](https://github.com/nico579/gpxsolar/blob/main/README.md) | [GPL versi 3](https://github.com/nico579/gpxsolar/blob/main/LICENSE) | Telaah hubungan posisi matahari dengan halangan medan di lintasan. Haula hanya memakai elevasi bawaan tanpa mengambil model vegetasi. |
| [ZenPak](https://github.com/zenpakapp/zenpak/blob/main/README.md) | [GPL versi 2](https://github.com/zenpakapp/zenpak/blob/main/LICENSE) | Hubungkan inventaris dengan beberapa perjalanan dan hitung ulang beban setelah penggantian barang. |

Untuk perilaku kamera, acuan interaksinya adalah [tampilan peta saat navigasi OsmAnd](https://osmand.net/docs/user/navigation/guidance/map-during-navigation/). Untuk perhitungan sudut matahari, lihat [persamaan geometri surya NOAA](https://gml.noaa.gov/grad/solcalc/solareqns.PDF). Penjadwalan pemberitahuan mengikuti [panduan alarm Android](https://developer.android.com/develop/background-work/services/alarms/schedule). Ketepatan waktu bergantung pada pengaturan Android yang ada. Pembacaan QR merujuk [parameter blok koreksi kesalahan](https://www.thonky.com/qr-code-tutorial/error-correction-table) dan [tabel format](https://www.thonky.com/qr-code-tutorial/format-version-tables). Hasil kode QR diuji dengan pembacaan balik lokal dan pemeriksaan blok koreksi.

## Riset tambahan untuk Haula 3.5.0

Saya membandingkan alur di dokumentasi publik, isi README dan berkas lisensi. Semua implementasi di Haula ditulis di proyek ini. Tidak ada kode dari repositori berikut yang disalin, dijalankan, dipasang atau ditautkan sebagai dependensi baru. Referensi aplikasi komersial hanya digunakan untuk memahami interaksi pengguna.

### Hal yang paling membantu saat mendaki

| Kebutuhan | Sumber perilaku | Hasil di Haula |
| --- | --- | --- |
| Tahu kapan dan kepada siapa harus memberi kabar | [Parks Canada, persiapan mendaki](https://parks.canada.ca/voyage-travel/experiences/sports/randonnee-hiking/preparer-prepare) dan [panduan rencana perjalanan NPS](https://home.nps.gov/articles/gtgtripplan.htm/index.htm) | Kartu untuk kontak berisi tanggal, akses, jumlah orang, batas kabar, dan tindakan yang disepakati. Jadwal harus dipilih sendiri. Pratinjau sebelum membuat berkas teks, tanpa pengiriman otomatis. |
| Memecah perjalanan panjang | [OnPath](https://github.com/happychriss/OnPath) dan [GPX Route Planner](https://github.com/patricklmarie/GPX-Route-Planner) | Pembagian hari memakai urutan titik GPX. Orang yang kembali melewati pos yang sama bisa memilih lintasan berbeda. Waktu, kenaikan dan jeda dihitung per tahap. |
| Mengantisipasi titik yang akan dilewati | [Garmin Up Ahead](https://support.garmin.com/en-US/?faq=lQMibRoY2I5Y4pP8EXgxv7) dan [Trailmap](https://github.com/maxbennedich/trailmap) | Tiga penanda GPX berikutnya dibatasi pada segmen yang sama selama posisi cocok. Di detail jalur, periksa ruas panjang tanpa penanda air. Jarak dihitung sepanjang jalur dan tidak membuktikan akses atau kelayakan air. |
| Memeriksa GPS saat kondisi sulit | [GPSTest](https://github.com/barbeau/gpstest) dan [CairnGPS](https://github.com/MatthieuTinnes/CairnGPS) | Uji diam satu menit, perbandingan tutupan, nilai acuan opsional, dan peredam kamera yang dapat dibatalkan. Kualitas penerimaan di hutan tetap perlu pengukuran. |
| Memilih ukuran angka saat berjalan | [Profil rekaman Locus Map](https://docs.locusmap.app/doku.php/manual%3Auser_guide%3Atracks%3Arecording%3Asettings) dan [OpenTracks](https://github.com/OpenTracksApp/OpenTracks) | Pilihan angka dan tampilan Ringkas, Besar, Fokus disimpan per mode rekam. Hanya tampilan berubah. |
| Menghubungkan peta dengan profil dan kondisi lereng | [Where?](https://github.com/henrik242/where), [Chikei](https://github.com/wanderwildwood/chikei), [PeakNav](https://github.com/Upabjojr/PeakNavApp) | Profil dan kamera 3D mengikuti indeks yang sama. Kerapatan sumber terlihat dan pemilihan tetap bekerja pada perjalanan pulang. Tidak menggunakan citra atau data luar wilayah dari proyek lain. |
| Menghapus lokasi yang tidak ingin dibagikan | [Visibilitas peta Strava](https://support.strava.com/en-us/articles/15402012-how-do-i-edit-my-map-visibility-on-strava) dan [gpx.studio](https://github.com/gpxstudio/gpx.studio) | Salinan GPX membuang metadata, titik dan potensi garis pelintas zona. Area tambahan hanya hidup selama dialog. Tidak mengunggah berkas. |
| Mempelajari dua rekaman sekaligus | [Footprints](https://github.com/JulianFreu/footprints) | Dua penanda bergerak berdasarkan waktu relatif. Jeda, posisi terakhir, perbedaan durasi dan jarak tidak diseragamkan. |

### Pemeriksaan lisensi

| Proyek | Catatan dari repositori |
| --- | --- |
| [OnPath](https://github.com/happychriss/OnPath/blob/HEAD/LICENSE), [GPSTest](https://github.com/barbeau/gpstest/blob/HEAD/LICENSE), [OpenTracks](https://github.com/OpenTracksApp/OpenTracks/blob/HEAD/LICENSE), [Organic Maps](https://github.com/organicmaps/organicmaps/blob/HEAD/LICENSE) | Apache 2.0 pada berkas yang dibaca. Data peta dan komponen lain memiliki ketentuan masing-masing. |
| [gpx.studio](https://github.com/gpxstudio/gpx.studio/blob/HEAD/LICENSE), [Footprints](https://github.com/JulianFreu/footprints/blob/HEAD/LICENSE), [Trail Sense](https://github.com/kylecorry31/Trail-Sense) | MIT untuk proyek atau kode terkait. Konten panduan bertahan hidup Trail Sense memiliki ketentuan terpisah. |
| [Where?](https://github.com/henrik242/where/blob/HEAD/LICENSE), [Chikei](https://github.com/wanderwildwood/chikei/blob/HEAD/LICENSE), [PeakNav](https://github.com/Upabjojr/PeakNavApp/blob/HEAD/LICENSE), [Oksigenia SOS](https://github.com/OksigeniaSL/oksigenia-sos/blob/HEAD/LICENSE) | Where? menyebut GPL 2 atau sesudahnya. Tiga yang lain menyertakan atau merujuk GPL 3. PeakNav juga menjelaskan nama dan merek. |
| [CairnGPS](https://github.com/MatthieuTinnes/CairnGPS) dan [LICENSE](https://github.com/MatthieuTinnes/CairnGPS/blob/HEAD/LICENSE) | README menyebut Apache 2.0, sementara LICENSE memuat AGPL 3. Tidak mengandalkan izin penggunaan ulang dari README. |
| [GPX Route Planner](https://github.com/patricklmarie/GPX-Route-Planner) dan [LICENSE](https://github.com/patricklmarie/GPX-Route-Planner/blob/HEAD/LICENSE) | README menyebut MIT, sedangkan LICENSE memuat GPL 3. Tidak mengandalkan izin penggunaan ulang dari README. |
| [Trailmap](https://github.com/maxbennedich/trailmap) | LICENSE di akar tidak tersedia saat diperiksa. Gunakan sebagai gambaran fungsi saja. |

### Usulan lanjutan setelah pengukuran lapangan

| Urutan | Fitur dan rujukan | Cara menilai manfaat dan risikonya |
| --- | --- | --- |
| 1 | Pemeriksaan terakhir sebelum berangkat dari [NPS](https://www.nps.gov/subjects/healthandsafety/trip-planning-guide.htm) | Satukan status rencana, aturan lokal, kesegaran GPS, daya, tenggat kabar dan titik keluar. Tampilkan hal yang belum diketahui. Jangan menerbitkan jaminan aman. |
| 2 | Catatan verifikasi mata air dan akses dari penanda [Trail Sense](https://github.com/kylecorry31/Trail-Sense) | Simpan tanggal pengamatan pribadi, status kering atau mengalir dan arah masuk. Perlihatkan umur catatan saat meninjau ruas. Jangan menyimpulkan air siap diminum. |
| 3 | Pos keluar cadangan seperti pengelolaan titik di [Organic Maps](https://github.com/organicmaps/organicmaps) | Siapkan alternatif mengikuti GPX atau jejak yang sudah ada. Jarak lurus tidak membuktikan lintasan bisa dilewati. Uji pada rute bercabang atau terputus. |
| 4 | Rentang perkiraan waktu per ruas dari [TrailScope](https://github.com/GSUI5051/TrailScope) dan [Trailmap](https://github.com/maxbennedich/trailmap) | Perlu beberapa lintasan searah yang sebanding dan waktu yang valid. Bandingkan selisih perkiraan dengan waktu tiba aktual sebelum mengganti model sekarang. |
| 5 | Peta bagian yang sering dilewati dari [Footprints](https://github.com/JulianFreu/footprints) | Hitung lokal untuk rentang tanggal pilihan. Batasi memori dan jangan ikutkan lokasi pribadi dalam gambar ekspor tanpa pilihan pengguna. |
| 6 | Ringkasan keterlihatan puncak seperti [PeakNav](https://github.com/Upabjojr/PeakNavApp) | Uji garis pandang dari kisi medan. Laporkan bagian tanpa data. Pengaruh vegetasi, kabut, bangunan dan galat elevasi harus tetap terlihat. |
| 7 | Pengingat lokal untuk memberi kabar, terinspirasi [Oksigenia SOS](https://github.com/OksigeniaSL/oksigenia-sos) | Uji saat layar mati, izin notifikasi ditolak, penghemat daya, dan restart. Aplikasi harus menjelaskan ketika pengingat bisa terlewat. Tidak menjanjikan penyelamatan atau mengirim pesan otomatis. |

Fungsi pelacakan daring bersama, perutean di luar jalur resmi, ramalan cuaca langsung, deteksi jatuh otomatis dan pengiriman SOS tidak ditambahkan. Beberapa memerlukan layanan luar, otorisasi atau pengujian ketepatan yang belum tersedia. Prakiraan cuaca dan status akses aktual tidak bisa disimpulkan dari peta tersimpan.


29 Desember 2026 WIB. Riset fitur menggunakan 10 repositori GitHub serta dokumentasi aplikasi dan platform. Riset gerakan peta di bawah mencatat sumber tambahan. Kode dan aset referensi tidak disalin atau dijalankan. Semua gagasan disesuaikan untuk penggunaan pribadi, data lokal, dan satu APK tanpa internet.

## Rujukan gerakan peta dan simulasi 3.2.1

- [Google Maps untuk Android, gestur](https://developers.google.com/maps/documentation/android-sdk/controls) menjelaskan geser, cubit, putar, ketuk ganda, ketuk dua jari dan ketuk ganda sambil menggeser. Haula memakai referensi perilaku, tanpa menambahkan SDK, ubin atau layanan Google.
- [Mapsforge Android 0.25.0, pengelolaan sentuhan](https://github.com/mapsforge/mapsforge/blob/0.25.0/mapsforge-map-android/src/main/java/org/mapsforge/map/android/input/TouchGestureHandler.java) menjadi acuan interaksi bawaan. Mesin peta ini sudah dipakai Haula. Proyek menerangkan [LGPL v3 beserta pengecualian bagian 4(d) dan 4(e)](https://github.com/mapsforge/mapsforge/blob/0.25.0/README.md#license). Implementasi Haula menggabungkan fokus sentuhan, skala dan rotasi di [MapPlane.kt](../../app/src/main/java/id/haula/trail/MapPlane.kt) dan [MapGestures.kt](../../app/src/main/java/id/haula/trail/MapGestures.kt).
- [MapLibre Native Android, interaksi kamera](https://github.com/maplibre/maplibre-native/blob/main/platform/android/MapLibreAndroid/src/main/java/org/maplibre/android/maps/MapGestureDetector.java) memisahkan penanganan perpindahan, skala, putaran dan ketukan. Referensi baca-saja dengan [lisensi BSD 2-Clause](https://github.com/maplibre/maplibre-native/blob/main/LICENSE.md). Tidak ada komponen MapLibre yang disalin ke APK.
- [Multi-sentuh di Compose](https://developer.android.com/develop/ui/compose/touch-input/pointer-input/multi-touch) dan [jam bingkai monoton](https://developer.android.com/reference/kotlin/androidx/compose/runtime/MonotonicFrameClock) menjadi rujukan untuk kontrol medan dan pembaruan posisi berdasarkan waktu tampilan.
- Kontur Haula diturunkan dari permukaan segitiga lokal melalui [TerrainScene.kt](../../app/src/main/java/id/haula/trail/TerrainScene.kt). Sumber elevasi yang sudah ada tetap mengikuti [catatan data dan atribusi](../../SUMBER.md). Ukuran keluaran gambar tidak menunjukkan akurasi elevasi.

## Keputusan awal

- **Prioritaskan diagnosis GPS.** Dalam [dua percobaan Motorola](../../UJI-MOTOROLA-3.2.0.md) tidak ada titik mentah masuk. [Akuisisi](../../app/src/main/java/id/haula/trail/Acquisition.kt) sudah mempercepat permintaan posisi hingga interval satu detik. Melonggarkan filter tidak akan menghasilkan sampel yang belum dikirim.
- **Pisahkan tiga pengukuran.** [Status satelit](../../app/src/main/java/id/haula/trail/SignalStatus.kt) saat ini bersifat sementara. [Sampel](../../app/src/main/java/id/haula/trail/Storage.kt) menyimpan waktu, akurasi dan alasan penyaringan. Itu memungkinkan peta mutu posisi lama. Kekuatan sinyal satelit per titik pada perjalanan lama tidak dapat direkonstruksi. Uji akurasi absolut memerlukan koordinat acuan yang diketahui. Lihat [GPSTest](#g02) dan [Android](#d13).
- **Jaga ketepatan di jalur terputus.** Antara akhir segmen dan awal segmen berikutnya, indikator harus menunjukkan perpindahan segmen. Jangan menambahkan jarak, waktu atau koordinat semu. Untuk rekaman lama yang hanya mempunyai beberapa titik, beri tahu pengguna saat informasi tidak memadai.
- **Pertahankan salinan asli.** Penggabungan, simulasi filter, dan ekspor dengan privasi harus menghasilkan tampilan atau salinan terpisah. Kode lokasi lengkap mengandung informasi lokasi. Jangan mengirim atau menyalin data secara otomatis.

## Pemeriksaan peta nasional dari rilis 3.2.0

Peta yang dianalisis cocok dengan entri `assets/indonesia.map` dalam APK yang ditandatangani. Pemeriksaan mandiri di komputer membaca arsip HMP1 yang sudah ada, mengurai kamus 102 jenis atribut titik dan 332 jenis atribut garis atau area, lalu menelusuri 1.899.366 blok detail zoom 12–21. Ada 128.595 blok berisi data, 602.554 rekaman titik dan 627.153 rekaman garis atau area. Jumlah total juga cocok dengan [pemeriksaan rilis](../../VERIFIKASI.md). Tidak diperlukan pengambilan peta baru.

| Atribut pada rekaman | Rekaman | Blok berisi atribut | Kesimpulan untuk usulan |
|---|---:|---:|---|
| `highway=steps` | 6.152 | 1.550 | Bedakan tangga dari garis setapak biasa pada B11. |
| `bridge=yes` | 21.882 | 9.568 | Beri simbol jembatan di zoom dekat. |
| `waterway=stream` | 37.681 | 7.372 | Cocok untuk pratinjau perpotongan B13 di area yang tersedia. |
| `access=private` | 3.885 | 859 | Beri informasi akses secara terpisah dari penyorotan rute. |
| `access=destination` | 539 | 339 | Pertahankan makna berbeda dari akses privat. |
| `highway=path` | 147.679 | 28.556 | Tampilkan sebagai klasifikasi jalan setapak. |
| `highway=track` | 307.644 | 73.425 | Jangan menyimpulkan kualitas jalan dari kategori ini saja. |
| `highway=track` dengan `tracktype` | 10.821 | 2.553 | Hanya sekitar 3,52% rekaman track memuat kelas ini. |

**Cara membaca angka.** Setiap jenis atribut dihitung maksimal sekali pada satu rekaman. Satu rekaman bisa memiliki beberapa jenis atribut. Satu objek lapangan dapat muncul di beberapa ubin. Angka bukan jumlah objek unik atau persentase panjang jalur. Dalam pemeriksaan ini, 20.514 rekaman bertanda jembatan juga bertanda path, steps, track, bridleway atau footway. Penghitungan itu tidak memastikan jembatan masih ada di lapangan.

Kamus garis tidak mencantumkan `sac_scale`, `trail_visibility`, `surface`, `ford` atau `incline`. [Trekarta](#g10) menginspirasi pembedaan gaya, tetapi informasi tersebut tidak boleh ditebak dari warna atau kemiringan. Jangan mengubah [tracktype](#d15) menjadi skor kesulitan. Jika peta tidak memuat aliran air atau atribut jembatan, statusnya tidak diketahui. [Penggambar Haula](../../app/src/main/java/id/haula/trail/TrailLines.kt) saat ini menggabungkan tangga dengan setapak untuk penyorotan dan mengecualikan akses privat dari sorotan.

**Metode pemeriksaan.** Bandingkan SHA-256 peta APK dengan [hash aset](../../scripts/trail.sha256). Dekompresi halaman sesuai tabel offset, baca bagian dasar zoom 14, hitung panjang indeks dari penunjuk lima byte pertama, baca jumlah titik dan garis tiap kelompok zoom, lewati blok titik, lalu cocokkan ID atribut setiap rekaman dengan kamus. Periksa posisi akhir pembacaan setiap blok. [Pembuat arsip](../../scripts/trail-map.mjs) dan [pembanding format](../../scripts/compare-trails.mjs) mendokumentasikan struktur. Rujukan geografis dan atribusi OpenStreetMap tersedia di [SUMBER.md](../../SUMBER.md).

- SHA-256 APK acuan 3.2.0 — `8e6a6ad1c031b38657ae6b7f57140ffe32d3325d3fe3a7bbcfef43a2b92ac5b5`
- SHA-256 arsip peta — `51c17c5d8ffad0ac5c3d6127460ed84538adf3ecfd3af92d94ab593c63371ab7`
- SHA-256 setelah dekompresi — `6cd421d5fb6632b5ab67a3e244d128de8f07709ce7ed1dd02d150e8508935e80`

## Ukuran dan kelancaran

Acuan 3.2.0 bertanda tangan berukuran 97.721.886 byte. Selisih ke 100 MB desimal adalah 2.278.114 byte. Pada saat riset, skrip rilis 3.2.0 memakai batas yang lebih ketat dari 3.1.0, yaitu kurang dari 97.947.166 byte. Selisih ke batas internal itu hanya 225.280 byte. Jangan menghitung ruang tersebut sebagai jaminan untuk sejumlah fitur tertentu.

Utamakan penggunaan data yang sudah tersedia dan hitung hanya bagian yang tampak atau dipilih. Hindari membaca seluruh Indonesia setiap kali peta bergerak. Ukur aplikasi bertanda tangan setelah fitur selesai. [Kriteria kelancaran](../../RENCANA-FITUR.md#kelancaran) berlaku juga untuk pengembangan berikutnya.

## Asal ide dan lisensi

Repositori dibaca pada cabang yang ditautkan. Isi cabang dapat berubah. Catatan lisensi menjelaskan rujukan yang dibaca, tanpa mengubah lisensi Haula. Trail Sense memisahkan lisensi konten panduan survival dari kode MIT. [OsmAnd](https://github.com/osmandapp/OsmAnd/blob/master/LICENSE) memisahkan ketentuan kode dan karya visual. Dokumentasi komersial dipakai sebagai rujukan perilaku. Tidak ada teks, ilustrasi, tema, dataset, atau implementasi pihak ketiga yang diimpor. Membuka tautan sumber eksternal membutuhkan koneksi. Katalog dan catatan lokal dapat dibaca tanpa internet.

### GitHub

<a id="g01"></a>
#### G01 · [GPSTest · catatan penerimaan](https://github.com/barbeau/gpstest/blob/master/LOGGING.md#L22-L41)

Bedakan laporan satelit per sinyal dan sampel posisi. Di Haula ringkasan uji cukup memuat waktu dan jumlah kejadian. [Apache-2.0](https://github.com/barbeau/gpstest/blob/master/LICENSE) · [P01](../../RENCANA-FITUR.md#p01) · [P02](../../RENCANA-FITUR.md#p02) · [B02](../../RENCANA-FITUR.md#b02)

<a id="g02"></a>
#### G02 · [GPSTest · titik acuan](https://github.com/barbeau/gpstest/blob/master/ACCURACY.md#L1-L18)

Uji terhadap koordinat acuan yang diketahui, terpisah dari pengukuran sebaran sampel. [Apache-2.0](https://github.com/barbeau/gpstest/blob/master/LICENSE) · [P01](../../RENCANA-FITUR.md#p01) · [B01](../../RENCANA-FITUR.md#b01)

<a id="g03"></a>
#### G03 · [Trail Sense · lintasan](https://github.com/kylecorry31/Trail-Sense/blob/main/site/src/user-guide/guide_tool_paths.md#L36-L39)

Penanda lokasi terakhir ada sinyal seluler. Versi awal Haula memakai konfirmasi manual untuk menghindari izin telepon baru. [MIT](https://github.com/kylecorry31/Trail-Sense/blob/main/LICENSE) · [B03](../../RENCANA-FITUR.md#b03)

<a id="g04"></a>
#### G04 · [Trail Sense · penanda](https://github.com/kylecorry31/Trail-Sense/blob/main/site/src/user-guide/guide_tool_beacons.md#L85-L93)

Sembunyikan atau tampilkan kelompok penanda di peta. [MIT](https://github.com/kylecorry31/Trail-Sense/blob/main/LICENSE) · [B18](../../RENCANA-FITUR.md#b18)

<a id="g05"></a>
#### G05 · [Trail Sense · sketsa](https://github.com/kylecorry31/Trail-Sense/blob/main/site/src/user-guide/guide_tool_map.md#L57-L68)

Geser titik dengan pembesar, lalu sisipkan titik berikutnya pada urutan yang dipilih. [MIT](https://github.com/kylecorry31/Trail-Sense/blob/main/LICENSE) · [B09](../../RENCANA-FITUR.md#b09)

<a id="g06"></a>
#### G06 · [Trail Sense · jiplak peta](https://github.com/kylecorry31/Trail-Sense/blob/main/site/src/user-guide/guide_tool_map.md#L75-L87)

Bekukan peta agar garis dapat disalin ke kertas. Di Haula mode ini tidak perlu mengubah kecerahan sistem. [MIT](https://github.com/kylecorry31/Trail-Sense/blob/main/LICENSE) · [B21](../../RENCANA-FITUR.md#b21)

<a id="g07"></a>
#### G07 · [Trail Sense · klinometer](https://github.com/kylecorry31/Trail-Sense/blob/main/site/src/user-guide/guide_tool_clinometer.md#L39-L54)

Ukur sudut terhadap dasar dan puncak objek untuk memperkirakan tingginya. [MIT](https://github.com/kylecorry31/Trail-Sense/blob/main/LICENSE) · [B20](../../RENCANA-FITUR.md#b20)

<a id="g08"></a>
#### G08 · [Open Location Code · Plus Code](https://github.com/google/open-location-code/blob/main/README.md#L7-L28)

Kode lengkap dapat diterjemahkan secara offline menjadi area. Kode pendek memerlukan acuan tambahan. [Apache-2.0](https://github.com/google/open-location-code/blob/main/LICENSE) · [B05](../../RENCANA-FITUR.md#b05)

<a id="g09"></a>
#### G09 · [OpenTracks · identitas ekspor](https://github.com/OpenTracksApp/OpenTracks/blob/main/README.md#L64-L74)

Identitas unik pada ekspor untuk mengenali aktivitas yang pernah disimpan. [Apache-2.0](https://github.com/OpenTracksApp/OpenTracks/blob/main/LICENSE) · [B16](../../RENCANA-FITUR.md#b16)

<a id="g10"></a>
#### G10 · [Trekarta · mode pendakian](https://github.com/andreynovikov/trekarta/blob/master/README.md#L15-L32)

Bedakan tampilan unsur jalan saat mendaki. Proyek diarsipkan. Kemampuan sumber peta berbeda dengan Haula. [GPL-3.0](https://github.com/andreynovikov/trekarta/blob/master/LICENSE) · [B11](../../RENCANA-FITUR.md#b11) · [B25](../../RENCANA-FITUR.md#b25)

<a id="g11"></a>
#### G11 · [GPX Library · informasi medan](https://github.com/rotadsr/web-gpx-library/blob/main/README.md#L25-L34)

Analisis lintasan terhadap jalur, akses dan air. Haula hanya memakai data lokal tanpa prakiraan aliran atau akses langsung. [MIT](https://github.com/rotadsr/web-gpx-library/blob/main/LICENSE) · [B11](../../RENCANA-FITUR.md#b11) · [B12](../../RENCANA-FITUR.md#b12) · [B13](../../RENCANA-FITUR.md#b13) · [B25](../../RENCANA-FITUR.md#b25)

<a id="g12"></a>
#### G12 · [GPX Library · beberapa jalur](https://github.com/rotadsr/web-gpx-library/blob/main/README.md#L104-L110)

Tumpuk profil dan aktifkan legenda per rute. Jalur sumber tidak perlu diubah. [MIT](https://github.com/rotadsr/web-gpx-library/blob/main/LICENSE) · [B08](../../RENCANA-FITUR.md#b08) · [B10](../../RENCANA-FITUR.md#b10)

<a id="g13"></a>
#### G13 · [GPX Library · pos di grafik](https://github.com/rotadsr/web-gpx-library/blob/main/README.md#L112-L115)

Satu penanda pada grafik menunjuk titik yang sama di peta. [MIT](https://github.com/rotadsr/web-gpx-library/blob/main/LICENSE) · [B06](../../RENCANA-FITUR.md#b06)

<a id="g14"></a>
#### G14 · [GPX Library · zona privasi](https://github.com/rotadsr/web-gpx-library/blob/main/README.md#L156-L170)

Pratinjau area yang akan dihilangkan. Haula hanya menulis salinan ke penyimpanan lokal pilihan pengguna. [MIT](https://github.com/rotadsr/web-gpx-library/blob/main/LICENSE) · [B17](../../RENCANA-FITUR.md#b17)

<a id="g15"></a>
#### G15 · [TrailScope · statistik per bagian](https://github.com/GSUI5051/TrailScope/blob/main/README.md#L70-L72)

Ruas menurut waypoint atau perubahan kemiringan. Tidak mengambil layanan daring atau skor keselamatan. [MIT](https://github.com/GSUI5051/TrailScope/blob/main/LICENSE) · [P05](../../RENCANA-FITUR.md#p05) · [B06](../../RENCANA-FITUR.md#b06) · [B07](../../RENCANA-FITUR.md#b07)

<a id="g16"></a>
#### G16 · [Footprints · putar ulang](https://github.com/JulianFreu/footprints/blob/main/README.md#L6-L14)

Memutar beberapa perjalanan dari waktu relatif nol untuk perbandingan. Gunakan peta bawaan Haula. [MIT](https://github.com/JulianFreu/footprints/blob/main/LICENSE) · [B19](../../RENCANA-FITUR.md#b19)

<a id="g17"></a>
#### G17 · [GPX Library · rencana terlewat](https://github.com/rotadsr/web-gpx-library/blob/main/README.md#L60-L67)

Tindak lanjut untuk rencana yang tanggalnya sudah lewat, lengkap dengan pilihan konfirmasi. [MIT](https://github.com/rotadsr/web-gpx-library/blob/main/LICENSE) · [B24](../../RENCANA-FITUR.md#b24)

### Dokumentasi aplikasi, Android dan peta

<a id="d01"></a>
#### D01 · [Garmin GPSMAP 67 · rata-rata waypoint](https://www8.garmin.com/manuals/webhelp/GUID-5724F4C0-7557-4C51-BF07-54A567FA4600/EN-US/GUID-DC65C2FC-0EA3-4182-9B6D-8DB8E4125B56.html)

Satu penanda dari beberapa pengamatan saat berhenti. [B01](../../RENCANA-FITUR.md#b01)

<a id="d02"></a>
#### D02 · [OsmAnd · filter GPS](https://osmand.net/docs/user/map/tracks/track-context-menu/?current-os=android)

Pratinjau pengaruh filter kecepatan, tinggi dan akurasi. [GPL-3.0](https://github.com/osmandapp/OsmAnd/blob/master/LICENSE) · [B02](../../RENCANA-FITUR.md#b02)

<a id="d03"></a>
#### D03 · [OsmAnd · penggaris radial](https://osmand.net/docs/user/widgets/radius-ruler/)

Lingkar jarak bertingkat dari tengah peta atau lokasi pilihan. [GPL-3.0](https://github.com/osmandapp/OsmAnd/blob/master/LICENSE) · [B14](../../RENCANA-FITUR.md#b14)

<a id="d04"></a>
#### D04 · [Locus Map · alarm titik](https://docs.locusmap.app/doku.php/manual%3Auser_guide%3Afunctions%3Apoi_alert)

Tentukan jarak, frekuensi peringatan dan kelompok penanda yang dipantau. [P04](../../RENCANA-FITUR.md#p04) · [B04](../../RENCANA-FITUR.md#b04)

<a id="d05"></a>
#### D05 · [Locus Map · laporan berkala](https://docs.locusmap.app/doku.php?id=manual%3Auser_guide%3Atracks%3Arecording%3Atrainingmanager)

Pilih metrik serta interval jarak atau waktu. Versi ringan Haula memulai dari teks dan getaran. [P10](../../RENCANA-FITUR.md#p10) · [B23](../../RENCANA-FITUR.md#b23)

<a id="d06"></a>
#### D06 · [gpx.studio · gabungkan berkas](https://gpx.studio/help/toolbar/merge)

Urutkan dan gabungkan beberapa lintasan sambil memisahkan segmen. [MIT](https://github.com/gpxstudio/gpx.studio/blob/main/LICENSE) · [P07](../../RENCANA-FITUR.md#p07) · [B10](../../RENCANA-FITUR.md#b10)

<a id="d07"></a>
#### D07 · [CalTopo · informasi titik](https://training.caltopo.com/all_users/tools/measure)

Informasi di lokasi pilihan termasuk kemiringan dan arah hadap lereng. [P06](../../RENCANA-FITUR.md#p06) · [B15](../../RENCANA-FITUR.md#b15)

<a id="d08"></a>
#### D08 · [CalTopo · profil dan medan](https://training.caltopo.com/all_users/objects/existing-lines)

Bedakan perubahan tinggi sepanjang jalur dari karakter medan di sekitar jalur. [P05](../../RENCANA-FITUR.md#p05) · [P06](../../RENCANA-FITUR.md#p06) · [B07](../../RENCANA-FITUR.md#b07) · [B15](../../RENCANA-FITUR.md#b15)

<a id="d09"></a>
#### D09 · [Strava · jarak sepatu](https://support.strava.com/en-us/articles/15401878-how-do-i-manage-shoe-mileage-notifications-on-strava)

Ambang kilometer per pasang sepatu yang dipilih pengguna. [B22](../../RENCANA-FITUR.md#b22)

<a id="d10"></a>
#### D10 · [Garmin Connect · riwayat perlengkapan](https://support.garmin.com/en-IN/?faq=9EtB5L0OA26gp56Yv9tyH9)

Kaitkan penggunaan peralatan dengan aktivitas masing-masing. [B22](../../RENCANA-FITUR.md#b22)

<a id="d11"></a>
#### D11 · [Android · laporan satelit](https://developer.android.com/reference/android/location/GnssStatus)

Status satelit, pemakaian dalam solusi posisi dan C/N₀ bila dilaporkan perangkat. [P01](../../RENCANA-FITUR.md#p01) · [P02](../../RENCANA-FITUR.md#p02)

<a id="d12"></a>
#### D12 · [Android · posisi awal](https://developer.android.com/reference/android/location/GnssStatus.Callback)

Pisahkan waktu posisi pertama penerima dari waktu sampel pertama yang diterima aplikasi. [P01](../../RENCANA-FITUR.md#p01)

<a id="d13"></a>
#### D13 · [Android · akurasi posisi](https://developer.android.com/reference/android/location/Location)

Akurasi horizontal adalah perkiraan radius ketidakpastian. Nilai ini tidak menunjukkan kekuatan sinyal satelit. [P01](../../RENCANA-FITUR.md#p01) · [P02](../../RENCANA-FITUR.md#p02) · [B01](../../RENCANA-FITUR.md#b01)

<a id="d14"></a>
#### D14 · [OpenStreetMap · akses](https://wiki.openstreetmap.org/wiki/Key:access)

Arti atribut akses. Informasi yang kosong tidak membuktikan jalur boleh dilalui. [B12](../../RENCANA-FITUR.md#b12)

<a id="d15"></a>
#### D15 · [OpenStreetMap · jenis jalan lintasan](https://wiki.openstreetmap.org/wiki/Key:tracktype)

Klasifikasi kondisi jalan track berbeda dari tingkat kesulitan pendakian. [B25](../../RENCANA-FITUR.md#b25)

<a id="d16"></a>
#### D16 · [OpenStreetMap · tangga](https://wiki.openstreetmap.org/wiki/Tag:highway%3Dsteps)

Garis bertanda tangga tidak memberi jumlah anak tangga. [B11](../../RENCANA-FITUR.md#b11)

<a id="d17"></a>
#### D17 · [OpenStreetMap · jembatan](https://wiki.openstreetmap.org/wiki/Key:bridge)

Interpretasi atribut jembatan pada garis yang dipetakan. [B11](../../RENCANA-FITUR.md#b11) · [B13](../../RENCANA-FITUR.md#b13)

<a id="d18"></a>
#### D18 · [COROS · arah navigasi](https://support.coros.com/hc/en-us/articles/360039841072-Using-Navigation-Features)

Pilihan arah maju atau terbalik menjadi acuan untuk pemilihan arah secara manual. Pemisahan dua cabang yang berimpit tetap perlu diuji dengan GPX pulang pergi di Haula. [P03](../../RENCANA-FITUR.md#p03)

<a id="d19"></a>
#### D19 · [Garmin Enduro · pengingat matahari terbenam](https://www8.garmin.com/manuals/webhelp/GUID-BD965919-30AA-4EB5-95D7-A899658C50EB/EN-US/GUID-E3FEFEA4-EDF3-4257-8D38-DF3C15AEEB8F.html)

Acuan pengingat waktu menjelang matahari terbenam. Perhitungan dinamis menurut sisa jalur dan jeda tetap rancangan Haula. [P08](../../RENCANA-FITUR.md#p08)

<a id="d20"></a>
#### D20 · [Android · penghentian oleh pengguna](https://developer.android.com/develop/background-work/services/fgs/handle-user-stopping)

Android menjelaskan bahwa penghentian oleh pengguna dari pengelola tugas dapat terjadi tanpa pemberitahuan ke aplikasi. Saat Haula dibuka kembali, konfirmasikan pilihan pengguna sebelum melanjutkan rekaman. [P09](../../RENCANA-FITUR.md#p09)

[Kembali ke katalog](katalog.html) · [Daftar pengembangan](../../RENCANA-FITUR.md)
