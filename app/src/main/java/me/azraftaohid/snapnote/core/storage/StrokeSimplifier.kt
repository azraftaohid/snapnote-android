package me.azraftaohid.snapnote.core.storage

import me.azraftaohid.snapnote.core.model.NormalizedPoint
import kotlin.math.hypot

object StrokeSimplifier {
    const val DEFAULT_MIN_NORMALIZED_DISTANCE = 0.004f

    fun simplify(
        points: List<NormalizedPoint>,
        minDistance: Float = DEFAULT_MIN_NORMALIZED_DISTANCE,
    ): List<NormalizedPoint> {
        if (points.size <= 2 || minDistance <= 0f) return points

        val result = ArrayList<NormalizedPoint>(points.size)
        var lastKept = points.first()
        result.add(lastKept)

        for (i in 1 until points.lastIndex) {
            val candidate = points[i]
            val dist = hypot(candidate.x - lastKept.x, candidate.y - lastKept.y)
            if (dist >= minDistance) {
                result.add(candidate)
                lastKept = candidate
            }
        }

        val last = points.last()
        if (last != lastKept || result.size == 1) {
            result.add(last)
        }
        return result
    }
}
