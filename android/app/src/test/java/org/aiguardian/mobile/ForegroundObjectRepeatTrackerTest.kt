package org.aiguardian.mobile

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ForegroundObjectRepeatTrackerTest {
    private val chair = ForegroundObject(
        label = "chair",
        direction = "ahead",
        score = 0.9f,
        normalizedBoxHeight = 0.5f,
        centerXRatio = 0.5f,
        centerYRatio = 0.5f,
        normalizedBoxWidth = 0.35f
    )

    @Test
    fun keepsRepeatingSameObjectAtSixSecondIntervalsUntilFocusChanges() {
        val tracker = ForegroundObjectRepeatTracker(repeatIntervalMs = 6_000L)
        tracker.updateFocus(chair, 0L)
        tracker.markAnnounced(chair, 0L) // first announcement

        assertFalse(tracker.shouldRepeat(chair, 5_999L))
        assertTrue(tracker.shouldRepeat(chair, 6_000L))
        tracker.markAnnounced(chair, 6_000L) // second announcement

        assertFalse(tracker.shouldRepeat(chair, 11_999L))
        assertTrue(tracker.shouldRepeat(chair, 12_000L))
        tracker.markAnnounced(chair, 12_000L) // third announcement

        assertTrue(tracker.shouldRepeat(chair, 18_000L))
        tracker.markAnnounced(chair, 18_000L) // fourth announcement
        assertTrue(tracker.shouldRepeat(chair, 24_000L))
    }

    @Test
    fun changingToAnotherObjectCancelsPreviousRepeatSchedule() {
        val tracker = ForegroundObjectRepeatTracker(repeatIntervalMs = 6_000L)
        tracker.markAnnounced(chair, 0L)

        val person = chair.copy(label = "person")
        tracker.updateFocus(person, 1_000L)

        assertFalse(tracker.shouldRepeat(person, 5_000L))
        tracker.markAnnounced(person, 5_000L)
        assertFalse(tracker.shouldRepeat(person, 10_999L))
        assertTrue(tracker.shouldRepeat(person, 11_000L))
    }

    @Test
    fun changingDirectionCancelsPreviousRepeatSchedule() {
        val tracker = ForegroundObjectRepeatTracker(repeatIntervalMs = 4_000L)
        tracker.markAnnounced(chair, 0L)

        val shifted = chair.copy(direction = "right", centerXRatio = 0.63f)
        tracker.updateFocus(shifted, 1_000L)

        assertFalse(tracker.shouldRepeat(shifted, 6_999L))
    }

    @Test
    fun changingVisualPositionCancelsPreviousRepeatSchedule() {
        val tracker = ForegroundObjectRepeatTracker(repeatIntervalMs = 4_000L)
        tracker.markAnnounced(chair, 0L)

        val anotherChair = chair.copy(centerXRatio = 0.9f, direction = "right")
        tracker.updateFocus(anotherChair, 1_000L)

        assertFalse(tracker.shouldRepeat(anotherChair, 6_999L))
    }
}
