package id.haula.trail

import kotlin.math.*
import org.junit.Assert.*
import org.junit.Test

class Visual42Test {
    @Test fun everyViewportParityCentresNativeTrailsOnWholePixels() {
        for (w in 388..391) for (h in 748..751) {
            val minSide = turnSpan(w,h)
            for (factor in listOf(1.15,1.23,1.4)) for (side in listOf(w,h)) {
                val buffer = turnExtent(side,minSide,factor)
                assertTrue(buffer >= max(minSide,(side * factor).toInt()))
                assertEquals(0,(buffer-side) % 2)
            }
        }
        assertEquals(864,turnExtent(390,863,1.15))
        assertEquals(864,turnExtent(750,863,1.15))
    }

    @Test fun codeCellShowsPhysicalEdgesAndKeepsPrecisionForSmallAreas() {
        val base = requireNotNull(codeCell("6PH57VP3+PR"))
        val fine = requireNotNull(codeCell("6PH57VP3+PR22222"))
        val main = codeBoxSize(base.corners)
        assertTrue(main,main.startsWith("Sel ≈ 13,") && main.contains(" × 13,") && main.endsWith(" m"))
        val small = codeBoxSize(fine.corners)
        assertTrue(small,small.endsWith(" cm"))
        assertFalse(small,small.contains(" 0,0"))
        assertEquals("",codeBoxSize(listOf(base.center)))
        assertEquals("",codeBoxSize(List(4){base.center}))
    }

    @Test fun rotationReserveCoversTheDiagonalAndLeavesSpaceForRecording() {
        val mb=1L shl 20
        for ((w,h) in listOf(390 to 750, 1220 to 2450, 2450 to 1220)) {
            assertTrue(canReserveTurn(w,h,256*mb,176*mb))
            val side=turnSpan(w,h)
            for (angle in 0..359) {
                val c=abs(cos(angle*RAD)); val s=abs(sin(angle*RAD))
                assertTrue(side>=w*c+h*s && side>=h*c+w*s)
            }
            assertFalse(canReserveTurn(w,h,256*mb,80*mb))
        }
        assertFalse(canReserveTurn(1220,2450,128*mb,126*mb))
        assertFalse(canReserveTurn(0,720,512*mb,352*mb))
        assertFalse(canReserveTurn(8192,8192,512*mb,352*mb))
    }

    @Test fun backStackNeverConfusesTwoToursOrPassesAcrossTheSamePoint() {
        val a=Geo(-7.4,110.42)
        val b=Geo(-7.401,110.43)
        val points=listOf(a,b,a,b)
        val index=RouteIndex(points)
        val player=RoutePlayer(index.point(2.25),6).also {
            it.route=index;it.loop=true;it.reverse=true;it.autoPause=true;it.legOnly=0
        }
        val transfer=TourTransfer()
        transfer.capture(player)
        assertArrayEquals(doubleArrayOf(2.25,6.0,1.0,1.0,0.0,1.0),
            requireNotNull(transfer.take(RouteIndex(points.toList()))),1e-12)
        assertNull(transfer.take(RouteIndex(points.reversed())))
        player.start(false)
        assertTrue(player.playing)
        assertFalse(player.following)
        player.stop()
    }

    @Test fun offscreenLocationRemainsClearOfMapControlsInBothOrientations() {
        for ((w,h) in listOf(320 to 570,390 to 750,740 to 306,1080 to 2000)) {
            val dp=if(w>1000) 3f else 1f
            val cx=w*.5f; val cy=h*.5f
            for(immersive in listOf(false,true)) {
                for(i in 0..359 step 3) {
                    val dx=4000*kotlin.math.cos(i*RAD).toFloat()
                    val dy=4000*kotlin.math.sin(i*RAD).toFloat()
                    val f=edgeForControls(dx,dy,cx,cy,dp,immersive)
                    assertTrue(f>0 && f<1)
                    val x=cx+dx*f; val y=cy+dy*f
                    assertTrue(x>=82*dp && x<=w-82*dp)
                    assertTrue(y>=30*dp && y<=h-30*dp)
                    if (i==180 && w==740) assertTrue(x>=160f)
                }
            }
        }
    }

    private val path=listOf(
        Geo(-7.46,110.44,2000.0,1000),Geo(-7.45,110.44,2120.0,2000),
        Geo(-7.45,110.44,2120.0,3000),Geo(-7.46,110.44,2000.0,5000),
        Geo(-7.65,110.50,1820.0,10000,true),Geo(-7.64,110.51,1900.0,11000))
    private val route=RouteIndex(path)
    @Test fun distantGpsApproachLandsInsideViewportWithoutIntermediateCrossCountryFrames() {
        val target=Geo(-7.4,110.4)
        for(a in listOf(0.0,-45.0,137.0)) {
            val from=MapPlane(Geo(-1.5,127.0),4.0,a,355)
            val landed=from.landing(target,16.0,360,740)
            assertTrue(landed.fits(target,360,740))
            assertEquals(50.4,hypot(landed.px(target),landed.py(target)),.02)
            assertEquals(a,landed.angle,0.0)
            assertTrue(distance(target,landed.towards(target,.5).center)<distance(target,landed.center))
            assertEquals(target,landed.towards(target,1.0).center)
        }
    }

    @Test fun rawGpsPositionIsIndependentOfRotatedViewport() {
        val here=path[1]
        for(a in listOf(0.0,23.0,90.0,-157.0)) {
            val p=MapPlane(path[0],17.75,a,383)
            val x=p.px(here).toFloat()
            val y=p.py(here).toFloat()
            val f=edgeFraction(x,y,130f,280f)
            assertTrue(f in 0f..1f)
            assertEquals(1f,max(abs(x*f)/130,abs(y*f)/280),.0001f)
            assertTrue(distance(here,p.at(x.toDouble(),y.toDouble()))<.01)
        }
        assertEquals(1f,edgeFraction(1f,2f,130f,240f),0f)
        assertEquals("2 jam",fixAge(7211))
        assertEquals("1 hari",fixAge(86400))
    }
    @Test fun reverseHandlesOverlapLimitAndGaps() {
        val rev=PlaybackClock(route,null,route.point(0.0),reverse=true)
        assertEquals(route.last,rev.point.index,0.0)
        var last=rev.point
        var bridged=false
        for(i in 0..5000) {
            val p=rev.frame(i*50_000_000L,4.0)
            assertTrue(p.index<=last.index)
            if (p.segment!=last.segment) {
                assertEquals(4.0,last.index,0.0)
                assertEquals(3.0,p.index,0.0)
                bridged=true
            }
            last=p
        }
        assertTrue(bridged && rev.done)
        assertEquals(0.0,last.index,0.0)
        assertEquals(path,route.points)
    }
    @Test fun replayUsesFileTimeIncludingStationaryWaits() {
        assertTrue(route.timed)
        val leg=route.segment(0)
        val c=PlaybackClock(route,leg,leg.start,realtime=true)
        for(i in 0..8) {
            val p=c.frame(i*500_000_000L,1.0)
            assertEquals(1000L+i*500,p.at.time)
            if(i==3) assertEquals(1.5,p.index,.0001)
        }
        assertTrue(c.done)
        val rev=PlaybackClock(route,leg,leg.start,true,true)
        for(i in 0..8) assertEquals(5000L-i*500,rev.frame(i*500_000_000L,1.0).at.time)
        assertTrue(rev.done)
        assertFalse(RouteIndex(path.map { it.copy(time=0) }).timed)
        assertFalse(RouteIndex(path.map { it.copy(time=4) }).timed)
    }
    @Test fun directResumeKeepsWhichSideOfAnOverlap() {
        val a=route.point(1.0)
        val b=route.point(2.0)
        assertEquals(a.along,b.along,0.0)
        assertNotEquals(a.at.time,b.at.time)
        assertEquals(b,route.point(Double.fromBits(b.index.toBits())))
        assertEquals(route.bookmarkKey,RouteIndex(path.toList()).bookmarkKey)
        assertNotEquals(route.bookmarkKey,RouteIndex(path.reversed()).bookmarkKey)
        assertEquals(0,route.ahead(b,false,50000.0).segment)
        assertEquals(1,route.ahead(route.point(4.0),true,50000.0).segment)
    }
    @Test fun qualityFollowsMemoryHeatAndSustainedCosts() {
        val budget=RenderBudget()
        fun detail(g:Graphics,low:Boolean=false,free:Long=170) =
            budget.choose(1220,2712,true,2f,384,free,false,low,g.detail(low))
        val g=Graphics()
        assertTrue(abs(detail(g).height-720)<=1)
        assertTrue(abs(detail(g.copy(quality=4)).height-960)<=1)
        assertTrue(detail(g,true).height in 480..600)
        assertTrue(detail(g,false,28).height<=480)
        repeat(12){budget.observe(12_000_000)}
        assertTrue(detail(g).height>=899)
        repeat(6){budget.observe(58_000_000)}
        assertTrue(detail(g).height<550)
        assertEquals(33L,g.intervalMs(true))
        assertEquals(16L,g.intervalMs(false))
        assertEquals(33L,g.copy(fps=1).intervalMs(false))
        val low=orbitSize(1220,2712,true,false,1)
        val high=orbitSize(1220,2712,true,false,4)
        assertTrue(high.width>low.width && high.height>low.height)
    }
    @Test fun longGpxCullingPreservesCrossingEdgesAndSource() {
        val p=List(50000){ i-> Geo(-7.42,105.0+i*.0002) }
        val blocks=OrbitBlocks(p)
        var n=0
        var hit=false
        blocks.visible(OrbitCamera(-7.42,110.0,13.0),390,820) { a,b->
            if (a<=25000 && b>25000) hit=true
            n+=b-a
        }
        assertTrue(hit)
        assertTrue(n<2000)
        val sparse=List(192) { Geo(-7.42,if(it<96)109.0 else 111.0) }
        var kept=false
        OrbitBlocks(sparse).visible(OrbitCamera(-7.42,110.0,13.0),390,820){a,b-> if(a<=95 && b>=97)kept=true }
        assertTrue(kept)
        assertEquals(50000,p.size)
    }
    @Test fun cameraUsesDistinctPerspectivesAndReverseBearing() {
        val p=route.point(.45)
        val choices=(1..4).map { route.tour(p,it,1f)!! }
        assertEquals(4,choices.distinct().size)
        assertTrue(choices[1].walking)
        assertEquals(180.0,abs(signedAngle(choices[1].angle-route.tour(p,2,1f,true)!!.angle.toDouble())),.1)
        assertNull(route.tour(p,0,1f))
        assertEquals(6,cameraNames.size)
        assertEquals(.5,playRates[Graphics().rate],0.0)
    }
    @Test fun reverseOnShortLegUsesTheReverseBearingAndNeverLooksPastABreak() {
        val begin=Geo(-7.45,110.41)
        val tiny=RouteIndex(listOf(begin,projectPoint(begin,73.0,1.5)!!,
            projectPoint(begin,210.0,450.0)!!.copy(start=true),begin))
        val p=tiny.point(.5)
        val out=tiny.tour(p,2,1f)!!
        val back=tiny.tour(p,2,1f,true)!!
        assertEquals(-73.0,out.angle.toDouble(),.1)
        assertEquals(180.0,abs(signedAngle(back.angle.toDouble()-out.angle)),.1)
    }

    @Test fun mountainOrbitKeepsRealSummitInViewWithoutCumulativeDrift() {
        val initial=OrbitCamera(-7.45,110.44,12.0,-23.0)
        assertEquals(initial,initial.orbit(0.0))
        val p=DoubleArray(2)
        for (step in 1..1600) {
            val sec=step*.1
            val cam=initial.orbit(sec)
            assertTrue(OrbitProjection(cam,1.0).locate(initial.center,p))
            assertEquals(0.0,p[0],1e-9)
            if(sec>=1.2) assertEquals(-.115,p[1],1e-9)
            if(sec>40 && step%400==0) {
                assertTrue(distance(cam.center,initial.orbit(40.0).center)<.001)
            }
        }
        assertTrue(distance(initial.orbit(10.0).center,initial.orbit(30.0).center)>500)
    }

    @Test fun terrainRejoinUsesShortTurnAndRejectsRemoteOrBrokenLegs() {
        val start=TerrainPose(175f,31f,2f,.2f,-.15f)
        val end=TerrainPose(-175f,68f,3f)
        val item=route.point(.17)
        val first=TerrainReturn(start,path.first(),0)
        assertEquals(start,first.view(end))
        val mid=first.copy(progress=.5f)
        assertEquals(180f,abs(mid.view(end).angle),.01f)
        assertEquals(2.5f,mid.view(end).zoom,.001f)
        assertTrue(distance(mid.pivot(item),item.at)<distance(path.first(),item.at))
        val next=route.point(4.5)
        assertEquals(next.at,mid.pivot(next))
        assertEquals(next.at,mid.copy(segment=1).pivot(next))
        assertEquals(end,first.copy(progress=1f).view(end))
    }

    @Test fun automaticPauseStopsAtRealPostInEitherDirectionAndResumesWithoutRetrigger() {
        val r=RouteIndex(listOf(path[0],path[1]))
        val post=r.point(.37)
        val midway=Milestone(Pin("Pos uji",post.at),post.along,0,0)
        var stamp=0L
        val timer=object: androidx.compose.runtime.MonotonicFrameClock {
            override suspend fun <R> withFrameNanos(onFrame:(Long)->R):R {
                stamp+=20_000_000L
                check(stamp<120_000_000_000L)
                return onFrame(stamp)
            }
        }
        for (back in listOf(false,true)) {
            val player=RoutePlayer(r.point(if(back) r.last else 0.0),1).also {
                it.route=r;it.checkpoints=listOf(midway);it.autoPause=true;it.reverse=back
            }
            fun play() {
                player.start(true)
                kotlinx.coroutines.runBlocking(timer) { player.run(PlaybackClock(r,null,player.head.value,back)) }
            }
            play()
            assertFalse(player.playing)
            assertEquals(midway,player.nextCheck)
            assertEquals(post.index,player.head.value.index,.000001)
            play()
            assertEquals(if(back)0.0 else r.last,player.head.value.index,0.0)
        }
    }

    @Test fun oneHourVirtualPlaybackSurvivesAllRatesRepeatedLegsAndDirectionChanges() {
        val original=path.toList()
        var clock=PlaybackClock(route,null,route.point(0.0))
        var rate=0
        var completed=0
        repeat(216000) { n->
            if(clock.done || n%4500==0) {
                if(clock.done) completed++
                rate=n/4500%playRates.size
                val backwards=(n/4500/playRates.size)%2==1
                clock=PlaybackClock(route,null,clock.point,backwards,rate==7)
            }
            val p=clock.frame(n*16_666_667L,playRates[rate])
            assertTrue(p.at.valid())
            assertTrue(p.index in 0.0..route.last)
            assertTrue(p.index<=3.0 || p.index>=4.0)
            assertTrue(p.segment in 0..1)
        }
        assertTrue(completed>100)
        assertEquals(original,path)
    }

    @Test fun transformedTileCanReactImmediatelyWhileRealDetailIsStillPending() {
        val window=FrameWindow(16)
        val tiles=TileFrames(window)
        window.record(4_000_000,16_666_667,0,0,1)
        fun start(x:Double,ms:Long) = tiles.begin(15,x,14.0,390,820,ms*1_000_000)
        start(1.0,1)
        tiles.missing()
        tiles.publish(2_000_000)
        tiles.drawn(0,3_000_000,3)
        tiles.drawn(5,12_000_000,12) // same image translated by the drag
        assertTrue(window.summary()!!.images.contains("7 ms"))
        assertTrue(window.summary()!!.images.contains("1 gambar baru"))
        assertFalse(window.summary()!!.images.contains("gambar detail"))
        start(2.0,23) // old waiting time must not move to another viewport
        tiles.missing()
        tiles.publish(24_000_000)
        tiles.drawn(0,25_000_000,25)
        start(2.0,100)
        tiles.publish(113_000_000)
        tiles.drawn(0,114_000_000,114)
        val text=window.summary()!!.images
        assertTrue(text.contains("3 gambar baru"))
        assertTrue(text.contains("gambar detail 91"))
        assertTrue(text.contains("P99 91"))
    }

    @Test fun renderMetricsSeparateTouchAndFreshFrames() {
        val window=FrameWindow(100)
        for(i in 1L..100)window.record(i*1_000_000,16_000_000,0,0,1024)
        for(i in 1L..10)repeat(3) {window.picture(i,20_000_000,true,i*100,i*40_000_000,i*100+15)}
        val summary=window.summary()!!
        assertEquals(99.0,summary.p99,0.0)
        assertTrue(summary.images.contains("10 gambar baru"))
        assertTrue(summary.images.contains("15 ms"))
        assertEquals(7,MapTask.entries.size)
    }
}
