package me.azraftaohid.snapnote.core.storage

import me.azraftaohid.snapnote.core.model.NormalizedPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class StrokeCodecTest {
    @Test
    fun encodeDecode_roundTripsPointsExactly() {
        assertEquals(emptyList<NormalizedPoint>(), StrokeCodec.decode(StrokeCodec.encode(emptyList())))

        val single = listOf(NormalizedPoint(0.25f, 0.75f))
        assertEquals(single, StrokeCodec.decode(StrokeCodec.encode(single)))

        val points =
            listOf(
                NormalizedPoint(0.0f, 0.0f),
                NormalizedPoint(0.123456f, 0.654321f),
                NormalizedPoint(0.9999f, 1.0f),
            )
        val encoded = StrokeCodec.encode(points)
        assertEquals(points.size * 8, encoded.size)
        assertEquals(points, StrokeCodec.decode(encoded))
    }

    @Test
    fun decode_rejectsCorruptedBlobLength() {
        try {
            StrokeCodec.decode(byteArrayOf(1, 2, 3))
            fail("Expected IllegalArgumentException for corrupted blob")
        } catch (_: IllegalArgumentException) {
            // Expected
        }
    }

    @Test
    fun simplify_preservesSinglePointAndTwoPoints() {
        val dot = listOf(NormalizedPoint(0.5f, 0.5f))
        assertEquals(dot, StrokeSimplifier.simplify(dot))

        val shortSegment =
            listOf(
                NormalizedPoint(0.5f, 0.5f),
                NormalizedPoint(0.5001f, 0.5001f),
            )
        assertEquals(shortSegment, StrokeSimplifier.simplify(shortSegment))
    }

    @Test
    fun simplify_decimatesDensePointsWhilePreservingEndpoints() {
        val dense =
            (0..100).map { i ->
                NormalizedPoint(x = i * 0.001f, y = 0.5f)
            }
        val simplified = StrokeSimplifier.simplify(dense, minDistance = 0.01f)

        assertTrue("Expected decimated list to be much smaller", simplified.size < 20)
        assertEquals(dense.first(), simplified.first())
        assertEquals(dense.last(), simplified.last())
    }
}
