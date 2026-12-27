# Haula 2.0.1

Aplikasi pendakian pribadi berbahasa Indonesia untuk Android 9 ke atas. APK rilis mencakup peta vektor Indonesia, indeks titik gunung, model elevasi, font dan panduan perlengkapan. Aplikasi berjalan tanpa akun dan tanpa izin internet. Seluruh data pribadi disimpan di perangkat.

**Pemasangan** cukup dengan [Haula.apk](out/Haula.apk). [Panduan pakai](PANDUAN.md) memuat alur inventaris, rencana, pengepakan, GPX, rekaman dan pencadangan. Baca [sumber dan batas data](SUMBER.md) serta [catatan uji](VERIFIKASI.md).

## Pengembangan

Proyek Kotlin menggunakan Compose, Room, Mapsforge dan LocationManager. Buka folder ini di Android Studio. Perintah berikut menggunakan PowerShell 7, JDK 21, Android SDK 36, Build Tools 36.0.0 dan Node.js 22 atau lebih baru. Atur `JAVA_HOME` dan `ANDROID_HOME`, serta tambahkan Java dan Node ke PATH.

```powershell
# Pada salinan sumber tanpa aset lokal, siapkan data sekali.
.\scripts\Prepare.ps1

# Untuk perubahan kode pada folder yang sudah siap, langsung mulai di sini.
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest
# Tes antarmuka dan layanan GPS di komputer menggunakan Robolectric
.\gradlew.bat -PhostUi=true testDebugUnitTest
.\scripts\Release.ps1
```

- Hanya penyiapan aset dan dependensi pada komputer pengembang yang memerlukan koneksi. Skrip memverifikasi versi peta terhadap `scripts/indonesia.sha256`. Jika penerbit mengganti berkas, gunakan salinan yang cocok atau tinjau perubahan sumber, ukuran, hash dan lisensi terlebih dahulu.
- Peta debug hanya berisi tingkat 0–11 untuk mempercepat pengujian. Gunakan **rilis** saat mendaki. APK rilis membaca peta dan medan langsung dari aset tanpa mengekstrak peta nasional kedua.
- `scripts/Release.ps1` membuat kunci penandatanganan lokal pada build pertama, menandatangani APK, memeriksa tanda tangan, penyelarasan dan izin, lalu membuat SHA-256. Simpan **kedua berkas di `.local/keys` secara privat** untuk pembaruan APK. Jangan membagikan kunci atau kata sandinya.
- Pengujian UI membuat data sintetis. Gunakan `.\gradlew.bat connectedDebugAndroidTest` dengan satu perangkat uji terhubung. Tes tampilan memakai layar privat Android. Versi debug memakai paket `id.haula.trail.qa` terpisah dari data rilis. Tambahkan `-PfullMapTest=true` untuk memakai data nasional saat pengujian.
- [Simulasi.gpx](examples/Simulasi.gpx) hanya untuk mencoba impor. Jangan ikuti simulasi ini di lapangan.

## Struktur

- `app/src/main/java/id/haula/trail` memuat kode, antarmuka dan mesin pelacakan.
- `app/src/main/assets` memuat indeks, medan, ikhtisar dan lisensi. `app/src/release/assets` memuat peta lengkap.
- `app/schemas` menyimpan skema Room. Pengujian ada di `app/src/test` dan `app/src/androidTest`.
- `mapdata` adalah cache peta untuk pembangunan ulang. `out` memuat hasil rilis.
