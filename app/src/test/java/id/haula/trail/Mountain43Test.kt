package id.haula.trail

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class Mountain43Test {
    @Test fun clinicalMeshNeverDrawsAMissingHeight() {
        val all=MeshTrial(14) { x,y-> (x-y)/30f }
        assertEquals(392,all.triangles)
        assertEquals(675,all.points.limit())
        val gap=MeshTrial(14) { x,y-> if(x==4 && y==4) Float.NaN else 0f }
        assertEquals(all.triangles-6,gap.triangles)
        for(i in 0 until gap.elements.limit()) assertTrue(gap.points[gap.elements[i]*3+2].isFinite())
    }
    @Test fun extraCamerasKeepTheSamePlayheadAndHaveIndependentSightLines() {
        val line=RouteIndex(listOf(Geo(-7.0,110.5,1023.0),Geo(-7.01,110.5,1099.0)))
        val point=line.point(.5)
        val choices=(6..9).map { line.tour(point,it,1.0f,false,Geo(-7.005,110.49))!! }
        assertEquals(4,choices.toSet().size)
        assertTrue(choices.all { it.zoom in .6f..8f && it.tilt in 10f..86f && !it.walking })
        assertEquals(90f,choices.last().angle,.1f)
        assertEquals(10,terrainCameras.size)
        assertFalse(followView(5))
        val player=RoutePlayer(point)
        player.start(true)
        player.freeCamera()
        player.follow()
        assertTrue(player.playing)
        assertEquals(point,player.head.value)
    }

    @Test fun adaptiveAxesPreserveEverySharedBoundaryAlongTheCorridor() {
        val grid=FloatArray(65) { (it-32)*12f }
        val bend=FloatArray(grid.size).apply { this[11]=28f }
        val road=BooleanArray(grid.size).apply { this[25]=true }
        fun draw(pixels:Float):List<Int> {
            val indices=IntArray(grid.size)
            val n=detailAxis(indices,0,64,grid,bend,road,0f,88.0,4,pixels,true)
            return indices.take(n)
        }
        val regular=draw(.2f)
        assertEquals(0,regular.first())
        assertEquals(64,regular.last())
        assertTrue(regular.containsAll(listOf(11,25,31,32,33)))
        assertTrue(regular.zipWithNext().all { (a,b)->b-a in 1..4 })
        assertTrue(regular.size>draw(.001f).size)
    }

    @Test fun advancingZoomRevealsMoreRowsBeforeCrossingAnLodBoundary() {
        val xy=FloatArray(65) { it-32f }
        val none=BooleanArray(xy.size)
        val bend=FloatArray(xy.size)
        var previous=emptyList<Int>()
        val lengths=mutableSetOf<Int>()
        for(z in 120..240 step 2) {
            val out=IntArray(xy.size)
            val zoom=z/100f
            val n=detailAxis(out,0,64,xy,bend,none,0f,1.5,if(zoom<2.1f)4 else 2,.05f,true,
                detailFront(zoom,2.1f),detailFront(zoom,2.4f))
            val next=out.take(n)
            assertTrue(next.containsAll(previous))
            lengths.add(n)
            previous=next
        }
        assertEquals((0..64).toList(),previous)
        assertTrue(lengths.size>8)
    }

    @Test fun depthEdgeLeavesOcclusionDataAndSkyIntact() {
        val z=FloatArray(25) { if(it%5<=1) 40f else 10f }
        val initial=z.copyOf()
        val rgb=IntArray(25) { -1 }
        depthEdges(rgb,z,5,5,10f){}
        assertArrayEquals(initial,z,0f)
        assertNotEquals(-1,rgb[11])
        assertEquals(-1,rgb[12])
        assertNotEquals(aspectTone(.6f,0f,1f),aspectTone(-.6f,0f,1f))
    }
}
