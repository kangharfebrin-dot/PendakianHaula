package id.haula.trail

import android.content.Context
import kotlin.math.floor

class Places(context: Context) {
    private fun cell(x: Int, y: Int) = x * 4000 + y

    private fun idx(v: Double) = floor(v * 10).toInt()

    private val byCell = HashMap<Int, MutableList<Pin>>()
    val all: List<Pin> by lazy { byCell.values.flatten().sortedBy { it.name.lowercase() } }
    var size = 0
        private set

    init {
        if (context.assets.list("")?.contains("spots.tsv") == true)
            context.assets.open("spots.tsv").bufferedReader().useLines { lines ->
                lines.forEach { line ->
                    val fields = line.split('\t')
                    if (fields.size >= 4) {
                        val p = Geo(fields[1].toDouble(), fields[2].toDouble())
                        val pin = Pin(fields[3], p, fields[0], id = "osm-" + size, added = 0)
                        byCell.getOrPut(cell(idx(p.lon), idx(p.lat))) { mutableListOf() }.add(pin)
                        size++
                    }
                }
            }
    }

    fun nearby(at: Geo, radius: Double = 10000.0): List<Pair<Pin, Double>> {
        val result = ArrayList<Pair<Pin, Double>>()
        val x = idx(at.lon)
        val y = idx(at.lat)
        for (i in x - 2..x + 2) for (j in y - 2..y + 2) for (pin in byCell[cell(i, j)].orEmpty()) {
            val d = distance(at, pin.at)
            if (d < radius) result.add(pin to d)
        }
        return result.sortedBy { it.second }
    }
}
