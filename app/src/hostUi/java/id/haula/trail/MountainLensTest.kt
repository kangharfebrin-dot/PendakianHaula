package id.haula.trail

import android.graphics.Bitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.*

@RunWith(AndroidJUnit4::class)
@Config(sdk=[34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MountainLensTest {
    private val at=Geo(-7.454,110.44)
    @Test fun rayMatchesDisplayedMeshAndWipeDoesNotMoveTheCamera() {
        val gps=RuntimeEnvironment.getApplication().store
        val grid=TerrainScene(requireNotNull(gps.terrain),at,3200.0,emptyList(),true)
        val head=FlightMarker(at,at,20.0)
        var view:GroundView?=null
        val pose=TerrainPose(-35f,65f,2.5f)
        fun paint(aspect:Boolean=false,wipe:Float=-1f):Bitmap = grid.render(pose,1.3f,TerrainRaster(380,320),
            landscape=true,flight=head,aspectMap=aspect,compare=wipe,lens={ view=it },hd=true)
        val normal=paint()
        val q=requireNotNull(view?.hit(.5f,.5f))
        assertTrue(distance(q,at)<.15)
        assertTrue(q.ele!=null && grid.inspect(q)?.second!=null)
        assertNull(view?.hit(-.1f,.2f))
        val slope=paint(true)
        assertFalse(normal.sameAs(slope))
        val bands=paint(false,.38f)
        assertTrue(distance(at,requireNotNull(view?.hit(.5f,.5f)))<.15)
        assertFalse(normal.sameAs(bands))
        val trial=grid.trial()
        assertTrue(trial.triangles>5000)
        normal.recycle();slope.recycle();bands.recycle()
    }
    @Test fun walkingRayCanMissSkyAndSeeGroundOnTheSameView() {
        val grid=TerrainScene(RuntimeEnvironment.getApplication().store.terrain!!,at,2400.0,emptyList(),true)
        var view:GroundView?=null
        val new=grid.aim(at,TourCamera(12f,5f,1f,true))
        assertTrue(new.tilt in -27f..33f)
        val b=grid.render(TerrainPose(12f,0f,1f),1f,TerrainRaster(320,400),
            landscape=true,flight=FlightMarker(at,at,348.0),walking=true,lens={view=it})
        assertNull(view?.hit(.5f,.002f))
        val down=view?.hit(.5f,.98f)
        assertNotNull(down)
        assertTrue(distance(at,down!!)<200)
        b.recycle()
    }
}
