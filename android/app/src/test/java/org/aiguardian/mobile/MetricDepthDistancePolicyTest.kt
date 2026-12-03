package org.aiguardian.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MetricDepthDistancePolicyTest {
    private fun observation(confidence: String = "higher", capturedAt: Long = 10_000L) =
        MetricDepthObservation(
            label = "chair",
            result = MetricDepthResult(
                distanceMeters = 2.0f,
                p10Meters = 1.8f,
                p90Meters = 2.2f,
                confidence = confidence,
                sceneType = "indoor",
                latencyMs = 400L
            ),
            capturedAtElapsedMs = capturedAt,
            centerXRatio = 0.5f,
            centerYRatio = 0.5f
        )

    @Test
    fun freshMatchingLowConfidenceMetricResultDoesNotUseVisualFallback() {
        var fallbackCalled = false
        val text = MetricDepthDistancePolicy.resolve(
            observation = observation(confidence = "low"),
            label = "chair",
            centerXRatio = 0.5f,
            centerYRatio = 0.5f,
            nowElapsedMs = 11_000L,
            strideLengthMeters = 0.7f,
            language = "English (US)",
            fallbackDistanceText = {
                fallbackCalled = true
                "visual estimate 1 metre"
            }
        )

        assertNull(text)
        assertTrue(!fallbackCalled)
    }

    @Test
    fun freshMatchingHighConfidenceMetricResultIsPreferred() {
        val text = MetricDepthDistancePolicy.resolve(
            observation = observation(),
            label = "chair",
            centerXRatio = 0.5f,
            centerYRatio = 0.5f,
            nowElapsedMs = 11_000L,
            strideLengthMeters = 0.7f,
            language = "English (US)",
            fallbackDistanceText = { "visual fallback" }
        )

        assertEquals("estimated 1.8 to 2.2 metres, approximately 3 to 4 steps", text)
    }

    @Test
    fun staleOrDifferentObjectMetricResultAllowsExistingFallback() {
        val text = MetricDepthDistancePolicy.resolve(
            observation = observation(capturedAt = 1_000L),
            label = "table",
            centerXRatio = 0.5f,
            centerYRatio = 0.5f,
            nowElapsedMs = 11_000L,
            strideLengthMeters = null,
            language = "English (US)",
            fallbackDistanceText = { "existing visual estimate" }
        )

        assertEquals("existing visual estimate", text)
    }
}
