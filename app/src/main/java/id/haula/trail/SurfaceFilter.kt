package id.haula.trail

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Shader
import android.os.Build
import kotlin.math.*

/** GPU presentation only. The original DEM, samples and camera maths remain independent.
 * Older and software canvases use the CPU image. No GL context or extra surface to lose. */
internal class SurfaceFilter {
    private val rect=Rect()
    private val brush=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private var program:Program?=null
    private var blocked=false
    @Volatile var sphereReady=false
        private set
    fun draw(c:Canvas,b:Bitmap,w:Int,h:Int,amount:Float,world:Bitmap?=null,eye:OrbitCamera?=null,region:Bitmap?=null,light:OrbitLight?=null) {
        if(w<=0 || h<=0) return
        rect.set(0,0,w,h)
        if (!blocked && Build.VERSION.SDK_INT>=33 && c.isHardwareAccelerated &&
            (world!=null || amount>0 && w>b.width)) {
            try {
                if (project(c,world ?: b,w,h,if(world==null) null else eye,amount,region,light)) return
            } catch (e:RuntimeException) {
                blocked=true
                sphereReady=false
                program=null
                android.util.Log.w("Haula","Filter layar tidak didukung. Menggunakan gambar dasar.",e)
            }
        }
        c.drawBitmap(b,null,rect,brush)
    }

    @androidx.annotation.RequiresApi(33)
    private fun project(c:Canvas,b:Bitmap,w:Int,h:Int,eye:OrbitCamera?,amount:Float,region:Bitmap?,light:OrbitLight?):Boolean {
        if (blocked || w<=0 || h<=0) return false
        try {
            val p=program ?: Program().also { program=it }
            brush.shader=p.sample(b,w,h,eye,amount,region,light)
            c.drawRect(0f,0f,w.toFloat(),h.toFloat(),brush)
            if (eye!=null && c.isHardwareAccelerated) sphereReady=true
            return true
        } finally { brush.shader=null }
    }

    @androidx.annotation.RequiresApi(33)
    internal class Program {
        // Android uses child.eval(p). Some native Skia backends still
        // parse only the earlier spelling of this sampling operation.
        private fun compile(source:String) = try {
            android.graphics.RuntimeShader(source)
        } catch(e: IllegalArgumentException) {
            if (e.message?.contains("swizzle value of type 'shader'")!=true) throw e
            android.graphics.RuntimeShader(source.replace("tex.eval(","sample(tex,").replace("nation.eval(","sample(nation,"))
        }
        private val detail=compile("""
            uniform shader tex;
            uniform float2 scale;
            uniform float amount;
            half4 main(float2 at) {
                float2 q=at*scale;
                half4 base=tex.eval(q);
                half4 m=(tex.eval(q+float2(1,0))+tex.eval(q-float2(1,0))+
                         tex.eval(q+float2(0,1))+tex.eval(q-float2(0,1)))*0.25;
                half3 gain=clamp((base.rgb-m.rgb)*half(amount),half3(-0.055),half3(0.055));
                return half4(clamp(base.rgb+gain,half3(0),half3(base.a)),base.a);
            }
        """)
        // Orthographic sphere in local canvas coordinates, including roll and the date line.
        private val sphere by lazy {
            compile("""
                uniform shader tex;
                uniform shader nation;
                uniform float2 grid;
                uniform float2 blend;
                uniform float3 solar;
                uniform float2 lamps;
                uniform float2 size;
                uniform float2 dims;
                uniform float2 rot;
                uniform float2 meridian;
                uniform float longitude;
                uniform float radius;
                half4 main(float2 at) {
                    float2 p=(at-size*0.5)/radius;
                    float d=dot(p,p);
                    if(d>=1.0) return half4(0.0);
                    float z=sqrt(1.0-d);
                    float u=dot(p,rot);
                    float v=p.y*rot.x-p.x*rot.y;
                    float lat=asin(clamp(z*meridian.x-v*meridian.y,-1.0,1.0));
                    float lon=longitude+atan(u,z*meridian.y+v*meridian.x);
                    float2 uv=float2(fract(lon*0.15915494309+0.5),0.5-lat*0.31830988618);
                    float3 rgb=float3(tex.eval(uv*dims).rgb);
                float2 geo=float2(uv.x*360.-180.,lat*57.29577951);
                float2 texel=float2((geo.x-92.)/52.,(9.-geo.y)/22.);
                float margin=min(min(geo.x-92.,144.-geo.x),min(geo.y+13.,9.-geo.y));
                if(margin>0. && blend.x>0.) {
                    float gain=clamp(min(blend.x,margin*blend.y),0.,1.);
                    rgb=mix(rgb,float3(nation.eval(texel*grid).rgb),gain);
                }
                float light=clamp(0.26+0.90*z-0.24*p.x-0.21*p.y,0.28,1.14);
                if(lamps.y>0.) light=clamp(0.58+0.56*dot(float3(p,z),solar),0.34,1.14);
                light=mix(1.,light,lamps.x);
                float3 air=float3(0.125,0.451,0.722)*(1.0-z)*(1.0-z)*lamps.x;
                return half4(min(rgb*light+air,float3(1.0)),1.0)*half(clamp((1.0-d)*radius*0.5,0.0,1.0));
                }
            """)
        }
        private var texture:BitmapShader?=null
        private var last:Bitmap?=null
        private var wrapping=false
        private var enhanced=true
        private var tile:Bitmap?=null
        private var regional:BitmapShader?=null
        private fun filtered(bitmap:Bitmap,wrap:Boolean):BitmapShader {
            val shader=BitmapShader(bitmap,if(wrap) Shader.TileMode.REPEAT else Shader.TileMode.CLAMP,Shader.TileMode.CLAMP)
            if(enhanced && Build.VERSION.SDK_INT>=34 && bitmap.hasMipMap()) shader.setMaxAnisotropy(4)
            else shader.filterMode=BitmapShader.FILTER_MODE_LINEAR
            return shader
        }
        fun sample(b:Bitmap,w:Int,h:Int,pose:OrbitCamera?,amount:Float,region:Bitmap?=null,light:OrbitLight?=null):Shader {
            return try {
                bind(b,w,h,pose,amount,region,light)
            } catch(error:UnsatisfiedLinkError) {
                // Some Android runtimes expose the API without its native
                // anisotropic path. Retry the very same textures with bilinear sampling.
                if(!enhanced || !bitmapUsesMipmaps(b,region)) throw error
                enhanced=false
                last=null;tile=null;regional=null;texture=null
                bind(b,w,h,pose,amount,region,light)
            }
        }
        private fun bitmapUsesMipmaps(b:Bitmap,region:Bitmap?)=b.hasMipMap() || region?.hasMipMap()==true
        private fun bind(b:Bitmap,w:Int,h:Int,pose:OrbitCamera?,amount:Float,region:Bitmap?,light:OrbitLight?):Shader {
            if(b!==last || wrapping!=(pose!=null)) {
                wrapping=pose!=null
                texture=filtered(b,pose!=null)
                last=b
            }
            val effect=if(pose==null) detail else sphere
            effect.setInputShader("tex",checkNotNull(texture))
            if(pose==null) {
                effect.setFloatUniform("scale",b.width.toFloat()/w,b.height.toFloat()/h)
                effect.setFloatUniform("amount",amount)
            } else {
                if(region!==tile) { tile=region; regional=region?.let { filtered(it,false) } }
                effect.setInputShader("nation",regional ?: checkNotNull(texture))
                effect.setFloatUniform("grid",region?.width?.toFloat() ?: 1f,region?.height?.toFloat() ?: 1f)
                effect.setFloatUniform("blend",if(region==null) 0f else ((pose.level-.65)*365/256).toFloat().coerceIn(0f,1f),
                    ((70+(pose.level-1.35).coerceIn(.0,2.0)*70)/256).toFloat())
                effect.setFloatUniform("solar",light?.x ?: 0f,light?.y ?: 0f,light?.z ?: 0f)
                effect.setFloatUniform("lamps",((3-pose.level)*.5).toFloat().coerceIn(0f,1f),if(light==null) 0f else 1f)
                effect.setFloatUniform("size",w.toFloat(),h.toFloat())
                effect.setFloatUniform("dims",b.width.toFloat(),b.height.toFloat())
                effect.setFloatUniform("rot",cos(pose.roll*RAD).toFloat(),sin(pose.roll*RAD).toFloat())
                effect.setFloatUniform("meridian",sin(pose.lat*RAD).toFloat(),cos(pose.lat*RAD).toFloat())
                effect.setFloatUniform("longitude",(pose.lon*RAD).toFloat())
                effect.setFloatUniform("radius",pose.radius(min(w,h).toDouble()).toFloat())
            }
            return effect
        }
    }
}
