# Haula 3.5.0 • Panduan dan batas uji

[Hasil uji komputer](../../VERIFIKASI.md) · [Katalog 35 butir](katalog.html) · [Riset GitHub dan lisensi](RISET.md)

## Memilih alat

Buka **Cari fitur** di Beranda atau ikon pencarian di Saya. Pilih Persiapan, Peta, Rekam atau Riwayat. Ketik misalnya `dua rekaman`, `GPS`, `kartu kontak`, `air` atau `privasi`. Pencarian juga membaca nomor dalam [lampiran 35 butir](../../RENCANA-FITUR.md). Nomor P01–P08 dalam tabel di bawah mengikuti daftar prioritas peta dan GPS setelah 3.4.0. Keduanya memiliki penomoran berbeda.

## Delapan prioritas peta dan GPS

| Prioritas | Cara memakainya | Penafsiran dan batas |
| --- | --- | --- |
| P01 · GPS di bawah vegetasi | Saya → Diagnostik perangkat → Baca posisi sekarang. Diam selama uji Terbuka, lalu ulangi di tempat Tertutup. Kedua percobaan berlangsung 60 detik per kondisi. Gunakan titik acuan yang telah diketahui bila ada. | Satu slot per detik untuk posisi segar. Waktu tunggu, kekosongan, akurasi dan sebaran membantu membandingkan penerimaan. Sebaran saja tidak membuktikan posisi benar. Penerimaan di hutan belum diukur pada HP. |
| P02 · Kelancaran di Motorola | Di Diagnostik, mulai pengukuran dan buka peta. Cobalah geser, putar, zoom serta pemutaran GPX 2D dan 3D. Kembali untuk menghentikan atau biarkan berhenti otomatis setelah lima menit. | P95 memakai hingga 1.800 bingkai terakhir per tampilan. Jumlah terlambat dan laporan hilang dihitung terpisah. Batas waktu Android atau perkiraan dari laju layar dipakai sesuai ketersediaan. Puncak heap Java hanya bagian dari RAM, tanpa seluruh memori native dan GPU. |
| P03 · Kerapatan elevasi | Peta → Lapisan peta → Kerapatan elevasi. Geser bidikan dan ketuk keterangannya. Baca juga titik pilihan di Jelajahi jalur. | Tampilan membedakan sampel asli, hasil interpolasi, tepi dan ketiadaan data. Jarak sumber sekitar 31, 38 atau 153 meter menunjukkan ukuran kisi. Memperbesar gambar tidak menambah ketelitian pengukuran. |
| P04 · Koridor lebih rapat | Buka Merbabu, Rinjani, Prau atau lokasi sasaran lain dan periksa label di pusat peta. | Blok terpilih di sekitar 53 puncak menambahkan data Skadi satu detik busur di atas medan dasar. Tidak seluruh jalur ke tiap puncak mendapat tambahan. Di tepi blok, campuran hingga tiga sel mengurangi patahan. |
| P05 · Pemutaran GPX 3D | Detail jalur → Jalur di medan 3D → Putar 3D. Pilih kecepatan, geser medan untuk melihat sekitar, tekan bidik untuk kembali. Geser grafik atau pengatur jarak untuk berhenti di titik pilihan. | Penanda mengikuti urutan lintasan, juga pada rute naik dan turun yang bertumpuk. Kemiringan medan memakai derajat. Gradien pada profil mengikuti garis jalur. Celah tidak dijadikan jalur penghubung. |
| P06 · Riwayat sinyal | Rekam → Statistik → Kondisi langit. Pilih Terbuka atau Tertutup saat memasuki area. Lihat Laporan → Analisis rekaman → Sinyal & daya. | Status diam dan laju GPS membentuk kategori gerak. Berjalan diperkirakan 0,35–2,5 m/dtk. Label langit berasal dari pengguna. Rekaman lama tidak diberi kondisi langit buatan. Posisi tersaring masih bisa ditinjau. |
| P07 · Konsumsi baterai | Halaman Sinyal & daya menampilkan waktu layar menyala dan penurunan muatan menurut kualitas sinyal. | Pengisian, jeda manual, data tak wajar dan selang panjang dilewati. Laju mAh/jam memerlukan sedikitnya 10 menit dan penurunan 10 mAh pada penghitung muatan. Perkiraan persen memerlukan 20 menit dan 3 poin persentase. Angka berlaku untuk seluruh HP. |
| P08 · Beban gambar | Penyesuaian bekerja otomatis. Periksa hasil setelah menghentikan gerakan atau menjeda pemutaran. | Pratinjau 3D disesuaikan dengan waktu gambar dan memori yang tersedia. Peta 2D membatasi gambar cadangan saat memori rendah. Penghemat daya perangkat hanya dibaca. Tidak ada pengaturan Android yang diubah. |

### Menguji tanpa mengubah jejak

- Pilihan peredam kamera muncul hanya bila cukup banyak bacaan stabil. Terapkan atau pulihkan dari Diagnostik. Dampaknya terbatas pada gerak kecil kamera GPS saat perkiraan akurasi 10–48 m. Titik perekam dan GPX asli tetap dipertahankan.
- P90 sebaran saat uji diam memakai jarak ke pusat pengamatan. P90 di laporan perjalanan memakai nilai akurasi yang disediakan Android. Keduanya mengukur hal berbeda. Jika acuan posisi tersedia, lihat selisih ke acuan tersebut.
- Ringkasan terbaru per kondisi disimpan tanpa posisi uji. Hasil waktu layar disimpan sementara dan dapat diekspor atas permintaan. Berkas GPX dan cadangan pribadi tetap bisa berisi koordinat.
- Perbandingan yang berguna memakai perangkat, mode perekaman, kecerahan dan jenis kegiatan serupa. Catat apakah HP sedang terhubung ke pengisi daya. Uji daya saat mengisi tidak dapat digunakan sebagai ukuran pengosongan baterai.

### Cakupan koridor

[Daftar koordinat prioritas](../../scripts/detail.tsv) diambil dari data publik. Urutan 53 sasaran mencakup Rinjani, Prau, Merbabu, Lawu, Semeru, Ciremai, Kerinci, Gede, Pangrango, Slamet, Sumbing, Sindoro, Papandayan, Bromo, Merapi, Argopuro, Arjuno, Welirang, Raung, Ijen, Batur, Agung, Tambora, Buntu Rantemario, Burangrang, Cikuray, Salak, Galunggung, Ungaran, Muria, Telomoyo, Penanggungan, Tangkuban Parahu, Sorikmarapi, Marapi, Talang, Singgalang, Sibayak, Sinabung, Leuser, Dempo, Bukittunggul, Sibuatan, Buthak, Klabat, Karangetang, Binaiya, Bukit Raya, Mutis, Keli Mutu, Trikora, Mandala dan Puncak Jaya. Ini daftar liputan data. Periksa status akses terkini ke pengelola masing-masing.

Kisi nasional dan peta vektor dasar dipertahankan. Setiap blok tambahan berisi 25 × 25 simpul, setara 24 × 24 sel, dengan tepi bersama antarkotak. [Daftar hash](../../scripts/skadi.sha256) dan [pemeriksaan sumber](../../app/src/fullMapTest/java/id/haula/trail/CorridorVerificationTest.kt) tersedia untuk mengulang verifikasi.

## Rencana, rekaman dan privasi

1. **Waktu per hari.** Di Jelajahi jalur → Waktu, pilih titik pada profil lalu tekan Akhiri hari. Ulangi untuk tahap berikutnya. Maksimal 14 batas dapat dihapus satu per satu. Jam berangkat tiap tahap mengikuti pilihan jam setempat yang sama. Jika perjalanan melebihi satu hari, keberangkatan berikutnya harus sesudah tiba. Draf menyimpan jadwal sebagai teks. Tinjau cuaca, izin bermalam, waktu istirahat dan hari perjalanan sebelum menyimpan.
2. **Penanda air.** Di Detail jalur, tampilkan ruas terpanjang antarpenanda air. Hanya penanda berjenis Sumber air hingga 50 m dari garis yang digunakan. Segmen terputus dihitung sendiri. Tempat yang sama bisa terlewati lebih dari sekali. Cek akses, keadaan dan mutu air dengan pengelola.
3. **Kartu untuk kontak.** Pilih rencana dan tetapkan tanggal, jam, zona waktu serta langkah jika terlambat memberi kabar. Periksa isi kartu sebelum menyimpan TXT. Jadwal bersifat pilihan. Kartu tidak memuat nomor pribadi, identitas medis, biaya, koordinat atau catatan otomatis. Teks yang diketik sendiri dapat memuat data sensitif. Haula tidak mengirim pesan atau memantau tenggat.
4. **Pengingat dan dasbor.** Tentukan mode di Pengaturan atau buka Statistik saat merekam. Pilih tiga angka dan format. Di Kompas, pilih penanda tujuan dan aktifkan pengulangan bila perlu. Peringatan memakai jarak lurus dan dua bacaan segar yang cukup akurat. Pengulangan memerlukan dua posisi di luar batas yang lebih lebar, lima menit sejak peringatan, lalu dua posisi di dalam. Tidak otomatis menghitung akses menuju tujuan.
5. **Dua jejak.** Di Laporan → Analisis rekaman, pilih Dua jejak dan rekaman pembanding. A hijau dan B ungu mengikuti waktu relatif. Pilih laju 0,5×, 1× atau 2×. Bila jeda disertakan, penanda menghilang saat data terputus dan berhenti saat rekamannya selesai. Saat jeda disingkirkan, posisi melompat langsung ke segmen berikutnya.
6. **Salinan tersamar.** Aktifkan Pratinjau & zona tambahan pada Ekspor GPX tersamar. Ketuk peta untuk menambah hingga empat zona selain awal dan akhir. Pilihan radius berlaku untuk semuanya. Kandidat ruas yang mungkin memasuki zona ikut dibuang, sehingga hasil bisa lebih pendek dari perkiraan. Potongan tidak disambung. Periksa garis hijau yang tersisa. Tidak tersedia tombol simpan jika tidak ada ruas. Sisa geometri masih mungkin dikenali.
7. **Plus Code.** Di Jelajah Indonesia → Koordinat, masukkan kode global lengkap. Periksa ukuran dan pusat sel. Tekan Lihat di peta untuk melihat batas pada zoom tinggi. Sel sangat kecil dapat berukuran kurang dari satu piksel. Salin hanya jika diperlukan.

8. **Sepatu.** Di Laporan, pilih sepatu pertama dan bila berganti, pilih pasangan kedua beserta jarak dari awal saat berganti. Setiap pasangan memiliki total terpisah. Batalkan pembagian untuk mengembalikan seluruh jarak ke pasangan pertama.
9. **Sketsa.** Tekan lama di dekat titik sketsa atau ketuk pensil. Aktifkan pembesar titik untuk melihat pusat bidikan. Pindahkan, sisipkan atau hapus titik. Membatalkan penyuntingan mempertahankan sketsa sebelumnya.

## Hal yang masih perlu diuji di HP

Versi ini belum dipasang ke HP oleh proses pengembangan ini. Uji antarmuka di komputer memakai data buatan. Penguncian layar dan pemulihan layanan tersimulasi tidak menggantikan boot ulang fisik, penerimaan GNSS di bawah vegetasi, konsumsi baterai pendakian berjam-jam, ketepatan sensor, suhu, waktu GPU, atau pengamatan daya dan memori langsung di Motorola Edge 60 Fusion.
