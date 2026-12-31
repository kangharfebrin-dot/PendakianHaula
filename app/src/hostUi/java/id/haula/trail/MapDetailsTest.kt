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
import org.mapsforge.core.model.Tag
import org.mapsforge.core.model.Tile
import org.mapsforge.map.datastore.MapReadResult
import org.mapsforge.map.datastore.Way
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w390dp-h820dp-port-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MapDetailsTest {
    @Test fun restrictedWaysDoNotCompleteARealMapSketch() {
        val origin=Geo(-7.454,110.44)
        val a=origin.copy(lon=110.439)
        val b=origin.copy(lon=110.441)
        val anchor=listOf(a,b)
        fun graph(key:String,value:String):FootNetwork {
            val data=MapReadResult()
            data.ways.add(Way(0,listOf(Tag("highway","path")),arrayOf(arrayOf(a.ll(),origin.ll())),null))
            data.ways.add(Way(0,listOf(Tag("highway","path"),Tag(key,value)),arrayOf(arrayOf(origin.ll(),b.ll())),null))
            return FootNetwork.load(anchor,true,{ data })
        }
        assertNull(graph("access","private").trace(anchor))
        assertNull(graph("foot","no").trace(anchor))
        assertNull(graph("bridge","yes").trace(anchor))
        assertEquals(3,graph("foot","yes").trace(anchor)!!.size)
        val app=RuntimeEnvironment.getApplication()
        val stored=AssetSlice(app.assets,"indonesia.map")
        try {
            val map=NationalMap(stored)
            try {
                val x=tileX(origin.lon,16).toInt()
                val y=tileY(origin.lat,16).toInt()
                val network=kotlinx.coroutines.runBlocking {
                    app.assets.walkGraph(listOf(origin.copy(lon=110.43),origin.copy(lon=110.45)),true)
                }
                assertFalse(network.partial)
                val found=(x-1..x+1).any { u-> (y-1..y+1).any { v->
                    val tile=Tile(u,v,16,256)
                    map.readMapData(tile)?.ways.orEmpty().any { way->
                        way.latLongs.any { part ->
                            if (part.size<2 || way.tags.none {it.key=="highway" && it.value in listOf("path","footway","track","steps")}) false
                            else {
                                val from=Geo(part.first().latitude,part.first().longitude)
                                val to=Geo(part.last().latitude,part.last().longitude)
                                distance(from,to)>20 && network.trace(listOf(from,to))?.let { path->
                                    path.size>=2 && path.all {it.valid()} && !path.drop(1).any {it.start}
                                }==true
                            }
                        }
                    }
                } }
                assertTrue("No usable national map footpath in fixture",found)
            } finally {map.close()}
        } finally {stored.close()}
    }

    @Test fun focusPreservesEveryChosenOverlayAndNeverEditsTheProfile() {
        val p=Profile(showRelief=true,showPlaces=true,field=FieldSetup(trailOnly=true))
        val line=listOf(Geo(-7.45,110.44),Geo(-7.46,110.45))
        val a=Scene(p,reference=line,path=line,other=listOf(line),secondary=line,highlight=line)
        val b=a.fieldLayers()
        assertTrue(b.profile.showContours && !b.profile.showPlaces && b.profile.highlightPaths)
        assertEquals(a,b.copy(profile=p))
        assertTrue(p.showRelief && p.showPlaces)
        val paper=a.copy(paper=true)
        assertSame(paper,paper.fieldLayers())
    }

    @Test fun slopeContoursRetainTheirPixelWidthEvenWhenBitmapDpiChanges() {
        val app=RuntimeEnvironment.getApplication()
        val relief=Relief(checkNotNull(app.store.terrain),1f)
        val side=416
        val position=Point(tileX(110.44,15)*256-side*.5,tileY(-7.454,15)*256-side*.5)
        fun draw(dpi:Int,layer:Relief=relief):IntArray {
            val bitmap=Bitmap.createBitmap(side,side,Bitmap.Config.ARGB_8888)
            bitmap.density=dpi
            val canvas=Canvas(bitmap)
            val layout=MapLabels().apply { reset(side,side,1f) }
            layer.draw(canvas,15,256,position,false,true,layout,false)
            val pixels=IntArray(side*side)
            bitmap.getPixels(pixels,0,side,0,0,side,side)
            bitmap.recycle()
            return pixels
        }
        val mdpi=draw(160)
        val highDpi=draw(640)
        val ink=mdpi.count { it ushr 24!=0 }
        assertTrue("Contours cover $ink of ${mdpi.size} pixels",ink in 200..(mdpi.size*2/3))
        assertArrayEquals(mdpi,highDpi)
        val prepared=Relief(checkNotNull(app.store.terrain),1f)
        prepared.prepare(15,256,position,side,side)
        assertArrayEquals("Preparing the visible area must preserve every contour",mdpi,draw(160,prepared))
    }

    @Test fun movingGpsDoesNotInvalidateTilesButRoutesAndStylesDo() {
        val scene = Scene(position = Geo(-7.46,110.44),accuracy = 4.0)
        val live = scene.copy(position = Geo(-7.451,110.43),accuracy = 28.0,
            off = true,lastKnown = true,rings = true)
        assertTrue(scene.sameLayers(live))
        assertTrue(live.sameLayers(scene.copy(position = null)))
        assertFalse(scene.sameLayers(live.copy(path = listOf(live.position!!))))
        assertFalse(scene.sameLayers(live.copy(dark = true)))
        assertFalse(scene.sameLayers(live.copy(profile = scene.profile.copy(showContours = !scene.profile.showContours))))
    }

    @Test fun summitAndDistanceStayUprightAndTheSameSizeUntilNewTilesArrive() {
        val centre=Geo(-7.454,110.44)
        val initial=MapPlane(centre,14.0,0.0,256)
        val paint=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            typeface=android.graphics.Typeface.DEFAULT_BOLD
            textSize=11.5f
        }
        val pin=MapStamp(centre,0f,0f,MapSymbol.Peak,"Gunung Merbabu · 3145 m",1f)
        pin.measure(paint,1f)
        val path=listOf(initial.at(-80.0,40.0),initial.at(80.0,40.0))
        val view=MapInk(1f)
        val image=Bitmap.createBitmap(480,420,Bitmap.Config.ARGB_8888)
        val canvas=Canvas(image)
        fun render(plane:MapPlane,legend:MapLegend,s:Scene):IntArray {
            image.eraseColor(0)
            view.draw(canvas,legend,plane,s,image.width,image.height,image.width,image.height,false)
            return IntArray(image.width*image.height).also {
                image.getPixels(it,0,image.width,0,0,image.width,image.height)
            }
        }
        try {
            val mark=MapLegend(listOf(pin))
            val summit=Scene()
            val g=GuideStamp(initial.x,initial.y,0f,1f,"1 km",40f)
            val guide=MapLegend(emptyList(),listOf(g),path)
            val scene=Scene(reference=path,guides=true)
            for ((layer,s) in listOf(mark to summit, guide to scene)) {
                val baseline=render(initial,layer,s)
                assertTrue(baseline.count { it!=0 }>150)
                for (i in 1..18) {
                    val moving=initial.copy(angle=i*19.5,zoom=12.0+i*.35)
                    assertArrayEquals(baseline,render(moving,layer,s))
                }
                val shift=render(initial.pan(32.0,-16.0),layer,s)
                for(y in 175..244) for(x in 200..420) {
                    assertEquals(baseline[y*image.width+x],shift[(y-16)*image.width+x+32])
                }
            }
            assertFalse(render(initial,guide,scene.copy(guides=false)).any { it!=0 })
            assertFalse(render(initial,guide,scene.copy(reference=path.reversed())).any { it!=0 })
        } finally { image.recycle() }
    }

    @Test fun firstRotationHasARealParentBeforeAnOffscreenTileHasEverBeenDrawn() {
        RuntimeEnvironment.getApplication()
        val factory=AndroidGraphicFactory.INSTANCE
        val step=257
        val cover=TileBackdrop(step*step*4L*16)
        val cache=ViewportTileCache(cover)
        val turn=TurnCover()
        val start=Point(1336.0*step+28.5,2202.0*step+63.25)
        val parents=turn.around(14,start,450,862,step)
        assertTrue(parents.size in 1..4)
        assertTrue(turn.around(14,start,450,862,step).isEmpty())
        assertTrue(turn.around(14,Point(start.x+4.0,start.y-2.0),450,862,step).isEmpty())
        cover.reserve(parents)
        val colour=0xff00ffff.toInt()
        for (tile in parents) {
            assertTrue(tile.zoomLevel.toInt() in 11..13)
            val source=factory.createTileBitmap(step,false)
            AndroidGraphicFactory.getBitmap(source).eraseColor(colour)
            cache.put(Job(tile,false),source)
            source.decrementRefCount()
        }
        // Force the normal LRU past one full viewport. No calls to
        // getImmediately for the parents, just like a predictive job.
        for (i in 0..20) {
            val next=factory.createTileBitmap(step,false)
            cache.put(Job(Tile(4500+i,127,14,step),false),next)
            next.decrementRefCount()
        }
        cache.purge()
        assertTrue(cover.usedBytes()<=step*step*4L*16)
        val out=factory.createBitmap(step,step,true)
        val image=AndroidGraphicFactory.getBitmap(out)
        val canvas=factory.createCanvas()
        canvas.setBitmap(out)
        try {
            for (i in 0 until 36) {
                val angle=i*10*RAD
                val x=(start.x+225+480*kotlin.math.cos(angle))/step
                val y=(start.y+431+480*kotlin.math.sin(angle))/step
                val tile=Tile(x.toInt(),y.toInt(),14,step)
                image.eraseColor(0)
                val zero=Point(tile.tileX*step.toDouble(),tile.tileY*step.toDouble())
                assertFalse(cache.containsKey(Job(tile,false)))
                assertTrue("Missing cover at $i",cover.draw(canvas,tile,zero))
                assertEquals(colour,image.getPixel(100,100))
            }
            cover.tune(12L shl 20)
            assertTrue(cover.usedBytes()<=step*step*4L*4)
            assertTrue(turn.around(14,Point(start.x+2600.0,start.y),450,862,step).isNotEmpty())
        } finally {
            cache.destroy()
            canvas.destroy()
            out.decrementRefCount()
            cover.clear()
        }
        assertEquals(0L,cover.usedBytes())
    }

    @Test fun zoomOutReusesAllQuadrantsWithoutMaskingNativeJobsOrRetainingOverlays() {
        RuntimeEnvironment.getApplication()
        val graphics = AndroidGraphicFactory.INSTANCE
        val size = 257
        val cover = TileBackdrop(size*size*4L*4)
        val cache = ViewportTileCache(cover)
        val root = Tile(3,4,8,size)
        val job = Job(root,false)
        val origin = Point(3.0*size,4.0*size)
        val output = graphics.createBitmap(size,size,true)
        val bitmap = AndroidGraphicFactory.getBitmap(output)
        val canvas = graphics.createCanvas()
        canvas.setBitmap(output)
        try {
            val colors = intArrayOf(0xffff0000.toInt(),0xff00ff00.toInt(),0xff0000ff.toInt(),-1)
            cache.beginFrame(9)
            for (i in 0..3) {
                val tile = Tile(6+i%2,8+i/2,9,size)
                val child = Job(tile,false)
                val image = graphics.createTileBitmap(size,false)
                AndroidGraphicFactory.getBitmap(image).eraseColor(colors[i])
                cache.put(child,image)
                image.decrementRefCount()
                checkNotNull(cache.getImmediately(child)).decrementRefCount()
            }
            cache.purge()
            cache.beginFrame(8)
            assertNull(cache.getImmediately(job))
            cache.fillGaps(canvas,origin)
            assertFalse(cache.containsKey(job))
            for (i in 0..3) assertEquals(colors[i],bitmap.getPixel(40+150*(i%2),40+150*(i/2)))
            for (i in 0 until size) assertNotEquals(0,bitmap.getPixel(i,128))
            // A skip of two native levels still covers the entire odd-size tile.
            val deep=Tile(root.tileX*4+3, root.tileY*4+1,10,size)
            bitmap.eraseColor(0)
            assertTrue(cover.draw(canvas,deep,Point(deep.tileX*size.toDouble(),deep.tileY*size.toDouble())))
            assertEquals(colors[1],bitmap.getPixel(size-1,size-1))
            val fill = graphics.createTileBitmap(size,false)
            AndroidGraphicFactory.getBitmap(fill).eraseColor(-1)
            cover.retain(root,fill)
            fill.decrementRefCount()
            assertTrue(cover.draw(canvas,root,origin))
            assertEquals(-1,bitmap.getPixel(13,13))
            cover.clear()
            val parent=graphics.createTileBitmap(size,false)
            AndroidGraphicFactory.getBitmap(parent).eraseColor(colors[2])
            cover.retain(root,parent)
            parent.decrementRefCount()
            bitmap.eraseColor(0)
            assertTrue(cover.draw(canvas,deep,Point(deep.tileX*size.toDouble(),deep.tileY*size.toDouble())))
            assertEquals(colors[2],bitmap.getPixel(0,0))
            assertEquals(colors[2],bitmap.getPixel(size-1,size-1))
            cover.clear()
            assertFalse(cover.draw(canvas,root,origin))
        } finally {
            cache.destroy()
            cover.clear()
            canvas.destroy()
            output.decrementRefCount()
        }
    }

    @Test fun inspectStepsBridgeAndAccessAcrossTileSeamsInBothPalettes() {
        for (z in listOf(16,19)) {
            val plane = MapPlane(Geo(0.0,0.0),z.toDouble(),0.0,256)
            val lines = TrailLines(1f)
            val tile = 1 shl (z-1)
            val data = MapReadResult()
            fun add(y: Double, type: String, vararg extra: Tag) {
                val a = plane.at(-115.0,y).ll()
                val b = plane.at(115.0,y).ll()
                data.ways.add(Way(0,listOf(Tag("highway",type),*extra),arrayOf(arrayOf(a,b)),null))
            }
            add(35.0,"steps")
            add(89.0,"path",Tag("bridge","yes"))
            add(135.0,"steps",Tag("access","private"))
            add(181.0,"track",Tag("foot","no"))
            add(225.0,"track",Tag("access","destination"))
            for (dx in -1..0) lines.collect(Tile(tile+dx,tile,z.toByte(),256),data)
            val rotated = plane.copy(zoom=plane.zoom+.75,angle=-121.25)
            fun read(x: Double,y: Double): TrailDetail? {
                val p = plane.at(x,y)
                return lines.nearest(rotated.at(rotated.px(p),rotated.py(p)),rotated)
            }
            for (x in listOf(-12.0,0.0,12.0)) {
                assertEquals(TrailDetail.Stairs,read(x,35.0))
                assertEquals(TrailDetail.Bridge,read(x,89.0))
                assertEquals(TrailDetail.Private,read(x,135.0))
                assertEquals(TrailDetail.Closed,read(x,181.0))
                assertEquals(TrailDetail.Destination,read(x,225.0))
                assertNull(read(x,62.0))
            }
            for (night in listOf(false,true)) {
                val bitmap = Bitmap.createBitmap(512,256,Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bitmap)
                val origin = Point(plane.scale*.5-256,plane.scale*.5)
                fun draw(): IntArray {
                    bitmap.eraseColor(0)
                    lines.draw(canvas,z,256,origin,night)
                    return IntArray(512*256).also { bitmap.getPixels(it,0,512,0,0,512,256) }
                }
                val first = draw()
                assertArrayEquals(first,draw())
                assertTrue((146..366).all { bitmap.getPixel(it,35) != 0 && bitmap.getPixel(it,89) != 0 })
                assertTrue((146..366).all { bitmap.getPixel(it,135) == 0 && bitmap.getPixel(it,181) == 0 })
                assertTrue((146..366).map { bitmap.getPixel(it,32) }.distinct().size > 1)
                assertNotEquals(bitmap.getPixel(257,89),bitmap.getPixel(257,86))
                bitmap.recycle()
            }
        }
    }

    @Test fun landscapeUsesLocalHeightsAndClipsPathsAndWaterAtRealCoordinates() {
        val app = RuntimeEnvironment.getApplication()
        val terrain = requireNotNull(app.store.terrain)
        val p = Geo(-7.454,110.44)
        val a = p.copy(lon=110.38)
        val b = p.copy(lon=110.50)
        val grid = TerrainScene(terrain,p,2400.0,listOf(a,b),surroundings=true)
        val centre = grid.surface(listOf(p.copy(ele=9999.0))).single()
        assertEquals(terrain.surfaceHeight(p)!!,centre[2].toDouble(),.01)
        assertTrue(grid.surface(listOf(a,b)).size>50)
        assertTrue(grid.surface(listOf(a,b.copy(start=true))).isEmpty())
        val data = MapReadResult()
        fun way(vararg tags: Tag) = Way(0,tags.toList(),arrayOf(arrayOf(a.ll(),b.ll())),null)
        data.ways.add(way(Tag("highway","path"),Tag("access","private")))
        data.ways.add(way(Tag("waterway","stream")))
        val layers = grid.details(emptyList(), listOf(Pin("Pusat",p)),{ data })
        assertTrue(layers.paths.isEmpty())
        assertTrue(layers.streams.size>50)
        assertEquals(1,layers.streams.count { it[3] == 1f })
        assertEquals("Pusat",layers.names.single().first)
        val actual = grid.readDetails(app.assets,emptyList(),emptyList())
        println("3D real map, water points ${actual.streams.size}, path points ${actual.paths.size}")
        assertTrue(actual.paths.isNotEmpty())
        assertTrue(actual.streams.isNotEmpty())
        val size = TerrainRaster(512,560)
        val ortho = grid.render(TerrainPose(),1f,size)
        val perspective = grid.render(TerrainPose(),1f,size,landscape=true)
        val mapped = grid.render(TerrainPose(),1f,size,landscape=true,details=actual)
        assertFalse(perspective.sameAs(ortho))
        assertFalse(perspective.sameAs(mapped))
        val pixels = IntArray(size.width*size.height)
        mapped.getPixels(pixels,0,size.width,0,0,size.width,size.height)
        assertTrue(pixels.count { it != 0 } > pixels.size*.78)
        assertTrue(pixels.count { it == 0xffed5118.toInt() } > 30)
        for (image in listOf(ortho,perspective,mapped)) image.recycle()
    }

    @Test fun realLandscapesRemainDistinctAndReachHighResolutionInFiveRegions() {
        val app = RuntimeEnvironment.getApplication()
        val terrain = requireNotNull(app.store.terrain)
        val places = listOf(Geo(-7.62738,111.1943),Geo(-8.42,116.46),Geo(-.9,100.4),
            Geo(-4.08,137.18),Geo(1.5,124.8))
        val hashes = mutableSetOf<Int>()
        for (place in places) {
            val scene = TerrainScene(terrain,place,3500.0,emptyList(),surroundings=true)
            val point = scene.surface(listOf(place)).single()
            assertEquals(terrain.surfaceHeight(place)!!,point[2].toDouble(),.01)
            val frame = scene.render(TerrainPose(),1f,TerrainRaster(300,340),landscape=true)
            val pixels = IntArray(300*340)
            frame.getPixels(pixels,0,300,0,0,300,340)
            hashes.add(pixels.contentHashCode())
            frame.recycle()
        }
        assertEquals(places.size,hashes.size)
        val scene = TerrainScene(terrain,places.first(),3500.0,emptyList(),surroundings=true)
        val labels = scene.readDetails(app.assets,emptyList(),emptyList())
        val times = mutableListOf<Long>()
        val fast = TerrainRaster.fit(1220,1590,true,1.25f,true)
        for (i in 0..10) {
            val before = System.nanoTime()
            val view = scene.render(TerrainPose(i*4f-50f,38f,1.25f),1f,fast,landscape=true,details=labels)
            if (i >= 2) times.add(System.nanoTime()-before)
            view.recycle()
        }
        val full = TerrainRaster.fit(1220,1590,false,1.25f,true)
        val before = System.nanoTime()
        val hd = scene.render(TerrainPose(-10f,38f,1.25f),1f,full,landscape=true,details=labels)
        val elapsed = System.nanoTime()-before
        println("3D landscape ${hd.width} x ${hd.height}, preview median ${times.sorted()[4]/1e6} ms, settled ${elapsed/1e6} ms")
        assertTrue(hd.width >= 1220 && hd.height >= 1590)
        System.getProperty("haula.screens")?.let { folder ->
            val dir = java.io.File(folder)
            dir.mkdirs()
            java.io.File(dir,"bentang-hd.png").outputStream().use { hd.compress(Bitmap.CompressFormat.PNG,100,it) }
        }
        hd.recycle()
    }

    @Test fun ringsMatchLocalDistanceAndTiltedTerrainCanReturnToTheSameFrame() {
        for (p in listOf(Geo(-8.5,116.4),Geo(5.0,97.0),Geo(-4.0,138.0))) {
            for (z in listOf(11.0,13.5,15.0,17.8,20.0)) {
                val plane = MapPlane(p,z,81.0,512)
                val ring = plane.barLength(220f) * 2.0
                val marker = plane.at(ring / plane.metersPerPixel(p), 0.0)
                assertEquals(ring,distance(p,marker),maxOf(.01,ring*.001))
            }
        }
        val app = RuntimeEnvironment.getApplication()
        val demo = listOf(Geo(-7.454,110.44),Geo(-7.452,110.446),Geo(-7.46,110.45,start=true))
        val model = TerrainScene(requireNotNull(app.store.terrain),demo.first(),3500.0,demo)
        val first = model.render(32f,44f,1.4f,1f,demo)
        assertEquals(800,first.width)
        assertEquals(760,first.height)
        val next = model.render(137f,65f,.8f,2.2f)
        assertFalse(first.sameAs(next))
        val restored = model.render(32f,44f,1.4f,1f,demo)
        assertTrue(first.sameAs(restored))
        for (image in listOf(first,next,restored)) image.recycle()
    }
    @Test fun rotatePreviewAndSettleInDenseSlopeModeAtPhoneAspect() {
        val terrain = requireNotNull(RuntimeEnvironment.getApplication().store.terrain)
        val center = Geo(-7.454,110.44)
        val points = listOf(center.copy(lat=-7.459),center,center.copy(lat=-7.449))
        val scene = TerrainScene(terrain,center,4800.0,points)
        val quick = TerrainRaster.fit(1220,2712,true,4f,true)
        val quality = TerrainRaster.fit(1220,2712,false,4f,true)
        val time = mutableListOf<Long>()
        for (i in 0..10) {
            val start = System.nanoTime()
            val preview = scene.render(TerrainPose(-50f+i*5,58f,4f),1.1f,quick,slopeMap=true)
            if (i>1) time.add(System.nanoTime()-start)
            preview.recycle()
        }
        val pose = TerrainPose(0f,58f,4f)
        val start = System.nanoTime()
        val hd = scene.render(pose,1.1f,quality,slopeMap=true)
        val elapsed = System.nanoTime()-start
        val pixels = IntArray(hd.width*hd.height)
        hd.getPixels(pixels,0,hd.width,0,0,hd.width,hd.height)
        val ink = pixels.count { it==0xff332e91.toInt() }
        println("Slope view ${hd.width} x ${hd.height}, GPX pixels $ink, preview median ${time.sorted()[4]/1e6} ms, settled ${elapsed/1e6} ms")
        assertTrue(ink > 500)
        assertTrue(pixels.count { it!=0 } > pixels.size/2)
        System.getProperty("haula.screens")?.let { folder ->
            val dir = java.io.File(folder)
            dir.mkdirs()
            java.io.File(dir,"lereng-hd.png").outputStream().use { hd.compress(Bitmap.CompressFormat.PNG,100,it) }
        }
        hd.recycle()
    }

    @Test fun hdUsesTheNativeTerrainAndContoursPreserveTheTrackAndGpxBreak() {
        val app = RuntimeEnvironment.getApplication()
        val terrain = requireNotNull(app.store.terrain)
        val center = Geo(-7.454,110.44)
        val source = listOf(center.copy(lat=-7.465),center.copy(lat=-7.446),
            center.copy(lon=110.45,start=true),center.copy(lat=-7.45,lon=110.445))
        val scene = TerrainScene(terrain,center,4800.0,source)
        assertTrue(scene.n > 104)
        val path = scene.surface(source)
        assertTrue(path.size > source.size)
        assertEquals(2,path.count { it[3] == 1f })
        val quality = TerrainRaster.fit(1220,1410,false,2.5f)
        val pose = TerrainPose(-16f,58f,2.5f)
        val a = scene.render(pose,1.1f,quality,contours=true)
        val b = scene.render(pose,1.1f,quality,contours=false)
        assertTrue(a.width >= 1220 && a.height >= 1410)
        val first = IntArray(a.width*a.height)
        val other = IntArray(first.size)
        a.getPixels(first,0,a.width,0,0,a.width,a.height)
        b.getPixels(other,0,b.width,0,0,b.width,b.height)
        val pathInk = 0xffed5118.toInt()
        val before = other.count { it == pathInk }
        val changed = first.indices.count { first[it] != other[it] }
        println("HD terrain ${a.width} x ${a.height}, ${scene.n} cells per edge, ${path.size} surface points, $before GPX pixels, $changed contour pixels")
        assertTrue(before > 200)
        assertEquals(before,first.count { it == pathInk })
        assertTrue(changed > 2000)
        assertTrue(changed < first.size * .55)
        System.getProperty("haula.screens")?.let { folder ->
            val dir = java.io.File(folder)
            dir.mkdirs()
            java.io.File(dir, "medan-hd.png").outputStream().use { a.compress(Bitmap.CompressFormat.PNG,100,it) }
        }
        a.recycle()
        b.recycle()
        var steps = 0
        assertThrows(java.util.concurrent.CancellationException::class.java) {
            scene.render(pose,1.1f,quality) {
                if (++steps == 8) throw java.util.concurrent.CancellationException()
            }
        }
    }

    @Test fun flightMarkerStaysCentredAcrossYawTiltAndZoomWithoutJoiningSegments() {
        val app=RuntimeEnvironment.getApplication()
        val p=Geo(-7.454243,110.439688)
        val t=checkNotNull(app.store.terrain)
        assertEquals(31,t.densityAt(p)?.metres)
        val path=listOf(projectPoint(p,200.0,650.0)!!,p,projectPoint(p,50.0,800.0)!!,
            projectPoint(p,200.0,1500.0)!!.copy(start=true),projectPoint(p,0.0,60.0)!!)
        val index=RouteIndex(path)
        val scene=TerrainScene(t,p,FLY_RADIUS,path,surroundings=true)
        assertEquals(2,scene.surface(path).count { it[3] == 1f })
        assertEquals(p,nextSceneCenter(p,path[0]))
        assertEquals(path[3],nextSceneCenter(p,path[3]))
        val colors = hashSetOf<Int>()
        for ((j,n) in listOf(0.0,.5,1.0,1.4,2.0,3.0,3.9).withIndex()) {
            val sample=index.point(n)
            val marker=index.marker(sample,null)
            val pose=TerrainPose(angle=-80f+j*35,tilt=40f+j*5,zoom=1f+j*.4f)
            val bitmap=scene.render(pose,1f,TerrainRaster(460,500),landscape=true,flight=marker)
            var ink=0
            for (x in 212..248) for(y in 232..268) if (bitmap.getPixel(x,y)==0xff6130ba.toInt()) ink++
            assertTrue("Marker missing from projected centre at $n ($ink)",ink>=18)
            colors.add(bitmap.getPixel(199,225))
            bitmap.recycle()
        }
        assertTrue(colors.size>=4)
        val shifted=scene.render(TerrainPose(tilt=65f,zoom=3f),1f,TerrainRaster(460,500),
            landscape=true,flight=index.marker(index.point(2.0),path.first()))
        assertFalse(shifted.getPixel(230,250)==0xff6130ba.toInt())
        shifted.recycle()
    }

    @Test fun backdropReturnsReferencesWhenHeapPressureRises() {
        RuntimeEnvironment.getApplication()
        val cache=TileBackdrop(4*256L*256*4)
        val images=List(4) { AndroidGraphicFactory.INSTANCE.createTileBitmap(256,false) }
        try {
            for ((i,bmp) in images.withIndex()) cache.retain(Tile(i,1,4,256),bmp)
            assertEquals(1048576L,cache.usedBytes())
            cache.tune(20L shl 20)
            assertEquals(262144L,cache.usedBytes())
            cache.tune(96L shl 20)
            cache.retain(Tile(0,1,4,256),images[0])
            assertEquals(524288L,cache.usedBytes())
        } finally {
            cache.clear()
            images.forEach { it.decrementRefCount() }
        }
        assertEquals(0L,cache.usedBytes())
    }
}
