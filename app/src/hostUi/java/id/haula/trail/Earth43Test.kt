package id.haula.trail

import android.graphics.Bitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@Config(sdk=[34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Earth43Test {
    @Test fun texturesAreBoundedAndTheRegionalShaderUsesTheSameCentres() {
        val atlas=RuntimeEnvironment.getApplication().store.earth!!
        val cache=OrbitTextures(atlas)
        val map=cache.mosaics(4){}
        assertSame(map,cache.mosaics(4){error("cache miss")})
        for(t in atlas.region) {
            val p=atlas.read(t,4)
            val i=-1-t.id
            assertEquals(p.data[(p.h/2)*p.w+p.w/2],map.getPixel(i%4*p.w+p.w/2,i/4*p.h+p.h/2))
        }
        val view=SurfaceFilter.Program()
        val world=cache.world()
        assertSame(world,cache.world())
        assertNotNull(view.sample(world,480,640,OrbitCamera(level=2.7),.2f,map,OrbitLight(.2f,.8f,.5f)))
        cache.trim()
        assertFalse(map.isRecycled)
        assertNotSame(cache.mosaics(4){},map)
    }

    @Test fun warmupIsLimitedToOneNearbySheetWithRoomForTheNextFrame() {
        val atlas=checkNotNull(org.robolectric.RuntimeEnvironment.getApplication().store.earth)
        val target=atlas.areas.first().center
        val eye=OrbitCamera(target.lat,target.lon,8.2)
        assertNull(atlas.nextSheet(eye,51))
        val (tile,step)=checkNotNull(atlas.nextSheet(eye,175))
        assertTrue(tile.contains(target))
        assertEquals(1,step)
        assertNull(atlas.nextSheet(eye.copy(level=11.0),180))
        assertNull(atlas.nextSheet(eye.copy(lat=57.0),180))
        assertTrue(checkNotNull(atlas.nextSheet(eye.copy(level=1.0),180)).first.id<0)
    }

    @Test fun scratchNeverReusesPublishedImage() {
        val pool=DraftImage()
        val a=pool.take(128,192)
        assertSame(a,pool.take(128,192))
        pool.publish(a)
        assertNotSame(a,pool.take(128,192))
        assertFalse(a.isRecycled)
    }

    @Test fun tiltDoesNotShiftSourcePixelAndReliefStaysOptional() {
        val db=RuntimeEnvironment.getApplication().store
        val atlas=db.earth!!
        val center=atlas.areas.first { it.name.contains("Merbabu") || it.name.contains("Merapi") }.center
        val pose=OrbitCamera().panorama(center,4400.0).copy(roll=29.0,pitch=48.0)
        val size=OrbitSize(401,351)
        val work=OrbitRaster()
        val p=work.pixels(atlas,pose,size,false)
        val flat=work.pixels(atlas,pose.copy(pitch=0.0),size,false).clone()
        val lean=work.pixels(atlas,pose,size,false)
        val i=(size.height/2)*size.width+size.width/2
        assertEquals(flat[i],lean[i])
        assertNotEquals(flat[100],lean[100])
        assertTrue(shadeOrbit(p,size,pose,db.terrain!!,atlas.areas,enhance=true))
    }
}
