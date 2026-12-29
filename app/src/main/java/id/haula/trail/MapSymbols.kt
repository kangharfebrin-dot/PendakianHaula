package id.haula.trail

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path

/** Original vector marks shared by the Mapsforge layer and its Compose legend. */
internal enum class MapSymbol(val title: String, val color: Int, val light: Int) {
    Peak("Puncak", 0xff6c4426.toInt(), 0xffffd698.toInt()),
    Spring("Sumber air", 0xff006399.toInt(), 0xff83d9ff.toInt()),
    Camp("Kemah", 0xff69409a.toInt(), 0xffd8b9ff.toInt()),
    Hut("Shelter", 0xff684294.toInt(), 0xffdfcaff.toInt()),
    Base("Basecamp", 0xffa34215.toInt(), 0xffffb794.toInt()),
    Post("Pos", 0xff884217.toInt(), 0xffffc893.toInt()),
    Danger("Bahaya", 0xffb62018.toInt(), 0xffffa198.toInt()),
    Pin("Penanda", 0xff094d40.toInt(), 0xff94ecce.toInt());

    companion object {
        fun from(type: String) = when (type) {
            "Puncak" -> Peak
            "Sumber air" -> Spring
            "Kemah" -> Camp
            "Shelter" -> Hut
            "Basecamp" -> Base
            "Pos" -> Post
            "Bahaya" -> Danger
            else -> Pin
        }
    }
}

internal class MapSymbols {
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val outlines = MapSymbol.entries.associateWith { mark ->
        Path().apply {
            when (mark) {
                MapSymbol.Peak -> {
                    moveTo(0f,-7f); lineTo(7f,5f); lineTo(-7f,5f)
                }
                MapSymbol.Spring -> {
                    moveTo(0f,-8f)
                    cubicTo(1f,-5f,5.5f,-1.5f,5.5f,2f)
                    cubicTo(5.5f,8.5f,-5.5f,8.5f,-5.5f,2f)
                    cubicTo(-5.5f,-1.5f,-1f,-5f,0f,-8f)
                }
                MapSymbol.Camp -> {
                    moveTo(-7.5f,5.5f); lineTo(-1.2f,-5f); lineTo(-2.5f,-7f)
                    lineTo(-.7f,-7f); lineTo(0f,-6f); lineTo(.7f,-7f); lineTo(2.5f,-7f)
                    lineTo(1.2f,-5f); lineTo(7.5f,5.5f)
                }
                MapSymbol.Hut -> {
                    moveTo(0f,-7f); lineTo(7f,-1f); lineTo(5.5f,-1f); lineTo(5.5f,6f)
                    lineTo(-5.5f,6f); lineTo(-5.5f,-1f); lineTo(-7f,-1f)
                }
                MapSymbol.Base -> {
                    moveTo(-5f,7f); lineTo(-5f,-7f); lineTo(6.5f,-7f)
                    lineTo(4f,-3f); lineTo(6.5f,1f); lineTo(-2.5f,1f); lineTo(-2.5f,7f)
                }
                MapSymbol.Post -> {
                    moveTo(0f,-7f); lineTo(7f,0f); lineTo(0f,7f); lineTo(-7f,0f)
                }
                MapSymbol.Danger -> {
                    moveTo(0f,-7.5f); lineTo(7.5f,6f); lineTo(-7.5f,6f)
                }
                MapSymbol.Pin -> addCircle(0f,0f,5.5f,Path.Direction.CW)
            }
            close()
        }
    }

    fun draw(canvas: Canvas, x: Float, y: Float, unit: Float, mark: MapSymbol, dark: Boolean) {
        val path = outlines.getValue(mark)
        val border = if (dark) 0xff102625.toInt() else 0xfffffff9.toInt()
        val save = canvas.save()
        try {
            canvas.translate(x,y)
            canvas.scale(unit,unit)
            pen.style = Paint.Style.FILL_AND_STROKE
            pen.strokeWidth = 3.4f
            pen.color = border
            canvas.drawPath(path,pen)
            pen.style = Paint.Style.FILL
            pen.color = if (dark) mark.light else mark.color
            canvas.drawPath(path,pen)
            pen.color = border
            when (mark) {
                MapSymbol.Peak -> {
                    pen.strokeWidth = 1.2f
                    canvas.drawLine(-2f,-1f,0f,-4.2f,pen)
                    canvas.drawLine(0f,-4.2f,2f,-1f,pen)
                }
                MapSymbol.Hut -> canvas.drawRect(-1.6f,1f,1.6f,6f,pen)
                MapSymbol.Camp -> {
                    pen.strokeWidth = 1.6f
                    canvas.drawLine(-2.7f,5.5f,0f,.3f,pen)
                    canvas.drawLine(0f,.3f,2.7f,5.5f,pen)
                }
                MapSymbol.Danger -> {
                    pen.strokeWidth = 1.5f
                    canvas.drawLine(0f,-2f,0f,1f,pen)
                    canvas.drawCircle(0f,3.6f,.9f,pen)
                }
                MapSymbol.Post -> canvas.drawCircle(0f,0f,2f,pen)
                MapSymbol.Spring -> canvas.drawCircle(-1.8f,2.3f,1.1f,pen)
                else -> Unit
            }
        } finally { canvas.restoreToCount(save) }
    }
}
