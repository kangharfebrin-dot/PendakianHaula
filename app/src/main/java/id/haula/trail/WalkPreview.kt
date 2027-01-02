package id.haula.trail

import android.hardware.*
import android.os.SystemClock
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.*
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay

@Composable
internal fun BoxScope.WalkPreview(map:HaulaMap,scene:Scene,bearing:Float?) {
    val context=LocalContext.current
    val owner=LocalLifecycleOwner.current
    val sketch=remember(map) { WalkSketch() }
    val heading by rememberUpdatedState(bearing)
    var active by remember(map) { mutableStateOf(false) }
    var estimate by remember(map) { mutableStateOf<StepHint?>(null) }
    val sensors=context.getSystemService(SensorManager::class.java)
    val detector=remember(sensors) { sensors?.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR) }
    DisposableEffect(owner,map) {
        val listener=object:SensorEventListener {
            override fun onSensorChanged(e:SensorEvent) {
                if(active && e.values.firstOrNull()==1f)
                    sketch.move(e.timestamp/1_000_000L,heading,SystemClock.elapsedRealtime())
            }
            override fun onAccuracyChanged(s:Sensor?,a:Int) {}
        }
        fun stop(){
            active=false
            sensors?.unregisterListener(listener)
            sketch.anchor(null,-1,null,null)
            estimate=null
            map.sketch(null)
        }
        val observer=LifecycleEventObserver { _,event ->
            when(event) {
                Lifecycle.Event.ON_RESUME -> active=detector!=null && context.stepAllowed() &&
                    runCatching { sensors.registerListener(listener,detector,SensorManager.SENSOR_DELAY_NORMAL) }.getOrDefault(false)
                Lifecycle.Event.ON_PAUSE -> stop()
                else->Unit
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer); stop() }
    }
    LaunchedEffect(active,scene.lastKnown,scene.observedAt,scene.position,bearing==null) {
        estimate=null
        map.sketch(null)
        if(!active || bearing==null) return@LaunchedEffect
        if(!scene.lastKnown) {
            val stamp=scene.observedAt ?: return@LaunchedEffect
            if(SystemClock.elapsedRealtime()-stamp in 0..3000L)
                sketch.anchor(scene.position,stamp,scene.accuracy,scene.motionSpeed)
            return@LaunchedEffect
        }
        val gps=context.getSystemService(android.location.LocationManager::class.java)
        while(context.stepAllowed() && context.precise() && runCatching {
                gps.isProviderEnabled(android.location.LocationManager.GPS_PROVIDER)
            }.getOrDefault(false)) {
            val now=SystemClock.elapsedRealtime()
            estimate=sketch.hint(now)
            map.sketch(estimate)
            if(sketch.expired(now)) break
            delay(500)
        }
        estimate=null
        map.sketch(null)
    }
    if(estimate!=null) Box(Modifier.align(Alignment.TopCenter).padding(top=78.dp)) {
        Tag("Perkiraan • ${estimate?.count} langkah • bukan GPS",white,androidx.compose.ui.graphics.Color(0xff683699))
    }
}
