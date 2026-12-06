package me.azraftaohid.snapnote.feature.camera

import android.view.OrientationEventListener
import android.view.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.compose.LifecycleStartEffect

@Composable
internal fun rememberCaptureOrientation(): State<CaptureOrientation> {
    val context = LocalContext.current
    val view = LocalView.current
    val configuration = LocalConfiguration.current
    val currentView by rememberUpdatedState(view)

    val readDisplayRotation: () -> Int = {
        currentView.display?.rotation ?: Surface.ROTATION_0
    }

    val orientationState =
        remember {
            val initialDisplay = view.display?.rotation ?: Surface.ROTATION_0
            mutableStateOf(
                CaptureOrientation(
                    deviceRotation = initialDisplay,
                    displayRotation = initialDisplay,
                ),
            )
        }

    val listener =
        remember(context) {
            object : OrientationEventListener(context) {
                override fun onOrientationChanged(orientation: Int) {
                    val current = orientationState.value
                    val nextDevice = orientationDegreesToSurfaceRotation(orientation, current.deviceRotation)
                    val nextDisplay = readDisplayRotation()
                    val next = CaptureOrientation(deviceRotation = nextDevice, displayRotation = nextDisplay)
                    if (next != current) {
                        orientationState.value = next
                    }
                }
            }
        }

    LaunchedEffect(configuration, listener) {
        val currentDisplay = readDisplayRotation()
        val current = orientationState.value
        val next =
            if (listener.canDetectOrientation()) {
                current.copy(displayRotation = currentDisplay)
            } else {
                CaptureOrientation(
                    deviceRotation = currentDisplay,
                    displayRotation = currentDisplay,
                )
            }
        if (next != current) {
            orientationState.value = next
        }
    }

    LifecycleStartEffect(listener) {
        if (listener.canDetectOrientation()) {
            listener.enable()
        } else {
            val currentDisplay = readDisplayRotation()
            val fallback =
                CaptureOrientation(
                    deviceRotation = currentDisplay,
                    displayRotation = currentDisplay,
                )
            if (orientationState.value != fallback) {
                orientationState.value = fallback
            }
        }
        onStopOrDispose {
            listener.disable()
        }
    }

    return orientationState
}
