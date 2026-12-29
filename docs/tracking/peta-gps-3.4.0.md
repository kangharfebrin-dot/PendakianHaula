# Haula 3.4.0 • Peta, pemutaran, medan dan GPS

Panduan ini menjelaskan perubahan dari 3.3.0 kode 11 ke 3.4.0 kode 12. [Buka hasil verifikasi](../../VERIFIKASI.md) atau [lihat panduan lengkap](../../PANDUAN.md).

## 1. Ikuti perjalanan sambil bebas melihat sekitar

| Tindakan | Yang terjadi |
| --- | --- |
| Pilih **Jelajahi jalur → Profil → Putar** | Kamera menuju indikator, lalu menjaga posisinya di pusat bidang peta. Tingkat zoom dan sudut yang dipilih tetap berlaku. |
| Lihat panah kecil pada indikator | Panah mengikuti urutan jalur, dengan pandangan hingga 8 m ke depan dan belakang dalam segmen yang sama. Panah disembunyikan bila arah tidak dapat ditentukan. |
| Geser, cubit, putar, atau perbesar peta | Kamera beralih ke kendali tangan. Simulasi, grafik dan jarak tetap berjalan. Kamera tidak menarik peta kembali. |
| Pilih **Ikuti** | Kamera kembali ke indikator pada posisi pemutaran saat ini. Gunakan juga tombol pusatkan pada panel Profil saat pemutaran berlangsung. |
| Pilih **Seluruh jalur** saat memutar ruas | Peta memperlihatkan jalur utuh. Batas pemutaran ruas tetap berlaku. |
| Pilih **Jeda**, ketuk titik GPX yang lain, telusuri grafik atau tinggalkan layar | Pemutaran berhenti. Pilihan titik dan rekaman sumber tetap tersedia. |
| Buka **Putar ulang jejak** | Kendali kamera sama. Jam mengikuti rekaman. Jeda simulasi tidak mengirim perintah ke perekam GPS. |

Waktu transisi kamera dekat sekitar 420 milidetik. Ketika pemutar melewati jeda antarsegmen atau pusat peta sudah jauh, kamera berpindah langsung. Tampilan tidak menyiratkan ada jalur di antara dua segmen terpisah. Kecepatan simulasi berdasarkan jarak. Jalur 5 km memerlukan sekitar 124 detik pada 1× sebelum jeda dan batas kecepatan layar.

## 2. Kurangi peta yang seperti memuat ulang

- Titik GPS, lingkaran akurasi, cincin jarak dan indikator putar berada di lapisan depan. Perubahan elemen itu tidak memerlukan penyusunan ulang peta dasar. Pergerakan kamera, penambahan garis rekaman dan perubahan lapisan tetap dapat meminta gambar baru.
- Selama kamera mengikuti gerakan kecil, gambar peta digeser dalam batas cadangan tepi layar. Posisi indikator dan koordinat sentuhan dihitung pada tampilan yang sedang terlihat. Saat berhenti, posisi akhir dikirim ke mesin peta.
- Ketika memperkecil, bagian peta yang sudah terlihat tetap bisa digunakan sampai detail pada skala baru siap. Salinan sementara hanya merujuk gambar dasar Indonesia sebelum penanda, lokasi atau jejak pribadi digambar. Batasnya paling besar 20 MiB atau seperempat belas batas memori aplikasi, mana yang lebih kecil. Android dapat meminta pelepasan memori ini.
- Peta di lokasi yang baru pertama dibuka tetap memerlukan waktu baca dari APK. Saat bergerak sangat cepat, area yang belum pernah dimuat dapat terlihat kosong sebentar. Uji di komputer belum mengukur frekuensi kedipan di layar Motorola.

## 3. Lihat bentuk wilayah yang dilalui

**Bentang** adalah tampilan awal Medan 3D. Pusatnya mengikuti lokasi peta yang dipilih. Dari Profil, pilih **Medan 3D di titik ini** untuk meninjau sekitar 3,8 km sepanjang sisi bidang fokus. Dari peta, bidang fokus berlebar 6,5 km. Membuka jalur secara langsung menyesuaikan cakupan dengan koordinatnya. Bila ada titik fokus dan jalur, **Seluruh jalur** mengubah cakupan. **Ikhtisar** mempertahankan tampilan potongan medan untuk meninjau keseluruhan bidang fokus.

| Unsur | Makna dan batas |
| --- | --- |
| Bentuk lereng dan punggungan | Diambil dari arsip elevasi Indonesia di APK. Makin jauh dari pusat, jarak sampel makin renggang. Skala tinggi awal 1×. Ketuk **Atur ulang** untuk kembali ke skala awal. |
| Warna dan bayangan | Warna menyatakan ketinggian atau sudut lereng. Pencahayaan dihitung dari permukaan. Warna hijau tidak mengidentifikasi jenis hutan. Tampilan ini tidak memuat foto satelit. |
| **Detail peta** | Aliran air berwarna biru dan setapak atau trek berwarna cokelat. Label dapat berasal dari katalog puncak dan penanda jalur. Detail dibatasi di area luas dan padat. Ketersediaan air, izin melintas dan keamanan jalur tetap perlu diperiksa. |
| Garis dan titik | GPX berwarna jingga atau nila saat mode lereng aktif. Jejak rekaman berwarna hijau. Titik biru menunjukkan GPS yang masih berlaku. Bagian yang tertutup punggungan bisa terlihat lagi setelah tampilan diputar. |
| Ketelitian | Jarak sampel sumber di pusat sekitar 38 m atau 153 m menurut wilayah. Sebagian nilai di luar area prioritas merupakan hasil interpolasi. Gambar HD dapat memperhalus tampilan tanpa menambah jumlah pengukuran. |

## 4. Bedakan posisi GPS dan gerakan kamera

1. Buka **Peta → Lokasi saya**. Ketika mencari sinyal, informasi satelit ditampilkan bila tersedia. Setelah ada posisi baru, lihat perkiraan akurasi horizontal di atas peta. Ketuk status untuk membuka diagnostik.
2. Lingkaran memperlihatkan ketidakpastian posisi menurut perangkat. Posisi terakhir ditandai dengan titik jingga berlubang. Kamera tidak otomatis menuju posisi lama. Status lokasi terakhir dapat berasal dari data sementara Android dan tidak dimasukkan ke rekaman.
3. Kamera meredam gerak kecil sesuai akurasi dan skala tampilan. Ambang perpindahan kamera dibatasi 2–12 m. Titik GPS tetap menampilkan posisi yang diterima. Penyaringan dan penyimpanan rekaman mempertahankan aturan sebelumnya.
4. Saat merekam, geser peta untuk melihat sekitar. Tekan **Ikuti posisi** untuk kembali. Periksa status rekam secara terpisah dari posisi kamera.

Pembacaan di luar rekaman menggunakan batas posisi GPS baru hingga 12 detik dengan laporan akurasi hingga 48 m. Pratinjau posisi terakhir dapat berumur hingga 5 menit. Perekaman menggunakan jendela kesegaran yang menyesuaikan interval. Tidak ada perubahan daya antena, izin sistem, sumber lokasi jaringan, atau ketelitian satelit.

## 5. Tampilan dan sumber

Label berulang di layar utama, pencarian, daftar pos dan pengaturan telah diringkas. Peringatan akses, kondisi air dan batas data tetap ada. Kredit peta mengecil setelah 5,5 detik. Tombol informasi di pojok peta serta **Pengaturan → Tentang Haula** membuka sumber dan lisensi.

## Rekomendasi lanjutan

| Prioritas | Perbaikan yang layak diuji berikutnya | Bukti yang diperlukan |
| --- | --- | --- |
| 1 | Sesuaikan ambang gerak kamera GPS untuk kondisi diam, berjalan pelan dan bergerak di bawah kanopi | Bandingkan posisi dengan titik acuan, hitung sebaran dan lama kehilangan sinyal. Gunakan rekaman uji tersendiri. |
| 2 | Sesuaikan jumlah gambar yang disimpan di RAM dan resolusi saat jari bergerak | Ukur waktu gambar persentil ke-95, area kosong dan memori saat melintasi wilayah padat, berpindah zoom, memakai mode malam dan membuka layar penuh di Motorola. |
| 3 | Tandai peralihan area sumber elevasi rapat dan renggang pada titik bidik | Diperlukan pengujian ketepatan terhadap metadata sampel, terutama dekat batas ubin dan daerah interpolasi. |
| 4 | Pertimbangkan data elevasi lebih rapat untuk koridor tertentu | Bandingkan ketelitian terhadap sumber independen, lisensi distribusi dan ukuran APK. Pertahankan cakupan Indonesia di satu APK. |

[Rujukan perangkat lunak dan data](../../SUMBER.md) · [Katalog 35 fitur](katalog.html)
