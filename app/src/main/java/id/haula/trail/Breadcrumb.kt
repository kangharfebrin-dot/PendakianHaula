package id.haula.trail

import kotlin.math.*
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.io.*
import java.util.zip.CRC32

/** One bounded emergency copy in the app-private, non-backup directory.
 * Written by the same ordered IO worker as Room, to an independent file.
 * No labels, identity, photos, medical details or rejected GPS readings. */
internal data class TailCopy(val id:String,val started:Long,val points:List<Geo>) {
    fun belongsTo(h:Hike)=h.id==id && started==h.started
    fun route()=points.mapIndexed { i,p->if(i==0) p.copy(start=true) else p }
}
internal fun encodeTail(tail:TailCopy):ByteArray {
    require(tail.points.size in 1..256)
    val raw=ByteArrayOutputStream()
    val out=DataOutputStream(raw)
    out.writeInt(0x48415431)
    out.writeUTF(tail.id)
    out.writeLong(tail.started)
    out.writeInt(tail.points.size)
    tail.points.forEach { p->
        require(p.valid())
        out.writeDouble(p.lat);out.writeDouble(p.lon);out.writeDouble(p.ele ?: Double.NaN)
        out.writeLong(p.time);out.writeBoolean(p.start);out.writeBoolean(p.estimated)
    }
    out.writeLong(CRC32().apply { update(raw.toByteArray()) }.value)
    return raw.toByteArray()
}
internal fun decodeTail(raw:ByteArray):TailCopy?=runCatching {
    require(raw.size in 54..16384)
    val data=DataInputStream(ByteArrayInputStream(raw))
    require(data.readInt()==0x48415431)
    val id=data.readUTF()
    val start=data.readLong()
    val count=data.readInt()
    require(count in 1..256)
    val points=List(count) {
        val lat=data.readDouble()
        val lon=data.readDouble()
        val h=data.readDouble()
        Geo(lat,lon,h.takeUnless { it.isNaN() },data.readLong(),data.readBoolean(),data.readBoolean())
            .also { require(it.valid()) }
    }
    require(data.available()==8 && data.readLong()==CRC32().apply { update(raw,0,raw.size-8) }.value)
    TailCopy(id,start,points)
}.getOrNull()

internal class Breadcrumb(folder:File) {
    private val file=File(folder,"haula-tail-v1.bin")
    private val staging=File(folder,"haula-tail-v1.bin.new")
    private var id=""
    private var start=0L
    private var saved=-1L
    private var dirty=false
    private val recent=ArrayDeque<Geo>()
    @Synchronized fun read():TailCopy? = try {
        if (file.length() !in 54L..16384L) null else decodeTail(file.readBytes())
    } catch (_:IOException) { null }

    @Synchronized fun forget() {
        Files.deleteIfExists(staging.toPath())
        Files.deleteIfExists(file.toPath())
        id=""
        recent.clear()
        saved=-1
        dirty=false
    }

    @Synchronized fun append(h:Hike,p:Geo,force:Boolean=false) {
        if (id!=h.id || start!=h.started) {
            val old=read()?.takeIf { it.belongsTo(h) }
            recent.clear()
            if (old!=null) recent.addAll(old.points)
            id=h.id;start=h.started;saved=-1
        }
        if (recent.lastOrNull()!=p) {
            if (recent.size>=256) recent.removeFirst()
            recent.addLast(p)
            dirty=true
        }
        if (force || p.start || saved<0 || p.time-saved !in 0L..14_999L) flush()
    }

    @Synchronized fun flush() {
        if (!dirty || recent.isEmpty()) return
        val bytes=encodeTail(TailCopy(id,start,recent.toList()))
        // Same private directory, fsync before replacement. Android AtomicFile
        // can log a failed rename without throwing. A failed replacement must
        // instead leave the older copy intact and surface a retryable warning.
        try {
            FileOutputStream(staging).use { tmp->
                tmp.write(bytes)
                tmp.fd.sync()
            }
            Files.move(staging.toPath(),file.toPath(),StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE)
            check(file.length()==bytes.size.toLong())
            saved=recent.last().time
            dirty=false
        } finally {
            if (staging.exists()) staging.delete()
        }
    }
}

internal data class TrackCheck(val count:Int,val breaks:Int,val longGaps:Int,val clockErrors:Int,
    val length:Double,val difference:Double,val countMatches:Boolean) {
    val matching get()=countMatches && difference<=1 && clockErrors==0 && count>0
}

/** Compare actual stored rows, not screen points. Explicit pauses are not outages. */
internal fun Hike.inspectSaved(points:List<Geo>):TrackCheck {
    var gaps=0
    var backwards=0
    for(i in 1..points.lastIndex) {
        val p=points[i]
        if (p.start) continue
        val dt=p.time-points[i-1].time
        if (dt<=0) backwards++
        if (dt>180000) gaps++
    }
    val stats=points.stats()
    return TrackCheck(points.size,max(0,stats.segments-1),gaps,backwards,stats.distance,
        abs(stats.distance-length),acceptedCount==null || acceptedCount==points.size)
}

internal data class PowerArrival(val minutes:Int,val reserve:Int,val eta:Int) {
    val limited get()=eta>=minutes || reserve<=10
}
internal fun predictPower(h:Hike,battery:Int,left:Double,charging:Boolean):PowerArrival? {
    if (charging || h.powerReset || h.startBattery !in 1..100 || battery !in 1..100 ||
        h.activeTime<600000L || h.length<250 || !left.isFinite() || left<0) return null
    val drop=h.startBattery-battery
    if (drop<2) return null
    val minutes=h.activeTime/60000.0
    val eta=left*minutes/h.length
    if (eta !in 0.0..14400.0) return null
    return PowerArrival((minutes*battery/drop).toInt(),(battery-eta*drop/minutes).roundToInt(),ceil(eta).toInt())
}
