package id.haula.trail

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.mapsforge.map.android.graphics.AndroidGraphicFactory
import org.mapsforge.map.layer.queue.Job
import org.mapsforge.core.model.Point
import org.mapsforge.core.model.Tile
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.roundToInt

@RunWith(AndroidJUnit4::class)
@Config(sdk=[34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Map43DrawingTest {
    private val anchor=MapPlane(Geo(-7.454,110.44),15.0,0.0,256)

    @Test fun vectorFootpathsSurviveTwoLevelsOfZoomUntilMorePreciseTilesArrive() {
        val basis=MapPlane(Geo(0.0,0.0),14.0,0.0,256)
        val n=1 shl 13
        val source=org.mapsforge.map.datastore.MapReadResult()
        val path=org.mapsforge.map.datastore.Way(0,listOf(org.mapsforge.core.model.Tag("highway","path")),
            arrayOf(arrayOf(basis.at(-51.0,7.0).ll(),basis.at(51.0,7.0).ll())),null)
        source.ways.add(path)
        val lines=TrailLines(1f)
        for(dx in -1..0) lines.collect(Tile(n+dx,n,14,256),source)
        val surface=Bitmap.createBitmap(512,512,Bitmap.Config.ARGB_8888)
        val canvas=Canvas(surface)
        fun show(p:MapPlane,x:Double,y:Double):Int {
            val w=basis.at(x,y)
            return surface.getPixel((256+p.px(w)).roundToInt(),(256+p.py(w)).roundToInt())
        }
        try {
            for(z in listOf(14.0,14.75,15.8,16.0,16.4)) {
                val p=basis.copy(zoom=z,angle=37.5*z)
                surface.eraseColor(0)
                lines.screen(canvas,p,512,512,false,true)
                for(x in listOf(-28.0,-12.0,12.0,28.0)) {
                    assertNotEquals("Missing path at $z ($x)",0,show(p,x,7.0))
                    assertEquals(0,show(p,x,15.0))
                }
            }
            lines.collect(Tile(n*4,n*4,16,256),org.mapsforge.map.datastore.MapReadResult())
            surface.eraseColor(0)
            val p=basis.copy(zoom=16.0,angle=-40.0)
            lines.screen(canvas,p,512,512,true,true)
            assertEquals("Native tile must displace the old path",0,show(p,18.0,7.0))
            assertNotEquals(0,show(p,-18.0,7.0))
        } finally { surface.recycle() }
    }

    @Test fun elevationNumeralsStayUprightAndDisappearWhenHidden() {
        val layer=MapLegend(contours=listOf(ContourStamp(anchor.x,anchor.y,"2325")))
        val bitmap=Bitmap.createBitmap(300,300,Bitmap.Config.ARGB_8888)
        val canvas=Canvas(bitmap)
        val view=MapInk(1f)
        val shown=Scene(Profile(showContours=true))
        fun pixels(p:MapPlane,s:Scene):IntArray {
            bitmap.eraseColor(0)
            view.draw(canvas,layer,p,s,300,300,300,300,false)
            return IntArray(90000).also { bitmap.getPixels(it,0,300,0,0,300,300) }
        }
        try {
            val flat=pixels(anchor,shown)
            assertTrue(flat.count { it!=0 }>45)
            for(a in 1..13) assertArrayEquals(flat,pixels(anchor.copy(angle=a*26.0,zoom=12+a*.57),shown))
            assertTrue(pixels(anchor,Scene(Profile(showContours=false))).none { it!=0 })
            assertTrue(pixels(anchor.copy(zoom=11.0),shown).none { it!=0 })
        } finally { bitmap.recycle() }
    }

    @Test fun exposedPatchUsesOnlyCachedGeographicReliefAndNeverCoversNativeTiles() {
        val app=RuntimeEnvironment.getApplication() as HaulaApp
        val relief=Relief(requireNotNull(app.store.terrain),1f)
        val s=257
        val z=14
        val col=tileX(anchor.center.lon,z).toInt()
        val row=tileY(anchor.center.lat,z).toInt()
        val key=Tile(col,row+1,z.toByte(),s)
        val origin=Point(col*s.toDouble(),(row+1)*s.toDouble())
        val cover=TileBackdrop(s*s*4L*5)
        val factory=AndroidGraphicFactory.INSTANCE
        val frame=factory.createBitmap(s,s,true)
        val canvas=factory.createCanvas().apply { setBitmap(frame) }
        val bitmap=AndroidGraphicFactory.getBitmap(frame)
        val expected=0xff0000ff.toInt()
        try {
            bitmap.eraseColor(0)
            // The UI must never open a terrain block itself.
            assertFalse(cover.draw(canvas,key,origin,terrain=relief))
            assertEquals(0,bitmap.getPixel(s/2,s/2))
            relief.prepare(z,s,origin,s,s)
            assertTrue(cover.draw(canvas,key,origin,terrain=relief))
            val pixels=IntArray(s*s)
            bitmap.getPixels(pixels,0,s,0,0,s,s)
            assertTrue(pixels.all { it ushr 24==255 })
            assertTrue(pixels.asSequence().distinct().take(36).count()>=36)
            assertFalse(cover.contains(key))
            assertEquals(0L,cover.usedBytes())
            // Do not project this relief onto a different region.
            val far=Tile(col-500,row+20,z.toByte(),s)
            assertFalse(cover.draw(canvas,far,Point(far.tileX*s.toDouble(),far.tileY*s.toDouble()),terrain=relief))
            val child=Tile(col*2,(row+1)*2,(z+1).toByte(),s)
            val image=factory.createTileBitmap(s,false)
            val childColour=0xffff0000.toInt()
            AndroidGraphicFactory.getBitmap(image).eraseColor(childColour)
            cover.retain(child,image)
            image.decrementRefCount()
            bitmap.eraseColor(0)
            assertTrue(cover.draw(canvas,key,origin,terrain=relief))
            assertEquals(childColour,bitmap.getPixel(13,21))
            assertEquals(pixels.last(),bitmap.getPixel(s-1,s-1))
            val native=factory.createTileBitmap(s,false)
            AndroidGraphicFactory.getBitmap(native).eraseColor(expected)
            cover.retain(key,native)
            native.decrementRefCount()
            assertTrue(cover.draw(canvas,key,origin,terrain=relief))
            assertEquals(expected,bitmap.getPixel(24,20))
            assertEquals(expected,bitmap.getPixel(s-1,s-1))
        } finally {
            cover.clear()
            canvas.destroy()
            frame.decrementRefCount()
        }
    }

    @Test fun aPartialWideLevelSurvivesRapidZoomEvenAfterTrimmingTheCache() {
        RuntimeEnvironment.getApplication()
        val s=256
        val bytes=s*s*4L
        val cover=TileBackdrop(bytes*80)
        val factory=AndroidGraphicFactory.INSTANCE
        val wide=Tile(3000,4000,14,s)
        val ox=(wide.tileX+.45)*s-430
        val oy=(wide.tileY+.45)*s-430
        fun store(tile:Tile) {
            val bitmap=factory.createTileBitmap(s,false)
            try { cover.retain(tile,bitmap) } finally { bitmap.decrementRefCount() }
        }
        try {
            cover.tune(26L shl 20)
            cover.focus(14)
            cover.rememberArea(14,Point(ox,oy),860,860,s)
            store(wide)
            val diagonal=Tile(3001,4001,14,s)
            store(diagonal)
            cover.focus(16)
            cover.rememberArea(16,Point(ox*4+1290,oy*4+1290),860,860,s)
            for(j in 0..7) for(i in 0..7) store(Tile(i+12000,j+16000,16,s))
            assertTrue(cover.usedBytes()<=bytes*20)
            assertTrue(cover.contains(wide))
            assertTrue(cover.contains(diagonal))
        } finally { cover.clear() }
    }

    @Test fun fadeRevealsTheNativeTileWithNoStaleLayerRemaining() {
        RuntimeEnvironment.getApplication()
        val factory=AndroidGraphicFactory.INSTANCE
        val s=257
        val cover=TileBackdrop(s*s*4L*4)
        val cache=ViewportTileCache(cover)
        val root=Tile(34,38,8,s)
        val child=Tile(68,77,9,s)
        val origin=Point(68.0*s,77.0*s)
        val output=factory.createBitmap(s,s,true)
        val canvas=factory.createCanvas().apply { setBitmap(output) }
        val bitmap=AndroidGraphicFactory.getBitmap(output)
        val parent=factory.createTileBitmap(s,false)
        AndroidGraphicFactory.getBitmap(parent).eraseColor(0xffff0000.toInt())
        cache.put(Job(root,false),parent)
        parent.decrementRefCount()
        try {
            val levels=listOf(0L,35L,70L,100L,145L,300L).map { t->
                bitmap.eraseColor(0xff0000ff.toInt())
                val alpha=tileBlend(t)
                if(alpha>0) assertTrue(cover.draw(canvas,child,origin,alpha))
                val at=bitmap.getPixel(110,107)
                assertEquals(at,bitmap.getPixel(s-1,s-1))
                at ushr 16 and 255
            }
            assertTrue(levels.toString(),levels.zipWithNext().all { (a,b)->a>=b })
            assertTrue(levels.toString(),levels.distinct().size>=4)
            assertEquals(0,levels[4])
            assertFalse(cache.containsKey(Job(child,false)))
        } finally {
            cache.destroy()
            canvas.destroy()
            output.decrementRefCount()
            cover.clear()
        }
    }

    @Test fun replayKeepsARealGapAtABlockBoundaryThroughReverseRotationAndZoom() {
        val trail=List(820) { i->
            val x=if(i<384) -180+.4*i else 28+.4*(i-384)
            anchor.at(x,0.0).copy(start=i==384)
        }
        val index=RouteIndex(trail)
        val foreground=MapForeground(1f).apply { replay=trail }
        val screen=Bitmap.createBitmap(560,512,Bitmap.Config.ARGB_8888)
        val canvas=Canvas(screen)
        try {
            for((i,end) in listOf(800,750,640,360,743,810,360).withIndex()) {
                val pose=anchor.copy(angle=i*53.7,zoom=15.0+.12*i)
                foreground.sample=index.point(end+.4)
                screen.eraseColor(0)
                foreground.draw(canvas,pose,560,512,Scene())
                fun color(originalX:Double):Int {
                    val at=anchor.at(originalX,0.0)
                    return screen.getPixel((280+pose.px(at)).roundToInt(),(256+pose.py(at)).roundToInt())
                }
                assertEquals("A gap was drawn at frame $i",0,color(0.0))
                assertEquals(0xff00875e.toInt(),color(-76.0))
                assertEquals(if(end<384) 0 else 0xff00875e.toInt(),color(74.0))
            }
        } finally { screen.recycle() }
    }
}
