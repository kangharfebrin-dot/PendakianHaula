package id.haula.trail

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import java.io.File
import kotlin.math.max
import kotlinx.coroutines.*

fun Store.saveImage(uri: Uri): String {
    val source = ImageDecoder.createSource(ctx.contentResolver, uri)
    val pic =
        ImageDecoder.decodeBitmap(source) { d, info, _ ->
            val w = info.size.width
            val h = info.size.height
            val scale = 1600.0 / max(w, h)
            if (scale < 1)
                d.setTargetSize(
                    (w * scale).toInt().coerceAtLeast(1),
                    (h * scale).toInt().coerceAtLeast(1),
                )
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    val name = uid() + ".jpg"
    File(folder, name).outputStream().use {
        check(pic.compress(Bitmap.CompressFormat.JPEG, 87, it))
    }
    pic.recycle()
    return name
}

@Composable
fun LocalPhoto(name: String, modifier: Modifier, edgeSize: Int = 400) {
    val db = repo
    val img by
        produceState<ImageBitmap?>(null, name, edgeSize) {
            value =
                withContext(Dispatchers.IO) {
                    runCatching {
                        val source = ImageDecoder.createSource(File(db.folder, name))
                        ImageDecoder.decodeBitmap(source) { d, info, _ ->
                                val largest = max(info.size.width, info.size.height)
                                if (largest > edgeSize)
                                    d.setTargetSampleSize((largest / edgeSize).coerceAtLeast(1))
                            }
                            .asImageBitmap()
                    }
                        .getOrNull()
                }
        }
    Box(modifier.clip(small).background(soft), contentAlignment = Alignment.Center) {
        val b = img
        if (b == null) Ic(I.Image, muted)
        else Image(b, "Foto lokal", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

@Composable
fun PhotoPicker(photo: String, update: (String) -> Unit) {
    val v = hub
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = gap) {
        if (photo != "") LocalPhoto(photo, Modifier.size(66.dp))
        Action(
            if (photo.isEmpty()) "Tambahkan foto" else "Ganti foto",
            I.AddPhotoAlternate,
            Modifier.weight(1f),
            alt = true,
        ) {
            v.image(update)
        }
        if (photo != "") Glyph(I.Close, "Lepas foto") { update("") }
    }
}
