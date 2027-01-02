# Haula 4.3.0 · Dasar teknis dan batas pengukuran

[Catatan rilis](haula-4.3.0.md) · [Perubahan per fitur](status-4.3.0.md) · [Asal dan lisensi data peta](../../SUMBER.md)

Rilis ini memakai komponen Android dan data yang sudah tersedia di proyek. Referensi berikut dibaca untuk memeriksa ketersediaan dan arti ukuran. Perhitungan, kontrol, shader dan pengujian baru berada di kode Haula. Tidak ada pustaka, font, citra atau layanan baru yang perlu diunduh pengguna.

## Sinyal dan langkah

- [GnssStatus](https://developer.android.com/reference/android/location/GnssStatus) dipakai untuk membedakan konstelasi, nomor satelit, azimut, elevasi, penggunaan pada solusi posisi dan C/N₀. Haula menggabungkan beberapa pengamatan atas satelit yang sama agar jumlahnya tidak berlipat. Indikasi pantulan berasal dari perubahan pengukuran. Aplikasi tidak bisa memastikan penyebab gangguan.
- [Sensor Android](https://developer.android.com/reference/android/hardware/Sensor) menjelaskan dukungan pendeteksi langkah. Ketergantungan pada arah HP dan panjang langkah membatasi ketepatan perkiraan. Karena itu sketsa dibatasi waktu dan jumlah langkah, dapat dimatikan, dan dipisahkan dari GPS yang disimpan.

## Membaca catatan pendakian

- [Location pada Android](https://developer.android.com/reference/android/location/Location) memisahkan kecepatan dari ketelitian kecepatan, tinggi elipsoid dari tinggi muka laut dan waktu pengukuran dari waktu penerimaan aplikasi. Haula menggunakan penanda waktu monoton untuk memeriksa urutan dan jeda. Filter laju memperlakukan angka nol yang bertentangan dengan gerakan secara hati-hati. Riwayat lama tetap dapat dilihat antartitik.
- [Pariwisata Jawa Tengah](https://visitjawatengah.jatengprov.go.id/id/artikel/gagal-move-on-mendaki-gunung-andong) mencantumkan Gunung Andong di Magelang dengan tinggi 1.726 m serta membedakan Makam, Jiwa, Andong dan Alap-alap. Angka publik ditampilkan sebagai rujukan tersendiri di katalog. Koordinat peta, data elevasi, penanda pengguna dan rekaman tidak digeser. Nama pintu masuk dipakai untuk pencarian. Status jalur dan perizinan dapat berubah.
- Perbedaan tinggi GPS dengan model medan dan jarak dari garis setapak hanya membandingkan sumber yang berbeda. Kebenaran letak memerlukan acuan independen. Sebagian setapak di lapangan dapat belum terpetakan. Di jalur bercabang, setapak terdekat juga bisa merupakan cabang lain.

## Waktu gambar dan daya

- [FrameMetrics](https://developer.android.com/reference/android/view/FrameMetrics) menyediakan waktu gambar jendela. Haula membaca metrik yang tersedia menurut versi Android dan membedakan waktu aplikasi, pekerjaan GPU dan detail yang selesai dimuat. Beberapa komponen dapat tumpang tindih. Menjumlahkan semuanya bisa menghasilkan angka yang menyesatkan.
- [Debug](https://developer.android.com/reference/android/os/Debug) menjadi acuan statistik memori dan aktivitas pengumpulan sampah saat pemantauan. Nilai tersebut mencakup proses aplikasi. Pengukuran singkat di komputer tidak mewakili suhu, ketahanan baterai atau kelancaran saat mendaki. Profil lokal bersifat pilihan dan dapat dihapus.

## Peta dan permukaan

- [RuntimeShader](https://developer.android.com/reference/android/graphics/RuntimeShader) dan [BitmapShader](https://developer.android.com/reference/android/graphics/BitmapShader) menjadi acuan untuk proyeksi globe dan penyaringan tekstur. Haula memeriksa versi sistem dan jalur gambar yang tersedia. Perangkat yang tidak mendukung efek tertentu tetap dapat memakai penggambaran alternatif.
- [EGL14](https://developer.android.com/reference/android/opengl/EGL14) dan [GLES20](https://developer.android.com/reference/android/opengl/GLES20) menjadi acuan evaluasi jaring elevasi pada permukaan uji di luar layar. Uji ini dipicu pengguna. Hasilnya memuat biaya sinkronisasi dan hanya berlaku untuk contoh geometri itu. Perender Medan 3D utama tetap dipakai selama menjelajah.

## Cakupan

Rincian tentang sumber peta dan lisensi tetap tersedia di [SUMBER.md](../../SUMBER.md) dan di dalam aplikasi. Haula mengolah kembali data lama untuk meningkatkan ketajaman tampilan. Area yang tidak memiliki citra rinci tidak mendapat detail buatan. Selisih ukuran kompresi diukur terhadap paket bertanda tangan dari revisi yang sama.
