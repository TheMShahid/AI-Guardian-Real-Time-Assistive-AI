package org.aiguardian.mobile

import kotlin.math.sqrt

/**
 * Schedules periodic reminders while the same visual focus remains
 * in front of the camera. Reminders continue until focus changes or disappears. This is a visual-focus heuristic, not physical
 * object identity tracking.
 */
internal class ForegroundObjectRepeatTracker(
    private val repeatIntervalMs: Long = 6_000L,
    private val maximumAnnouncements: Int = Int.MAX_VALUE,
    private val maxFocusShiftRatio: Float = 0.22f,
    private val maxScaleRatio: Float = 1.8f
) {
    private var focus: ForegroundObject? = null
    private var announcementCount = 0
    private var lastAnnouncementAtMs = 0L

    init {
        require(repeatIntervalMs > 0L)
        require(maximumAnnouncements >= 1)
        require(maxFocusShiftRatio in 0.05f..0.75f)
        require(maxScaleRatio >= 1f)
    }

    /** Call for every selected foreground candidate to cancel stale reminders on focus change. */
    fun updateFocus(candidate: ForegroundObject?, nowMs: Long) {
        require(nowMs >= 0L)
        if (candidate == null) {
            focus = null
            announcementCount = 0
            lastAnnouncementAtMs = 0L
            return
        }

        val current = focus
        if (current == null || !sameVisualFocus(current, candidate)) {
            focus = candidate
            announcementCount = 0
            lastAnnouncementAtMs = 0L
        } else {
            focus = candidate
        }
    }

    fun shouldRepeat(candidate: ForegroundObject, nowMs: Long): Boolean {
        require(nowMs >= 0L)
        updateFocus(candidate, nowMs)
        return announcementCount in 1 until maximumAnnouncements &&
            nowMs >= lastAnnouncementAtMs &&
            nowMs - lastAnnouncementAtMs >= repeatIntervalMs
    }

    fun markAnnounced(candidate: ForegroundObject, nowMs: Long) {
        require(nowMs >= 0L)
        updateFocus(candidate, nowMs)
        if (announcementCount < maximumAnnouncements) {
            announcementCount += 1
            lastAnnouncementAtMs = nowMs
        }
    }

    fun reset() {
        focus = null
        announcementCount = 0
        lastAnnouncementAtMs = 0L
    }

    private fun sameVisualFocus(first: ForegroundObject, second: ForegroundObject): Boolean {
        if (first.label != second.label || first.direction != second.direction) return false
        val dx = first.centerXRatio - second.centerXRatio
        val dy = first.centerYRatio - second.centerYRatio
        if (sqrt(dx * dx + dy * dy) > maxFocusShiftRatio) return false

        val firstHeight = first.normalizedBoxHeight
        val secondHeight = second.normalizedBoxHeight
        if (firstHeight > 0f && secondHeight > 0f) {
            if (maxOf(firstHeight, secondHeight) / minOf(firstHeight, secondHeight) > maxScaleRatio) {
                return false
            }
        }

        val firstWidth = first.normalizedBoxWidth
        val secondWidth = second.normalizedBoxWidth
        if (firstWidth > 0f && secondWidth > 0f) {
            if (maxOf(firstWidth, secondWidth) / minOf(firstWidth, secondWidth) > maxScaleRatio) {
                return false
            }
        }
        return true
    }
}
