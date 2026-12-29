# Haula 3.2.0 di Motorola Edge 60 Fusion

28 Desember 2026 • Android API 37 • USB

## Pembaruan di tempat

Versi awal pada perangkat adalah 3.0.0 kode 7, identik dengan salinan pemasang yang disimpan di komputer. Sertifikat cocok. Pembaruan langsung ke 3.2.0 kode 9 dengan opsi `-r` berhasil. Sidik SHA-256 APK yang terpasang sesudah tes sesuai dengan [berkas rilis](out/Haula.apk.sha256).

Identitas aplikasi, waktu pemasangan pertama, identitas direktori data, dan izin lokasi utama tidak berubah. Peluncuran utama berhasil dengan waktu yang dilaporkan Android 859 ms. Proses tetap hidup tanpa pengecualian startup yang terdeteksi. Tidak ada pencopotan atau penghapusan data Haula utama. Pengecekan ini tidak memverifikasi tiap isi rekaman pribadi. Tidak dibuat salinan database pengguna.

## Hasil pengujian perangkat

Uji interaksi memakai Haula Uji 3.2.0 dengan ruang data terpisah, peta nasional dan medan yang cocok dengan rilis. Hasil ini melengkapi [98 pengujian komputer](VERIFIKASI.md). Pemasang utama memakai optimasi rilis yang berbeda dari aplikasi uji.

| Kelompok | Hasil |
|---|---|
| Peta pada layar virtual di perangkat fisik, peta offline, proyeksi medan, GPX, database dan cadangan contoh, sensor gerak, audio lokal tanpa suara, kemampuan senter dan impor foto contoh | 9 lulus dalam 51,205 detik |
| Navigasi melalui 39 tujuan layar, ekspor GPX/PNG/CSV, lapisan, kunci sentuh, pengingat, pencarian, perencanaan dan perlengkapan | 5 lulus dalam 23,9 detik |
| Penerimaan GPS asli | 1 skenario gagal dalam dua percobaan, 77,232 dan 77,261 detik |

Pengujian peta memeriksa kestabilan gambar setelah geser, zoom, lapisan peta dan medan, perubahan arah, rotasi kembali ke utara serta mode malam. Ini tidak membuktikan setiap bingkai bebas kedipan di panel fisik. Uji sensor memperoleh data dari akselerometer, magnetometer, giroskop dan vektor rotasi. Sembilan suara dapat diputar dalam keadaan dibisukan. Kemampuan senter terdeteksi tanpa menyalakan sinyal SOS.

Lokasi sistem sudah aktif. Izin lokasi presisi hanya ditambahkan sementara pada paket uji. Layanan GPS mulai, jeda, lanjut dan selesai. Pada kedua percobaan terdapat 0 titik mentah dan 0 penolakan filter. Penyebab belum diketahui. Akurasi, jarak berjalan, lokasi di hutan, penerimaan di langit terbuka, perekaman terkunci dan daya selama pendakian belum terverifikasi. Jangan mengandalkan posisi terakhir sebagai posisi terkini.

Kedua paket uji berhasil dicopot. Hanya paket utama yang tersisa dalam keluarga `id.haula.trail`. Tidak ada koordinat atau isi riwayat pribadi dalam laporan ini.
