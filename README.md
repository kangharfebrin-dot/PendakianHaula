# Haula 3.4.0

Aplikasi pendakian pribadi berbahasa Indonesia untuk Android 9 ke atas. Satu APK memuat peta vektor Indonesia, katalog gunung, lokasi pendakian, model elevasi, panduan perlengkapan dan suara. Tidak memerlukan akun, izin internet atau unduhan wilayah. Data pribadi disimpan di perangkat.

[Perubahan per fitur](docs/tracking/peta-gps-3.4.0.md) · [Hasil uji](VERIFIKASI.md)

Folder lokal `out/` menyimpan APK bertanda tangan (`Haula.apk`), checksum (`Haula.apk.sha256`) dan galeri 54 gambar uji (`pratinjau-3.4.0/index.html`). Git mengecualikan folder ini dari repositori.

## Perubahan sejak 3.3.0

- **Pemutaran dan riwayat** mengikuti indikator sejak awal. Panah menunjukkan arah di dalam segmen yang sama. Geser atau putar peta untuk melihat sekitar selama simulasi. Tekan **Ikuti** untuk kembali.
- **Peta** menggunakan ulang gambar dasar yang sudah tersedia ketika berganti skala atau halaman. Pembaruan titik GPS, lingkaran akurasi dan indikator putar dipisahkan dari gambar dasar. Tekan tombol informasi untuk melihat sumber.
- **Bentang 3D** menampilkan perspektif berdasarkan elevasi wilayah. Lihat setapak, aliran air, puncak dan penanda yang tersedia. Skala tinggi awal 1×. **Ikhtisar** mempertahankan tampilan potongan medan.
- **GPS** membedakan posisi terakhir dari posisi baru. Kamera mengabaikan gerakan kecil sesuai ketidakpastian posisi dan skala peta. Perekam mempertahankan data dan penyaringan yang ada.

## Alat pendakian

- **Detail jalur** memberi jarak pada ikon katalog saat peta diperkecil. Warna profil membedakan turunan, landai, tanjakan dan terjal. Kecepatan pemutaran mulai 0,25×. Pembaruan kamera sentuh digabung menurut bingkai layar.
- **Medan 3D** menampilkan elevasi atau sudut lereng dengan garis GPX kontras. Setelah gerakan berhenti, gambar dapat mencapai 2.560 piksel pada sisi panjang ketika diperbesar di perangkat yang memadai.
- **GPX** mendukung perbandingan tiga profil dengan pilihan rentang, pembagian otomatis, sketsa yang bisa diedit, pemeriksaan akses dan aliran air, deteksi duplikat, gabung jalur dan ekspor tersamar.
- **Perjalanan** dilengkapi diagnostik GPS, titik rata-rata, kelompok penanda, statistik yang dapat disusun, simulasi waktu balik, ringkasan berkala, analisis kunjungan, sesi lintas hari, perbandingan dua rekaman dan kilometer sepatu.

[Katalog fitur](RENCANA-FITUR.md) mencakup 33 entri tersedia, termasuk fitur terdahulu, dan dua yang masih memerlukan verifikasi perangkat. Baca [panduan](PANDUAN.md) dan [batasan data](SUMBER.md).

**163 dari 163 uji komputer lulus**, tanpa uji yang dilewati. Android Lint mencatat 0 kesalahan dan 31 peringatan. Pengujian antarmuka memakai data simulasi dan peta Indonesia di komputer. Pembaruan dari 3.3.0 ke 3.4.0 berhasil dipasang di Motorola Edge 60 Fusion. Pengujian fitur di HP belum dilakukan. Kelancaran peta, ketepatan GPS di bawah vegetasi, perekaman saat layar terkunci dan konsumsi baterai masih perlu diukur.

## Meninjau lintasan

Buka **Peta → Koleksi → Detail jalur**. Geser peta tanpa ikut menggulir halaman. Ketuk garis GPX atau telusuri grafik untuk memeriksa suatu titik. Pilih **Jelajahi jalur** untuk melihat profil, ruas, tanjakan, pos, dan perkiraan waktu. Di layar mendatar peta dan rincian berdampingan. Ikon bidik di kiri memeriksa titik di luar garis GPX.

- **Ruas** dapat dipilih per 500 m, 1 km, 5 km, segmen GPX, atau dua titik pilihan sendiri. Simpan potongan sebagai jalur baru tanpa menimpa sumber.
- **Pos** menggabungkan daftar GPX, lokasi dari peta offline, penanda pribadi dan perubahan arah garis. Patok di peta menunjukkan jarak dari awal. Panah mengikuti urutan titik. Tetap periksa medan dan akses.
- **Waktu** menghitung simulasi dengan laju, waktu naik dan jeda yang dipilih. Bandingkan jam tiba dan terbenam. Buka draf rencana sebelum menyimpan.
- **Alat lapangan** memuat arah, proyeksi koordinat, puncak sekitar, waktu cahaya, klinometer dan barometer. Dukungan sensor bergantung pada HP.
- **Rekam → Elevasi** memperlihatkan sisa jarak dan ketinggian per segmen ketika posisi cocok. **Jelajahi rekaman** meninjau ulang jejak GPS yang diterima dari laporan.

## Satu APK di bawah 100 MB

**97,191 MB** (97.191.311 byte). Turun 98.304 byte (0,101%) dari 3.3.0 kode 11. Paket, sertifikat, izin, peta nasional, medan dan audio tetap. Kompresi ZIP menggunakan zipalign dari Android SDK. Setiap isi berkas dibandingkan sebelum penandatanganan.

Pembaca peta membuka blok 128 KiB sesuai kebutuhan dan tetap bisa membaca format lama 64 KiB. Cache isi peta menampung hingga 24 blok baru atau 48 blok lama, sekitar 3 MiB. Cache gambar Mapsforge terpisah. Setelah dekompresi, seluruh 93.786.558 byte peta identik dengan 3.1.0. Berkas medan juga identik. APK tidak menyalin seluruh peta saat dibuka.

Peta memakai latar nasional hingga zoom 11 dan lapisan jalur serta titik lokasi asli mulai zoom 12. Sebagian jalan umum dan bangunan tidak terlihat. Di luar wilayah perlindungan jalur, puncak dan titik pendukung, sebagian nilai elevasi dihitung dari sampel sekitarnya. Baca [cakupan dan batas data](SUMBER.md). Android membutuhkan ruang tambahan untuk instalasi dan data pribadi.

## Pengembangan

Proyek Kotlin menggunakan Compose, Room, Mapsforge dan LocationManager. Buka folder ini di Android Studio. Perintah berikut menggunakan PowerShell 7, JDK 21, Android SDK 36, Build Tools 36.0.0 dan Node.js 24.20.0. Contoh ini memakai lingkungan yang sudah siap, semua aset lokal, cache Gradle, JDK, SDK, Node dan citra Robolectric API 34 yang telah tersedia.

```powershell
# Build dan uji di komputer dengan dependensi yang telah tersedia
.\gradlew.bat --offline -PhostUi=true -PfullMapTest=true testDebugUnitTest lintDebug assembleRelease assembleDebugAndroidTest
node scripts/verify-trails.mjs
# Tandatangani APK hasil build yang baru lulus pengujian
.\scripts\Release.ps1 -SkipBuild
# Bandingkan dengan APK 3.3.0 kode 11 dan ukur pembacaan peta pada komputer
.\scripts\Compare-Release.ps1 -MeasureMap
```

- Jika aset atau cache belum tersedia, penyiapan awal di komputer pengembang dapat memerlukan koneksi. `scripts/Prepare.ps1` merupakan tahap terpisah dari pengujian offline. Skrip memverifikasi versi peta terhadap `scripts/indonesia.sha256`. Jika penerbit mengganti berkas, gunakan salinan yang cocok atau tinjau perubahan sumber, ukuran, hash dan lisensi terlebih dahulu.
- Untuk membuat ulang aset tanpa internet dari peta asli, model `mapdata/terrain-v1.bin`, `peaks.tsv` dan `spots.tsv` serta `scripts/detail.tsv`, jalankan `.\scripts\Build-Trails.ps1`. Skrip menyiapkan arsip peta HMP1 dan indeks perlindungan jalur, membandingkan peta dengan sumber, lalu membuat data HDE3 dan menyimpan ulang medan tanpa kehilangan data sebagai HDE4. Hanya aset yang sesuai dengan [hash rilis](scripts/trail.sha256) yang disalin. Kompresi diuji dengan Node 24.20.0. Versi kompresor lain dapat mengubah hasil. Untuk membandingkan dengan v2.1, siapkan `mapdata/haula-national.map` melalui `node scripts/compact-map.mjs`, lalu jalankan `node scripts/verify-trails.mjs --compare-v2`.
- Opsi `-MeasureMap` menjalankan [penguji lokal](scripts/BenchMap.java) dengan JDK 21, kelas dari `assembleRelease` dan Kotlin 2.2.21 dari cache Gradle. Opsi ini memeriksa semua byte peta, lalu mengukur dua pola baca di RAM. Tanpa opsi ini kedua APK tetap diperiksa.
- Untuk memeriksa langsung kecocokan peta lama dengan versi baru, jalankan `node scripts/compare-trails.mjs <jalur-ke-indonesia.map-kode-8>` menggunakan aset dari APK lama. Dengan kode 8, pengujian ini memeriksa hash dan kesamaan setiap byte peta setelah dekompresi. Masukan kode 7 juga didukung untuk memeriksa latar, rekaman titik, urutan dan geometri per tingkat zoom sejak 3.0.0.
- Peta debug standar hanya berisi tingkat 0–11 untuk mempercepat pengujian. Gunakan **rilis** saat mendaki. APK rilis membaca peta dan medan langsung dari aset tanpa mengekstrak peta nasional kedua.
- `scripts/Release.ps1` membuat kunci penandatanganan lokal pada build pertama jika belum ada APK. Untuk pembaruan, skrip mempertahankan APK sebelumnya jika kunci tidak tersedia atau sertifikat berubah. Skrip menandatangani APK, memeriksa tanda tangan, penyelarasan dan izin, lalu membuat SHA-256. Simpan **kedua berkas di `.local/keys` secara privat** untuk pembaruan APK. Jangan membagikan kunci atau kata sandinya.
- Pengujian UI di komputer menggunakan data sintetis. Opsi `-PhostUi=true` memakai Robolectric dengan API 34 dan `-PfullMapTest=true` memakai peta nasional. Sertakan `'-PscreenOutput=out/pratinjau-3.4.0'` untuk menyimpan pratinjau. Direktori `androidTest` berisi pengujian perangkat yang terpisah. Menjalankan `assembleDebugAndroidTest` hanya membuat berkas uji.
- [GPX dua segmen](app/src/test/resources/Simulasi-Penjelajah.gpx) sesuai dengan galeri. [Simulasi.gpx](examples/Simulasi.gpx) menyediakan contoh impor sederhana. Keduanya berisi data buatan. Jangan mengikuti kedua jalur ini di lapangan.

## Struktur

- `app/src/main/java/id/haula/trail` memuat kode, antarmuka dan mesin pelacakan.
- `app/src/main/assets` memuat indeks, medan, ikhtisar dan lisensi. `app/src/compact/assets` memuat arsip peta nasional untuk rilis. Berkas lama di `app/src/release/assets` tidak dimasukkan ke APK.
- `app/schemas` menyimpan skema Room. Pengujian ada di `app/src/test`, `app/src/hostUi`, `app/src/fullMapTest` dan `app/src/androidTest`.
- `mapdata` adalah cache peta untuk pembangunan ulang. `out` memuat hasil rilis.
