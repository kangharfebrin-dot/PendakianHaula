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
