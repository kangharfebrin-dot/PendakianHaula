# Haula • Panduan pendakian pribadi

## Baru di Haula 2.0.0

- **Peta** • Ikon layar penuh menyembunyikan panel, tombol kembali mengembalikannya. Ketuk kompas agar peta mengikuti arah HP. Tanpa posisi GPS, arah mengacu ke utara magnetik. Pilih Lapisan untuk peta malam dan warna kemiringan GPX. Data elevasi yang kurang akurat juga memengaruhi warna. Pilihan tema AMOLED ada di Pengaturan.
- **Jalur** • Di detail GPX ketuk Urutan pos. Waypoint diproyeksikan ke garis terdekat dalam radius 100 m. Jalur yang pergi dan pulang lewat lintasan sama dapat menghasilkan urutan ambigu. ETA memakai jarak sepanjang jalur dan laju bergerak rata-rata, dengan asumsi awal 3 km/j. Angka ini belum memperhitungkan medan atau istirahat. Saat merekam, buka Elevasi untuk posisi pada profil atau Medan 3D untuk melihat rekaman dan titik terakhir.
- **Checklist** • Isi volume tiap barang serta kapasitas dan batas berat isi carrier. Buka Simulasi tas untuk melihat pilihan lebih ringan, mengatur posisi tiap barang dan menyalin daftar kekurangan. Periksa kembali barang yang otomatis dipilih jika stok berubah. Saat mengedit alat, buka detail tambahan untuk mengatur pemeriksaan berkala berdasarkan hari dan penggunaan yang ditandai di jurnal.
- **Saya → Pengingat perjalanan** • Atur GPS adaptif, pengingat berkala dan suara. Coba suara terlebih dahulu. Waktu putar balik memakai jadwal berikutnya di jam HP. Pastikan tanggalnya benar. Jeda menghentikan hitungan durasi aktif. Pengingat putar balik tetap bergantung pada layanan rekaman. Setelah HP dimulai ulang, buka Rekam dan lanjutkan sesi yang tersimpan.
- **Darurat** • Isi kontak serta catatan medis. Data termasuk dalam cadangan. Periksa jam dan akurasi posisi sebelum menyalin. Lampu memakai izin kamera saat diminta. Sinyal SOS hanya berupa kilatan lokal. Tidak ada pengiriman lokasi, panggilan atau permintaan bantuan otomatis.
- **Jurnal** • Tandai puncak yang dicapai dan barang yang terpakai. Buka laporan untuk putar ulang, medan 3D dan ekspor kartu PNG. Statistik menampilkan puncak terhubung serta biaya per tahun menurut bulan kalender yang dipilih.
- **Katalog** • Ringkasan sembilan gunung dan data sekitar puncak disertakan di APK. Kontak dan situs adalah rujukan persiapan di luar aplikasi. Haula tidak dapat mengecek perubahan izin, biaya, larangan, sumber air atau kondisi jalur secara langsung.

## Mulai memakai Haula

Salin **Haula.apk** ke penyimpanan internal Motorola dan buka dari pengelola berkas. Android akan meminta izin instalasi dari sumber tersebut jika belum diizinkan. Setelah instalasi, izin itu bisa dimatikan kembali. Peta nasional dan medan sudah disertakan. Sisakan ruang kosong untuk berkas APK, salinan pemasangan Android, ruang kerja pemasang, dan data pribadi.

Untuk memperbarui Haula 1.x, selesaikan rekaman aktif dan simpan cadangan. Buka APK 2.0.0 dan pilih **Perbarui** tanpa mencopot Haula. Saat pengujian lewat USB ada paket terpisah **Haula Uji** (`id.haula.trail.qa`) serta instrumennya (`id.haula.trail.qa.test`). Keduanya dapat dihapus setelah pengujian dari pengaturan aplikasi Android jika masih terpasang. Pertahankan aplikasi utama **Haula** (`id.haula.trail`).

Buka **Saya → Pengaturan** untuk mengatur nama, satuan berat badan dalam kg, target berat tas, kontak darurat, tampilan dan profil GPS. Semua data awal bersifat lokal. Inventaris dan riwayat awal kosong.

## Dari lemari peralatan ke checklist

1. Buka **Peralatan → +**. Isi nama, kategori, jumlah stok, berat per unit dalam gram, dan volume per unit saat dikemas. Untuk tas, isi kapasitas dalam liter. Periksa kategori yang disarankan dari nama. Kamu bisa menambah kategori sendiri.
2. Bila membawa air, pilih liter atau ml. Sebagai contoh pencatatan, 1 liter air berbobot sekitar 1.000 g. Berat wadah dicatat terpisah. Untuk gas, catat satuan isi dan perhitungkan wadah secara terpisah. Isi baterai dan kedaluwarsa jika relevan.
3. Dari **Beranda → Gunung**, cari tujuan dan pilih **Rencanakan pendakian**. Gunakan **Buat rencana** untuk tujuan lain. Isikan jenis, durasi, jumlah peserta dan cuaca yang sudah kamu cek. Data penutupan dan prakiraan baru tidak tersedia offline.
4. Di detail rencana, pilih GPX tersimpan atau impor berkas opsional. **Ketentuan lokal** menyimpan catatan dari pengelola, tanggal pemeriksaan dan kategori tambahan untuk gunung yang sama. Cantumkan batas akses dan syarat registrasi pada catatan.
5. Buka **Checklist otomatis**. Ketuk baris untuk mengubah jumlah atau memilih barang lain. Filter **Kurang** menampilkan kekurangan, stok tidak cukup dan barang yang perlu ditinjau. Barang habis pakai memerlukan jumlah kebutuhan. Barang regu bisa dititipkan ke teman dan dikonfirmasi.
6. **Salin daftar yang belum dikemas** menyalin daftar ringkas yang masih perlu disiapkan, termasuk penanggung jawab dan tindakan seperti pinjam atau sewa. **Siap** dihitung dari catatan inventaris. **Dikemas** ditandai sendiri saat pengepakan. Mengganti barang atau jumlah mengharuskan pemeriksaan ulang. Saat mulai merekam dari rencana, yang masuk ke riwayat adalah barang pribadi yang sudah dicentang.
7. Buka **Analisis beban dan kapasitas**. Berat tas mengacu pada rencana. Berat dikemas hanya menghitung barang dalam tas yang sudah dikonfirmasi. Saat mengganti satuan air, Haula mengonversi liter dan mililiter. Periksa jumlah lama yang disimpan sebelum versi 1.0.1, terutama jika satuannya berubah. Volume merupakan perkiraan. Berat yang dikenakan dan titipan regu dipisahkan dari berat tas. Catatan menu tidak menambah berat dua kali.
8. Simpan susunan sebagai templat untuk perjalanan selanjutnya. Centang pengepakan, konfirmasi dan biaya direset saat diduplikasi.

## Peta dan GPX

- **Peta** menampilkan Indonesia, lalu beralih dari ikhtisar ke detail saat diperbesar. Gunakan ikon lapisan untuk relief, kontur, puncak, waypoint dan jejak terdahulu. Tahan lokasi untuk memberi nama, catatan, jenis dan foto. Ketuk ikon sasaran untuk memusatkan peta ke GPS.
- Ketuk kolom pencarian. **Pos & lokasi** memuat penanda pribadi dan kategori dari OpenStreetMap, terurut dari pusat terakhir peta utama. **Koordinat** menerima pasangan lintang, bujur dalam derajat desimal, misalnya `-7.62738, 111.19432`. Pada menu **Lapisan peta**, aktifkan **Lokasi pendakian** dan perbesar untuk menampilkan pos, basecamp, shelter, kemah, serta titik air.
- Ketuk grafik di **Detail jalur** untuk melihat jarak dan elevasi lalu pilih **Tampilkan titik di peta**. Penanda merah menunjukkan lokasi pilihan. Tombol seluruh jalur mengembalikan tampilan ke keseluruhan GPX.
- **Impor GPX** menerima berkas .gpx hingga 24 MB dan kurang dari atau sama dengan 150.000 titik masukan, termasuk waypoint. Bila berkas memuat track dan route, Haula memilih track. Rute terputus tetap terpisah. Berkas yang hanya berisi waypoint dapat dipratinjau tetapi tidak dipakai sebagai jalur navigasi.
- **Koleksi** berisi rute dan penanda tersimpan. Kamu bisa membalik jalur, membandingkan dua rute, menyimpan GPX, atau menyusun sketsa manual. Garis sketsa adalah sambungan lurus antartitik. Tidak ada perhitungan jalur aman otomatis.
- **Medan 3D** dapat dibuka dari gunung, GPX atau ikon gunung di peta. Geser mendatar untuk memutar, geser vertikal untuk mengubah kemiringan, cubit untuk memperbesar. Angka pada penggeser mengubah perbesaran vertikal. Skala 1× mempertahankan proporsi sumbu.
- **Oranye** menandai rute rencana, **hijau** jejak terekam, **ungu** rute pembanding, **biru** posisi dan **merah** peringatan keluar GPX. Informasi peta bersumber dari kontribusi komunitas dan model elevasi. Ketersediaan dan kualitas sumber air, izin, maupun akses lokasi tidak dapat dipastikan dari ikon.

## Merekam

Buka **Rekam** untuk merekam bebas atau mengikuti GPX. Untuk membawa checklist dan biaya, mulai dari detail rencana. Izinkan lokasi presisi saat aplikasi digunakan serta notifikasi untuk kontrol dan peringatan. Mulai dari layar Haula yang terbuka agar layanan lokasi berjalan sebagai layanan foreground. Tidak diperlukan akun.

Sebelum perjalanan pertama, uji di lokasi yang dikenal. Lihat **Saya → Diagnostik perangkat**. Periksa GPS, baterai, sensor dan ruang kosong. Tunggu posisi akurat. Coba berjalan dengan layar terkunci, buka kembali dan periksa jejak. Bila sistem menghentikan perekaman, tinjau pengaturan baterai aplikasi. Sistem Android dan perangkat dapat membatasi frekuensi lokasi.

Mode Rinci, Seimbang, Hemat dan Ekspedisi meminta interval 2, 6, 20 dan 45 detik. Interval lebih lama dapat melewatkan belokan. Jeda otomatis menggunakan perkiraan gerakan. Estimasi ketinggian DEM, data GPS dan elevasi file dapat berbeda. Peringatan keluar jalur bergantung pada akurasi dan beberapa sampel berurutan. Periksa posisi secara mandiri.

Tombol panah balik mengaktifkan **jejak pulang**. Ini mengikuti salinan jejak saat tombol ditekan. Saat aktif, arah dan peringatan keluar jalur beralih ke jejak pulang. Haula menyimpan titik mulai pulang agar rekaman bisa dilanjutkan. Tekan panah balik sekali lagi untuk mematikan panduan pulang dan kembali ke GPX sebelumnya bila ada. Saat keluar jalur, kompas mengarah ke bagian terdekat dari garis acuan jika kamu tidak memilih penanda lain. Jangan memotong medan langsung menuju garis tersebut. Gunakan kompas dalam posisi potret dan datar. Arah ke penanda berupa garis lurus. Jika proses dihentikan, buka **Rekam → Lanjutkan rekaman**. Segmen baru mempertahankan celah. Tidak ada rekaman saat perangkat mati.

## Setelah selesai

Tekan kotak merah lalu **Akhiri**. Dari laporan, tandai barang yang dipakai, evaluasi kondisi jalur, catat pencapaian puncak dan tambahkan foto. Konfirmasikan jumlah stok terpakai satu kali. Laporan memungkinkan ekspor jejak GPX, CSV mentah dan kartu perjalanan PNG.

Buka **Saya → Cadangan lokal** untuk membuat ZIP. Enkripsi dapat dipilih. Simpan kata sandi dan berkas cadangan di tempat terpisah. Pemulihan mengganti data lokal setelah validasi. Cadangan tidak mencakup peta bawaan. Gunakan pemilih berkas lokal bila ingin seluruh data tetap di perangkat. Menghapus aplikasi dapat menghapus semua data pribadi yang belum dicadangkan.

Haula tidak mengirim SOS atau membagikan lokasi ke pihak lain. Siapkan rencana cadangan, alat navigasi independen dan kontak darurat. Konfirmasikan kondisi dan peraturan terkini dengan pengelola sebelum berangkat.
