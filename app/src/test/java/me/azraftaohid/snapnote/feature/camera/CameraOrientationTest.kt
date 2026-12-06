package me.azraftaohid.snapnote.feature.camera

import android.view.OrientationEventListener
import android.view.Surface
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CameraOrientationTest {
    @Test
    fun orientationDegreesToSurfaceRotation_mapsAllFourBandsAndWrapAround() {
        // Use opposite-band previous values so hysteresis does not mask band boundaries.
        assertEquals(Surface.ROTATION_0, orientationDegreesToSurfaceRotation(0, Surface.ROTATION_180))
        assertEquals(Surface.ROTATION_0, orientationDegreesToSurfaceRotation(44, Surface.ROTATION_180))
        assertEquals(Surface.ROTATION_0, orientationDegreesToSurfaceRotation(315, Surface.ROTATION_180))
        assertEquals(Surface.ROTATION_0, orientationDegreesToSurfaceRotation(359, Surface.ROTATION_180))
        assertEquals(Surface.ROTATION_0, orientationDegreesToSurfaceRotation(360, Surface.ROTATION_180))
        assertEquals(Surface.ROTATION_0, orientationDegreesToSurfaceRotation(-10, Surface.ROTATION_180))

        assertEquals(Surface.ROTATION_270, orientationDegreesToSurfaceRotation(45, Surface.ROTATION_90))
        assertEquals(Surface.ROTATION_270, orientationDegreesToSurfaceRotation(46, Surface.ROTATION_90))
        assertEquals(Surface.ROTATION_270, orientationDegreesToSurfaceRotation(90, Surface.ROTATION_90))
        assertEquals(Surface.ROTATION_270, orientationDegreesToSurfaceRotation(134, Surface.ROTATION_90))

        assertEquals(Surface.ROTATION_180, orientationDegreesToSurfaceRotation(135, Surface.ROTATION_0))
        assertEquals(Surface.ROTATION_180, orientationDegreesToSurfaceRotation(180, Surface.ROTATION_0))
        assertEquals(Surface.ROTATION_180, orientationDegreesToSurfaceRotation(224, Surface.ROTATION_0))

        assertEquals(Surface.ROTATION_90, orientationDegreesToSurfaceRotation(225, Surface.ROTATION_270))
        assertEquals(Surface.ROTATION_90, orientationDegreesToSurfaceRotation(270, Surface.ROTATION_270))
        assertEquals(Surface.ROTATION_90, orientationDegreesToSurfaceRotation(314, Surface.ROTATION_270))
    }

    @Test
    fun orientationDegreesToSurfaceRotation_hysteresisKeepsPreviousWithinMarginAndSwitchesBeyond() {
        val margin = ORIENTATION_HYSTERESIS_DEGREES

        // From ROTATION_0 (center 0°, boundaries 45° and 315°)
        assertEquals(Surface.ROTATION_0, orientationDegreesToSurfaceRotation(45 + margin, Surface.ROTATION_0))
        assertEquals(Surface.ROTATION_270, orientationDegreesToSurfaceRotation(45 + margin + 1, Surface.ROTATION_0))
        assertEquals(Surface.ROTATION_0, orientationDegreesToSurfaceRotation(315 - margin, Surface.ROTATION_0))
        assertEquals(Surface.ROTATION_90, orientationDegreesToSurfaceRotation(315 - margin - 1, Surface.ROTATION_0))

        // From ROTATION_270 (center 90°, boundaries 45° and 135°)
        assertEquals(Surface.ROTATION_270, orientationDegreesToSurfaceRotation(45 - margin, Surface.ROTATION_270))
        assertEquals(Surface.ROTATION_0, orientationDegreesToSurfaceRotation(45 - margin - 1, Surface.ROTATION_270))
        assertEquals(Surface.ROTATION_270, orientationDegreesToSurfaceRotation(135 + margin, Surface.ROTATION_270))
        assertEquals(Surface.ROTATION_180, orientationDegreesToSurfaceRotation(135 + margin + 1, Surface.ROTATION_270))

        // From ROTATION_180 (center 180°, boundaries 135° and 225°)
        assertEquals(Surface.ROTATION_180, orientationDegreesToSurfaceRotation(135 - margin, Surface.ROTATION_180))
        assertEquals(Surface.ROTATION_270, orientationDegreesToSurfaceRotation(135 - margin - 1, Surface.ROTATION_180))
        assertEquals(Surface.ROTATION_180, orientationDegreesToSurfaceRotation(225 + margin, Surface.ROTATION_180))
        assertEquals(Surface.ROTATION_90, orientationDegreesToSurfaceRotation(225 + margin + 1, Surface.ROTATION_180))

        // From ROTATION_90 (center 270°, boundaries 225° and 315°)
        assertEquals(Surface.ROTATION_90, orientationDegreesToSurfaceRotation(225 - margin, Surface.ROTATION_90))
        assertEquals(Surface.ROTATION_180, orientationDegreesToSurfaceRotation(225 - margin - 1, Surface.ROTATION_90))
        assertEquals(Surface.ROTATION_90, orientationDegreesToSurfaceRotation(315 + margin, Surface.ROTATION_90))
        assertEquals(Surface.ROTATION_0, orientationDegreesToSurfaceRotation(315 + margin + 1, Surface.ROTATION_90))
    }

    @Test
    fun orientationDegreesToSurfaceRotation_unknownKeepsPrevious() {
        val rotations = listOf(Surface.ROTATION_0, Surface.ROTATION_90, Surface.ROTATION_180, Surface.ROTATION_270)
        for (previous in rotations) {
            assertEquals(
                previous,
                orientationDegreesToSurfaceRotation(OrientationEventListener.ORIENTATION_UNKNOWN, previous),
            )
        }
    }

    @Test
    fun captureOrientation_allSixteenCombinationsComputeExpectedRelativeQuarterTurnAndHudAngle() {
        val rotations = listOf(Surface.ROTATION_0, Surface.ROTATION_90, Surface.ROTATION_180, Surface.ROTATION_270)
        val degreesByRotation =
            mapOf(
                Surface.ROTATION_0 to 0,
                Surface.ROTATION_90 to 90,
                Surface.ROTATION_180 to 180,
                Surface.ROTATION_270 to 270,
            )

        for (device in rotations) {
            for (display in rotations) {
                val orientation = CaptureOrientation(deviceRotation = device, displayRotation = display)
                val expectedRelative = (degreesByRotation.getValue(device) - degreesByRotation.getValue(display) + 360) % 360
                val expectedQuarterTurn = expectedRelative == 90 || expectedRelative == 270
                val expectedHud =
                    when (expectedRelative) {
                        0 -> 0f
                        90 -> 90f
                        180 -> 180f
                        270 -> -90f
                        else -> error("Unexpected relative degrees: $expectedRelative")
                    }

                assertEquals("device=$device display=$display relative", expectedRelative, orientation.relativeDegrees)
                if (expectedQuarterTurn) {
                    assertTrue("device=$device display=$display quarterTurn", orientation.isQuarterTurnFromDisplay)
                } else {
                    assertFalse("device=$device display=$display quarterTurn", orientation.isQuarterTurnFromDisplay)
                }
                assertEquals("device=$device display=$display hud", expectedHud, orientation.hudRotationDegrees, 0.001f)
            }
        }
    }

    @Test
    fun nextShortestRotationTarget_choosesShortestPathAcrossWrapAround() {
        assertEquals(90f, nextShortestRotationTarget(currentTarget = 0f, desired = 90f), 0.001f)
        assertEquals(-90f, nextShortestRotationTarget(currentTarget = 0f, desired = -90f), 0.001f)
        assertEquals(0f, nextShortestRotationTarget(currentTarget = -90f, desired = 0f), 0.001f)
        assertEquals(360f, nextShortestRotationTarget(currentTarget = 270f, desired = 0f), 0.001f)
        assertEquals(270f, nextShortestRotationTarget(currentTarget = 180f, desired = -90f), 0.001f)
        assertEquals(270f, nextShortestRotationTarget(currentTarget = 90f, desired = -90f), 0.001f)
        assertEquals(90f, nextShortestRotationTarget(currentTarget = -90f, desired = 90f), 0.001f)
        assertEquals(360f, nextShortestRotationTarget(currentTarget = 360f, desired = 0f), 0.001f)
        assertEquals(270f, nextShortestRotationTarget(currentTarget = 360f, desired = -90f), 0.001f)
    }
}
