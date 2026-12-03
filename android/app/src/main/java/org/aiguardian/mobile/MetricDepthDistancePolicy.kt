package org.aiguardian.mobile

/**
 * Chooses a distance source without replacing a rejected fresh metric reading
 * with a less reliable visual-size estimate.
 */
internal object MetricDepthDistancePolicy {
    fun resolve(
        observation: MetricDepthObservation?,
        label: String,
        centerXRatio: Float,
        centerYRatio: Float,
        nowElapsedMs: Long,
        strideLengthMeters: Float?,
        language: String,
        fallbackDistanceText: () -> String?
    ): String? {
        val matchingObservation = observation?.takeIf {
            val dx = it.centerXRatio - centerXRatio
            val dy = it.centerYRatio - centerYRatio
            it.label.equals(label, ignoreCase = true) &&
                dx.isFinite() && dy.isFinite() &&
                dx * dx + dy * dy <= 0.18f * 0.18f &&
                nowElapsedMs >= it.capturedAtElapsedMs &&
                nowElapsedMs - it.capturedAtElapsedMs <= 6_000L
        }

        // A fresh matching metric result owns this decision. If its confidence
        // or values are invalid, return unavailable rather than inventing a
        // visual-distance fallback.
        if (matchingObservation != null) {
            return MetricDepthSpeechFormatter.format(
                matchingObservation.result,
                strideLengthMeters,
                language
            )
        }

        // No matching fresh metric result: preserve the existing fallback path.
        return fallbackDistanceText()
    }
}
