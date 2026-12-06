package me.azraftaohid.snapnote.feature.camera

import android.view.OrientationEventListener
import android.view.Surface
import kotlin.math.abs

internal const val ORIENTATION_HYSTERESIS_DEGREES: Int = 15

/**
 * Snapshot of the device's physical orientation and the active display rotation at a given instant.
 *
 * Rotation sign convention for [hudRotationDegrees]:
 * When the display stays portrait (`ROTATION_0`) and the phone is turned counter-clockwise by 90°
 * (natural landscape, `deviceRotation == Surface.ROTATION_90`), `relativeDegrees` is `90` and
 * [hudRotationDegrees] is `+90f`. Rotating HUD icons/labels clockwise by `+90f` via Compose
 * `graphicsLayer { rotationZ = hudRotationDegrees }` keeps them upright relative to gravity.
 * When turned clockwise (`Surface.ROTATION_270`), `relativeDegrees` is `270` and
 * [hudRotationDegrees] is `-90f` (counter-clockwise).
 */
data class CaptureOrientation(
    val deviceRotation: Int = Surface.ROTATION_0,
    val displayRotation: Int = Surface.ROTATION_0,
) {
    val relativeDegrees: Int
        get() = (surfaceRotationToDegrees(deviceRotation) - surfaceRotationToDegrees(displayRotation) + 360) % 360

    val isQuarterTurnFromDisplay: Boolean
        get() = relativeDegrees == 90 || relativeDegrees == 270

    val hudRotationDegrees: Float
        get() =
            if (relativeDegrees > 180) {
                (relativeDegrees - 360).toFloat()
            } else {
                relativeDegrees.toFloat()
            }
}

internal fun surfaceRotationToDegrees(rotation: Int): Int =
    when (rotation) {
        Surface.ROTATION_90 -> 90
        Surface.ROTATION_180 -> 180
        Surface.ROTATION_270 -> 270
        else -> 0
    }

internal fun orientationDegreesToSurfaceRotation(
    degrees: Int,
    previous: Int,
): Int {
    if (degrees == OrientationEventListener.ORIENTATION_UNKNOWN) {
        return previous
    }
    val normalized = ((degrees % 360) + 360) % 360
    val previousCenter =
        when (previous) {
            Surface.ROTATION_0 -> 0
            Surface.ROTATION_270 -> 90
            Surface.ROTATION_180 -> 180
            Surface.ROTATION_90 -> 270
            else -> null
        }
    if (previousCenter != null) {
        val rawDelta = abs(normalized - previousCenter)
        val angularDistance = minOf(rawDelta, 360 - rawDelta)
        if (angularDistance <= 45 + ORIENTATION_HYSTERESIS_DEGREES) {
            return previous
        }
    }
    return when (normalized) {
        in 45..134 -> Surface.ROTATION_270
        in 135..224 -> Surface.ROTATION_180
        in 225..314 -> Surface.ROTATION_90
        else -> Surface.ROTATION_0
    }
}

internal fun nextShortestRotationTarget(
    currentTarget: Float,
    desired: Float,
): Float {
    var delta = (desired - currentTarget) % 360f
    if (delta > 180f) {
        delta -= 360f
    } else if (delta <= -180f) {
        delta += 360f
    }
    return currentTarget + delta
}
