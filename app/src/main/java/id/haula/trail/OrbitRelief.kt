package id.haula.trail

import kotlin.math.*

/** Shaded relief for land outside the fine imagery. Normals use the real
 * elevation grid, including its gaps. Lighting is illustrative, from NW.
 * The RGB photograph stays unchanged inside a Sentinel footprint. */
internal fun shadeOrbit(pixels:IntArray,size:OrbitSize,pose:OrbitCamera,terrain:Terrain,
                        images:List<EarthTile>,enhance:Boolean=false,sun:OrbitLight?=null,check:()->Unit={}):Boolean {
    if(pose.level<6.5 || pose.lat !in -14.0..10.0 || pose.lon !in 91.0..145.0)return false
    val w=size.width
    val h=size.height
    if(w<2 || h<2)return false
    val short=min(w,h).toDouble()
    val eye=OrbitProjection(pose,short)
    val scale=pose.metres(short)
    val reach=scale*hypot(w.toDouble(),h.toDouble())*.53/(EARTH*RAD)*(if(pose.lean>0) 3.2 else 1.0)
    val left=pose.lon-reach*1.05
    val right=pose.lon+reach*1.05
    val bottom=pose.lat-reach
    val top=pose.lat+reach
    val areas=images.filter { it.overlaps(left,bottom,right,top) }
    if(!enhance && areas.any { it.west<=left && it.east>=right && it.south<=bottom && it.north>=top })return false
    val step=max(2,ceil(max(20.0/scale,max(w,h)/385.0)).toInt())
    val cols=(w-1)/step+4
    val rows=(h-1)/step+4
    val heights=FloatArray(rows*cols){Float.NaN}
    val ratios=FloatArray(rows*cols)
    val xy=DoubleArray(2)
    val spacing=step*scale
    val wide=spacing>132 || pose.shortSide()>81000.0
    val gain=((pose.level-6.5)*.62).coerceIn(0.0,1.0).toFloat()
    for(y in 0 until rows) {
        check()
        val v=((y-1)*step+.5-h*.5)/eye.radius
        for(x in 0 until cols) {
            val u=((x-1)*step+.5-w*.5)/eye.radius
            val z=1-u*u-v*v
            if(z<=0)continue
            eye.inverse(u,v,sqrt(z),xy)
            val point=Geo(xy[1],xy[0])
            var amount=1f
            for(j in areas.indices) {
                // Transition on the relief side of the image boundary.
                val edge=areas[j].coverage(point)
                amount=min(amount,(-edge*9).coerceIn(0.0,1.0).toFloat())
            }
            if(enhance) amount=max(amount,.32f)
            if(amount<=0) continue
            val i=y*cols+x
            ratios[i]=amount*gain
            heights[i]=terrain.surfaceHeight(point,distant=wide)?.toFloat() ?: continue
        }
    }
    // Separate illumination from colour. A continuous, normalized Lambert
    // term retains detail on steep slopes, including their shaded sides.
    val shade=FloatArray(rows*cols)
    val land=FloatArray(rows*cols)
    var any=false
    val zx=sun?.let { -it.x } ?: ((eye.cr-eye.sr)*.5).toFloat()
    val zy=sun?.let { -it.y } ?: ((eye.cr+eye.sr)*.5).toFloat()
    val up=sun?.z ?: .7071f
    val rise=(1.0/(2*spacing)).toFloat()
    for(y in 1 until rows-1) for(x in 1 until cols-1){
        val i=y*cols+x
        val z=heights[i]
        if(!z.isFinite() || z<=0f)continue
        val dx=heights[i+1]-heights[i-1]
        val dy=heights[i+cols]-heights[i-cols]
        if(!dx.isFinite() || !dy.isFinite())continue
        val nx=dx*rise
        val ny=dy*rise*pose.squeeze.toFloat()
        val lambert=(nx*zx+ny*zy+up)/sqrt(1f+nx*nx+ny*ny)
        land[i]=ratios[i]*min(z/45f,1f)
        shade[i]=land[i]*(.44f+.84f*max(0f,lambert))
        any=true
    }
    if(!any)return false
    val reflectance=FloatArray(256) { x->x*.53f+.47f*sqrt(x*255f) }
    for(y in 0 until h){
        if(y%16==0)check()
        val row=(y/step+1)*cols
        val f=y%step/step.toFloat()
        for(x in 0 until w) {
            val i=row+x/step+1
            val t=x%step/step.toFloat()
            val a=shade[i]+(shade[i+1]-shade[i])*t
            val b=shade[i+cols]+(shade[i+cols+1]-shade[i+cols])*t
            val light=a+(b-a)*f
            if(light<=0f)continue
            val u=land[i]+(land[i+1]-land[i])*t
            val v=land[i+cols]+(land[i+cols+1]-land[i+cols])*t
            val amount=u+(v-u)*f
            val base=1f-amount
            val sky=amount*15f
            val j=y*w+x
            val rgb=pixels[j]
            val red=rgb ushr 16 and 255
            val green=rgb ushr 8 and 255
            val b0=rgb and 255
            val r=min(255,(base*red+light*reflectance[red]+sky*.55f+.5f).toInt())
            val g=min(255,(base*green+light*reflectance[green]+sky*.8f+.5f).toInt())
            val blue=min(255,(base*b0+light*reflectance[b0]+sky*1.35f+.5f).toInt())
            pixels[j]=(rgb and -16777216) or (r shl 16) or (g shl 8) or blue
        }
    }
    return true
}
