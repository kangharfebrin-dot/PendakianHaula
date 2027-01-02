# Haula 4.3.0

Aplikasi pendakian pribadi berbahasa Indonesia untuk Android 9 ke atas. Satu APK memuat peta vektor Indonesia, katalog gunung, lokasi pendakian, model elevasi, panduan perlengkapan dan suara. Tidak memerlukan akun, izin internet atau unduhan wilayah. Data pribadi disimpan di perangkat.

[Catatan 4.3.0](docs/tracking/haula-4.3.0.md) · [105 penyempurnaan](docs/tracking/status-4.3.0.md) · [Panduan](PANDUAN.md) · [Verifikasi](VERIFIKASI.md) · [Riset dan lisensi](docs/tracking/riset-4.3.0.md)

Direktori lokal `out/` berisi APK bertanda tangan (`Haula.apk`), checksum (`Haula.apk.sha256`) dan laporan pengujian dengan galeri simulasi (`pratinjau-4.3.0/index.html`). Git mengecualikan direktori ini. Data riwayat dan lokasi pribadi tidak termasuk dalam galeri.

## Haula 4.3.0 • Peta, GPS dan jelajah

- **Peta** mempertahankan penanda saat kamera digeser. Gunakan **Lokasi saya** untuk kembali. Detail lokal dipersiapkan mengikuti arah gerakan dan koridor GPX. Saat berganti skala, Haula menggunakan kembali gambar yang sesuai sambil menyiapkan sumber detail. Label ketinggian tetap tegak.
- **GPS** membedakan pergerakan kecil, posisi yang belum stabil dan dugaan lonjakan. Periksa diagram satelit serta riwayat 60 detik di diagnostik. Aktifkan sketsa langkah bila sensor mendukung. Perkiraan ini tidak masuk rekaman.
- **Jelajah Bumi** menyediakan orbit miring, tur hingga delapan gunung dan penyimpanan hingga 40 sudut pandang di perangkat. Pencahayaan, relief, ukuran gambar dan penyaringan menyesuaikan cakupan serta kemampuan perangkat.
- **Tur GPX** berawal pada 0,5×. Geser peta untuk melepas kamera sambil melanjutkan tur. Gunakan angka kecepatan untuk mundur 10 atau 30 detik, menyimpan titik favorit atau mengulang antara A dan B. Mode adaptif dapat melambat di tikungan dan simpang. Mode Asli mengikuti waktu GPX. Pindah melalui kontrol tur di peta, globe dan medan untuk melanjutkan dari posisi sebelumnya. Jika tur dijeda, status jeda tetap berlaku.
- **Medan 3D** menggunakan data elevasi lokal, sepuluh kamera, pencahayaan permukaan dan detail yang mengikuti jarak ke kamera. Tahan permukaan untuk melihat tinggi dan arah turun. Bandingkan lapisan atau telusuri penampang melintang. Ketajaman sumber tetap dibatasi data geografis.
- **Riwayat** menampilkan grafik laju yang lebih stabil sekaligus mempertahankan pilihan antartitik. Bedakan selang bacaan mentah dari titik yang disimpan pada **Analisis rekaman → GPS**. Pilih **Bandingkan dengan setapak peta** untuk memeriksa selisih tanpa menyunting rekaman.
- **Saya → Pengaturan → Peta dan grafis** mengatur kontrol, gestur, ketajaman, kontras luar ruang, pemantauan kelancaran dan profil kinerja lokal. Pilihan ini tidak mengubah pengaturan sistem.

Versi sebelumnya terdokumentasi pada [catatan 4.2.0](docs/tracking/haula-4.2.0.md) dan [82 butir 4.2.0](docs/tracking/status-4.2.0.md).

## Haula 4.1.0 • Peta dan persiapan

[Buka panduan globe dan 53 area citra](docs/tracking/haula-4.1.0.md) · [Katalog 128 pintasan](docs/tracking/katalog.html)

- Pilih **Jelajahi Bumi** dari beranda atau ikon globe dari peta. Ketuk **Merbabu** lalu **Peta 2D** atau **Medan 3D**. Nama sumber dan tahun membantu membedakan citra lama dari pengamatan lapangan.
- Buka **Detail jalur → Jalur di Bumi → Tur GPX**. Geser globe saat diputar untuk melihat sekitar. Ketuk bidik untuk mengikuti kembali. Pilih **Rute** untuk melihat keseluruhan GPX. Ikon informasi di kartu jalur menampilkan panjang yang berada dalam cakupan citra rinci.
- Di **Cari fitur**, gunakan E01–E06 untuk peta dan tur, E07 untuk memeriksa persiapan. Ketuk bintang untuk menyematkan alat di beranda. Mengetuk ulang bintang melepas pintasan tanpa menghapus data.
- Di **Rekam → Statistik**, buka **Pantau kualitas GPS** untuk meninjau tren galat, jumlah bacaan untuk panduan dan jeda panjang. Nilai ini berasal dari perangkat dan tidak membuktikan posisi sebenarnya.

## Perubahan terdahulu pada 4.0.0

- **Navigasi** menampilkan simpang, pemeriksaan GPX dan pilihan mengikuti setapak saat menyimpan sketsa. Pengguna dapat beralih ke GPX jalur keluar tanpa mengubah rencana utama atau membuat rekaman baru.
- **Medan** mendukung dua tampilan dengan indikator yang sama, kamera terbang, sudut mata, kontur, potongan melintang, simulasi cahaya dan perkiraan penghalang arah puncak.
- **Rekaman** memisahkan posisi terkini, titik andal dan titik sesuai jalur. Ada pengingat lokal, latihan, QR dengan pilihan isi dan salinan darurat. Aplikasi tidak mengirim pesan atau lokasi otomatis.
- **Persiapan dan riwayat** menghubungkan alat, regu, stok, berat sisa, jurnal, waktu tiap ruas dan peta frekuensi. Grafik perbandingan memanfaatkan kembali garis yang sama saat beralih antara jarak dan persentase. **Cari fitur** memuat 121 pintasan, termasuk 48 pintasan lama dan 73 kode pengembangan yang dapat membuka alat bersama.

## Perubahan terdahulu pada 3.5.0

- **Cari fitur** membuka 48 pintasan dari Beranda dan Saya. Tab aktif memiliki warna dan penanda pilihan.
- **Peta dan medan** menambahkan kerapatan sumber, koridor terpilih sekitar 53 puncak, batas sel Plus Code, pemutaran GPX 3D dengan kamera bebas serta adaptasi saat bergerak.
- **Perjalanan** mendukung pembagian hari, jarak antarpenanda air, kartu untuk kontak, pengingat kunjungan ulang dan format dasbor per mode.
- **Diagnostik dan riwayat** menambahkan uji diam 60 detik, pengukuran bingkai, kondisi sinyal dan daya, dua penanda pemutaran, pembagian jarak sepatu dan zona privasi tambahan.

## Fitur 3.4.0 yang tetap tersedia

- **Pemutaran dan riwayat** mengikuti indikator sejak awal. Panah menunjukkan arah di dalam segmen yang sama. Geser atau putar peta untuk melihat sekitar selama simulasi. Tekan **Ikuti** untuk kembali.
- **Peta** menggunakan ulang gambar dasar yang sudah tersedia ketika berganti skala atau halaman. Pembaruan titik GPS, lingkaran akurasi dan indikator putar dipisahkan dari gambar dasar. Tekan tombol informasi untuk melihat sumber.
- **Bentang 3D** menampilkan perspektif berdasarkan elevasi wilayah. Lihat setapak, aliran air, puncak dan penanda yang tersedia. Skala tinggi awal 1×. **Ikhtisar** mempertahankan tampilan potongan medan.
- **GPS** membedakan posisi terakhir dari posisi baru. Kamera mengabaikan gerakan kecil sesuai ketidakpastian posisi dan skala peta. Penyaringan perekam 4.3.0 berlaku untuk perjalanan baru. Riwayat yang sudah ada tetap utuh.

## Alat pendakian

- **Detail jalur** memberi jarak pada ikon katalog saat peta diperkecil. Warna profil membedakan turunan, landai, tanjakan dan terjal. Tur memakai 0,5× sebagai kecepatan awal. Pilih 0,1× atau 0,25× untuk mengamati belokan. Pembaruan kamera sentuh digabung menurut bingkai layar.
- **Medan 3D** menampilkan elevasi atau sudut lereng dengan garis GPX kontras. Setelah gerakan berhenti, gambar dapat mencapai 3.072 piksel pada sisi panjang ketika diperbesar di perangkat yang memadai.
- **GPX** mendukung perbandingan tiga profil dengan pilihan rentang, pembagian otomatis, sketsa yang bisa diedit, pemeriksaan akses dan aliran air, deteksi duplikat, gabung jalur dan ekspor tersamar.
- **Perjalanan** dilengkapi diagnostik GPS, titik rata-rata, kelompok penanda, statistik yang dapat disusun, simulasi waktu balik, ringkasan berkala, analisis kunjungan, sesi lintas hari, perbandingan dua rekaman dan kilometer sepatu.

[Katalog fitur](RENCANA-FITUR.md) mencakup 33 entri tersedia, termasuk fitur terdahulu, dan dua yang masih memerlukan verifikasi perangkat. Baca [panduan](PANDUAN.md) dan [batasan data](SUMBER.md).

**382 dari 382 pengujian komputer lulus dalam 56 kelompok.** Seluruh 302 pengujian 4.2.0 lulus kembali, ditambah 80 pengujian baru. Tidak ada pengujian yang dilewati. Android Lint melaporkan 0 kesalahan dan 24 peringatan. Belum ada pemasangan atau uji fisik 4.3.0 pada Motorola. Keakuratan GPS di vegetasi rapat, jalur pulang yang bertumpuk, kemampuan sensor, kinerja GPU, waktu bingkai layar, suhu, daya dan pemulihan ketika layar terkunci tetap perlu diuji pada perangkat. Riwayat lama tidak diubah. Peningkatan versi pada HP yang berisi riwayat pribadi belum divalidasi.

## Meninjau lintasan

Buka **Peta → Koleksi → Detail jalur**. Geser peta tanpa ikut menggulir halaman. Ketuk garis GPX atau telusuri grafik untuk memeriksa suatu titik. Pilih **Jelajahi jalur** untuk melihat profil, ruas, tanjakan, pos, dan perkiraan waktu. Di layar mendatar peta dan rincian berdampingan. Ikon bidik di kiri memeriksa titik di luar garis GPX.

- **Ruas** dapat dipilih per 500 m, 1 km, 5 km, segmen GPX, atau dua titik pilihan sendiri. Simpan potongan sebagai jalur baru tanpa menimpa sumber.
- **Pos** menggabungkan daftar GPX, lokasi dari peta offline, penanda pribadi dan perubahan arah garis. Patok di peta menunjukkan jarak dari awal. Panah mengikuti urutan titik. Tetap periksa medan dan akses.
- **Waktu** menghitung simulasi dengan laju, waktu naik dan jeda yang dipilih. Bandingkan jam tiba dan terbenam. Buka draf rencana sebelum menyimpan.
- **Alat lapangan** memuat arah, proyeksi koordinat, puncak sekitar, waktu cahaya, klinometer dan barometer. Dukungan sensor bergantung pada HP.
- **Rekam → Elevasi** memperlihatkan sisa jarak dan ketinggian per segmen ketika posisi cocok. **Jelajahi rekaman** meninjau ulang jejak GPS yang diterima dari laporan.

## Satu APK di bawah 100 MB

Satu APK bertanda tangan berukuran **99.681.807 byte** atau **99,681807 MB** desimal. Ukuran 4.2.0 adalah 99.718.671 byte. Selisih −36.864 byte. Tersisa **318.193 byte** sebelum batas 100 MB desimal. Paket id.haula.trail mempertahankan sertifikat dan daftar izin 4.2.0. Manifest tidak mencantumkan android.permission.INTERNET. Peta, elevasi, koridor dan atlas berada di dalam APK.

Pembaca peta membuka blok 128 KiB sesuai kebutuhan dan tetap bisa membaca format lama 64 KiB. Cache isi peta menampung hingga 24 blok baru atau 48 blok lama, sekitar 3 MiB. Cache gambar Mapsforge terpisah. Setelah dekompresi, seluruh 93.786.558 byte peta identik dengan 3.1.0. Berkas medan dasar juga identik. Lapisan koridor baru dimuat sesuai kebutuhan. APK tidak menyalin seluruh peta saat dibuka.

Peta memakai latar nasional hingga zoom 11 dan lapisan jalur serta titik lokasi asli mulai zoom 12. Sebagian jalan umum dan bangunan tidak terlihat. Di luar wilayah perlindungan jalur, puncak dan titik pendukung, sebagian nilai elevasi dihitung dari sampel sekitarnya. Baca [cakupan dan batas data](SUMBER.md). Android membutuhkan ruang tambahan untuk instalasi dan data pribadi.

## Pengembangan

Proyek Kotlin menggunakan Compose, Room, Mapsforge dan LocationManager. Buka folder ini di Android Studio. Perintah berikut menggunakan PowerShell 7, JDK 21, Android SDK 36, Build Tools 36.0.0 dan Node.js 24.20.0. Contoh ini memakai lingkungan yang sudah siap, semua aset lokal, cache Gradle, JDK, SDK, Node dan citra Robolectric API 34 yang telah tersedia.

```powershell
# Build dan uji di komputer dengan dependensi yang telah tersedia
# Simpan salinan APK lama sebelum penandatanganan, bila perlu
# Gunakan satu salinan terpisah 4.2.0 sebagai acuan perbandingan.
.\gradlew.bat --offline -PhostUi=true -PfullMapTest=true '-PscreenOutput=out/pratinjau-4.3.0' testDebugUnitTest lintDebug assembleRelease assembleDebugAndroidTest
node scripts/verify-trails.mjs
node scripts/verify-earth.mjs
.\scripts\Release.ps1 -SkipBuild
.\scripts\Compare-Release.ps1 -Previous .local/43/Haula-4.2.0.apk -MeasureMap
node scripts/report-43.mjs
```

- Pengukuran opsional ukuran ikhtisar memakai pembanding yang dibuat dari sumber rilis sama. Setelah APK ditandatangani gunakan `./scripts/Measure-Catalog.ps1 -Overview -Gradle (Resolve-Path ./gradlew.bat).Path -Run cek43` dengan distribusi Gradle yang sudah tersedia. Salinan hanya masuk `.local/catalog-cek43`. Gunakan nama baru saat mengulangi build atau tambahkan `-CompareOnly` untuk hasil yang sudah ada.
- Jika aset atau cache belum tersedia, penyiapan awal di komputer pengembang dapat memerlukan koneksi. `scripts/Prepare.ps1` merupakan tahap terpisah dari pengujian offline. Skrip memverifikasi versi peta terhadap `scripts/indonesia.sha256`. Jika penerbit mengganti berkas, gunakan salinan yang cocok atau tinjau perubahan sumber, ukuran, hash dan lisensi terlebih dahulu.
- Untuk membuat ulang aset tanpa internet dari peta asli, model `mapdata/terrain-v1.bin`, `peaks.tsv` dan `spots.tsv` serta `scripts/detail.tsv` dan 35 arsip lokal `mapdata/skadi/` sesuai `scripts/skadi.sha256`, jalankan `.\scripts\Build-Trails.ps1`. Skrip menyiapkan arsip peta HMP1 dan indeks perlindungan jalur, membandingkan peta dengan sumber, mengompresi kembali blok melalui SDK 36.0.0 tanpa mengubah aliran peta, menyiapkan lapisan HDC1, lalu membuat data HDE3 dan menyimpan ulang medan tanpa kehilangan data sebagai HDE4. Hanya aset yang sesuai dengan [hash rilis](scripts/trail.sha256) yang disalin. Kompresi diuji dengan Node 24.20.0. Versi kompresor lain dapat mengubah hasil. Untuk membandingkan dengan v2.1, siapkan `mapdata/haula-national.map` melalui `node scripts/compact-map.mjs`, lalu jalankan `node scripts/verify-trails.mjs --compare-v2`.
- Opsi `-MeasureMap` menjalankan [penguji lokal](scripts/BenchMap.java) dengan JDK 21, kelas dari `assembleRelease` dan Kotlin 2.2.21 dari cache Gradle. Opsi ini memeriksa semua byte peta, lalu mengukur dua pola baca di RAM. Tanpa opsi ini kedua APK tetap diperiksa.
- Untuk memeriksa langsung kecocokan peta lama dengan versi baru, jalankan `node scripts/compare-trails.mjs <jalur-ke-indonesia.map-kode-12>` menggunakan aset dari APK lama. Dengan kode 12, pengujian ini memeriksa hash dan kesamaan setiap byte peta setelah dekompresi. Masukan kode 7 juga didukung untuk memeriksa latar, rekaman titik, urutan dan geometri per tingkat zoom sejak 3.0.0.
- Peta debug standar hanya berisi tingkat 0–11 untuk mempercepat pengujian. Gunakan **rilis** saat mendaki. APK rilis membaca peta dan medan langsung dari aset tanpa mengekstrak peta nasional kedua.
- `scripts/Release.ps1` membuat kunci penandatanganan lokal pada build pertama jika belum ada APK. Untuk pembaruan, skrip mempertahankan APK sebelumnya jika kunci tidak tersedia atau sertifikat berubah. Skrip menandatangani APK, memeriksa tanda tangan, penyelarasan dan izin, lalu membuat SHA-256. Simpan **kedua berkas di `.local/keys` secara privat** untuk pembaruan APK. Jangan membagikan kunci atau kata sandinya.
- Pengujian UI di komputer menggunakan data sintetis. Opsi `-PhostUi=true` memakai Robolectric dengan API 34 dan `-PfullMapTest=true` memakai peta nasional. Sertakan `'-PscreenOutput=out/pratinjau-4.3.0'` untuk menyimpan pratinjau. Direktori `androidTest` berisi pengujian perangkat yang terpisah. Menjalankan `assembleDebugAndroidTest` hanya membuat berkas uji.
- [GPX dua segmen](app/src/test/resources/Simulasi-Penjelajah.gpx) sesuai dengan galeri. [Simulasi.gpx](examples/Simulasi.gpx) menyediakan contoh impor sederhana. Keduanya berisi data buatan. Jangan mengikuti kedua jalur ini di lapangan.

## Struktur

- `app/src/main/java/id/haula/trail` memuat kode, antarmuka dan mesin pelacakan.
- `app/src/main/assets` memuat indeks, medan, ikhtisar dan lisensi. `app/src/compact/assets` memuat arsip peta nasional untuk rilis. Berkas lama di `app/src/release/assets` tidak dimasukkan ke APK.
- `app/schemas` menyimpan skema Room. Pengujian ada di `app/src/test`, `app/src/hostUi`, `app/src/fullMapTest` dan `app/src/androidTest`.
- `mapdata` adalah cache peta untuk pembangunan ulang. `out` memuat hasil rilis.
