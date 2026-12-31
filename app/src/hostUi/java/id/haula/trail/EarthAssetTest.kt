package id.haula.trail

import org.junit.Test
import org.junit.Assert.*
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EarthAssetTest {
    @Test fun nativeShaderCompilesBothProgramsAndSoftwareCanvasUsesRealProjectedImage() {
        val ctx=ApplicationProvider.getApplicationContext<HaulaApp>()
        val atlas=checkNotNull(ctx.store.earth)
        val filter=SurfaceFilter()
        val program=SurfaceFilter.Program()
        val w=255
        val world=android.graphics.Bitmap.createBitmap(360,180,android.graphics.Bitmap.Config.ARGB_8888)
        world.eraseColor(android.graphics.Color.RED)
        val output=android.graphics.Bitmap.createBitmap(w,w,android.graphics.Bitmap.Config.ARGB_8888)
        val cpu=android.graphics.Bitmap.createBitmap(w,w,android.graphics.Bitmap.Config.ARGB_8888)
        val c=android.graphics.Canvas(output)
        val art=OrbitRaster()
        assertFalse(c.isHardwareAccelerated)
        try {
            val detail=program.sample(world,w,w,null,.22f)
            for (point in listOf(Geo(-15.0,-90.0),Geo(-10.0,100.0),Geo(70.0,121.0))) {
                val pose=OrbitCamera(point.lat,point.lon,level=0.0,roll=35.0)
                val sphere=program.sample(world,w,w,pose,0f)
                assertNotSame(detail,sphere)
                val data=art.pixels(atlas,pose,OrbitSize(w,w),false)
                cpu.setPixels(data,0,w,0,0,w,w)
                output.eraseColor(0)
                filter.draw(c,cpu,w,w,.22f,world,pose)
                assertEquals(0,output.getPixel(0,0))
                assertEquals(data[(w/2)*w+w/2],output.getPixel(w/2,w/2))
                assertTrue(cpu.sameAs(output))
                assertFalse(filter.sphereReady)
            }
        } finally { output.recycle();world.recycle();cpu.recycle() }
    }

    @Test fun everyImageDecodesAtTheRecordedGeographicBounds() {
        val ctx=ApplicationProvider.getApplicationContext<HaulaApp>()
        val atlas=checkNotNull(ctx.store.earth)
        assertEquals(53,atlas.areas.size)
        assertEquals(8,atlas.region.size)
        assertEquals(62,atlas.sheets.size)
        val world=atlas.read(atlas.world)
        assertEquals(2048,world.w)
        for(tile in atlas.sheets){
            val p=atlas.read(tile)
            assertTrue(p.data.all { it ushr 24 == 255 })
            assertTrue(p.data.asSequence().distinct().take(128).count()==128)
            if(!tile.summit)continue
            assertEquals(576,p.w)
            assertEquals(576,p.h)
            assertEquals(tile,atlas.area(tile.center))
            assertTrue(tile.flagged in 0..100)
            assertTrue(kotlin.math.abs(distance(Geo(tile.south,tile.center.lon),Geo(tile.north,tile.center.lon))-11520)<1)
            assertEquals(tile,atlas.drape(tile.center,3000.0)?.best(0f,0f)?.pixels?.tile)
        }
        assertNull(atlas.area(Geo(-6.2,106.8)))
        atlas.trim()
        assertEquals(576,atlas.read(atlas.areas[2]).w)
        AssetSlice(ctx.assets,"earth.bin").use { bytes->
            val header=bytes.bytes(0,8192)
            assertTrue(runCatching { AtlasHeader.read(header,bytes.size()-1) }.isFailure)
            header[0]=0
            assertTrue(runCatching { AtlasHeader.read(header,bytes.size()) }.isFailure)
        }
    }

    @Test fun globeAndSummitProjectionAgreeWithTheSameTexturePosition() {
        val ctx=ApplicationProvider.getApplicationContext<HaulaApp>()
        val atlas=checkNotNull(ctx.store.earth)
        val art=OrbitRaster()
        val frame=OrbitSize(351,741)
        val p=art.pixels(atlas,OrbitCamera(),frame,false)
        assertEquals(0,p[0])
        assertEquals(255,p[370*351+175] ushr 24)
        assertTrue(p.count {it!=0} in 75500..77800)
        for(t in atlas.areas.take(7)) {
            val pose=OrbitCamera().panorama(t.center,6300.0)
            val expected=atlas.read(t).at(t.center.lon,t.center.lat)
            val a=art.pixels(atlas,pose,frame,false)
            assertEquals(expected,a[370*351+175])
            assertTrue(a.all {it!=0})
        }
        val reg=art.pixels(atlas,OrbitCamera(level=1.3),frame,true)
        assertTrue(reg[350*351+150]!=0)
        var cancelled=false
        runCatching {art.pixels(atlas,OrbitCamera(),frame,true){cancelled=true;error("cancel")}}
        assertTrue(cancelled)
    }

    @Test fun fallbackUsesElevationWithoutPaintingOverThePhotoOrCreatingTerrainOffshore() {
        val ctx=ApplicationProvider.getApplicationContext<HaulaApp>()
        val atlas=checkNotNull(ctx.store.earth)
        val terrain=checkNotNull(ctx.store.terrain)
        val size=OrbitSize(351,541)
        val camera=OrbitCamera().panorama(atlas.areas[2].center,3600.0)
        val pixels=IntArray(351*541){0xff5a884f.toInt()}
        assertFalse(shadeOrbit(pixels,size,camera,terrain,atlas.areas))
        assertTrue(pixels.all {it==0xff5a884f.toInt()})
        assertTrue(shadeOrbit(pixels,size,camera,terrain,emptyList()))
        assertTrue(pixels.toSet().size>30)
        assertFalse(shadeOrbit(pixels,size,OrbitCamera(),terrain,emptyList()))
        val saved=pixels.copyOf()
        assertFalse(shadeOrbit(pixels,size,camera.copy(lat=40.0),terrain,emptyList()))
        assertArrayEquals(saved,pixels)
    }

    @Test fun repeatedTerrainFramesUseRealElevationAndRecoverAfterInterruptedSunlight() {
        val ctx=ApplicationProvider.getApplicationContext<HaulaApp>()
        val t=checkNotNull(ctx.store.terrain)
        val origin=Geo(-7.454,110.44)
        val path=listOf(origin,origin.copy(lat=origin.lat+.005))
        val scene=TerrainScene(t,origin,2600.0,path,true)
        val source=scene.surface(path).map { it.toList() }
        val raster=TerrainRaster(312,480,true)
        val sun=SunRay(69.0,10.0)
        val pose=TerrainPose(0f,20f,1.1f)
        fun draw(shadow:Int=2,angle:Float=0f)=scene.render(pose.copy(angle=angle),1f,raster,
            landscape=true,sun=sun,shadow=shadow,overlay=android.graphics.Picture())
        val original=draw()
        val noShade=draw(0)
        val light=draw(1)
        assertFalse(original.sameAs(noShade))
        assertFalse(original.sameAs(light))
        noShade.recycle()
        light.recycle()
        val data=IntArray(312*480)
        var soft=0
        val costs=LongArray(120)
        for (i in costs.indices) {
            val before=System.nanoTime()
            val b=draw(angle=i*3f)
            costs[i]=System.nanoTime()-before
            b.getPixels(data,0,312,0,0,312,480)
            assertTrue(data.any { it ushr 24==255 })
            soft+=data.count { (it ushr 24) in 1..254 }
            b.recycle()
        }
        assertTrue(soft>0)
        var checks=0
        assertThrows(java.util.concurrent.CancellationException::class.java) {
            scene.render(pose,1f,raster,landscape=true,sun=SunRay(271.0,28.0),shadow=2) {
                if (++checks==14) throw java.util.concurrent.CancellationException()
            }
        }
        val restored=draw()
        assertTrue(original.sameAs(restored))
        assertEquals(source,scene.surface(path).map { it.toList() })
        restored.recycle()
        original.recycle()
        costs.sort()
        println("Terrain rotation CPU 120 samples 312x480 median ${costs[59]/1e6} ms P95 ${costs[113]/1e6} ms P99 ${costs[118]/1e6} ms")
    }

    // Same original summit, photo and contour grid through every budget. Report CPU
    // time only. Robolectric cannot measure the display or the Motorola GPU.
    @Test fun movingAtlasKeepsTheTourAlignedAtEveryInteractiveResolution() {
        val app=ApplicationProvider.getApplicationContext<HaulaApp>()
        val terrain=checkNotNull(app.store.terrain)
        val at=Geo(-7.454243,110.439688)
        val route=listOf(projectPoint(at,225.0,700.0)!!,at,projectPoint(at,15.0,620.0)!!)
        val index=RouteIndex(route)
        val scene=TerrainScene(terrain,at,FLY_RADIUS,route,surroundings=true)
        val drape=checkNotNull(app.store.earth?.drape(at,scene.radius))
        val surface=scene.surface(route).map { it.toList() }
        val heap=Runtime.getRuntime()
        for (edge in listOf(480,540,720,900,960)) {
            val size=TerrainRaster.fit(1220,2712,true,1.55f,true,edge)
            assertTrue(kotlin.math.abs(size.height-edge)<=1)
            val samples=LongArray(100)
            val single=LongArray(100)
            val compare=edge>=720
            val centre=mutableSetOf<Int>()
            var peak=0L
            for (i in -16 until samples.size) {
                val t=i.coerceAtLeast(0)
                val point=index.point(0.25+t/66.0)
                val pose=TerrainPose(-66f+t*1.5f,42f,1.55f)
                val marker=index.marker(point,null)
                val refInk=android.graphics.Picture()
                val started=System.nanoTime()
                val reference=if(compare) scene.render(pose,1f,size,landscape=true,flight=marker,
                    drape=drape,overlay=refInk,hd=true,uiScale=3f*size.width/1220f) else null
                if (compare && i>=0) single[i]=System.nanoTime()-started
                val whenReady=System.nanoTime()
                val ink=android.graphics.Picture()
                val image=scene.render(pose,1f,size,landscape=true,flight=marker,
                    drape=drape,overlay=ink,hd=true,uiScale=3f*size.width/1220f,parallel=true)
                if (i>=0) samples[i]=System.nanoTime()-whenReady
                if (reference!=null) {
                    assertTrue("Surface mismatch at $edge px frame $i",reference.sameAs(image))
                    reference.recycle()
                }
                peak=maxOf(peak,heap.totalMemory()-heap.freeMemory())
                assertEquals(size.width,ink.width)
                assertEquals(size.height,ink.height)
                val x=size.width/2
                val y=size.height/2
                val photo=image.getPixel(x,y)
                assertEquals(255,photo ushr 24)
                centre.add(photo)
                if (i>=0 && i%20==0) {
                    val layer=android.graphics.Bitmap.createBitmap(size.width,size.height,android.graphics.Bitmap.Config.ARGB_8888)
                    android.graphics.Canvas(layer).drawPicture(ink)
                    if (reference!=null) {
                        val expected=android.graphics.Bitmap.createBitmap(size.width,size.height,android.graphics.Bitmap.Config.ARGB_8888)
                        android.graphics.Canvas(expected).drawPicture(refInk)
                        assertTrue("Tour overlay changed at $edge px frame $i",expected.sameAs(layer))
                        expected.recycle()
                    }
                    var hits=0
                    for (u in x-15..x+15) for (v in y-15..y+15)
                        if (layer.getPixel(u,v)==0xff6130ba.toInt()) hits++
                    assertTrue("Missing tour marker at $edge px frame $i",hits>0)
                    layer.recycle()
                }
                image.recycle()
            }
            assertTrue(centre.size>10)
            samples.sort()
            single.sort()
            if(compare) println("Atlas serial CPU ${size.width}x${size.height} n=100 median ${single[49]/1e6} ms P95 ${single[94]/1e6} ms P99 ${single[98]/1e6} ms")
            println("Atlas tour CPU ${size.width}x${size.height} n=100 median ${samples[49]/1e6} ms P95 ${samples[94]/1e6} ms P99 ${samples[98]/1e6} ms JVM peak ${peak shr 20} MiB")
        }
        // Cancel during the two disjoint spans. The exact next image must be
        // complete even if the auxiliary worker was in the middle of a row.
        val sharp=TerrainRaster(1001,821)
        val near=TerrainPose(138f,32f,4.5f)
        val expected=scene.render(near,1f,sharp,landscape=true,drape=drape)
        var checks=0
        assertThrows(java.util.concurrent.CancellationException::class.java) {
            scene.render(near.copy(angle=222f),1f,sharp,landscape=true,drape=drape,parallel=true) {
                if (++checks==scene.n+154) throw java.util.concurrent.CancellationException()
            }
        }
        val restored=scene.render(near,1f,sharp,landscape=true,drape=drape,parallel=true)
        assertTrue(expected.sameAs(restored))
        expected.recycle()
        restored.recycle()
        assertEquals(surface,scene.surface(route).map { it.toList() })
    }

    @Test fun photographyRespectsSlopeMaskDrapeAndRecordedGeometry() {
        val ctx=ApplicationProvider.getApplicationContext<HaulaApp>()
        val atlas=checkNotNull(ctx.store.earth)
        val t=atlas.areas[2]
        val p=t.center
        val points=listOf(p,p.copy(lat=p.lat-.008))
        val terrain=checkNotNull(ctx.store.terrain)
        val scene=TerrainScene(terrain,p,3250.0,points,true)
        val cover=checkNotNull(atlas.drape(p,scene.radius))
        val prev=scene.surface(points).map {it.toList()}
        val size=TerrainRaster(440,320)
        fun view(d:EarthDrape?,slopes:Boolean) = scene.render(TerrainPose(),1f,size,landscape=true,contours=true,slopeMap=slopes,drape=d)
        val a=view(null,false)
        val b=view(cover,false)
        assertFalse(a.sameAs(b))
        assertTrue(view(null,true).sameAs(view(cover,true)))
        assertEquals(prev,scene.surface(points).map {it.toList()})
        assertTrue(view(null,false).sameAs(a))
    }
}
