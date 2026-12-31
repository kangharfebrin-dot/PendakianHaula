package id.haula.trail

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.*
import kotlin.math.*
import kotlinx.serialization.Serializable

@Serializable
data class FieldSetup(
    val forks: Boolean = true,
    val autoZoom: Boolean = false,
    val lead: Boolean = false,
    val trailOnly: Boolean = false,
    val satellite: Boolean = false,
    val photoTerrain: Boolean = true,
    val motion: Boolean = true,
    val critical: Boolean = false,
    val stopMinutes: Int = 0,
    val hand: Int = 0,
    val rain: Boolean = false,
    val gloves: Boolean = false,
    val red: Boolean = false,
    val partner: Boolean = false,
    val graphics: Graphics = Graphics(),
)
internal fun Store.fieldEdit(update:(FieldSetup)->FieldSetup) =
    editProfile { it.copy(field=update(it.field)) }

@Composable
internal fun FieldOptions() {
    val db=repo
    val p=lib.profile
    val f=p.field
    val v=hub
    Page("Mode lapangan") {
        GraphicsLink()
        Panel {
            Cap("Saat mengikuti GPS")
            SwitchRow("Pratinjau simpang",f.forks,"Tampilkan cabang pada peta dan beri peringatan saat GPX cocok.") { b->
                db.fieldEdit { it.copy(forks=b) }
            }
            SwitchRow("Zoom mendekati simpang",f.autoZoom,"Kembali ke skala pilihan setelah melewati simpang atau pos. Geser untuk menjelajah bebas.") { b->
                db.fieldEdit { it.copy(autoZoom=b) }
            }
            SwitchRow("Lihat jauh ke depan",f.lead,"Sediakan ruang lebih luas di depan posisi sesuai arah GPX.") { b->
                db.fieldEdit { it.copy(lead=b) }
            }
            SwitchRow("Fokus setapak",f.trailOnly,"Utamakan jalur, garis tinggi dan penanda. Matikan untuk kembali ke pilihan lapisan semula.") { b->
                db.fieldEdit { it.copy(trailOnly=b) }
            }
            SwitchRow("Pola getar navigasi",p.vibration,"Satu panjang untuk pos, dua pendek untuk simpang, tiga panjang jika menyimpang.") { b->
                db.editProfile { it.copy(vibration=b) }
            }
            Sub("Simpang memakai titik bersama di peta. Periksa petunjuk setempat. Persilangan, akses dan arah masuk belum tentu lengkap.")
        }
        Panel {
            Cap("Gerak dan daya")
            SwitchRow("Periksa gerak HP",f.motion,"Gunakan sensor gerak saat merekam jika tersedia. Koordinat tetap dari GPS.") { b->
                db.fieldEdit { it.copy(motion=b) }
            }
            SwitchRow("Hemat saat kritis",f.critical,"Sederhanakan gambar saat baterai tersisa ${p.lowBattery}% atau kurang. Rekaman tetap berjalan.") { b->
                db.fieldEdit { it.copy(critical=b) }
            }
            val minutes=listOf(0,10,15,30,45,60,90)
            fun label(n:Int)=if (n<=0) "Mati" else "$n menit"
            Pick("Ingatkan bila lama diam",label(f.stopMinutes),minutes.map(::label)) { i->
                db.fieldEdit { it.copy(stopMinutes=minutes[i]) }
            }
            SwitchRow("Rekan virtual otomatis",f.partner,"Pilih rekaman terakhir di GPX yang sama saat mulai. Ganti atau matikan lewat Statistik.") { b->
                db.fieldEdit { it.copy(partner=b) }
            }
        }
        Panel {
            Cap("Kontrol dan tampilan")
            val hands=listOf("Biasa","Tangan kiri","Tangan kanan")
            Pick("Jangkauan kontrol",hands.getOrElse(f.hand){hands.first()},hands) { i->
                db.fieldEdit { it.copy(hand=i) }
            }
            SwitchRow("Mode hujan",f.rain,"Lindungi kontrol rekam dan minta konfirmasi ketika menjeda atau melanjutkan.") { b->
                db.fieldEdit { it.copy(rain=b) }
            }
            SwitchRow("Sarung tangan",f.gloves,"Perbesar tombol utama dan jarak sentuh pada peta.") { b->
                db.fieldEdit { it.copy(gloves=b) }
            }
            SwitchRow("Malam merah",f.red,"Redupkan tampilan dengan warna merah. Tidak mengubah kecerahan sistem.") { b->
                db.fieldEdit { it.copy(red=b) }
            }
            Link("Kembalikan mode bawaan") {
                v.ask("Atur ulang mode lapangan?","Pengaturan profil dan data perjalanan tetap tersimpan.","Atur ulang") {
                    db.fieldEdit { FieldSetup() }
                }
            }
        }
    }
}
