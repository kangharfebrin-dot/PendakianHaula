# Haula 4.0.0 • dari mengecek jalur sampai pulang

[Beranda proyek](../../README.md) · [Panduan](../../PANDUAN.md) · [Pengujian dan ukuran](../../VERIFIKASI.md) · [Referensi dan lisensi](RISET.md)

Buka **Cari fitur** di Beranda atau Saya. Cari kata biasa seperti *simpang*, *berat*, *kering*, *kamera* atau masukkan kode lengkap, misalnya **H07**. Pilih jalur, rencana, barang, atau rekaman jika diminta. Alat terkait dikelompokkan pada layar yang sama agar peta tetap lega.

Kode H01–H66 dan S01–S07 memetakan 66 sasaran pengembangan dan 7 tambahan. Sebagian menyempurnakan alat versi 3.5.0. Sebagian bekerja otomatis saat memenuhi syarat. Semua tersedia di satu APK tanpa unduhan tambahan. Kode lama P, B, F dan N tetap berlaku. Jumlah entri pencarian mencakup pintasan ke fungsi yang saling berkaitan.

## Alur yang disarankan

1. Buka **Koleksi jalur**. Impor GPX bila diperlukan atau gambar sendiri. Periksa **Kondisi GPX & simpang** sebelum meninjau profil. Simpan sketsa sebagai jalur baru. Jika jalur tidak terhubung, jangan menganggap garis lurus sebagai jalan yang dapat dilalui.
2. Tekan **Medan 3D**. Ikon bagi layar menyatukan peta datar dan medan. Pilih **Terbang** atau **Sudut mata**, lalu putar. Geser kamera dengan bebas dan gunakan tombol bidik untuk mengikuti lagi. Geser pengatur jarak untuk berhenti di lokasi yang dipilih. Menu kecepatan menyediakan pengulangan. Untuk mengecek arah cahaya, aktifkan **Matahari & bayangan** dan pilih tanggal serta zona waktu.
3. Tambahkan GPX cadangan di rencana sebagai **Jalur keluar cadangan**. Tinjau bersama jalur utama. Di **Titik saya**, beri jenis *Sumber air* atau jenis penanda lain, isi hasil pengamatan, lalu tekan **Tambahkan ke catatan** dan **Simpan titik**.
4. Lengkapi peralatan. Di **Logistik & menu**, isi **Bekal per hari** dan periksa perubahan sebelum menyesuaikan checklist. Gunakan **Simulasi tas** untuk melihat alternatif, posisi barang atau pembagian regu. Pilihan milik teman masih perlu dikonfirmasi. **Tinjau kebutuhan** memuat pengingat dari jurnal dan benturan pilihan antarperjalanan.
5. Periksa **Kartu untuk kontak**, tentukan jam dan zona waktu, lalu tekan **Ingatkan di HP**. Pengingat bersifat lokal. Pengguna sendiri perlu menyampaikan rencana dan memberi kabar. Buka **Pemeriksaan akhir** di rencana atau sebelum mulai merekam.
6. Di **Rekam → Statistik**, buka **Pantau kualitas GPS**. Indikator andal terakhir punya waktu sendiri. Bila ragu dengan lokasi, periksa **Mode tersesat**. Pengalihan GPX mengubah panduan tanpa mengganti jalur utama pada laporan. **Rekan virtual** membandingkan riwayat pribadi pada GPX yang sama. **Sisa bekal** mencatat jumlah yang sudah dipakai.
7. Sesudah selesai, buka **Periksa rekaman** dan **Jurnal**. Jika perlu simpan salinan jejak terakhir sebagai jalur terpisah sebelum merekam perjalanan baru. Catat barang yang terlupa atau bermasalah. Pengurangan stok harus dikonfirmasi. Tinjau pola perjalanan di **Saya → Statistik**.

## Cara membaca data

- **Simpang dan sketsa.** Grafik jalan lokal memakai titik bersama pada geometri peta yang tersedia. Ruas dengan penanda akses terbatas, jembatan, terowongan, dan kondisi ambigu dikecualikan. Data yang hilang pada sumber tetap tidak diketahui. Pembacaan dibatasi 240 ubin, 36.000 sisi dan 5 km antarjangkar. Sketsa otomatis perlu 2–24 jangkar dalam 18 m dari jalur, koneksi lengkap, dan hasil hingga 12.000 titik. Jalur asli tetap bisa ditinjau di luar batas tersebut. Keterangan cakupan sebagian berlaku untuk analisis simpang.
- **Navigasi.** Usia dan ketelitian posisi dipisahkan. Setelah sinyal buruk, panduan menunggu dua bacaan konsisten. Status stabil memerlukan ketelitian terakhir hingga 12 m dan empat satelit terpakai bila jumlah satelit terbaca. Sensor gerak hanya membantu menilai kemungkinan pergeseran. Tidak ada posisi rekaan ketika sinyal hilang. Peta area lemah memerlukan dua kunjungan dengan bacaan buruk. Area tanpa koordinat tidak dapat diberi lokasi. Akurasi di hutan atau dalam bangunan tetap bergantung pada penerima HP dan lingkungan.
- **Medan.** Resolusi sumber peta dan elevasi sama dengan 3.5.0. Kamera setinggi 1,7 m mengikuti interpolasi permukaan. Detail jauh dan saat bergerak disesuaikan agar beban gambar lebih ringan. Saat dijeda, gambar dirender lebih tajam. Bayangan lereng dan garis pandang hanya menghitung sampel medan. Pepohonan, bangunan dan cuaca tidak dimodelkan. Pemandangan bukan foto lapangan. Analisis garis pandang dibatasi 100 km, perkiraan halangan matahari di titik pilihan hingga 15 km.
- **Air dan akses.** Pengamatan bertanggal adalah catatan pengguna. Titik air dalam radius 15 m diperlakukan sebagai calon duplikat dan pengamatan terbaru diutamakan. Titik kering atau tertutup terakhir dikecualikan dari perhitungan jarak antarpenanda dalam jarak 50 m dari jalur. Periksa akses, kondisi aktual dan mutu air secara terpisah.
- **Daya dan waktu.** Proyeksi daya perlu sedikitnya 250 m, 10 menit aktif dan penurunan 2 poin baterai. Pengisian daya, lintasan ganda atau posisi meragukan menahan proyeksi. Waktu rencana mengukur menit aktif, termasuk istirahat saat perekam tetap aktif. Selisih tidak memasukkan jeda yang menghentikan penghitung aktif. Pengingat saat diam, pemberian kabar dan getaran bergantung pada izin dan perilaku Android.
- **Perbandingan pribadi.** Hingga 24 perjalanan lokal dipakai. Pengamatan laju memerlukan ruas berurutan 100 m dengan waktu dan elevasi. Setiap perjalanan menyumbang satu median per kelompok lereng. Rentang tiap 500 m menggabungkan bagian yang lebih pendek pada segmen GPX yang sama. Dibutuhkan dua perjalanan pada tiap jenis medan. Jika ada dua perjalanan dengan beban dalam 2,5 kg dari masukan, keduanya diprioritaskan. Durasi mengabaikan jeda tambahan dan ketidakpastian cuaca. Peta frekuensi memakai paling banyak 16.000 petak sekitar 55 m. Rekaman yang lama diam di satu petak tidak dihitung berkali-kali.
- **Perlengkapan.** Berat sisa berkurang sebanding dengan jumlah yang dicatat untuk barang habis pakai. Berat kemasan yang tetap dapat menimbulkan selisih. Tidak ada angka konsumsi wajib. Hari dan jumlah dimasukkan pengguna. Pemeriksaan stok memperhitungkan pilihan yang disimpan, kepemilikan, tanggal dan barang yang habis setelah dipakai. Periksa kembali berat yang belum diisi dan kecocokan barang sebelum menerima alternatif.
- **Privasi dan pemulihan.** Pengingat lokal, latihan dan QR tidak menghubungi tim penyelamat. QR berupa teks terbuka hingga 133 byte, dengan pilihan data pribadi awalnya mati. Salinan darurat disimpan di ruang privat aplikasi, di luar berkas utama. Maksimal 256 titik terakhir yang diterima disimpan berkala sekitar 15 detik serta saat ada batas segmen, jeda atau selesai. Beberapa titik terakhir bisa belum tersalin saat HP mati. Salinan bisa diganti perjalanan berikutnya. Buat cadangan lengkap sebelum memindahkan atau menghapus aplikasi.

## Daftar 73 sasaran

### Peta dan petunjuk arah

| Kode | Fitur | Buka dari | Pemakaian |
| --- | --- | --- | --- |
| H01 | Simpang di sepanjang jalur | Detail jalur | Kondisi GPX & simpang menampilkan pratinjau cabang dari peta. |
| H02 | Zoom otomatis di simpang dan pos | Saya → Mode lapangan | Atur skala mendekati titik berikutnya saat mengikuti GPS. |
| H03 | Lihat jauh ke depan | Saya → Mode lapangan | Sisakan ruang layar ke arah GPX sambil berjalan. |
| H04 | Getaran navigasi | Saya → Mode lapangan | Bedakan pola untuk pos, simpang dan penyimpangan. |
| H05 | Ikuti setapak peta | Koleksi jalur → Gambar | Buat sketsa 2–24 titik dan pilih setapak saat menyimpan. |
| H06 | Pemeriksaan GPX | Detail jalur | Tinjau waktu, celah, lompatan dan elevasi sebelum berangkat. |
| H07 | Peta 2D dan medan 3D bersama | Detail jalur → Medan 3D | Satu indikator dan satu kendali waktu pada dua tampilan. |
| H08 | Fokus setapak | Saya → Mode lapangan | Utamakan garis jalur dan kontur tanpa menghapus lapisan lain. |
| H09 | Kembali ke tampilan peta sebelumnya | Peta | Buka Alat cepat dan pilih Tampilan sebelumnya. |
| H10 | Petunjuk simpang saat berjalan | Saya → Mode lapangan | Aktifkan pratinjau sebelum mengikuti GPX. |

Bagian aplikasi terkait meliputi [FootNetwork](../../app/src/main/java/id/haula/trail/FootNetwork.kt) · [RouteAudit](../../app/src/main/java/id/haula/trail/RouteAudit.kt) · [JunctionPanel](../../app/src/main/java/id/haula/trail/JunctionPanel.kt) · [MeasureScreen](../../app/src/main/java/id/haula/trail/MeasureScreen.kt) · [FieldOptions](../../app/src/main/java/id/haula/trail/FieldOptions.kt) · [MapEngine](../../app/src/main/java/id/haula/trail/MapEngine.kt) · [MapPlane](../../app/src/main/java/id/haula/trail/MapPlane.kt) · [FieldControls](../../app/src/main/java/id/haula/trail/FieldControls.kt) · [TrackService](../../app/src/main/java/id/haula/trail/TrackService.kt).

Skenario pengujian ada di [NavigationFourTest](../../app/src/test/java/id/haula/trail/NavigationFourTest.kt) · [MapDetailsTest](../../app/src/hostUi/java/id/haula/trail/MapDetailsTest.kt) · [RecordingTest](../../app/src/hostUi/java/id/haula/trail/RecordingTest.kt).

### Penerimaan GPS

| Kode | Fitur | Buka dari | Pemakaian |
| --- | --- | --- | --- |
| H11 | Keandalan GPS berjalan | Rekam | Statistik memperlihatkan usia dan konsistensi posisi. |
| H12 | Grafik penerimaan terbaru | Rekam | Pantau perubahan ketelitian GPS dan jumlah satelit terpakai. |
| H13 | Gerak dan orientasi HP | Saya → Mode lapangan | Pakai sensor yang tersedia sebagai petunjuk gerakan. |
| H14 | Pergeseran GPS saat diam | Rekam | Tinjau peringatan posisi yang bergeser saat tidak bergerak. |
| H15 | Pemulihan setelah kehilangan GPS | Rekam | Lihat status pemeriksaan ulang saat bacaan kembali. |
| H16 | Posisi andal terakhir | Rekam | Buka lokasi dan waktu bacaan terakhir yang stabil. |
| H17 | Zona penerimaan lemah | Rekam | Tinjau petak dengan sinyal buruk berulang pada riwayat jalur. |
| H18 | Dua kemungkinan lintasan | Rekam | Periksa posisi saat jalur pergi dan kembali sangat berdekatan. |

Bagian aplikasi terkait meliputi [FixInsight](../../app/src/main/java/id/haula/trail/FixInsight.kt) · [GpsInsightPanel](../../app/src/main/java/id/haula/trail/GpsInsightPanel.kt) · [TrackService](../../app/src/main/java/id/haula/trail/TrackService.kt) · [MapUI](../../app/src/main/java/id/haula/trail/MapUI.kt) · [Tracking](../../app/src/main/java/id/haula/trail/Tracking.kt).

Skenario pengujian ada di [NavigationFourTest](../../app/src/test/java/id/haula/trail/NavigationFourTest.kt) · [RecordingTest](../../app/src/hostUi/java/id/haula/trail/RecordingTest.kt).

### Bentang dan pemutaran tiga dimensi

| Kode | Fitur | Buka dari | Pemakaian |
| --- | --- | --- | --- |
| H19 | Kamera terbang | Detail jalur → Medan 3D | Periksa belokan GPX dari kamera yang menghaluskan arah. |
| H20 | Sudut mata pendaki | Detail jalur → Medan 3D | Simulasikan pandangan 1,7 m di atas sampel medan. |
| H21 | Arah cahaya menurut waktu | Detail jalur → Medan 3D | Pilih jam, tanggal dan zona waktu untuk menerangi lereng. |
| H22 | Bayangan punggungan | Detail jalur → Medan 3D | Lihat bagian model elevasi yang terhalang dari matahari. |
| H23 | Garis kontur utama | Detail jalur → Medan 3D | Lihat garis indeks dan angka ketinggian pada medan. |
| H24 | Potongan melintang | Detail jalur → Medan 3D | Bandingkan ketinggian sisi kiri dan kanan jalur. |
| H25 | Kemiringan medan dan jalur | Detail jalur → Medan 3D | Baca lereng permukaan dan arah GPX secara terpisah. |
| H26 | Detail medan mengikuti kamera | Detail jalur → Medan 3D | Jelajahi medan dan perbesar area fokus di sepanjang GPX. |
| H27 | Lintasan dan perairan pada medan | Detail jalur → Medan 3D | Tampilkan detail peta di model elevasi lokal. |
| H28 | Pemeriksaan matahari di titik pilihan | Detail jalur → Medan 3D | Jeda simulasi untuk meninjau penghalang medan ke arah cahaya. |

Bagian aplikasi terkait meliputi [Skyline](../../app/src/main/java/id/haula/trail/Skyline.kt) · [TerrainView](../../app/src/main/java/id/haula/trail/TerrainView.kt) · [TerrainScene](../../app/src/main/java/id/haula/trail/TerrainScene.kt) · [TerrainFlight](../../app/src/main/java/id/haula/trail/TerrainFlight.kt) · [MountainLight](../../app/src/main/java/id/haula/trail/MountainLight.kt) · [RoutePlayer](../../app/src/main/java/id/haula/trail/RoutePlayer.kt).

Skenario pengujian ada di [MountainLightTest](../../app/src/test/java/id/haula/trail/MountainLightTest.kt) · [TerrainCameraTest](../../app/src/test/java/id/haula/trail/TerrainCameraTest.kt) · [MapDetailsTest](../../app/src/hostUi/java/id/haula/trail/MapDetailsTest.kt) · [TrailScreenTest](../../app/src/hostUi/java/id/haula/trail/TrailScreenTest.kt).

### Orientasi, daya dan pemulihan

| Kode | Fitur | Buka dari | Pemakaian |
| --- | --- | --- | --- |
| H29 | Mode tersesat | Darurat → Mode tersesat | Periksa posisi, arah acuan dan jejak kembali. |
| H30 | Salinan jejak terakhir | Riwayat → Laporan | Tinjau salinan terpisah bila masih tersimpan. |
| H31 | Baterai saat tiba | Rekam | Bandingkan waktu perjalanan dengan laju penurunan daya. |
| H32 | Hemat saat kritis | Saya → Mode lapangan | Sederhanakan gambar saat daya rendah tanpa memutus rekaman. |
| H33 | Pengingat lama diam | Saya → Mode lapangan | Pilih batas diam saat merekam. |
| H34 | QR darurat | Darurat | Pilih isi, periksa pratinjau dan tampilkan teks untuk dipindai. |
| H35 | Terakhir sesuai jalur | Darurat → Mode tersesat | Bandingkan bacaan andal dengan titik terakhir di GPX. |
| H36 | Latihan kondisi darurat | Darurat → Latihan | Coba kasus GPS hilang, keluar jalur dan daya rendah. |
| H37 | Periksa rekaman | Riwayat → Laporan | Hitung ulang titik, jarak, urutan waktu dan jeda. |
| H38 | Pemulihan aman | Rekam | Periksa arsip saat membuka rekaman yang terputus. |

Bagian aplikasi terkait meliputi [TrailProtection](../../app/src/main/java/id/haula/trail/TrailProtection.kt) · [Breadcrumb](../../app/src/main/java/id/haula/trail/Breadcrumb.kt) · [Storage](../../app/src/main/java/id/haula/trail/Storage.kt) · [EmergencyCard](../../app/src/main/java/id/haula/trail/EmergencyCard.kt) · [EmergencyCode](../../app/src/main/java/id/haula/trail/EmergencyCode.kt) · [TrackService](../../app/src/main/java/id/haula/trail/TrackService.kt).

Skenario pengujian ada di [ProtectionFourTest](../../app/src/test/java/id/haula/trail/ProtectionFourTest.kt) · [RecordingTest](../../app/src/hostUi/java/id/haula/trail/RecordingTest.kt) · [TrailScreenTest](../../app/src/hostUi/java/id/haula/trail/TrailScreenTest.kt).

### Laju dan riwayat pribadi

| Kode | Fitur | Buka dari | Pemakaian |
| --- | --- | --- | --- |
| H39 | Laju menurut medan | Saya → Statistik | Bandingkan perjalanan menurut kemiringan jalur. |
| H40 | Laju dan beban tas | Saya → Statistik | Bandingkan menit per km di rentang berat berbeda. |
| H41 | Tren perjalanan | Saya → Statistik | Bandingkan laju terbaru dengan kelompok sebelumnya. |
| H42 | Rekan virtual | Saya → Mode lapangan | Bandingkan dengan rekaman GPX lama dari Statistik saat merekam. |
| H43 | Kebiasaan istirahat | Saya → Statistik | Lihat menit jeda aktif per jam bergerak. |
| H44 | Lokasi sering melambat | Saya → Statistik | Temukan perlambatan berulang di medan serupa. |
| H45 | Pelajaran dari jurnal | Rencana → Checklist | Periksa kekurangan yang dicatat dan buat pengingat. |
| H46 | Waktu rencana dan aktual | Riwayat → Laporan | Bandingkan durasi aktif dengan target saat berangkat. |

Bagian aplikasi terkait meliputi [TrailHabits](../../app/src/main/java/id/haula/trail/TrailHabits.kt) · [PersonalPace](../../app/src/main/java/id/haula/trail/PersonalPace.kt) · [LogStudy](../../app/src/main/java/id/haula/trail/LogStudy.kt) · [RouteSchedule](../../app/src/main/java/id/haula/trail/RouteSchedule.kt) · [History](../../app/src/main/java/id/haula/trail/History.kt) · [PackingReview](../../app/src/main/java/id/haula/trail/PackingReview.kt).

Skenario pengujian ada di [TrailHabitsTest](../../app/src/test/java/id/haula/trail/TrailHabitsTest.kt) · [JournalToolsTest](../../app/src/test/java/id/haula/trail/JournalToolsTest.kt) · [TrailScreenTest](../../app/src/hostUi/java/id/haula/trail/TrailScreenTest.kt).

### Tas, bekal dan peralatan

| Kode | Fitur | Buka dari | Pemakaian |
| --- | --- | --- | --- |
| H47 | Pilihan alat sejenis | Checklist → Simulasi tas | Bandingkan berat dan volume alternatif inventaris. |
| H48 | Kombinasi lebih ringan | Checklist → Simulasi tas | Bandingkan isi tas yang memenuhi kapasitas dan stok. |
| H49 | Benturan stok | Rencana → Checklist | Periksa persediaan yang dipilih di beberapa rencana. |
| H50 | Keseimbangan kiri dan kanan | Checklist → Simulasi tas | Tentukan sisi barang dan bagikan isi saku luar. |
| H51 | Bagi beban regu | Checklist → Simulasi tas | Isi kapasitas rekan dan konfirmasi barang bersama. |
| H52 | Bekal per hari | Rencana → Logistik & menu | Hitung air, porsi dan bahan bakar untuk checklist. |
| H53 | Sisa bekal dan berat | Rekam | Catat pemakaian tanpa langsung mengubah stok. |
| H54 | Biaya alat per km | Alat → Detail barang | Lihat total jarak perjalanan yang memakai alat ini. |
| H55 | Siklus pemeriksaan alat | Alat → Detail barang | Tinjau batas pemakaian, tanggal dan catatan kondisi. |
| H56 | Evaluasi isi tas | Laporan → Jurnal | Catat barang terlupa, kurang, berlebih atau rusak. |

Bagian aplikasi terkait meliputi [PackAnalysis](../../app/src/main/java/id/haula/trail/PackAnalysis.kt) · [PackingReview](../../app/src/main/java/id/haula/trail/PackingReview.kt) · [SupplyPanel](../../app/src/main/java/id/haula/trail/SupplyPanel.kt) · [Loadout](../../app/src/main/java/id/haula/trail/Loadout.kt) · [Packing](../../app/src/main/java/id/haula/trail/Packing.kt) · [Gear](../../app/src/main/java/id/haula/trail/Gear.kt) · [History](../../app/src/main/java/id/haula/trail/History.kt).

Skenario pengujian ada di [PackAnalysisTest](../../app/src/test/java/id/haula/trail/PackAnalysisTest.kt) · [PackGuideTest](../../app/src/test/java/id/haula/trail/PackGuideTest.kt) · [TrailScreenTest](../../app/src/hostUi/java/id/haula/trail/TrailScreenTest.kt).

### Penggunaan di lapangan

| Kode | Fitur | Buka dari | Pemakaian |
| --- | --- | --- | --- |
| H57 | Jangkauan satu tangan | Saya → Mode lapangan | Pilih posisi kontrol untuk tangan kiri atau kanan. |
| H58 | Sarung tangan | Saya → Mode lapangan | Perbesar tombol utama dan area sentuh saat di jalur. |
| H59 | Mode hujan | Saya → Mode lapangan | Lindungi rekaman dari sentuhan tidak sengaja. |
| H60 | Malam merah | Saya → Mode lapangan | Redupkan tampilan aplikasi dengan warna merah. |
| H61 | Alat cepat peta | Peta | Buka kompas, penanda dan bantuan dari pusat peta. |
| H62 | Pratinjau saat zoom | Peta | Pertahankan konteks saat gambar detail sedang disiapkan. |
| H63 | Warna navigasi dan ukuran kontrol | Saya → Pengaturan | Sesuaikan tampilan dan lihat penanda menu aktif. |
| H64 | Lanjutkan dari tab terakhir | Beranda | Pindah menu bawah dan kembali ke halaman sebelumnya. |
| H65 | Kendali putar terpadu | Jelajahi jalur | Pilih kecepatan atau pengulangan di menu kecepatan 2D, 3D dan rekaman. |
| H66 | Beranda sesuai perjalanan | Beranda | Lihat tindakan berikutnya sebelum, saat dan sesudah merekam. |

Bagian aplikasi terkait meliputi [FieldOptions](../../app/src/main/java/id/haula/trail/FieldOptions.kt) · [FieldControls](../../app/src/main/java/id/haula/trail/FieldControls.kt) · [MainActivity](../../app/src/main/java/id/haula/trail/MainActivity.kt) · [Home](../../app/src/main/java/id/haula/trail/Home.kt) · [TileBackdrop](../../app/src/main/java/id/haula/trail/TileBackdrop.kt) · [MapUI](../../app/src/main/java/id/haula/trail/MapUI.kt) · [RoutePlayer](../../app/src/main/java/id/haula/trail/RoutePlayer.kt).

Skenario pengujian ada di [NavigationFourTest](../../app/src/test/java/id/haula/trail/NavigationFourTest.kt) · [MapDetailsTest](../../app/src/hostUi/java/id/haula/trail/MapDetailsTest.kt) · [PlaybackClockTest](../../app/src/test/java/id/haula/trail/PlaybackClockTest.kt) · [TrailScreenTest](../../app/src/hostUi/java/id/haula/trail/TrailScreenTest.kt).

### Tujuh tambahan perjalanan

| Kode | Fitur | Buka dari | Pemakaian |
| --- | --- | --- | --- |
| S01 | Pemeriksaan akhir | Detail rencana | Tinjau GPS, daya, tas, izin, jalur dan kontak sebelum berangkat. |
| S02 | Riwayat air dan akses | Titik saya | Pilih titik, lalu tambahkan hasil pengecekan bertanggal. |
| S03 | Jalur keluar cadangan | Detail rencana | Pilih GPX kedua di rencana dan tinjau akses sebelum berpindah. |
| S04 | Waktu pribadi per ruas | Detail jalur | Bandingkan kisaran durasi tiap 500 m dengan riwayat sejenis. |
| S05 | Peta frekuensi perjalanan | Saya → Statistik | Saring petak yang pernah dilalui dalam beberapa perjalanan. |
| S06 | Garis pandang puncak | Alat lapangan → Puncak | Pilih puncak untuk meninjau penghalang elevasi. |
| S07 | Pengingat memberi kabar | Detail rencana | Jadwalkan pemberitahuan lokal dan tandai saat selesai. |

Bagian aplikasi terkait meliputi [Departure](../../app/src/main/java/id/haula/trail/Departure.kt) · [TrailReadiness](../../app/src/main/java/id/haula/trail/TrailReadiness.kt) · [AlongRoute](../../app/src/main/java/id/haula/trail/AlongRoute.kt) · [PersonalPace](../../app/src/main/java/id/haula/trail/PersonalPace.kt) · [ContactAlarm](../../app/src/main/java/id/haula/trail/ContactAlarm.kt) · [ContactPlan](../../app/src/main/java/id/haula/trail/ContactPlan.kt) · [MountainLight](../../app/src/main/java/id/haula/trail/MountainLight.kt).

Skenario pengujian ada di [DepartureTest](../../app/src/test/java/id/haula/trail/DepartureTest.kt) · [ProtectionFourTest](../../app/src/test/java/id/haula/trail/ProtectionFourTest.kt) · [TrailHabitsTest](../../app/src/test/java/id/haula/trail/TrailHabitsTest.kt) · [TrailScreenTest](../../app/src/hostUi/java/id/haula/trail/TrailScreenTest.kt).
