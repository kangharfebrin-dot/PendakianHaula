# Sumber dan batas penggunaan Haula

## Data geografis

- **Peta dan indeks** menggunakan © OpenStreetMap contributors, [ODbL 1.0](https://www.openstreetmap.org/copyright). Berkas [indonesia.map](https://download.mapsforge.org/maps/v5/asia/indonesia.map) diterbitkan oleh [Mapsforge](https://download.mapsforge.org/) pada 29 September 2026. Nama, tinggi dan posisi dalam indeks gunung serta daftar lokasi sekitar diekstraksi dari POI di peta. Salinan data OSM dan turunan basis datanya tetap berada di bawah ODbL. Kode ekstraksi tersedia di [PeakIndex.java](scripts/PeakIndex.java).
- **Ikhtisar dan label wilayah** memakai [Natural Earth](https://www.naturalearthdata.com/about/terms-of-use/), domain publik. Geometri ikhtisar berasal dari [admin 0 skala 1:50 juta](https://github.com/nvkelso/natural-earth-vector/blob/master/geojson/ne_50m_admin_0_countries.geojson). Label wilayah didekatkan dari [admin 1 skala 1:10 juta](https://github.com/nvkelso/natural-earth-vector/blob/master/geojson/ne_10m_admin_1_states_provinces.geojson). Wilayah di perbatasan dan pemekaran bersifat indikatif.
- **Model medan** memakai [Terrain Tiles, AWS Open Data](https://registry.opendata.aws/terrain-tiles/) dari Mapzen / Linux Foundation, diakses 23 Desember 2026. Atribusi lengkap di [Tilezen Joerd](https://github.com/tilezen/joerd/blob/master/docs/attribution.md) dan dalam APK. Sumber global mencakup SRTM dan GMTED2010 dari USGS serta ETOPO1 dari NOAA. Wilayah pemrosesan dibatasi [poligon Geofabrik Indonesia](https://download.geofabrik.de/asia/indonesia.poly). Peta dasar tidak dibuat dengan mengunduh tile dari server publik openstreetmap.org.
- **Model lokal** menyimpan meter bilangan bulat. Nilai negatif dipotong di permukaan laut. Sampel berjarak sekitar 153 m pada tingkat 10, sekitar 38 m pada tingkat 12 di area terpilih. Jarak sampel berbeda dengan akurasi tinggi. Interpolasi dan kontur bukan pengukuran survei. Resolusi tidak cukup untuk melihat semua lereng kecil, jurang atau rintangan.

Untuk pencarian, nama Cereme pada peta diselaraskan dengan [Ciremai dari Badan Geologi](https://geologi.esdm.go.id/perpustakaan/?id=22665&keywords=&p=show_detail). Keterangan wilayah perbatasan [Kerinci](https://tnkerinciseblat.ksdae.kehutanan.go.id/gunung-kerinci-atap-sumatera-yang-menyimpan-magis-dan-misteri/) dan [Lawu](https://berkalaarkeologi.kemdikbud.go.id/index.php/berkalaarkeologi/article/download/795/737#page=3) mencakup dua provinsi.

## Checklist dan informasi gunung

Acuan diakses pada 23 Desember 2026. Ringkasan digunakan untuk menyusun pengingat, bukan untuk menyatakan bahwa suatu jalur terbuka atau bahwa persyaratan sudah lengkap.

| Tujuan | Dokumen |
| --- | --- |
| Umum | [National Park Service, perlengkapan dasar](https://www.nps.gov/grsm/planyourvisit/hiking.htm) |
| Ciremai | [Protap TNGC, perlengkapan pribadi dan regu](https://tngciremai.menlhk.go.id/wp-content/uploads/2020/08/Protap-Pendakian-TNGC_Final.pdf#page=31) |
| Rinjani | [Arsip prosedur TNGR, termasuk ketentuan era pandemi](https://www.rinjaninationalpark.id/ebook/831b5b80-b702-11ed-afe8-ff8f37b3b9d5/download#page=15) dan [contoh pemberitahuan perubahan akses](https://www.rinjaninationalpark.id/detail/jalur-pendakian-torean-ditutup-sementara) |
| Semeru | [Portal pemesanan TNBTS](https://bromotenggersemeru.org/form/home/) dan [informasi pintu masuk](https://bromotenggersemeru.org/news/one-gate-system-di-jalur-pendakian-gunung-semeru/) |
| Kerinci | [Portal Pemprov Jambi](https://bams.jambiprov.go.id/legenda-gunung-kerinci-dan-keindahan-danaunya/), panduan umum daerah |
| Gede dan Pangrango | [Peta resmi TNGGP](https://gedepangrango.org/booking.gedepangrango.org/asset-booking/peta-pendakian-tnggp.pdf#page=1) |
| Merbabu | [Daftar jalur dari Balai TN Merbabu](https://tngunungmerbabu.org/2018/03/01/pembukaan-jalur-pendakian-di-tn-gunung-merbabu/) |
| Prau | [Dinas pariwisata Jawa Tengah](https://visitjawatengah.jatengprov.go.id/id/artikel/pendakian-gunung-prau-pesona-golden-sunrise-terbaik) dan [buku Dieng](https://repositori.kemendikdasmen.go.id/22714/1/DIENG%20E-BOOK_ISBN.pdf#page=45) |
| Lawu | [Pemerintah Desa Ngancar, Cemoro Sewu](https://ngancar.magetan.go.id/desa/detail-potensi-desa?kode_gambar=potensi_37535.20.07.20015f4736a5c3ccb9.67617383) |

## Rujukan perangkat lunak

Arsitektur dan antarmuka Haula dibuat khusus untuk proyek ini. Proyek yang dipelajari sebagai referensi fungsional meliputi [Trail Sense](https://github.com/kylecorry31/Trail-Sense) untuk navigasi offline dan packing, [OnPath](https://github.com/happychriss/OnPath) untuk pengelolaan GPX dan [PathTrackerApp](https://github.com/Daanfb/PathTrackerApp) untuk perekaman melalui layanan foreground.

Perbaikan versi 1.0.1 mengacu pada [penghitungan kapasitas cache Mapsforge](https://github.com/mapsforge/mapsforge/blob/0.25.0/mapsforge-map-android/src/main/java/org/mapsforge/map/android/util/AndroidUtil.java) dan [cara kerja lapisan tile](https://github.com/mapsforge/mapsforge/blob/0.25.0/mapsforge-map/src/main/java/org/mapsforge/map/layer/TileLayer.java). Haula menyesuaikan kapasitas dengan jumlah potongan yang diminta setiap tampilan. [Trail Sense](https://github.com/kylecorry31/Trail-Sense) menjadi referensi untuk jejak balik dan penanda arah, [OnPath](https://github.com/happychriss/OnPath) untuk peninjauan jalur dan profil elevasi, serta [OpenTracks](https://github.com/OpenTracksApp/OpenTracks) untuk alur rekaman, titik dan ekspor lokal. Implementasinya ditulis di proyek Haula.

[Mapsforge](https://github.com/mapsforge/mapsforge) dipakai sebagai dependensi. [Kode sumber library 0.25.0](https://github.com/mapsforge/mapsforge/tree/0.25.0) tersedia di bawah LGPL 3 dengan ketentuan proyek Mapsforge. Sumber library dapat diganti dan ditautkan ulang saat membangun APK dari proyek ini. Library lain mencakup [Jetpack dari AndroidX](https://github.com/androidx/androidx), [Kotlin](https://github.com/JetBrains/kotlin), [AndroidSVG](https://github.com/BigBadaboom/androidsvg) dan [Zip4j](https://github.com/srikanth-lingala/zip4j). Font [Plus Jakarta Sans](https://github.com/google/fonts/tree/main/ofl/plusjakartasans) menggunakan SIL Open Font License. Ilustrasi gunung dan ikon aplikasi digambar dalam kode. Lisensi lokal tersedia di [folder lisensi](app/src/main/assets/licenses) dan menu Saya → Tentang Haula.

## Catatan pengembangan 2.0.0 • 23 Desember 2026

Rujukan perilaku aplikasi dan desain fitur di GitHub. Daftar ini tidak menyatakan semua repositori dipaketkan dalam APK.

- Peta dan GPX mengacu pada [Mapsforge](https://github.com/mapsforge/mapsforge), [Organic Maps](https://github.com/organicmaps/organicmaps), [OsmAnd](https://github.com/osmandapp/OsmAnd), [OnPath](https://github.com/happychriss/OnPath), [BRouter](https://github.com/abrensch/brouter) dan [gpx.studio](https://github.com/gpxstudio/gpx.studio).
- Pencatatan perjalanan dan status GPS mengacu pada [OpenTracks](https://github.com/OpenTracksApp/OpenTracks), [GPSTest](https://github.com/barbeau/gpstest), [PathTrackerApp](https://github.com/Daanfb/PathTrackerApp), [GPSLogger](https://github.com/mendhak/gpslogger) dan [Trail Sense](https://github.com/kylecorry31/Trail-Sense).
- Inventaris dan jurnal mengacu pada [packlist](https://github.com/jimothyGator/packlist), [ZenPak](https://github.com/zenpakapp/zenpak) dan [AdventureLog](https://github.com/seanmorley15/AdventureLog). Susunan isi tas mengacu pada [REI](https://www.rei.com/learn/expert-advice/loading-backpack.html). Optimasi membandingkan berat dan volume hingga 256 kombinasi tersaring per kategori. Kecocokan barang dan batas angkut harus dikonfirmasi pemilik.
- Senter merujuk [Fossify Flashlight](https://github.com/FossifyOrg/Flashlight), [Simple Flashlight](https://github.com/SimpleMobileTools/Simple-Flashlight) dan [CameraManager](https://developer.android.com/reference/android/hardware/camera2/CameraManager). Terbit dan terbenam menggunakan pendekatan [NOAA](https://gml.noaa.gov/grad/solcalc/solareqns.PDF) dengan pembanding [solarpositioning](https://github.com/KlausBrunner/solarpositioning) dan [commons-suncalc](https://github.com/shred/commons-suncalc).
- Sembilan suara Indonesia dibuat saat pengembangan dengan [eSpeak NG](https://github.com/espeak-ng/espeak-ng) melalui [Emscripten](https://github.com/echogarden-project/espeak-ng-emscripten). Lihat `scripts/voices.mjs`. APK hanya memutar rekaman WAV dan tidak memerlukan mesin TTS di HP.

### Katalog jalur

Sumber ditinjau 23 Desember 2026. Tanggal peninjauan tidak menjamin jalur terbuka. Pengamatan titik sekitar dari OpenStreetMap hanya menunjukkan lokasi relatif. Urutan pos dari GPX dihitung terpisah sesuai jalur yang diimpor.

- [Balai TN Merbabu, Selo](https://tngunungmerbabu.org/jalur-selo/) dan [registrasi](https://tngunungmerbabu.org/f-a-q/).
- [Prau via Patak Banteng](https://visitjawatengah.jatengprov.go.id/id/artikel/pendakian-gunung-prau-pesona-golden-sunrise-terbaik) dan [Lawu via Cemoro Sewu](https://lifestyle.bisnis.com/read/20221220/361/1610223/jalur-pendakian-gunung-lawu-untuk-pemula-via-cemoro-sewu-7-km-dari-basecamp).
- [Peta Gede dan Pangrango](https://gedepangrango.org/booking.gedepangrango.org/asset-booking/peta-pendakian-tnggp.pdf) dan [portal Semeru](https://bromotenggersemeru.org/form/home/).
- [Jurnal Geodesi Undip, Ciremai](https://download.garuda.kemdikbud.go.id/article.php?article=1413154&title=Pembuatan+Peta+Jalur+Pendakian+Gunung+Ciremai&val=4685#page=8). Perkiraan panjang segmen diambil dari tabel penelitian 2014.
- [SOP BBTNKS](https://tnkerinciseblat.ksdae.kehutanan.go.id/wp-content/uploads/2026/10/SOP-Pendakian-Lingkup-BBTNKS.pdf) dan [catatan jalur Kersik Tuo](https://superlive.id/superadventure/artikel/place-gears/menilik-jalur-pendakian-gunung-kerinci-via-kersik-tuo).
- [Uraian lintasan Sembalun oleh TNGR](https://www.rinjaninationalpark.id/detail/peserta-dari-34-negara-berpartisiapi-dalam-event-rinjani-100-ultra) dan [informasi kontak](https://www.rinjaninationalpark.id/ebook/da63c8f0-9b3e-11ef-bd87-c7b86a801e1a/download#page=9).
