package id.haula.trail

import android.app.DatePickerDialog
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import java.time.LocalDate
import kotlinx.coroutines.*

val Pine = Color(0xFF124B3D)
val Deep = Color(0xFF0F332F)
val Clay = Color(0xFFF88149)
val Lime = Color(0xFFDDF49C)
val Warm = Color(0xFFF7F7F1)
val white = Color.White
val I = Icons.Outlined
val ink
    @Composable get() = MaterialTheme.colorScheme.onBackground
val muted
    @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
val accent
    @Composable get() = MaterialTheme.colorScheme.primary
val card
    @Composable get() = MaterialTheme.colorScheme.surface
val soft
    @Composable get() = MaterialTheme.colorScheme.surfaceVariant
val edge
    @Composable get() = MaterialTheme.colorScheme.outlineVariant
val warn
    @Composable get() = MaterialTheme.colorScheme.tertiary
val bad
    @Composable get() = MaterialTheme.colorScheme.error
val jumbo = RoundedCornerShape(26.dp)
val round = RoundedCornerShape(19.dp)
val small = RoundedCornerShape(13.dp)
val pill = RoundedCornerShape(50)
val gap = Arrangement.spacedBy(12.dp)
val tight = Arrangement.spacedBy(6.dp)
val bold = FontWeight.Bold

@OptIn(ExperimentalTextApi::class)
private fun jakarta(weight: FontWeight) =
    Font(
        R.font.jakarta,
        weight,
        variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)),
    )

private val family =
    FontFamily(
        jakarta(FontWeight.Normal),
        jakarta(FontWeight.Medium),
        jakarta(FontWeight.SemiBold),
        jakarta(FontWeight.Bold),
        jakarta(FontWeight.ExtraBold),
    )

@Composable
fun HaulaTheme(dark: Boolean, amoled: Boolean = false, outdoor:Boolean=false, content: @Composable () -> Unit) {
    val scheme =
        if (!dark)
            lightColorScheme(
                primary = Pine,
                onPrimary = white,
                primaryContainer = Color(0xffd7f1e3),
                secondaryContainer = Color(0xffdcece4),
                onSecondaryContainer = Deep,
                tertiaryContainer = Color(0xffffe1ce),
                onTertiaryContainer = Color(0xff63270d),
                onTertiary = white,
                errorContainer = Color(0xffffe0da),
                onErrorContainer = Color(0xff721c16),
                surfaceContainerHighest = Color(0xffdbe9df),
                surfaceContainer = Color(0xffedf4ee),
                surfaceContainerHigh = Color(0xffe5f0e6),
                surfaceTint = Pine,
                onPrimaryContainer = Deep,
                secondary = Deep,
                onSecondary = white,
                background = Warm,
                onBackground = Color(0xff152F2A),
                surface = white,
                onSurface = Color(0xff152F2A),
                surfaceVariant = Color(0xffeaf0e8),
                onSurfaceVariant = Color(0xff425E55),
                outlineVariant = Color(0xffcbdad2),
                outline = Color(0xff637970),
                tertiary = Color(0xffa34317),
                error = Color(0xffB5352D),
            )
        else
            darkColorScheme(
                primary = Color(0xffa8dfc6),
                onPrimary = Deep,
                primaryContainer = Color(0xff224738),
                secondaryContainer = Color(0xff305345),
                onSecondaryContainer = Color(0xffe1f4ea),
                tertiaryContainer = Color(0xff65320f),
                onTertiaryContainer = Color(0xffffdeca),
                onTertiary = Color(0xff422005),
                onError = Color(0xff5e110e),
                errorContainer = Color(0xff792621),
                onErrorContainer = Color(0xffffdad4),
                surfaceContainerHighest = Color(0xff354f45),
                surfaceContainer = Color(0xff172d25),
                surfaceContainerHigh = Color(0xff213a31),
                surfaceTint = Color(0xffa8dfc6),
                onPrimaryContainer = white,
                secondary = Lime,
                onSecondary = Deep,
                background = if (amoled) Color.Black else Color(0xff070F0D),
                onBackground = Color(0xfff5f5ec),
                surface = Color(0xff14231f),
                onSurface = Color(0xfff4f6f0),
                surfaceVariant = Color(0xff233730),
                onSurfaceVariant = Color(0xffc0d5cc),
                outlineVariant = Color(0xff39564c),
                outline = Color(0xff718e81),
                tertiary = Color(0xffffb18a),
                error = Color(0xffffb4ab),
            )
    val body =
        TextStyle(fontFamily = family, fontSize = 14.sp, lineHeight = 21.sp, letterSpacing = 0.sp)
    MaterialTheme(
        colorScheme = if(!outdoor) scheme else {
            val fg=if(dark) Color.White else Color(0xff031814)
            val bg=if(dark) Color(0xff00110e) else Color.White
            scheme.copy(onBackground=fg,onSurface=fg,onSurfaceVariant=fg,
                background=bg,surface=bg,outlineVariant=if(dark) Color(0xff8fa8a1) else Color(0xff64746f),
                primary=if(dark) Lime else Color(0xff003429))
        },
        typography =
            Typography(
                bodyLarge = body.copy(fontSize = 16.sp),
                bodyMedium = body,
                bodySmall = body.copy(fontSize = 12.sp),
                labelLarge = body.copy(fontWeight = bold),
                titleLarge = body.copy(fontSize = 21.sp, fontWeight = bold),
            ),
        content = content,
    )
}

@Composable
fun Txt(
    s: String,
    size: Int = 14,
    color: Color = ink,
    weight: FontWeight = FontWeight.Medium,
    mod: Modifier = Modifier,
    lines: Int = Int.MAX_VALUE,
    align: TextAlign? = null,
    spacing: Float = 0f,
) {
    Text(
        s,
        mod,
        color = color,
        fontSize = size.sp,
        fontFamily = family,
        fontWeight = weight,
        lineHeight = (size * 1.33).sp,
        letterSpacing = spacing.sp,
        textAlign = align,
        overflow = TextOverflow.Ellipsis,
        maxLines = lines,
    )
}

@Composable
fun Sub(s: String, mod: Modifier = Modifier, color: Color = muted) = Txt(s, 13, color, mod = mod)

@Composable
fun Cap(s: String, color: Color = muted) = Txt(s.uppercase(), 11, color, bold, Modifier.semantics { heading() }, spacing = 1.1f)

@Composable
fun Title(text: String, mod: Modifier = Modifier) =
    Txt(text, 24, ink, FontWeight.ExtraBold, mod.semantics { heading() }, spacing = -.7f)

@Composable
fun Ic(v: ImageVector, tint: Color = ink, sz: Int = 22, label: String? = null) =
    Icon(v, label, Modifier.size(sz.dp), tint = tint)

// In daylight a saturated number sits on a pale background. At night the
// value becomes lighter. The label and the symbol still convey its meaning.
internal enum class TrailTone(val day: Color, val pale: Color, val night: Color, val shade: Color) {
    Water(Color(0xff14578b),Color(0xffe1efff),Color(0xff95d5ff),Color(0xff173d55)),
    Climb(Color(0xff994011),Color(0xffffe9db),Color(0xffffbe8b),Color(0xff51311f)),
    Time(Color(0xff584292),Color(0xffefe9fc),Color(0xffd2beff),Color(0xff39294d)),
    Safety(Color(0xffa12739),Color(0xffffe4e5),Color(0xffffaab6),Color(0xff52232d)),
    Travel(Color(0xff01654d),Color(0xffdcf4e9),Color(0xff93e3bf),Color(0xff123e35));

    fun text(dark: Boolean) = if (dark) night else day
    fun base(dark: Boolean) = if (dark) shade else pale
}

internal fun iconTone(v: ImageVector): TrailTone? = when (v.name.substringAfterLast('.')) {
    "WaterDrop","WbCloudy","Umbrella","Sensors","TrendingDown","GpsFixed","MyLocation","Public","FileUpload","Layers","GpsNotFixed" -> TrailTone.Water
    "Terrain","WbSunny","TrendingUp","Backpack","Inventory2","Restaurant","LocalFireDepartment","AutoStories","Inventory","ShowChart" -> TrailTone.Climb
    "CalendarMonth","CalendarToday","EventNote","Schedule","Alarm","Bed","Cabin","Timer","History","Event" -> TrailTone.Time
    "HealthAndSafety","Warning","MedicalServices","BatteryAlert","ContactPhone" -> TrailTone.Safety
    "Route","Navigation","Hiking","Map","Explore","DirectionsWalk","Landscape" -> TrailTone.Travel
    else -> null
}

internal fun metricTone(key: String): TrailTone? = when (key) {
    "Naik","Tertinggi","Tanjakan","Menanjak","Naik tersisa","Sudah naik","Lereng lokal","Lereng" -> TrailTone.Climb
    "Turun","Terendah","Turunan","Air","Menurun","Turun tersisa","Akurasi","Kecepatan","Disaring" -> TrailTone.Water
    "Waktu","Durasi","Bergerak","Jeda","Waktu aktif","ETA","Tiba","Kembali","Mulai balik","Terbenam","Terbit" -> TrailTone.Time
    "Jarak","Dari awal","Tersisa","Jarak total","Sisa jalur","Sisa ruas","Disimpan" -> TrailTone.Travel
    else -> null
}

@Composable
fun Glyph(
    v: ImageVector,
    label: String,
    bg: Color = soft,
    tint: Color = accent,
    sz: Int = 48,
    click: () -> Unit,
) {
    val alpha=LocalLibrary.current.profile.field.graphics.opacity()
    IconButton(tapFeedback(click), Modifier.size(sz.dp).clip(CircleShape).background(bg.copy(alpha=bg.alpha*alpha))) {
        Ic(v, tint, if (sz >= 48) 23 else 21, label)
    }
}

@Composable
fun Mark(v: ImageVector, bg: Color = soft, fg: Color = accent, sz: Int = 44) {
    val tone = if (bg == soft && fg == accent) iconTone(v) else null
    val dark = card.luminance() < .4f
    Box(Modifier.size(sz.dp).background(tone?.base(dark) ?: bg, small), contentAlignment = Alignment.Center) {
        Ic(v, tone?.text(dark) ?: fg, 21)
    }
}

@Composable
fun Tag(label: String, fg: Color = accent, bg: Color = soft) {
    val alpha=LocalLibrary.current.profile.field.graphics.opacity()
    Box(Modifier.background(bg.copy(alpha=bg.alpha*alpha), pill).padding(horizontal = 10.dp, vertical = 6.dp)) {
        Txt(label, 11, fg, bold, lines = 2)
    }
}

@Composable
fun Action(
    text: String,
    icon: ImageVector? = null,
    mod: Modifier = Modifier.fillMaxWidth(),
    alt: Boolean = false,
    orange: Boolean = false,
    enabled: Boolean = true,
    click: () -> Unit,
) {
    val bg =
        when {
            orange -> Clay
            alt -> soft
            else -> accent
        }
    val fg =
        when {
            orange -> Color(0xff26190e)
            alt -> accent
            else -> MaterialTheme.colorScheme.onPrimary
        }
    Button(
        tapFeedback(click),
        mod.heightIn(min = if (LocalLibrary.current.profile.field.gloves) 60.dp else 50.dp),
        enabled,
        shape = small,
        colors = ButtonDefaults.buttonColors(containerColor = bg, contentColor = fg),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
    ) {
        if (icon != null) {
            Ic(icon, LocalContentColor.current, 19)
            Spacer(Modifier.width(8.dp))
        }
        Txt(text, 13, LocalContentColor.current, bold, align = TextAlign.Center)
    }
}

@Composable
fun Link(label: String, color: Color = accent, click: () -> Unit) {
    TextButton(onClick = click, modifier=Modifier.heightIn(min=48.dp), contentPadding = PaddingValues(6.dp)) {
        Txt(label, 13, color, bold)
    }
}

@Composable
fun Panel(
    mod: Modifier = Modifier,
    bg: Color = card,
    pad: Int = 16,
    click: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        mod.fillMaxWidth()
            .clip(round)
            .background(bg)
            .then(if (click != null) Modifier.clickable(role=Role.Button,onClick = click) else Modifier)
            .padding(pad.dp),
        verticalArrangement = gap,
        content = content,
    )
}

@Composable
fun Section(title: String, link: String = "", action: () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 34.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Txt(title, 17, ink, FontWeight.ExtraBold, Modifier.weight(1f).semantics { heading() }, spacing = -.35f)
        if (link.isNotBlank()) Link(link, click = action)
    }
}

@Composable
fun Line() {
    HorizontalDivider(color = edge, thickness = .7.dp)
}

@Composable
fun Item(
    title: String,
    sub: String = "",
    icon: ImageVector? = null,
    trailing: String = "",
    mod: Modifier = Modifier,
    click: (() -> Unit)? = null,
) {
    Row(
        mod.fillMaxWidth()
            .clip(small)
            .then(if (click != null) Modifier.clickable(role=Role.Button,onClick = click) else Modifier)
            .padding(vertical = 6.dp)
            .heightIn(min = if (LocalLibrary.current.profile.field.gloves) 48.dp else 40.dp),
        horizontalArrangement = gap,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Mark(icon)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Txt(title, 14, ink, bold, lines = 3)
            if (sub.isNotBlank()) Sub(sub)
        }
        if (trailing.isNotBlank())
            Txt(trailing, 13, accent, bold, Modifier.widthIn(max = 121.dp), align = TextAlign.End)
        if (click != null) Ic(I.ChevronRight, muted, 19)
    }
}

@Composable
fun Note(text: String, alert: Boolean = false, icon: ImageVector = I.Info) {
    val c = if (alert) warn else accent
    Row(
        Modifier.fillMaxWidth().background(c.copy(alpha = .08f), small).padding(13.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Ic(icon, c, 18)
        Sub(text, Modifier.weight(1f), c)
    }
}

@Composable
fun Empty(
    title: String,
    hint: String,
    icon: ImageVector,
    action: String = "",
    click: () -> Unit = {},
) {
    Panel {
        Mark(icon)
        Txt(title, 16, ink, bold)
        Txt(hint, 13, muted)
        if (action.isNotBlank()) Action(action, I.Add, alt = true, click = click)
    }
}

@Composable
fun Metrics(vararg data: Pair<String, String>, fg: Color = ink, dim: Color = muted) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        data.forEach { (key, value) ->
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Txt(
                    value,
                    if (value.length > 10) 14 else 17,
                    if (fg == ink && value != "—") metricTone(key)?.text(card.luminance() < .4f) ?: fg else fg,
                    FontWeight.ExtraBold,
                    spacing = -.3f,
                )
                Txt(key, 11, dim, FontWeight.Medium)
            }
        }
    }
}

@Composable
fun Gauge(value: Number, of: Number, c: Color = accent, bg: Color = edge) {
    val p = if (of.toFloat() > 0) (value.toFloat() / of.toFloat()).coerceIn(0f, 1f) else 0f
    Box(Modifier.fillMaxWidth().semantics { progressBarRangeInfo=ProgressBarRangeInfo(p,0f..1f) }.height(8.dp).background(bg, pill)) {
        Box(Modifier.fillMaxWidth(p).fillMaxHeight().background(c, pill))
    }
}

@Composable
fun Field(
    label: String,
    value: String,
    mod: Modifier = Modifier.fillMaxWidth(),
    multi: Boolean = false,
    number: Boolean = false,
    password: Boolean = false,
    hint: String = "",
    update: (String) -> Unit,
) {
    OutlinedTextField(
        value,
        update,
        mod,
        label = { Txt(label, 13, muted) },
        trailingIcon = if (value.isNotEmpty() && (label.startsWith("Cari") || label.startsWith("Telusuri"))) {
            { IconButton({update("")}) { Ic(I.Close,muted,20,"Bersihkan pencarian") } }
        } else null,
        singleLine = !multi,
        minLines = if (multi) 3 else 1,
        placeholder =
            if (hint.isEmpty()) null
            else {
                { Sub(hint) }
            },
        keyboardOptions =
            KeyboardOptions(
                keyboardType =
                    when {
                        number -> KeyboardType.Decimal
                        password -> KeyboardType.Password
                        else -> KeyboardType.Text
                    }
            ),
        visualTransformation =
            if (password) PasswordVisualTransformation() else VisualTransformation.None,
        shape = small,
        colors =
            OutlinedTextFieldDefaults.colors(
                unfocusedBorderColor = edge,
                focusedBorderColor = accent,
                unfocusedContainerColor = card,
                focusedContainerColor = card,
            ),
    )
}

fun String.dec(fallback: Double = 0.0) =
    trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 && it <= 1e12 }
        ?: fallback

fun Number.input() = if (toDouble() == 0.0) "" else num(this, 4)

@Composable
fun SwitchRow(label: String, on: Boolean, desc: String = "", change: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(small).toggleable(on, role=Role.Switch,onValueChange=change)
            .heightIn(min=if (LocalLibrary.current.profile.field.gloves) 60.dp else 52.dp).padding(vertical=4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = gap,
    ) {
        Column(Modifier.weight(1f)) {
            Txt(label, 14, ink, FontWeight.SemiBold)
            if (desc != "") Sub(desc)
        }
        Switch(on, onCheckedChange=null)
    }
}

@Composable
fun CheckRow(label: String, on: Boolean, desc: String = "", change: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(small).toggleable(on, role=Role.Checkbox,onValueChange=change)
            .heightIn(min=if (LocalLibrary.current.profile.field.gloves) 60.dp else 50.dp).padding(vertical=4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(on, onCheckedChange=null, modifier=Modifier.padding(start=6.dp,end=12.dp))
        Column(Modifier.weight(1f)) {
            Txt(label, 14, if (on) accent else ink, FontWeight.SemiBold)
            if (desc.isNotEmpty()) Sub(desc)
        }
    }
}

@Composable
internal fun InlineChoices(labels: List<String>, selected:Int, change:(Int)->Unit) {
    Row(Modifier.fillMaxWidth().selectableGroup(),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        labels.forEachIndexed {i,label->
            val active=selected==i
            Box(Modifier.weight(1f).clip(round).background(if (active) accent else soft)
                .selectable(active,role=Role.RadioButton) {change(i)}.heightIn(min=48.dp).padding(horizontal=4.dp,vertical=7.dp),
                contentAlignment=Alignment.Center) {
                Txt(label,12,if (active) MaterialTheme.colorScheme.onPrimary else ink,bold,align=TextAlign.Center)
            }
        }
    }
}

@Composable
fun Choices(labels: List<String>, selected: Int, change: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectableGroup().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        labels.forEachIndexed { n, name ->
            val yes = n == selected
            Box(
                Modifier.clip(pill)
                    .background(if (yes) accent else soft)
                    .selectable(yes,role=Role.RadioButton) { change(n) }
                    .heightIn(min=48.dp)
                    .padding(horizontal = 15.dp, vertical = 9.dp),
                contentAlignment=Alignment.Center
            ) {
                Txt(name, 13, if (yes) MaterialTheme.colorScheme.onPrimary else ink, bold)
            }
        }
    }
}

@Composable
fun DateField(label: String, value: String, optional: Boolean = false, change: (String) -> Unit) {
    val ctx = LocalContext.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Item(
            label,
            value.ifBlank { "Belum diatur" }.let { dateText(it) },
            I.CalendarMonth,
            mod = Modifier.weight(1f),
        ) {
            val d = runCatching { LocalDate.parse(value) }.getOrDefault(LocalDate.now())
            DatePickerDialog(
                    ctx,
                    { _, y, m, day -> change(LocalDate.of(y, m + 1, day).toString()) },
                    d.year,
                    d.monthValue - 1,
                    d.dayOfMonth,
                )
                .show()
        }
        if (optional && value != "") Glyph(I.Close, "Kosongkan") { change("") }
    }
}

@Composable
fun Pick(label:String,selected:String,options:List<String>,select:(Int)->Unit) =
    Pick(label,selected,options,options.size>7,select)

@Composable
internal fun Pick(label:String,selected:String,options:List<String>,searchable:Boolean,select:(Int)->Unit) {
    var show by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth()
            .clip(small)
            .border(1.dp, edge, small)
            .background(card)
            .clickable(role=Role.Button) { show = true }
            .padding(horizontal = 15.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Sub(label)
            Txt(selected, 14, ink, bold)
        }
        Ic(I.ExpandMore, muted)
    }
    if (show) {
        var q by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { show = false },
            containerColor = card,
            title = { Title(label) },
            text = {
                Column(verticalArrangement = gap) {
                    if (searchable) Field("Cari", q) { q = it }
                    Column(Modifier.heightIn(max = 360.dp).selectableGroup().verticalScroll(rememberScrollState())) {
                        if (options.none { it.contains(q,true) }) Sub("Tidak ada pilihan yang cocok.")
                        options.forEachIndexed { i, s ->
                            if (s.contains(q, true)) {
                                Row(
                                    Modifier.fillMaxWidth()
                                        .heightIn(min=48.dp)
                                        .selectable(s==selected,role=Role.RadioButton) {
                                            show = false
                                            select(i)
                                        }
                                        .padding(vertical = 14.dp),
                                    horizontalArrangement = gap,
                                ) {
                                    Txt(
                                        s,
                                        14,
                                        if (s == selected) accent else ink,
                                        bold,
                                        Modifier.weight(1f),
                                    )
                                    if (s == selected) Ic(I.Check, accent, 19)
                                }
                                Line()
                            }
                        }
                    }
                }
            },
            confirmButton = { Link("Tutup") { show = false } },
        )
    }
}

@Composable
fun Confirm(
    title: String,
    msg: String,
    ok: String = "Hapus",
    dismiss: () -> Unit,
    yes: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = dismiss,
        containerColor = card,
        title = { Title(title) },
        text = { Txt(msg, 14, ink, mod=Modifier.verticalScroll(rememberScrollState())) },
        confirmButton = {
            Link(ok, bad) {
                dismiss()
                yes()
            }
        },
        dismissButton = { Link("Batal", click = dismiss) },
    )
}

@Composable
fun AskText(label: String, start: String = "", close: () -> Unit,
            validate: (String) -> String? = { null }, ok: (String) -> Unit) {
    var text by remember { mutableStateOf(start) }
    AlertDialog(
        onDismissRequest = close,
        containerColor = card,
        title = { Title(label) },
        text = {
            Column(verticalArrangement = tight) {
                Field(label, text) { text = it }
                validate(text.trim())?.let { Sub(it,color = bad) }
            }
        },
        confirmButton = {
            Link("Simpan") {
                if (text.isNotBlank() && validate(text.trim()) == null) {
                    ok(text.trim())
                    close()
                }
            }
        },
        dismissButton = { Link("Batal", click = close) },
    )
}
