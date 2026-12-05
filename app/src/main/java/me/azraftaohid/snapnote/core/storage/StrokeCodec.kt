package me.azraftaohid.snapnote.core.storage

import me.azraftaohid.snapnote.core.model.NormalizedPoint
import java.nio.ByteBuffer
import java.nio.ByteOrder

object StrokeCodec {
    private const val BYTES_PER_POINT = Float.SIZE_BYTES * 2

    fun encode(points: List<NormalizedPoint>): ByteArray {
        if (points.isEmpty()) return ByteArray(0)
        val buffer = ByteBuffer.allocate(points.size * BYTES_PER_POINT).order(ByteOrder.BIG_ENDIAN)
        for (point in points) {
            buffer.putFloat(point.x)
            buffer.putFloat(point.y)
        }
        return buffer.array()
    }

    fun decode(bytes: ByteArray): List<NormalizedPoint> {
        if (bytes.isEmpty()) return emptyList()
        require(bytes.size % BYTES_PER_POINT == 0) {
            "Corrupted stroke point blob length: ${bytes.size}"
        }
        val count = bytes.size / BYTES_PER_POINT
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.BIG_ENDIAN)
        val result = ArrayList<NormalizedPoint>(count)
        repeat(count) {
            val x = buffer.float
            val y = buffer.float
            result.add(NormalizedPoint(x = x, y = y))
        }
        return result
    }
}
