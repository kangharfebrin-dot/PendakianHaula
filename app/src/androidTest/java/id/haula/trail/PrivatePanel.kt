package id.haula.trail

import android.app.Presentation
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.view.WindowManager
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.OnBackPressedDispatcherOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.core.app.ActivityOptionsCompat
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.*
import androidx.savedstate.*

/** Hosts only the test UI on an app-owned virtual display, never the main screen. */
class PrivatePanel(val ctx: HaulaApp) : OnBackPressedDispatcherOwner, SavedStateRegistryOwner, ActivityResultRegistryOwner {
    // Presentation is not a ComponentActivity. Allow permission launchers to
    // register while preventing a test from opening a dialog on the main display.
    override val activityResultRegistry = object : ActivityResultRegistry() {
        override fun <I, O> onLaunch(
            requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?
        ) {
            error("System dialog requested from private test panel")
        }
    }
    override val lifecycle = LifecycleRegistry(this)
    private val saved = SavedStateRegistryController.create(this)
    override val savedStateRegistry get() = saved.savedStateRegistry
    override val onBackPressedDispatcher = OnBackPressedDispatcher()
    private val reader = ImageReader.newInstance(1080, 2400, PixelFormat.RGBA_8888, 3)
    private val worker = HandlerThread("HaulaPrivateUI").apply { start() }
    private val display = ctx.getSystemService(DisplayManager::class.java).createVirtualDisplay(
        "HaulaPrivateUI", 1080, 2400, 420, reader.surface,
        DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY or
            DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION
    ) ?: error("Layar privat tidak tersedia")
    private val dialog = Presentation(ctx, display.display)
    private val content = ComposeView(dialog.context)
    val vm = Hub(ctx)
    fun show() {
        check(ctx.packageName.endsWith(".qa"))
        reader.setOnImageAvailableListener({ it.acquireLatestImage()?.close() }, Handler(worker.looper))
        saved.performAttach()
        saved.performRestore(null)
        lifecycle.currentState = Lifecycle.State.CREATED
        dialog.window!!.addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
        dialog.window!!.decorView.apply {
            setViewTreeLifecycleOwner(this@PrivatePanel)
            setViewTreeSavedStateRegistryOwner(this@PrivatePanel)
        }
        content.setContent {
            val state by ctx.store.state.collectAsState()
            val ready by ctx.store.ready.collectAsState()
            HaulaTheme(false) {
                CompositionLocalProvider(
                    LocalOnBackPressedDispatcherOwner provides this@PrivatePanel,
                    LocalActivityResultRegistryOwner provides this@PrivatePanel,
                    LocalHub provides vm,
                    LocalLibrary provides state
                ) { Box(Modifier.fillMaxSize()) { if (ready) Shell() } }
            }
        }
        dialog.setContentView(content)
        lifecycle.currentState = Lifecycle.State.RESUMED
        dialog.show()
    }
    fun close() {
        content.disposeComposition()
        dialog.dismiss()
        lifecycle.currentState = Lifecycle.State.DESTROYED
        display.release()
        reader.close()
        worker.quitSafely()
    }
}
