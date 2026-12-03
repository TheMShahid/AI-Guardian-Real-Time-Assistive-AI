package org.aiguardian.mobile

import java.util.Locale
import kotlin.math.ceil

object MetricDepthSpeechFormatter {
    fun format(
        result: MetricDepthResult,
        strideLengthMeters: Float?,
        language: String
    ): String? {
        // Low-consistency regions are deliberately not spoken as a distance.
        if (result.confidence == "low") return null
        val minimum = result.p10Meters
        val maximum = result.p90Meters
        if (!minimum.isFinite() || !maximum.isFinite() || minimum <= 0f || maximum < minimum) {
            return null
        }

        val validStride = strideLengthMeters?.takeIf { it.isFinite() && it in 0.20f..1.50f }
        val minSteps = validStride?.let { ceil(minimum / it).toInt().coerceAtLeast(1) }
        val maxSteps = validStride?.let { ceil(maximum / it).toInt().coerceAtLeast(1) }
        val minText = formatMeters(minimum)
        val maxText = formatMeters(maximum)

        return when (language) {
            "Urdu (Pakistan)" -> {
                val meters = "تقریباً $minText سے $maxText میٹر"
                if (minSteps != null && maxSteps != null) {
                    "$meters، یعنی تقریباً $minSteps سے $maxSteps قدم"
                } else meters
            }
            "Pashto (Afghanistan)" -> {
                val meters = "شاوخوا له $minText تر $maxText مترو"
                if (minSteps != null && maxSteps != null) {
                    "$meters، یعنې شاوخوا له $minSteps تر $maxSteps ګامونو"
                } else meters
            }
            else -> {
                val meters = "estimated $minText to $maxText metres"
                if (minSteps != null && maxSteps != null) {
                    "$meters, approximately $minSteps to $maxSteps steps"
                } else meters
            }
        }
    }

    private fun formatMeters(value: Float): String =
        String.format(Locale.US, "%.1f", value)
}
