package org.aiguardian.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MetricDepthSpeechFormatterTest {

    @Test
    fun formatsMetricRangeAndStrideBasedStepRange() {
        val result = MetricDepthResult(
            distanceMeters = 2.0f,
            p10Meters = 1.8f,
            p90Meters = 2.2f,
            confidence = "higher",
            sceneType = "indoor",
            latencyMs = 420L
        )

        val spoken = MetricDepthSpeechFormatter.format(
            result = result,
            strideLengthMeters = 0.7f,
            language = "English (US)"
        )

        assertTrue(spoken!!.contains("1.8 to 2.2 metres"))
        assertTrue(spoken.contains("3 to 4 steps"))
    }

    @Test
    fun doesNotSpeakLowConsistencyDepthAsDistance() {
        val result = MetricDepthResult(
            distanceMeters = 3.0f,
            p10Meters = 1.0f,
            p90Meters = 5.0f,
            confidence = "low",
            sceneType = "outdoor",
            latencyMs = 900L
        )

        assertNull(
            MetricDepthSpeechFormatter.format(
                result = result,
                strideLengthMeters = 0.65f,
                language = "Urdu (Pakistan)"
            )
        )
    }

    @Test
    fun omitsStepsWhenStrideLengthIsNotConfigured() {
        val result = MetricDepthResult(
            distanceMeters = 1.5f,
            p10Meters = 1.4f,
            p90Meters = 1.6f,
            confidence = "moderate",
            sceneType = "indoor",
            latencyMs = 300L
        )

        val spoken = MetricDepthSpeechFormatter.format(
            result = result,
            strideLengthMeters = null,
            language = "English (US)"
        )

        assertEquals("estimated 1.4 to 1.6 metres", spoken)
    }
}
