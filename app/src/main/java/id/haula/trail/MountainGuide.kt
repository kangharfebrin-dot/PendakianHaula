package id.haula.trail

import androidx.compose.runtime.Composable

data class Guide(val via: String, val stops: String, val contact: String, val details: String, val source: String)

private fun cibodas(peak: String) = Guide("Cibodas",
    "Cibodas → Air Panas → Kandang Batu → Kandang Badak → cabang $peak",
    "BBTNGGP • booking.gedepangrango.org",
    "Peta taman mencatat titik air di sekitar Kandang Batu. Konfirmasi tempat kemah, syarat pemeriksaan kesehatan dan kondisi titik air kepada petugas.",
    "Peta jalur TNGGP • gedepangrango.org")

val guides = mapOf(
    "Rinjani" to Guide("Sembalun","Sembalun → Pos 1 → Pos 2 → Pos 3 → Pos 4 → Plawangan Sembalun",
        "TNGR • erinjani.id • erinjani.cs@gmail.com",
        "Urutan diambil dari uraian lintasan TNGR. Periksa izin, lokasi kemah dan logistik air lewat eRinjani serta petugas pintu masuk.",
        "TNGR • rinjaninationalpark.id"),
    "Merbabu" to Guide("Selo","Basecamp Selo → Pos 1 → Pos 2 → Pos 3 Batu Tulis → Pos 4 Sabana I → Pos 5 Sabana II",
        "BTN Gunung Merbabu • booking.tngunungmerbabu.org/app/ • btn.gnmerbabu@kehutanan.go.id",
        "Periksa kuota dan data anggota sebelum berangkat. Konfirmasi area kemah yang diizinkan dan persediaan air di basecamp.",
        "Jalur Selo dan FAQ • tngunungmerbabu.org"),
    "Prau" to Guide("Patak Banteng","Patak Banteng → Sikut Dewo → Canggal Walangan → Watu Wayang",
        "Basecamp Patak Banteng • Jalan Dieng, Kejajar, Wonosobo",
        "Konfirmasi registrasi dan tiket di basecamp. Jalur menuju Pos 3 banyak akar. Periksa batas area kemah.",
        "Dinas Pariwisata Jawa Tengah • visitjawatengah.jatengprov.go.id"),
    "Lawu" to Guide("Cemoro Sewu","Cemoro Sewu → Pos 1 → Pos 2 → Pos 3 → Pos 4 → Pos 5",
        "Pos Cemoro Sewu • Desa Ngancar, Magetan",
        "Konfirmasi registrasi di pos. Sendang Drajat disebut dalam catatan perjalanan. Cek kondisi aktual sebelum mengandalkannya.",
        "Desa Ngancar dan Bisnis.com • 20 Des 2022"),
    "Semeru" to Guide("Ranu Pani","Ranu Pani → lintasan menuju Ranu Kumbolo",
        "BBTNBTS • bromotenggersemeru.org/contact/ • pendaftaran melalui /form/home/",
        "Batas pendakian dapat berubah. Periksa pengumuman vulkanik dan batas resmi sebelum berangkat. Lokasi di sini tidak menyatakan area terbuka.",
        "BBTNBTS • portal pendaftaran dan SOP"),
    "Ciremai" to Guide("Apuy","Apuy → Berod → Blok Arban → Pos Bayangan → Tegal Wasawa",
        "Balai TNGC • tngciremai.menlhk.go.id • konfirmasi registrasi Apuy",
        "Cuplikan pemetaan tahun 2014 memperkirakan Berod ke Blok Arban 1,19 km dan Pos Bayangan ke Tegal Wasawa 0,93 km. Periksa penamaan dan jalur terbaru.",
        "Jurnal Geodesi Undip 2014 dan Protap TNGC"),
    "Kerinci" to Guide("Kersik Tuo","Kersik Tuo → Pintu Rimba → Pos 1 → Pos 2 → Pos 3 → Shelter 1 → Shelter 2 → Shelter 3",
        "BBTNKS • ayoketamannasional.kehutanan.go.id • tnkerinciseblat.ksdae.kehutanan.go.id",
        "Cek registrasi AyoKeTamanNasional, ketentuan perlengkapan dan perbekalan, serta batas kawasan yang diizinkan.",
        "SOP BBTNKS 2026 dan catatan jalur Kersik Tuo"),
    "Gede" to cibodas("Gede"),
    "Pangrango" to cibodas("Pangrango")
)

@Composable
fun MountainGuide(p: Peak) {
    if (p.access.isBlank()) return
    val guide = guides[p.name.removePrefix("Gunung ")] ?: return
    Section("Panduan • " + guide.via)
    Panel {
        Cap("Urutan titik acuan")
        Txt(guide.stops,15,ink,bold)
        Sub(guide.details)
        Cap("Registrasi & kontak")
        Txt(guide.contact,14)
        Sub(guide.source + " • sumber ditinjau 23 Des 2026")
        Sub("Ringkasan offline. Konfirmasi pembukaan dan aturan langsung ke pengelola. Jarak antarpos dari GPX tersedia jika ada waypoint.",color=warn)
    }
}
