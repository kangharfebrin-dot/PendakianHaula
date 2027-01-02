package id.haula.trail

import android.opengl.EGL14.*
import android.opengl.EGLConfig
import android.opengl.GLES20.*
import androidx.compose.runtime.*
import java.nio.*
import kotlin.math.*
import kotlinx.coroutines.*

/** An isolated depth-tested draw from the current elevation grid. No SurfaceView,
 * application window, camera or user track is passed to EGL. The test does not
 * select a new renderer, request a display mode or store any measurements. */
internal class MeshTrial(val cells:Int,elevation:(Int,Int)->Float) {
    init { require(cells in 1..160) }
    val points:FloatBuffer=direct((cells+1)*(cells+1)*12).asFloatBuffer()
    val elements:ShortBuffer=direct(12*cells*cells).asShortBuffer()
    val triangles get()=elements.limit()/3
    private fun direct(n:Int)=ByteBuffer.allocateDirect(n).order(ByteOrder.nativeOrder())

    init {
        val row=cells+1
        for(y in 0..cells) for(x in 0..cells) {
            points.put(1.7f*x/cells-.85f).put(1.7f*y/cells-.85f).put(elevation(x,y))
        }
        points.flip()
        fun add(a:Int,b:Int,c:Int) {
            if(points[3*a+2].isFinite() && points[3*b+2].isFinite() && points[3*c+2].isFinite())
                elements.put(a.toShort()).put(b.toShort()).put(c.toShort())
        }
        for(y in 0 until cells) for(x in 0 until cells) {
            val a=y*row+x
            add(a,a+1,a+row+1)
            add(a,a+row+1,a+row)
        }
        elements.flip()
    }

    private fun shader(type:Int,source:String):Int {
        val shader=glCreateShader(type)
        glShaderSource(shader,source)
        glCompileShader(shader)
        val ok=IntArray(1)
        glGetShaderiv(shader,GL_COMPILE_STATUS,ok,0)
        check(ok[0]!=0)
        return shader
    }

    private fun measure():Double {
        val vert=shader(GL_VERTEX_SHADER,"""
            attribute vec3 p;
            varying float h;
            void main(){
                h=p.z+.5;
                gl_Position=vec4(p.x,p.z*.68-p.y*.58,-p.y*.54-p.z*.4,1.);
            }
        """.trimIndent())
        val frag=shader(GL_FRAGMENT_SHADER,"""
            precision mediump float;
            varying float h;
            void main(){ gl_FragColor=vec4(.16+h*.44,.4+h*.45,.36,1.); }
        """.trimIndent())
        val program=glCreateProgram()
        glAttachShader(program,vert)
        glAttachShader(program,frag)
        glLinkProgram(program)
        val ok=IntArray(1)
        glGetProgramiv(program,GL_LINK_STATUS,ok,0)
        check(ok[0]!=0)
        glUseProgram(program)
        val attr=glGetAttribLocation(program,"p")
        check(attr>=0)
        glVertexAttribPointer(attr,3,GL_FLOAT,false,12,points)
        glEnableVertexAttribArray(attr)
        glViewport(0,0,256,256)
        glClearColor(0f,0f,0f,0f)
        glEnable(GL_DEPTH_TEST)
        fun paint() {
            glClear(GL_COLOR_BUFFER_BIT or GL_DEPTH_BUFFER_BIT)
            glDrawElements(GL_TRIANGLES,elements.limit(),GL_UNSIGNED_SHORT,elements)
            glFinish()
            check(glGetError()==GL_NO_ERROR)
        }
        paint()
        val times=LongArray(5) {
            val start=System.nanoTime()
            paint()
            System.nanoTime()-start
        }
        val pixels=direct(256*256*4)
        glReadPixels(0,0,256,256,GL_RGBA,GL_UNSIGNED_BYTE,pixels)
        check(glGetError()==GL_NO_ERROR && (0 until 256*256 step 11).count { pixels[it*4+1].toInt()!=0 }>150)
        glDisableVertexAttribArray(attr)
        glDeleteProgram(program)
        glDeleteShader(vert)
        glDeleteShader(frag)
        return times.sorted()[2]/1e6
    }

    fun run():Double {
        check(triangles>0 && eglGetCurrentContext()==EGL_NO_CONTEXT)
        val display=eglGetDisplay(EGL_DEFAULT_DISPLAY)
        check(display!=EGL_NO_DISPLAY && eglInitialize(display,null,0,null,0))
        var context=EGL_NO_CONTEXT
        var surface=EGL_NO_SURFACE
        try {
            val options=intArrayOf(EGL_RENDERABLE_TYPE,EGL_OPENGL_ES2_BIT,EGL_SURFACE_TYPE,EGL_PBUFFER_BIT,
                EGL_RED_SIZE,8,EGL_GREEN_SIZE,8,EGL_BLUE_SIZE,8,EGL_DEPTH_SIZE,16,EGL_NONE)
            val configs=arrayOfNulls<EGLConfig>(1)
            check(eglChooseConfig(display,options,0,configs,0,1,IntArray(1),0))
            val config=requireNotNull(configs[0])
            context=eglCreateContext(display,config,EGL_NO_CONTEXT,intArrayOf(EGL_CONTEXT_CLIENT_VERSION,2,EGL_NONE),0)
            check(context!=EGL_NO_CONTEXT)
            surface=eglCreatePbufferSurface(display,config,intArrayOf(EGL_WIDTH,256,EGL_HEIGHT,256,EGL_NONE),0)
            check(surface!=EGL_NO_SURFACE && eglMakeCurrent(display,surface,surface,context))
            return measure()
        } finally {
            eglMakeCurrent(display,EGL_NO_SURFACE,EGL_NO_SURFACE,EGL_NO_CONTEXT)
            if(surface!=EGL_NO_SURFACE) eglDestroySurface(display,surface)
            if(context!=EGL_NO_CONTEXT) eglDestroyContext(display,context)
            eglTerminate(display)
            eglReleaseThread()
        }
    }
}

internal fun TerrainScene.trial():MeshTrial {
    val count=min(160,n)
    return MeshTrial(count) { x,y->
        val z=meshHeight((2.0*x/count-1)*radius,(2.0*y/count-1)*radius)
        ((z-(high+low)*.5)/max(1f,high-low)*.7).toFloat()
    }
}

@Composable
internal fun MeshTrialPanel(grid:TerrainScene,allowed:Boolean) {
    if(!allowed) return
    var start by remember(grid) { mutableStateOf(false) }
    var result by remember(grid) { mutableStateOf("") }
    if(start) {
        Sub("Mengukur geometri medan…")
        LaunchedEffect(grid) {
            result=try {
                withContext(DrawingQueue.spare) {
                    val job=grid.trial()
                    val ms=job.run()
                    "OpenGL ES • ${job.triangles} segitiga • median "+num(ms,2)+
                        " ms untuk 5 gambar 256 × 256. Termasuk waktu tunggu GPU. Uji geometri ini tidak mengukur FPS navigasi."
                }
            } catch(c:CancellationException) { throw c }
            catch(_:LinkageError) { "Driver OpenGL ES tidak tersedia. Tampilan medan tetap bisa digunakan." }
            catch(_:Exception) { "Uji OpenGL ES tidak tersedia. Tampilan medan tetap bisa digunakan." }
            start=false
        }
    } else Link("Uji gambar 3D dengan OpenGL ES") { start=true }
    if(result.isNotBlank()) Sub(result)
}
