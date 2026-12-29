package id.haula.trail

import androidx.compose.ui.graphics.*
import androidx.compose.material.icons.outlined.*
import org.junit.Assert.*
import org.junit.Test

class PaletteTest {
    private fun ratio(a:Color,b:Color):Float {
        val x=a.luminance()+.05f
        val y=b.luminance()+.05f
        return maxOf(x,y)/minOf(x,y)
    }
    @Test fun labelsAndElevationBadgesContrastInBothThemes() {
        for (tone in TrailTone.entries) {
            for (bg in listOf(white,Warm,tone.pale)) assertTrue(tone.name,ratio(tone.day,bg)>=4.5f)
            for (bg in listOf(Color.Black,Color(0xff14231f),tone.shade)) assertTrue(tone.name,ratio(tone.night,bg)>=4.5f)
        }
        for (color in gradeColors) assertTrue(ratio(Color(color),white)>=4.5f)
        for (color in gradeNight) assertTrue(ratio(Color(color),Deep)>=4.5f)
        assertEquals(TrailTone.Water,iconTone(I.WaterDrop))
        assertEquals(TrailTone.Climb,iconTone(I.Backpack))
        assertEquals(TrailTone.Time,iconTone(I.Schedule))
        assertEquals(TrailTone.Safety,iconTone(I.MedicalServices))
    }
}
