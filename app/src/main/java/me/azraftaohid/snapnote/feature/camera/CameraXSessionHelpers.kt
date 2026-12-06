package me.azraftaohid.snapnote.feature.camera

import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.util.Size
import android.view.Display
import android.view.Surface
import android.view.View
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.view.PreviewView
import me.azraftaohid.snapnote.core.media.BoundedBitmapDecoder
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

internal class CaptureExecutorHandle {
    val executor: ExecutorService = Executors.newSingleThreadExecutor()
    private val inFlightCount = AtomicInteger(0)
    private val shutdownRequested = AtomicBoolean(false)

    fun tryAcquireCapture(): Boolean {
        if (shutdownRequested.get()) return false
        inFlightCount.incrementAndGet()
        if (shutdownRequested.get()) {
            releaseCapture()
            return false
        }
        return true
    }

    fun releaseCapture() {
        if (inFlightCount.decrementAndGet() == 0 && shutdownRequested.get()) {
            executor.shutdown()
        }
    }

    fun requestShutdownAfterInFlight() {
        if (shutdownRequested.compareAndSet(false, true) && inFlightCount.get() == 0) {
            executor.shutdown()
        }
    }
}

internal class DisplayRotationWatcher(
    private val onRotationChanged: (Int) -> Unit,
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var displayManager: DisplayManager? = null
    private var displayListener: DisplayManager.DisplayListener? = null
    private var previewAttachListenerView: PreviewView? = null
    private var previewAttachListener: View.OnAttachStateChangeListener? = null

    fun resolveDisplayRotation(
        context: Context,
        previewView: PreviewView,
    ): Int {
        previewView.display?.rotation?.let { return it }
        val manager = context.getSystemService(DisplayManager::class.java)
        return manager?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: Surface.ROTATION_0
    }

    fun register(
        context: Context,
        previewView: PreviewView,
    ) {
        registerDisplayListener(context, previewView)
        registerAttachRotationSync(previewView)
    }

    fun unregister() {
        unregisterDisplayListener()
        unregisterAttachRotationSync()
    }

    private fun syncTargetRotation(previewView: PreviewView) {
        val rotation = previewView.display?.rotation ?: return
        onRotationChanged(rotation)
    }

    private fun registerAttachRotationSync(previewView: PreviewView) {
        unregisterAttachRotationSync()
        if (previewView.isAttachedToWindow) {
            syncTargetRotation(previewView)
        }
        val listener =
            object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {
                    syncTargetRotation(previewView)
                }

                override fun onViewDetachedFromWindow(v: View) = Unit
            }
        previewAttachListenerView = previewView
        previewAttachListener = listener
        previewView.addOnAttachStateChangeListener(listener)
    }

    private fun unregisterAttachRotationSync() {
        val view = previewAttachListenerView
        val listener = previewAttachListener
        if (view != null && listener != null) {
            view.removeOnAttachStateChangeListener(listener)
        }
        previewAttachListenerView = null
        previewAttachListener = null
    }

    private fun registerDisplayListener(
        context: Context,
        previewView: PreviewView,
    ) {
        unregisterDisplayListener()
        val manager = context.getSystemService(DisplayManager::class.java) ?: return
        val listener =
            object : DisplayManager.DisplayListener {
                override fun onDisplayAdded(displayId: Int) = Unit

                override fun onDisplayRemoved(displayId: Int) = Unit

                override fun onDisplayChanged(displayId: Int) {
                    val currentDisplay = previewView.display ?: return
                    if (currentDisplay.displayId == displayId) {
                        syncTargetRotation(previewView)
                    }
                }
            }
        displayManager = manager
        displayListener = listener
        manager.registerDisplayListener(listener, mainHandler)
    }

    private fun unregisterDisplayListener() {
        val manager = displayManager
        val listener = displayListener
        if (manager != null && listener != null) {
            runCatching { manager.unregisterDisplayListener(listener) }
        }
        displayManager = null
        displayListener = null
    }
}

internal fun buildCameraResolutionSelectors(sensorBucket: CameraSensorBucket): Pair<ResolutionSelector, ResolutionSelector> {
    val aspectStrategy =
        when (sensorBucket) {
            CameraSensorBucket.WIDE_16_9 -> AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY
            CameraSensorBucket.STANDARD_4_3 -> AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY
        }
    val previewResolutionSelector =
        ResolutionSelector
            .Builder()
            .setAspectRatioStrategy(aspectStrategy)
            .build()
    val captureResolutionStrategy =
        ResolutionStrategy(
            Size(
                BoundedBitmapDecoder.MAX_EDIT_DIMENSION_PX,
                BoundedBitmapDecoder.MAX_EDIT_DIMENSION_PX,
            ),
            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER,
        )
    val captureResolutionSelector =
        ResolutionSelector
            .Builder()
            .setAspectRatioStrategy(aspectStrategy)
            .setResolutionStrategy(captureResolutionStrategy)
            .build()
    return previewResolutionSelector to captureResolutionSelector
}

internal fun CameraLensFacing.toCameraX(): Int =
    when (this) {
        CameraLensFacing.BACK -> CameraSelector.LENS_FACING_BACK
        CameraLensFacing.FRONT -> CameraSelector.LENS_FACING_FRONT
    }

internal fun CameraFlashMode.toCameraX(): Int =
    when (this) {
        CameraFlashMode.OFF -> ImageCapture.FLASH_MODE_OFF
        CameraFlashMode.ON -> ImageCapture.FLASH_MODE_ON
        CameraFlashMode.AUTO -> ImageCapture.FLASH_MODE_AUTO
    }
