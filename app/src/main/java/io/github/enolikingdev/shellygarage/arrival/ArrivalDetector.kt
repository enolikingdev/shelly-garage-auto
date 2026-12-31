package io.github.enolikingdev.shellygarage.arrival

/**
 * Turns distances from the gate into at most one arrival per approach.
 *
 * It must first see the car clearly outside the zone, so leaving home never asks.
 */
class ArrivalDetector(private val radiusMeters: Float) {

    private var armed = false

    /** Returns true exactly once, when the car enters the zone after being outside it. */
    fun onLocation(distanceMeters: Float, accuracyMeters: Float): Boolean {
        if (accuracyMeters > MAX_ACCURACY_METERS) return false
        if (distanceMeters > radiusMeters + REARM_MARGIN_METERS) {
            armed = true
            return false
        }
        if (armed && distanceMeters <= radiusMeters) {
            armed = false
            return true
        }
        return false
    }

    companion object {
        const val REARM_MARGIN_METERS = 150f
        const val MAX_ACCURACY_METERS = 100f

        /** GPS interval: relaxed far away, quick near the zone. */
        fun intervalMillis(distanceMeters: Float, radiusMeters: Float): Long = when {
            distanceMeters > radiusMeters + 10_000 -> 60_000
            distanceMeters > radiusMeters + 2_000 -> 15_000
            else -> 2_000
        }
    }
}
