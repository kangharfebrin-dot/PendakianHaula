package id.haula.trail

import org.junit.Test
import org.junit.Assert.*
import java.time.Instant
import java.util.TimeZone

class ProtectionFourTest {
    private val now=1777112222000L
    private val h=Hike("Satu",started=now)
    private val points=List(8){ i->Geo(-7.0+i*.0001,110.0,if(i%2==0) null else 120.0,now+i*6000L,i==4) }

    @Test fun boundedCopySurvivesReopenAndOverwritesTheFirstPoint() {
        val path=java.nio.file.Files.createTempDirectory("haula-tail-check").toFile()
        try {
            val first=Breadcrumb(path)
            val points=(0..289).map {i -> Geo(-7+i*.0001,110.0,time=1000L+i*2000,start=i==73)}
            points.take(175).forEach {first.append(h,it)}
            first.flush()
            val second=Breadcrumb(path)
            assertEquals(175,second.read()?.points?.size)
            points.drop(175).forEach {second.append(h,it)}
            second.flush()
            val last=Breadcrumb(path)
            assertEquals(points.takeLast(256),last.read()?.points)
            last.forget()
            assertNull(last.read())
        } finally {path.listFiles()?.forEach {it.delete()};path.delete()}
    }

    @Test fun spareFileRejectsDamageAndOtherSessionsAndPreservesBoundaries() {
        val copy=TailCopy(h.id,h.started,points)
        val raw=encodeTail(copy)
        val result=decodeTail(raw)!!
        assertEquals(copy,result)
        assertTrue(result.belongsTo(h))
        assertFalse(result.belongsTo(h.copy(started=now+1)))
        assertTrue(result.route().first().start)
        assertTrue(result.route()[4].start)
        assertNull(decodeTail(raw.copyOf(90)))
        raw[raw.size-14]=4
        assertNull(decodeTail(raw))
        assertFalse(points.first().start)
    }

    @Test fun savedTrackFlagsPartialWritesAndDoesNotCallPausesOutages() {
        val data=h.copy(length=points.stats().distance,acceptedCount=points.size)
        assertTrue(data.inspectSaved(points).matching)
        assertEquals(1,data.inspectSaved(points).breaks)
        assertFalse(data.inspectSaved(points.dropLast(1)).matching)
        val out=points.mapIndexed { i,p->p.copy(time=p.time+if (i>3) 450000L else 0L) }
        assertEquals(0,data.inspectSaved(out).longGaps)
        assertEquals(1,data.inspectSaved(out.map {it.copy(start=false)}).longGaps)
        assertFalse(data.inspectSaved(out.reversed()).matching)
    }

    @Test fun chargeAndAmbiguousDataCannotYieldPlausibleForecast() {
        val sample=h.copy(startBattery=90,activeTime=3600000,length=3000.0)
        val p=predictPower(sample,80,6000.0,false)!!
        assertEquals(60,p.reserve)
        assertEquals(120,p.eta)
        assertFalse(p.limited)
        assertNull(predictPower(sample,89,1500.0,false))
        assertNull(predictPower(sample,80,1500.0,true))
        assertNull(predictPower(sample.copy(powerReset=true),80,1500.0,false))
        assertNull(predictPower(sample,80,Double.NaN,false))
        assertTrue(predictPower(sample,15,6000.0,false)!!.limited)
    }

    @Test fun checkInHonorsZoneAndRemainsUntilExplicitAcknowledgement() {
        val plan=Plan("P",date="2027-01-02")
        val wall=plan.deadline("2027-01-02",9*60,2)
        assertEquals(Instant.parse("2027-01-02T01:00:00Z").toEpochMilli(),wall!!)
        assertNull(plan.deadline("2027-01-01",400,1))
        val active=plan.copy(contactAt=wall,closed=true)
        val later=active.copy(contactAt=wall+900000)
        assertEquals(wall,listOf(later,active).nextContact()!!)
        assertFalse(active.needsCheckIn(wall-1))
        assertTrue(active.needsCheckIn(wall))
        assertFalse(active.copy(contactDone=true).needsCheckIn(wall))
        assertFalse(active.copy(contactAlerted=true).needsCheckIn(wall))
        assertEquals(later.contactAt,listOf(later,active.copy(contactAlerted=true)).nextContact()!!)
        assertNull(listOf(active.copy(contactDone=true),later.copy(template=true)).nextContact())
        assertEquals(0L,active.duplicate(false).contactAt)
    }

    @Test fun privacyRequiresExplicitFieldsAndDoesNotTruncateUnicode() {
        val p=Profile(name="Ayu",emergency="Kontak contoh",medical="Rahasia")
        val text=emergencyText(p,points.last(),true,false,false,false,"Uji é")
        assertEquals("Ayu\nUji é",text)
        assertFalse("Rahasia" in text)
        assertTrue("GPS terakhir" in emergencyText(p,points.last(),false,false,false,true,""))
        assertTrue(EmergencyCode.matrix("a".repeat(133)).size==1681)
        assertTrue(runCatching { EmergencyCode.matrix("é".repeat(67)) }.isFailure)
    }

    @Test fun readerReconstructsDataAndVerifiesBothParityBlocks() {
        // Independent read path, including BCH format ID, masking, UTF-8 and
        // the syndrome of each block at every expected Reed-Solomon root.
        for (s in listOf("Haula","Uji jalur • 1,3 km","x".repeat(133),"Gunung 🌄")) {
            val code=EmergencyCode.matrix(s)
            var format=0
            for (i in 0 until 15) {
                val index=if (i<8) 8*41+40-i else (26+i)*41+8
                if (code[index]) format=format or (1 shl i)
            }
            val unmasked=format xor 0x5412
            var b=unmasked
            for(i in 14 downTo 10) if (b and (1 shl i)!=0) b=b xor (0x537 shl (i-10))
            assertEquals(0,b)
            assertEquals(1,unmasked shr 13)
            val mask=(unmasked shr 10) and 7
            val stream=mutableListOf<Int>()
            for (band in 0..19) {
                val right=40-2*band-(if (band>16) 1 else 0)
                for (i in 0..40) for(x in right downTo right-1) {
                    val y=if (band%2==0) 40-i else i
                    if(x==6 || y==6 || x<9 && y<9 || x>=33 && y<9 || x<9 && y>=33 ||
                        x in 32..36 && y in 32..36) continue
                    val masks=listOf((x+y)%2,y%2,x%3,(x+y)%3,(y/2+x/3)%2,
                        x*y%6,(x*y%2+x*y%3)%2,((x+y)%2+x*y%3)%2)
                    stream.add(if (code[y*41+x] != (masks[mask]==0)) 1 else 0)
                }
            }
            assertEquals(1383,stream.size)
            val bytes=stream.take(1376).chunked(8).map { it.fold(0){ a,k->a*2+k } }
            val data=IntArray(136)
            for (part in 0..1) {
                val block=bytes.filterIndexed { i,_->i%2==part }
                fun twice(a:Int)=(a shl 1) xor if (a>=128) 285 else 0
                for (power in 0..17) {
                    var value=0
                    for (entry in block) {
                        repeat(power) { value=twice(value) }
                        value=value xor entry
                    }
                    assertEquals(0,value)
                }
                for(i in 0..67) data[i+part*68]=block[i]
            }
            assertEquals(0x71a4,(data[0] shl 8)+data[1])
            assertEquals(s,String(ByteArray(data[2]) { data[it+3].toByte() },Charsets.UTF_8))
        }
    }
}
