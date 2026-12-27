package id.haula.trail

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import kotlin.math.*
import kotlin.random.Random
import kotlinx.coroutines.*

/** Illustration in normalized coordinates. Rebuild paths only after a layout change. */
@Composable
fun Landscape(modifier: Modifier) {
    Canvas(modifier) {
        val sx = size.width / 400f
        val sy = size.height / 250f
        val r = Random(29)
        scale(sx, sy, Offset.Zero) {
            drawRect(
                Brush.verticalGradient(
                    listOf(Color(0xff89bcb3), Color(0xffffdfab), Color(0xffffb16f)),
                    0f,
                    176f,
                ),
                size = Size(400f, 250f),
            )
            for (i in 0..4) drawCircle(
                Color(0xffffe9b0).copy(alpha = .17f),
                72 - i * 10f,
                Offset(302f, 68f),
            )
            drawCircle(Color(0xfffff2b9), 28f, Offset(302f, 68f))
            for (i in 0..16) {
                val x = r.nextInt(-30, 395).toFloat()
                val y = r.nextInt(22, 125).toFloat()
                val p =
                    Path().apply {
                        moveTo(x, y)
                        relativeQuadraticBezierTo(28f, -r.nextInt(2, 7).toFloat(), 68f, -1f)
                        close()
                    }
                drawPath(p, Color.White.copy(.36f))
            }
            fun ridge(
                color: Long,
                coords: List<Pair<Int, Int>>,
                noise: Float,
                trees: Int = 0,
            ): Path {
                val path = Path()
                path.moveTo(-1f, 260f)
                var j = 1
                for (x in -1..401) {
                    if (j < coords.lastIndex && x > coords[j].first) j++
                    val (a, l) = coords[j - 1]
                    val (b, h) = coords[j]
                    val y =
                        l +
                            (h - l) * (x - a).toFloat() / (b - a) +
                            noise *
                                (.55f * sin(x * .38f) + .32f * cos(x * .92f) + r.nextFloat() - .5f)
                    path.lineTo(x.toFloat(), y)
                    if (trees > 0 && r.nextInt(4) == 1) {
                        val tall = trees * (.35f + r.nextFloat())
                        path.lineTo(x - tall * .26f, y + 1)
                        path.lineTo(x.toFloat(), y - tall)
                        path.lineTo(x + tall * .24f, y + 1)
                        path.lineTo(x.toFloat(), y)
                    }
                }
                path.lineTo(401f, 260f)
                path.close()
                drawPath(path, Color(color.toInt()))
                return path
            }
            ridge(
                0xff9fb3a0,
                listOf(
                    0 to 75,
                    50 to 88,
                    74 to 80,
                    117 to 110,
                    190 to 121,
                    240 to 96,
                    285 to 102,
                    328 to 80,
                    365 to 94,
                    400 to 85,
                ),
                3f,
            )
            ridge(
                0xff739a8e,
                listOf(
                    0 to 119,
                    52 to 113,
                    130 to 141,
                    231 to 121,
                    288 to 106,
                    320 to 93,
                    345 to 102,
                    400 to 81,
                ),
                3f,
            )
            val main =
                ridge(
                    0xff447d72,
                    listOf(
                        0 to 144,
                        64 to 115,
                        99 to 108,
                        128 to 98,
                        166 to 75,
                        178 to 66,
                        187 to 68,
                        198 to 64,
                        208 to 71,
                        221 to 79,
                        248 to 99,
                        275 to 112,
                        340 to 133,
                        400 to 160,
                    ),
                    2.6f,
                )
            clipPath(main) {
                for (i in 0..95) {
                    val x = 162f + r.nextFloat() * 57
                    val tip = x + (x - 190) * r.nextFloat() * 6 - r.nextFloat() * 34
                    val p =
                        Path().apply {
                            moveTo(x, 61f)
                            quadraticBezierTo(
                                x + r.nextInt(-6, 9),
                                81f,
                                tip,
                                130f + r.nextFloat() * 28f,
                            )
                            lineTo(x + 7, 65f)
                            close()
                        }
                    drawPath(
                        p,
                        if (i % 3 == 0) Color(0xff235958).copy(.36f)
                        else Color(0xfffed391).copy(if (x > 193) .16f else .06f),
                    )
                }
                drawRect(
                    Brush.verticalGradient(listOf(Color.Transparent, Color(0xffcee0bb)), 88f, 143f),
                    size = Size(400f, 250f),
                )
            }
            ridge(
                0xff477e6d,
                listOf(
                    0 to 92,
                    35 to 105,
                    69 to 113,
                    124 to 131,
                    149 to 138,
                    215 to 159,
                    293 to 154,
                    351 to 174,
                    400 to 130,
                ),
                1.7f,
                3,
            )
            ridge(
                0xff285e54,
                listOf(
                    0 to 132,
                    74 to 156,
                    160 to 174,
                    224 to 150,
                    290 to 139,
                    342 to 119,
                    400 to 110,
                ),
                1.8f,
                5,
            )
            ridge(
                0xff17473f,
                listOf(
                    0 to 132,
                    60 to 145,
                    120 to 161,
                    187 to 185,
                    285 to 189,
                    332 to 162,
                    400 to 129,
                ),
                1.6f,
                7,
            )
            ridge(
                0xff0d352f,
                listOf(0 to 159, 90 to 183, 145 to 194, 235 to 206, 334 to 174, 400 to 140),
                1.4f,
                11,
            )
            fun pine(x: Float, y: Float, h: Float) {
                val c = Color(0xff0d352f)
                drawLine(c, Offset(x, y), Offset(x + 1, y - h), h * .023f)
                for (i in 1..16) {
                    val a = y - h + i * h / 21
                    val width = (.02f + i * .009f) * h
                    for (s in listOf(-1, 1)) {
                        val p =
                            Path().apply {
                                moveTo(x + 1, a - h * .08f)
                                for (j in 1..7) lineTo(
                                    x + s * width * j / 7,
                                    a - h * .07f + j * .018f * h + r.nextFloat() * h * .037f,
                                )
                                lineTo(x, a + h * .04f)
                                close()
                            }
                        drawPath(p, c)
                    }
                }
            }
            pine(11f, 190f, 91f)
            pine(35f, 189f, 62f)
            pine(370f, 179f, 81f)
            pine(394f, 170f, 106f)
            for (i in 0..4) {
                val x = 137f + r.nextFloat() * 45
                val y = 37f + r.nextFloat() * 19
                drawPath(
                    Path().apply {
                        moveTo(x, y)
                        relativeQuadraticBezierTo(3f, 0f, 4f, 2f)
                        relativeQuadraticBezierTo(2f, -3f, 5f, -3f)
                    },
                    Deep,
                    style = Stroke(.9f),
                )
            }
            drawRect(
                Brush.verticalGradient(
                    listOf(Color.Transparent, Deep.copy(.65f), Deep),
                    108f,
                    230f,
                ),
                size = Size(400f, 250f),
            )
        }
    }
}

@Composable
fun Brand() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Canvas(Modifier.size(35.dp)) {
            val s = size.width / 36f
            scale(s, s, Offset.Zero) {
                drawCircle(Clay, 3.4f, Offset(27f, 7f))
                drawPath(
                    Path().apply {
                        moveTo(1f, 28f)
                        lineTo(14f, 5f)
                        lineTo(19f, 14f)
                        lineTo(16.4f, 18f)
                        lineTo(14f, 14f)
                        lineTo(6f, 28f)
                        close()
                        moveTo(10f, 28f)
                        lineTo(21f, 11f)
                        lineTo(35f, 28f)
                        lineTo(29f, 28f)
                        lineTo(21f, 19f)
                        lineTo(16f, 28f)
                        close()
                    },
                    Color(0xff33926f),
                )
            }
        }
        Txt("Haula", 24, ink, FontWeight.ExtraBold, spacing = -.9f)
    }
}
