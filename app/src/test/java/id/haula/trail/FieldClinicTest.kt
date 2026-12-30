package id.haula.trail

import org.junit.Assert.*
import org.junit.Test

class FieldClinicTest {
    private val point = Geo(-7.4,110.4)
    @Test fun minuteOfChecksIncludesTheFirstAndLastOutageOnlyOnce() {
        val run = CanopyCheck(1,1000L,point)
        assertNull(run.result(60_999,1))
        run.add(point,8.0,999,1000)
        run.add(point,2.0,1500,14000)
        run.add(point,5.0,1200,1199)
        for (i in 4..54) {
            val t = 1000L+i*1000
            val p = projectPoint(point,0.0,if (i%2 == 0) 5.4 else 14.5)!!
            run.add(p,13.0,t,t)
            run.add(point,1.0,t+400,t+401)
        }
        run.add(point,60.0,56000,56000)
        run.add(point,4.0,61000,61000)
        val result = run.result(61_000,100)!!
        assertEquals(52,result.receivedSeconds)
        assertEquals(51,result.secondsWithFix)
        assertEquals(5,result.longestGap)
        assertEquals(4000L,result.firstMs)
        assertEquals(13.0,result.medianAccuracy!!,.0001)
        assertEquals(5.4,result.errorMedian!!,.01)
        assertEquals(9.1,result.scatter90!!,.01)
        assertEquals(10,result.cameraFloor)
        val saved = codec.encodeToString(FieldReading.serializer(),result)
        assertFalse(saved.contains("lat"))
        assertFalse(saved.contains("110.4"))
    }

    @Test fun movementAndMissingDataCannotCalibrateTheCamera() {
        val trial = CanopyCheck(1,0L,null)
        val empty = trial.result(60000,0)!!
        assertEquals(60,empty.longestGap)
        assertNull(empty.cameraFloor)
        assertNull(empty.errorMedian)
        repeat(60) { i ->
            trial.add(projectPoint(point,55.0,(i+1)*2.5)!!,15.0,i*1000L,i*1000L)
        }
        assertNull(trial.result(60000,0)!!.cameraFloor)
        val plane = MapPlane(point,18.0,0.0,512)
        val target = projectPoint(point,0.0,7.0)!!
        assertTrue(plane.needsGpsPan(target,12.0,1f))
        assertFalse(plane.needsGpsPan(target,12.0,1f,10))
        assertTrue(plane.needsGpsPan(target,3.0,1f,10))
        val test = ReceiverCheck()
        test.field=trial
        test.begin(1000L)
        assertNull(test.field)
    }

    @Test fun labelledCoverIsIndependentOfMotionAndNoFixIsInvented() {
        val h = Hike("Fixture").withCover(1,2000).withCover(1,3000).withCover(2,4000).withCover(0,6000)
        assertEquals(3,h.skyChanges.size)
        fun sample(time: Long, speed: Double?, accuracy: Double, reason: String="") =
            Sample(hike=h.id,lat=0.0,lon=0.0,time=time,accuracy=accuracy,altitude=null,speed=speed,reason=reason)
        val samples = listOf(sample(1000,null,4.0),sample(2000,1.2,5.0),sample(3000,1.0,12.0,"Diam"),
            sample(4000,.3,63.0,"Akurasi rendah"),sample(5000,1.0,34.0),sample(6000,null,0.0,"Akurasi rendah"))
        val p = receptionProfile(samples,h.skyChanges)
        assertEquals(listOf(2,2,2,2,2),p.map { it.total })
        assertEquals(listOf(1,2,1,2,1),p.map { it.usable })
        assertEquals(63.0,p.last().accuracy90!!,.01)
        assertEquals(0,receptionProfile(samples, emptyList()).last().total)
        assertEquals(h,h.copy(end=7000).withCover(2,8000).copy(end=0))
        val plain = codec.decodeFromString(Hike.serializer(),"""{"name":"3.4.0"}""")
        assertTrue(plain.powerLog.isEmpty() && plain.skyChanges.isEmpty())
        val oldProfile = codec.decodeFromString(Profile.serializer(),"{}")
        assertTrue(oldProfile.fieldChecks.isEmpty() && oldProfile.cameraFloor==0)
    }

    @Test fun chargeStudyExcludesNonComparableIntervalsAndAvoidsFalsePrecision() {
        val e = EnergyStudy()
        var log = emptyMap<Int,DrawLog>()
        fun sample(at: Long,band: Int=0, plugged: Boolean=false,charge: Int=3_000_000) =
            BatterySample(at,85,charge,plugged,true,band)
        e.reset(sample(0))
        log=e.update(log,sample(10000,charge=2_999_500))
        assertEquals(500L,log.getValue(0).microAh)
        assertNull(log.getValue(0).rate())
        e.mark(3)
        log=e.update(log,sample(20000,charge=2_999_000))
        assertEquals(10000L,log.getValue(4).millis)
        val before=log
        for (row in listOf(sample(30000,plugged=true),sample(40000),sample(100000),
            sample(110000,charge=3_100_000),sample(120000,charge=0).copy(level=-1))) {
            log=e.update(log,row)
        }
        assertEquals(before,log)
        e.reset(sample(200000,3,charge=-1))
        log=e.update(log,sample(210000,3,charge=-1).copy(level=84))
        assertEquals(0L,log.getValue(3).counterMs)
        assertEquals(1,log.getValue(3).levelDrop)
        assertNull(log.getValue(3).rate())
        assertNotNull(DrawLog(600000,0,1,600000,30000).rate())
        assertNotNull(DrawLog(1200000,0,3).rate())
        assertEquals(3,Live().signalBand(1000))
        for ((i,acc) in listOf(10.0,25.0,38.0).withIndex()) {
            val l = Live(fix=point,accuracy=acc,acceptedAt=1000)
            assertEquals(i,l.signalBand(2000))
            assertEquals(3,l.signalBand(50000))
        }
        val h = Hike("P").copy(powerLog=log,skyChanges=listOf(SkyChange(1,2)))
        assertEquals(h,codec.decodeFromString(Hike.serializer(),codec.encodeToString(Hike.serializer(),h)))
    }

    @Test fun budgetsReturnToFullQualityAndFramesUseTheActualDeadline() {
        val meter = FrameWindow(20)
        repeat(21) { meter.record((it+1)*1_000_000L,18_000_000,0L,if(it==0)5 else 0,it*100L) }
        val r=meter.summary()!!
        assertEquals(20.0,r.p95,.001)
        assertEquals(21,r.count)
        assertEquals(4,r.late)
        assertEquals(5L,r.dropped)
        assertEquals(2000L,r.heapPeak)
        meter.record(-1,0,0,2,1)
        meter.record(15_000_000,0,16_666_666,0,100)
        assertEquals(1,meter.summary()!!.estimates)
        assertEquals(7L,meter.summary()!!.dropped)
        val renderer=RenderBudget()
        fun size(moving:Boolean,free: Long=105) = renderer.choose(1220,2712,moving,4f,384,free,false,false)
        val detail=size(false)
        val base=size(true)
        repeat(2) { renderer.observe(43_000_000) }
        assertEquals(base,size(true))
        repeat(5) { renderer.observe(43_000_000) }
        assertEquals(2,renderer.level)
        assertTrue(size(true).height < base.height)
        assertEquals(detail,size(false))
        assertTrue(size(false,19).height < detail.height)
        repeat(24) { renderer.observe(15_000_000) }
        assertEquals(base,size(true))
        assertEquals(5,tabTones.values.distinct().size)
    }
}
