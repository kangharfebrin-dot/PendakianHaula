package id.haula.trail

import android.app.DatePickerDialog
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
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
fun HaulaTheme(dark: Boolean, amoled: Boolean = false, content: @Composable () -> Unit) {
    val scheme =
        if (!dark)
            lightColorScheme(
                primary = Pine,
                onPrimary = white,
                primaryContainer = Color(0xffd9ecdf),
                onPrimaryContainer = Deep,
                secondary = Deep,
                onSecondary = white,
                background = Warm,
                onBackground = Color(0xff152F2A),
                surface = white,
                onSurface = Color(0xff152F2A),
                surfaceVariant = Color(0xffeaf0e8),
                onSurfaceVariant = Color(0xff596D65),
                outlineVariant = Color(0xffdce4dc),
                outline = Color(0xff809089),
                tertiary = Color(0xffa34317),
                error = Color(0xffB5352D),
            )
        else
            darkColorScheme(
                primary = Color(0xffa8dfc6),
                onPrimary = Deep,
                primaryContainer = Color(0xff224738),
                onPrimaryContainer = white,
                secondary = Lime,
                onSecondary = Deep,
                background = if (amoled) Color.Black else Color(0xff070F0D),
                onBackground = Color(0xfff5f5ec),
                surface = Color(0xff14231f),
                onSurface = Color(0xfff4f6f0),
                surfaceVariant = Color(0xff233730),
                onSurfaceVariant = Color(0xffafc0b6),
                outlineVariant = Color(0xff2d4139),
                outline = Color(0xff718e81),
                tertiary = Color(0xffffb18a),
                error = Color(0xffffb4ab),
            )
    val body =
        TextStyle(fontFamily = family, fontSize = 14.sp, lineHeight = 21.sp, letterSpacing = 0.sp)
    MaterialTheme(
        colorScheme = scheme,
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
fun Sub(s: String, mod: Modifier = Modifier, color: Color = muted) = Txt(s, 12, color, mod = mod)

@Composable
fun Cap(s: String, color: Color = muted) = Txt(s.uppercase(), 10, color, bold, spacing = 1.4f)

@Composable
fun Title(text: String, mod: Modifier = Modifier) =
    Txt(text, 24, ink, FontWeight.ExtraBold, mod, spacing = -.7f)

@Composable
fun Ic(v: ImageVector, tint: Color = ink, sz: Int = 22, label: String? = null) =
    Icon(v, label, Modifier.size(sz.dp), tint = tint)

@Composable
fun Glyph(
    v: ImageVector,
    label: String,
    bg: Color = soft,
    tint: Color = accent,
    sz: Int = 44,
    click: () -> Unit,
) {
    IconButton(click, Modifier.size(sz.dp).clip(CircleShape).background(bg)) {
        Ic(v, tint, 21, label)
    }
}

@Composable
fun Mark(v: ImageVector, bg: Color = soft, fg: Color = accent, sz: Int = 44) {
    Box(Modifier.size(sz.dp).background(bg, small), contentAlignment = Alignment.Center) {
        Ic(v, fg, 21)
    }
}

@Composable
fun Tag(label: String, fg: Color = accent, bg: Color = soft) {
    Box(Modifier.background(bg, pill).padding(horizontal = 10.dp, vertical = 6.dp)) {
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
        click,
        mod.heightIn(min = 50.dp),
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
    TextButton(onClick = click, contentPadding = PaddingValues(6.dp)) {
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
            .then(if (click != null) Modifier.clickable(onClick = click) else Modifier)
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
        Txt(title, 17, ink, FontWeight.ExtraBold, Modifier.weight(1f), spacing = -.35f)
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
            .then(if (click != null) Modifier.clickable(onClick = click) else Modifier)
            .padding(vertical = 6.dp)
            .heightIn(min = 40.dp),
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
                    fg,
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
    Box(Modifier.fillMaxWidth().height(8.dp).background(bg, pill)) {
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
        label = { Txt(label, 12, muted) },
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
        Modifier.fillMaxWidth().clip(small).clickable { change(!on) }.heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = gap,
    ) {
        Column(Modifier.weight(1f)) {
            Txt(label, 14, ink, FontWeight.SemiBold)
            if (desc != "") Sub(desc)
        }
        Switch(on, change)
    }
}

@Composable
fun CheckRow(label: String, on: Boolean, desc: String = "", change: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(small).clickable { change(!on) }.heightIn(min = 46.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(on, change)
        Column(Modifier.weight(1f)) {
            Txt(label, 13, if (on) accent else ink, FontWeight.SemiBold)
            if (desc.isNotEmpty()) Sub(desc)
        }
    }
}

@Composable
fun Choices(labels: List<String>, selected: Int, change: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        labels.forEachIndexed { n, name ->
            val yes = n == selected
            Box(
                Modifier.clip(pill)
                    .background(if (yes) accent else soft)
                    .clickable { change(n) }
                    .padding(horizontal = 15.dp, vertical = 11.dp)
            ) {
                Txt(name, 12, if (yes) MaterialTheme.colorScheme.onPrimary else muted, bold)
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
fun Pick(label: String, selected: String, options: List<String>, select: (Int) -> Unit) {
    var show by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth()
            .clip(small)
            .border(1.dp, edge, small)
            .background(card)
            .clickable { show = true }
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
                    if (options.size > 7) Field("Cari", q) { q = it }
                    Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                        options.forEachIndexed { i, s ->
                            if (s.contains(q, true)) {
                                Row(
                                    Modifier.fillMaxWidth()
                                        .clickable {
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
        text = { Txt(msg, 14, muted) },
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
fun AskText(label: String, start: String = "", close: () -> Unit, ok: (String) -> Unit) {
    var text by remember { mutableStateOf(start) }
    AlertDialog(
        onDismissRequest = close,
        containerColor = card,
        title = { Title(label) },
        text = { Field(label, text) { text = it } },
        confirmButton = {
            Link("Simpan") {
                if (text.isNotBlank()) {
                    ok(text.trim())
                    close()
                }
            }
        },
        dismissButton = { Link("Batal", click = close) },
    )
}
