package id.haula.trail

import org.mapsforge.core.graphics.Canvas
import org.mapsforge.core.graphics.TileBitmap
import org.mapsforge.core.model.Point
import org.mapsforge.core.model.Tile
import kotlin.math.roundToInt

/**
 * A short-lived, RAM-only cover for the blank squares between zoom levels or
 * two map views. Entries are unfiltered national tiles, before Haula draws
 * paths, pins, GPS, night tint or any personal information. Never report a
 * substitute as a cache hit to Mapsforge: the native job must always run.
 */
internal class TileBackdrop(private val budget: Long = minOf(20L shl 20, Runtime.getRuntime().maxMemory() / 14)) {
    private val recent = LinkedHashMap<Tile, TileBitmap>(32, .75f, true)
    private val levelCount=IntArray(20)
    private var margin:List<Tile> = emptyList()

    // Keep a few parents ahead of the normal LRU only while there is space.
    // These are references to keys already counted against the same budget.
    @Synchronized
    fun reserve(tiles:List<Tile>) {
        margin=if (limit>=budget && tiles.size in 1..4 &&
            tiles.sumOf(::weight)<=budget/3) tiles else emptyList()
    }
    // Keep the most recent wide native coverage while zooming in. The
    // foreground can return to it before the worker completes the reverse
    // zoom, even when the user disabled speculative tile requests.
    private var baseLevel=-1
    private var baseX=0.0
    private var baseY=0.0
    private var baseRadius=0.0
    @Synchronized fun rememberArea(z:Int,origin:Point,w:Int,h:Int,size:Int) {
        if(z !in 7..19 || w<=0 || h<=0 || size<=0) return
        val world=(1 shl z).toDouble()*size
        val x=(origin.x+w*.5)/world
        val y=(origin.y+h*.5)/world
        if(z in baseLevel+1..baseLevel+3 &&
            maxOf(kotlin.math.abs(x-baseX),kotlin.math.abs(y-baseY))<baseRadius*.68) return
        baseLevel=z; baseX=x; baseY=y
        baseRadius=(maxOf(w,h)*.55 + size*.5)/world
    }
    private fun kept(tile:Tile):Boolean {
        if(baseLevel!=tile.zoomLevel.toInt()) return false
        val scale=(1 shl baseLevel).toDouble()
        val radius=if(limit==budget) baseRadius else {
            // Do not discard all coarse coverage at once when trimming the
            // cache. A bounded centre still fits beside the visible tiles.
            val span=kotlin.math.sqrt(limit*.58/weight(tile))
            minOf(baseRadius, kotlin.math.floor(span)*.499/scale)
        }
        return maxOf(kotlin.math.abs((tile.tileX+.5)/scale-baseX),
            kotlin.math.abs((tile.tileY+.5)/scale-baseY))<=radius
    }
    private var active=-1
    @Synchronized fun focus(level:Int) { active=level }
    @Synchronized fun contains(tile:Tile)=recent.containsKey(tile)
    private var bytes = 0L
    private var limit = budget
    @Synchronized
    fun tune(headroom: Long) {
        limit = when {
            headroom < (32L shl 20) -> budget / 4
            headroom < (60L shl 20) -> budget / 2
            headroom > (80L shl 20) -> budget
            else -> limit
        }
        if(limit<budget) margin=emptyList()
        trim()
    }

    @Synchronized
    internal fun usedBytes() = bytes
    private fun weight(tile: Tile) = tile.tileSize * tile.tileSize * 4L

    @Synchronized
    fun retain(tile: Tile, image: TileBitmap) {
        if (tile.zoomLevel.toInt() !in levelCount.indices || recent[tile] === image || weight(tile) > limit) return
        image.incrementRefCount()
        val old = recent.put(tile, image)
        if (old == null) {
            bytes+=weight(tile)
            levelCount[tile.zoomLevel.toInt()]++
        } else old.decrementRefCount()
        trim()
    }

    private fun trim() {
        while (bytes > limit) {
            // Keep the nearest coarser and finer levels warm without growing
            // the byte limit. Distant levels yield before visible neighbours.
            var entry=recent.entries.first()
            var worst=-1
            for(candidate in recent.entries) {
                val z=candidate.key.zoomLevel.toInt()
                val distance=if(active<0) 0 else kotlin.math.abs(z-active)
                val score=when {
                    candidate.key in margin -> 0
                    kept(candidate.key) -> 1
                distance>1 -> 6
                    distance==1 && levelCount[z]>maxOf(2,limit/weight(candidate.key)/5) -> 5
                    distance==0 -> 4
                    else -> 2
                }
                if(score>worst) { entry=candidate; worst=score }
                if(score==6) break
            }
            bytes -= weight(entry.key)
            levelCount[entry.key.zoomLevel.toInt()]--
            recent.remove(entry.key)?.decrementRefCount()
        }
    }

    @Synchronized
    fun clear() {
        recent.values.forEach { it.decrementRefCount() }
        recent.clear()
        margin=emptyList()
        active=-1
        baseLevel=-1
        levelCount.fill(0)
        bytes = 0
    }

    @Synchronized
    private fun available(level:Int) = level in levelCount.indices && levelCount[level]>0

    @Synchronized
    private fun acquire(tile: Tile): TileBitmap? = recent[tile]?.also { it.incrementRefCount() }

    // Hold a reference for the draw, not a lock on the cache.
    private fun patch(canvas: Canvas, tile: Tile, x: Int, y: Int, w: Int, h: Int,
                      u: Int = 0, v: Int = 0, size: Int = tile.tileSize, height: Int = size,alpha:Float=1f): Boolean {
        val image = acquire(tile) ?: return false
        try {
            canvas.drawBitmap(image, u, v, u + size, v + height, x, y, x + w, y + h, alpha)
        } finally { image.decrementRefCount() }
        return true
    }

    fun draw(canvas: Canvas, tile: Tile, origin: Point, fade:Float=0f,terrain:Relief?=null): Boolean {
        val s = tile.tileSize
        val x = (tile.tileX * s.toDouble() - origin.x).roundToInt()
        val y = (tile.tileY * s.toDouble() - origin.y).roundToInt()
        if (fade<=0f && patch(canvas, tile, x, y, s, s)) return true
        val z = tile.zoomLevel.toInt()
        var covered = false
        // Reuse a coarser view on re-entry. Mapsforge already handles the
        // deeper parent chain within the current view.
        // A fast two-finger zoom can skip an entire native level. Limit the
        // fallback to four levels and draw finer pieces over it when available.
        var parent=tile.parent
        for (depth in 1..4) {
            val ancestor=parent ?: break
            val step=1 shl depth
            val u=tile.tileX%step
            val v=tile.tileY%step
            // Compute both edges independently. Many densities give odd
            // tile sizes and every child must share its boundary exactly.
            val startX=u*s/step
            val startY=v*s/step
            if (patch(canvas,ancestor,x,y,s,s,startX,startY,
                    (u+1)*s/step-startX,(v+1)*s/step-startY,if(fade>0f) fade else 1f)) {
                covered=true
                break
            }
            parent=ancestor.parent
        }
        if(fade>0f) return covered
        // A diagonal pan can uncover a tile before any base tile at that
        // position was published. Only the screen pass may paint a ready
        // terrain underlay. Children and native tiles take precedence.
        if(!covered && terrain!=null) covered=terrain.edge(canvas,tile,x,y)
        // During zoom-out, retain all available quadrants at the previous
        // native resolution. Odd tile sizes must not leave a one-pixel seam.
        val deep=available(z+2)
        if (z < 19 && (available(z+1) || deep)) for (j in 0..1) for (i in 0..1) {
            val child = Tile(tile.tileX * 2 + i, tile.tileY * 2 + j, (z+1).toByte(), s)
            val left = i * (s/2)
            val top = j * (s/2)
            if (patch(canvas, child, x + left, y + top, (i+1)*s/2 - left, (j+1)*s/2 - top)) {
                covered = true
            } else if (deep) {
                for (b in 2*j..2*j+1) for (a in 2*i..2*i+1) {
                    val fine = Tile(tile.tileX * 4 + a, tile.tileY * 4 + b, (z+2).toByte(), s)
                    val l = a*s/4
                    val t = b*s/4
                    if (patch(canvas, fine, x+l, y+t, (a+1)*s/4-l, (b+1)*s/4-t)) covered=true
                }
            }
        }
        return covered
    }
}

/**
 * A cold, narrow portrait viewport has no neighbouring images to expose on
 * the first twist. Reserve at most four real parents around its diagonal,
 * once per area and after the screen has its native tiles. Do not attempt
 * to keep a second viewport up to date during a gesture.
 */
internal class TurnCover {
    private var z = -1
    private var cx = 0.0
    private var cy = 0.0

    fun around(level:Int, origin:Point, width:Int, height:Int, tileSize:Int): List<Tile> {
        if (level !in 8..19 || width<=0 || height<=0 || tileSize<=0) return emptyList()
        val x=origin.x+width*.5
        val y=origin.y+height*.5
        val scale=tileSize.toDouble()*(1 shl level)
        val diagonal=kotlin.math.hypot(width.toDouble(),height.toDouble())
        if (z>=0 && kotlin.math.abs(level-z)<=1 &&
            maxOf(kotlin.math.abs(cx*scale-x),kotlin.math.abs(cy*scale-y)) < diagonal*.72)
            return emptyList()
        cx=x/scale
        cy=y/scale
        z=level
        var steps=1
        while (steps<minOf(level-7,3) && (tileSize shl steps)<diagonal) steps++
        val span=tileSize shl steps
        val parentZ=level-steps
        val end=(1 shl parentZ)-1
        val radius=minOf(span*.496,diagonal*.58)
        fun index(pos:Double)=kotlin.math.floor(pos/span).toInt().coerceIn(0,end)
        return buildList(4) {
            for (row in index(y-radius)..index(y+radius))
                for (col in index(x-radius)..index(x+radius))
                    add(Tile(col,row,parentZ.toByte(),tileSize))
        }
    }
}
