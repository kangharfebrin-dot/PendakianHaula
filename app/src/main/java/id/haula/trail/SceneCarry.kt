package id.haula.trail

import android.graphics.Bitmap
import android.graphics.Picture
import android.graphics.Rect
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.core.graphics.withSave
import kotlinx.coroutines.delay
import kotlin.math.max

/** A one-shot transition. No screen capture, copies, file, navigation history
 * or reference to an Activity. Both layers are already published and immutable. */
internal class SceneCarry private constructor(
    val pixels:Bitmap,val overlay:Picture,val shiftX:Float,val shiftY:Float
) {
    companion object {
        fun of(bitmap:Bitmap,ink:Picture,x:Float=0f,y:Float=0f):SceneCarry? {
            val heap=Runtime.getRuntime()
            val free=heap.maxMemory()-heap.totalMemory()+heap.freeMemory()
            if(free < (64L shl 20) || ink.width<1 || ink.height<1 || bitmap.isRecycled) return null
            return SceneCarry(bitmap,ink,x,y)
        }
    }
}

@Composable
internal fun LayerArrival(d:Destination,ready:Boolean) {
    var carry by remember(d.key) { mutableStateOf(d.arrival.also { d.arrival=null }) }
    val scene=carry ?: return
    val opacity=remember(scene) { Animatable(1f) }
    LaunchedEffect(scene,ready) {
        // Yield to the error message even if the new layer cannot load.
        if(!ready) delay(2500)
        opacity.animateTo(0f,tween(225))
        carry=null
    }
    val bounds=remember(scene) { Rect(0,0,scene.overlay.width,scene.overlay.height) }
    val paint=remember { android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG) }
    Canvas(Modifier.fillMaxSize().graphicsLayer {
        alpha=opacity.value
        clip=true
    }) {
        val factor=max(size.width/bounds.width(),size.height/bounds.height())
        drawIntoCanvas { target->
            target.nativeCanvas.withSave {
                translate(size.width*.5f,size.height*.5f)
                scale(factor,factor)
                translate(scene.shiftX-bounds.width()*.5f,scene.shiftY-bounds.height()*.5f)
                drawBitmap(scene.pixels,null,bounds,paint)
                drawPicture(scene.overlay)
            }
        }
    }
}
