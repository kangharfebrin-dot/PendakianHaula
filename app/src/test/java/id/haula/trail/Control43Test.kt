package id.haula.trail

import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class Control43Test {
    @Test fun oldGraphicsKeepUserSelectionsAndAccessibleDefaults() {
        val g=Json.decodeFromString<Graphics>("""{"quality":3,"camera":4,"full":true}""")
        assertEquals(Graphics(quality=3,camera=4,full=true),g)
        assertEquals(1f,g.opacity())
        assertEquals(0,g.hideAfter)
        assertFalse(g.minimal || g.stepHint || g.feedback)
        assertEquals(1f,g.copy(panel=2,outdoor=true).opacity())
        assertEquals(0,g.copy(dock=2).dockOffset(true))
        val f=FieldSetup(graphics=g.copy(minimal=true,shortcut=5,dock=2,hideAfter=2))
        assertEquals(f,Json.decodeFromString<FieldSetup>(Json.encodeToString(f)))
    }
    @Test fun expirationNeverHidesButtonsWhilePressedOrAfterANewContact() {
        val c=IdleControls(5000L,true)
        assertFalse(c.visible)
        c.show()
        c.down=true
        c.expire(c.epoch)
        assertTrue(c.visible)
        val t=c.epoch
        c.down=false
        c.show()
        c.expire(t)
        assertTrue(c.visible)
        c.expire(c.epoch)
        assertFalse(c.visible)
        val locked=IdleControls(0,false)
        locked.expire(0)
        assertTrue(locked.visible)
    }
    @Test fun movingAnItemKeepsEveryMetricOnce() {
        val current=listOf(3,5,9)
        assertEquals(listOf(5,9,3),reordered(current,0,2))
        assertEquals(listOf(9,3,5),reordered(current,2,0))
        assertEquals(current,reordered(current,-1,3))
        assertEquals(current,reordered(reordered(current,2,0),0,2))
    }
}
