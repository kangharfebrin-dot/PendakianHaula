package id.haula.trail

import java.io.InputStream
import java.io.OutputStream
import java.time.Instant
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

object Gpx {
    const val LIMIT = 150000
    private const val NS = "https://haula.id/offline/1"

    private fun InputStream.limited(limit: Int): ByteArray {
        val buffer = java.io.ByteArrayOutputStream()
        val chunk = ByteArray(8192)
        while (buffer.size() <= limit) {
            val count = read(chunk)
            if (count < 0) break
            buffer.write(chunk, 0, count)
        }
        return buffer.toByteArray()
    }

    fun read(
        input: InputStream,
        fallback: String = "Rute GPX",
        elevation: (Geo) -> Double? = { null },
    ): Trail {
        val parser =
            XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }.newPullParser()
        val data = input.limited(24 * 1024 * 1024)
        require(data.size <= 24 * 1024 * 1024) { "Ukuran GPX maksimal 24 MB" }
        if (parser.getFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL))
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false)
        parser.setInput(data.inputStream(), null)
        val tracks = ArrayList<Geo>()
        val routes = ArrayList<Geo>()
        val pins = ArrayList<Pin>()
        var root = false
        var name = ""
        var routeName = ""
        var trackName = ""
        var pointCount = 0
        val routePins = ArrayList<Pin>()
        var newSeg = true
        var point: Geo? = null
        var ptName = ""
        var note = ""
        var type = ""
        var parent = ""
        val parents = ArrayList<String>()
        val text = StringBuilder()
        while (true) {
            when (parser.nextToken()) {
                XmlPullParser.END_DOCUMENT -> break
                XmlPullParser.DOCDECL,
                XmlPullParser.ENTITY_REF -> {
                    require(parser.eventType != XmlPullParser.DOCDECL && parser.text != null) {
                        "GPX dengan deklarasi eksternal ditolak"
                    }
                    text.append(parser.text)
                }
                XmlPullParser.START_TAG -> {
                    require(parser.depth <= 32) { "Struktur GPX terlalu dalam" }
                    text.setLength(0)
                    parent = parents.lastOrNull().orEmpty()
                    val tag = parser.name
                    parents.add(tag)
                    if (parser.depth == 1) {
                        require(tag == "gpx") { "Berkas bukan GPX" }
                        root = true
                    }
                    when (tag) {
                        "trkseg",
                        "rte",
                        "trk" -> newSeg = true
                        "trkpt",
                        "rtept",
                        "wpt" -> {
                            require(
                                point == null && ++pointCount <= LIMIT
                            ) {
                                "Terlalu banyak titik atau GPX rusak"
                            }
                            val lat = parser.getAttributeValue(null, "lat")?.toDoubleOrNull()
                            val lon = parser.getAttributeValue(null, "lon")?.toDoubleOrNull()
                            require(lat != null && lon != null) { "Koordinat tidak lengkap" }
                            point = Geo(lat, lon, start = newSeg)
                            require(point.valid()) { "Koordinat di luar jangkauan peta" }
                            if (tag != "wpt") newSeg = false
                            ptName = ""
                            note = ""
                            type = ""
                        }
                    }
                }
                XmlPullParser.CDSECT,
                XmlPullParser.TEXT -> if (text.length < 4096) text.append(parser.text.take(4096))
                XmlPullParser.END_TAG -> {
                    val s = text.toString().trim()
                    val tag = parser.name
                    val p = point
                    if (p != null) {
                        when (tag) {
                            "name" -> ptName = s.take(160)
                            "desc" -> note = s.take(1600)
                            "type" -> type = s.take(60)
                            "time" ->
                                point =
                                    p.copy(
                                        time =
                                            runCatching { Instant.parse(s).toEpochMilli() }
                                                .getOrDefault(0)
                                    )
                            "ele" ->
                                point =
                                    p.copy(
                                        ele = s.toDoubleOrNull()?.takeIf { it in -1500.0..12000.0 }
                                    )
                            "estimated" ->
                                if (parser.namespace == NS) point = p.copy(estimated = s == "true")
                            "wpt",
                            "rtept",
                            "trkpt" -> {
                                val withEle =
                                    if (p.ele != null) p
                                    else
                                        elevation(p)?.let { p.copy(ele = it, estimated = true) }
                                            ?: p
                                when (tag) {
                                    "wpt" -> {
                                        require(pins.size < 3000) { "Maksimal 3.000 waypoint" }
                                        pins.add(
                                            Pin(
                                                ptName.ifBlank { "Titik ${pins.size+1}" },
                                                withEle,
                                                type.ifBlank { "Pos" },
                                                note,
                                            )
                                        )
                                    }
                                    "rtept" -> {
                                        routes.add(withEle)
                                        if (ptName.isNotBlank() && routePins.size < 3000)
                                            routePins.add(Pin(ptName, withEle, "Pos", note))
                                    }
                                    else -> tracks.add(withEle)
                                }
                                point = null
                            }
                        }
                    } else if (tag == "name" && s.isNotBlank()) {
                        if (parent == "metadata" || parent == "gpx") name = s.take(160)
                        if (parent == "trk" && trackName.isEmpty()) trackName = s.take(160)
                        if (parent == "rte" && routeName.isEmpty())
                            routeName = s.take(160)
                    }
                    parents.removeAt(parents.lastIndex)
                    parent = parents.getOrNull(parents.lastIndex - 1).orEmpty()
                    text.setLength(0)
                }
            }
        }
        fun usable(path: List<Geo>) = path.indices.any { i ->
            i > 0 && !path[i].start &&
                (path[i].lat != path[i-1].lat || path[i].lon != path[i-1].lon)
        }
        val hasTrack = usable(tracks)
        val points = when {
            hasTrack -> tracks
            usable(routes) -> routes
            else -> emptyList()
        }
        if (!hasTrack) pins.addAll(routePins.take(3000 - pins.size))
        val selectedName = if (hasTrack) trackName else routeName
        require(
            root &&
                parents.isEmpty() &&
                point == null &&
                (points.any { !it.start } || pins.isNotEmpty())
        ) {
            "GPX tidak memuat jalur atau waypoint yang bisa dibaca"
        }
        return Trail(selectedName.ifBlank { name }.ifBlank { fallback }, points, pins)
    }

    private fun xml(t: String) =
        t.filter { it >= ' ' || it == '\n' || it == '\t' }
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")

    fun write(trail: Trail, output: OutputStream) {
        val w = output.bufferedWriter()
        w.appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        w.appendLine(
            """<gpx version="1.1" creator="Haula" xmlns="http://www.topografix.com/GPX/1/1" xmlns:h="$NS">"""
        )
        fun point(tag: String, p: Geo, pin: Pin? = null) {
            w.append("""<$tag lat="${p.lat}" lon="${p.lon}">""")
            p.ele?.let { w.append("<ele>$it</ele>") }
            if (p.time > 0) w.append("<time>${Instant.ofEpochMilli(p.time)}</time>")
            if (pin != null)
                w.append(
                    "<name>${xml(pin.name)}</name><desc>${xml(pin.note)}</desc><type>${xml(pin.type)}</type>"
                )
            if (p.estimated) w.append("<extensions><h:estimated>true</h:estimated></extensions>")
            w.appendLine("</$tag>")
        }
        w.appendLine("<metadata><name>${xml(trail.name)}</name></metadata>")
        trail.pins.forEach { point("wpt", it.at, it) }
        if (trail.points.isNotEmpty()) {
            w.appendLine("<trk><name>${xml(trail.name)}</name><trkseg>")
            trail.points.forEachIndexed { i, p ->
                if (i > 0 && p.start) w.appendLine("</trkseg><trkseg>")
                point("trkpt", p)
            }
            w.appendLine("</trkseg></trk>")
        }
        w.appendLine("</gpx>")
        w.flush()
    }
}
