package id.haula.trail

import kotlin.math.floor

// Independent implementation of the published Open Location Code specification.
// Short codes require a reference locality and are intentionally not guessed.
private const val alphabet = "23456789CFGHJMPQRVWX"

internal fun plusCode(at: Geo): String {
    if (!at.valid()) return "—"
    val y = floor((at.lat+90.0)*8000+1e-8).toInt()
    val x = floor(((if (at.lon==180.0) -180.0 else at.lon)+180.0)*8000+1e-8).toInt().coerceAtMost(2879999)
    return buildString {
        var place = 160000
        repeat(5) { n ->
            if (n==4) append('+')
            append(alphabet[y/place%20])
            append(alphabet[x/place%20])
            place /= 20
        }
    }
}

internal data class CodeCell(val center: Geo,val corners: List<Geo>)

internal fun parsePlusCode(raw: String): Geo? = codeCell(raw)?.center

internal fun codeCell(raw: String): CodeCell? {
    val code = raw.trim().uppercase()
    if (code.length !in 11..16 || code[8] != '+') return null
    var lat = -90.0
    var lon = -180.0
    var height = 20.0
    var width = 20.0
    for ((index,c) in code.withIndex()) {
        if (index == 8) continue
        val digit = alphabet.indexOf(c)
        if (digit < 0) return null
        if (index < 11) {
            val odd = (index % 2 == 1) xor (index > 8)
            if (!odd) lat += digit*height else {
                lon += digit*width
                if (index!=10) { width /= 20; height /= 20 }
            }
        } else {
            width /= 4
            height /= 5
            lat += digit/4*height
            lon += digit%4*width
        }
    }
    val center=Geo(lat+height/2,lon+width/2).takeIf { it.valid() } ?: return null
    return CodeCell(center,listOf(Geo(lat,lon),Geo(lat,lon+width),
        Geo(lat+height,lon+width),Geo(lat+height,lon)))
}

internal fun objectHeight(range: Double, eyeHeight: Double, angle: Double): Double? {
    if (range !in .1..10000.0 || eyeHeight !in 0.0..5.0 || angle !in 0.0..85.0) return null
    return eyeHeight + range*kotlin.math.tan(angle*RAD)
}
