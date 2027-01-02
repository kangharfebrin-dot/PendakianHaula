package id.haula.trail

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.*
import androidx.compose.ui.semantics.*
import kotlin.math.*

internal fun reordered(order:List<Int>,from:Int,to:Int):List<Int> {
    if(from !in order.indices || to !in order.indices || from==to) return order
    return order.toMutableList().apply { add(to,removeAt(from)) }
}

@Composable
internal fun MetricOrder(order:List<Int>,update:(List<Int>)->Unit) {
    var from by remember { mutableIntStateOf(-1) }
    var to by remember { mutableIntStateOf(-1) }
    Sub("Geser nama angka ke kiri atau kanan untuk mengubah urutan.")
    Row(Modifier.fillMaxWidth().semantics {
        contentDescription="Urutan angka dasbor"
    }.pointerInput(order) {
        fun column(x:Float)=floor((x/size.width.coerceAtLeast(1))*order.size).toInt().coerceIn(order.indices)
        detectHorizontalDragGestures(
            onDragStart={ from=column(it.x);to=from },
            onDragEnd={ update(reordered(order,from,to));from=-1;to=-1 },
            onDragCancel={from=-1;to=-1},
        ) { point,_-> to=column(point.position.x) }
    },horizontalArrangement=tight) {
        for((i,key) in reordered(order,from,to).withIndex()) {
            val active=i==to
            Column(Modifier.weight(1f).semantics {
                customActions=buildList {
                    if(i>0) add(CustomAccessibilityAction("Pindah ke kiri") {
                        update(reordered(order,i,i-1));true
                    })
                    if(i<order.lastIndex) add(CustomAccessibilityAction("Pindah ke kanan") {
                        update(reordered(order,i,i+1));true
                    })
                }
            }.background(if(active) Deep else soft,small)
                .padding(6.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                Ic(I.DragHandle,if(active) Lime else accent,20)
                Txt(dashboardLabels[key],12,if(active) white else ink,bold,lines=2)
            }
        }
    }
}
