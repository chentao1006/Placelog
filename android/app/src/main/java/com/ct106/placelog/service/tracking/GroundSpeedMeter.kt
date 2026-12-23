package com.ct106.placelog.service.tracking

import com.ct106.placelog.AppConfig
import kotlin.math.max
import kotlin.math.min

/**
 * Smoothes the speed shown in live tracking without feeding presentation
 * noise back into footprint inference. This mirrors the recent iOS dashboard
 * behaviour: a speed increase needs two distinct fixes to corroborate it,
 * while a stop is reflected immediately.
 */
class GroundSpeedMeter(
    private val freshnessSeconds: Double = TrackingConfig.FRESH_FIX_MAX_AGE,
    private val maximumAcceleration: Double = AppConfig.DISPLAY_SPEED_MAX_ACCELERATION_MPS2
) {
    private var previousSample: Sample? = null
    internal val lastCandidate: Double? get() = previousSample?.speed
    private var lastAcceptedTimeMs: Long? = null
    var speed: Double = 0.0
        private set

    fun freshSpeed(nowMs: Long): Double {
        val time = lastAcceptedTimeMs ?: return 0.0
        return if (nowMs - time < freshnessSeconds * 1000) speed else 0.0
    }

    fun accept(fix: TrackingFix, previousFix: TrackingFix?): Double {
        val reported = fix.speed.takeIf { it.isFinite() && it >= 0.0 }
        val candidate = reported ?: inferredSpeed(fix, previousFix) ?: return speed
        if (!candidate.isFinite() || candidate < 0.0 || candidate > AppConfig.PHYSICAL_MAX_SPEED_THRESHOLD) return speed
        val prior = previousSample
        if (prior != null && fix.timeMs <= prior.timeMs) return speed

        val previousAccepted = lastAcceptedTimeMs
        if (previousAccepted == null || (fix.timeMs - previousAccepted) / 1000.0 >= freshnessSeconds) speed = 0.0

        if (candidate <= speed) {
            speed = candidate
        } else if (prior != null) {
            val elapsed = (fix.timeMs - prior.timeMs) / 1000.0
            if (elapsed >= 0.0 && elapsed < freshnessSeconds) {
                val corroborated = min(prior.speed, candidate)
                speed = max(speed, min(corroborated, speed + maximumAcceleration * elapsed))
            }
        }
        previousSample = Sample(candidate, fix.timeMs)
        lastAcceptedTimeMs = fix.timeMs
        return speed
    }

    private fun inferredSpeed(fix: TrackingFix, previous: TrackingFix?): Double? {
        previous ?: return null
        val elapsed = fix.secondsSince(previous)
        if (elapsed <= 0.0) return null
        val uncertainty = max(0.0, fix.accuracy) + max(0.0, previous.accuracy)
        return max(0.0, fix.distanceTo(previous) - uncertainty) / elapsed
    }

    private data class Sample(val speed: Double, val timeMs: Long)
}
