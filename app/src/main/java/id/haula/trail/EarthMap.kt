package id.haula.trail

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.core.graphics.withClip
import android.graphics.Paint
import android.graphics.RectF
import org.mapsforge.core.model.Point
import kotlin.math.*

/** Mercator drape for the background renderer. Screen overlays, contours,
 * vector footpaths and fixes are drawn afterwards, at native resolution. */
internal class EarthMap(private val atlas: EarthAtlas) {
    private val paint=Paint(Paint.FILTER_BITMAP_FLAG)
    private val layer=RectF()
    private val bitmaps=object:android.util.LruCache<Int,Bitmap>(7*1024*1024) {
        override fun sizeOf(key:Int,value:Bitmap)=value.allocationByteCount
    }
    private fun image(t:EarthTile,step:Int):Bitmap {
        val key=t.id*32+step
        bitmaps.get(key)?.let { return it }
        val pix=atlas.read(t,step)
        val bitmap=if(!t.summit) pix.bitmap() else {
            // The narrow edge cross-fades to the original vector map.
            val argb=pix.data.copyOf()
            val band=max(2,pix.w/26)
            for(y in 0 until pix.h) for(x in 0 until pix.w) {
                val d=min(min(x,pix.w-1-x),min(y,pix.h-1-y))
                if(d<band) {
                    val i=y*pix.w+x
                    argb[i]=(argb[i] and 0xffffff) or ((d*255/band) shl 24)
                }
            }
            Bitmap.createBitmap(argb,pix.w,pix.h,Bitmap.Config.ARGB_8888)
        }
        bitmaps.put(key,bitmap)
        return bitmap
    }

    fun draw(c:Canvas,origin:Point,total:Double,z:Int,dark:Boolean,fraction:Double=0.0) {
        fun y(lat:Double)=tileY(lat.coerceIn(-85.05112878,85.05112878),0)*total-origin.y
        fun layer(t:EarthTile,step:Int,opacity:Int) {
            val left=tileX(t.west,0)*total-origin.x
            val right=tileX(t.east,0)*total-origin.x
            if(left>=c.width || right<=0 || y(t.south)<=0 || y(t.north)>=c.height) return
            val src=image(t,step)
            paint.alpha=if(dark) (opacity*.76f).toInt() else opacity
            // Project latitude bands separately, with a shared integer clip
            // boundary. At z19 even a summit-sized image is not affine.
            val dy=when { t.summit && z<16 -> src.height; t.summit -> 64; t.id==0 -> 4; else -> 16 }
            val h=t.north-t.south
            for(i in 0 until src.height step dy) {
                val end=min(i+dy,src.height)
                val top=y(t.north-h*i/src.height)
                if(top>=c.height) break
                val bottom=y(t.north-h*end/src.height)
                if(bottom<=0 || bottom<=top || top.roundToInt()==bottom.roundToInt())continue
                val factor=(bottom-top)/(end-i)
                c.withClip(0,top.roundToInt(),c.width,bottom.roundToInt()) {
                    layer.set(left.toFloat(),(top-i*factor).toFloat(),right.toFloat(),(bottom+(src.height-end)*factor).toFloat())
                    c.drawBitmap(src,null,layer,paint)
                }
            }
        }
        fun blend(a:Int,b:Int):Int=(a+(b-a)*fraction.coerceIn(0.0,1.0)).roundToInt()
        if(z<=6) layer(atlas.world,2,if (z==6) blend(238,0) else 238)
        if(z in 3..11) {
            fun opacity(level:Int)=when(level){4->150;5,6->242;7->194;8->165;9->128;10->90;11->56;else->0}
            val alpha=blend(opacity(z),opacity(z+1))
            if (alpha>0) for(t in atlas.region) layer(t,when{z<=5->8;z<=7->4;z==8->2;else->1},alpha)
        }
        if(z>=9 || z==8 && fraction>0.0) {
            val alpha=when (z) {8->blend(0,130);9->blend(130,219);15->blend(219,190)
                17->blend(190,147); in 10..14->219;16->190;else->147}
            for(t in atlas.areas.asReversed()) layer(t,when {z<11->4;z<12->2;else->1},alpha)
        }
    }
}
