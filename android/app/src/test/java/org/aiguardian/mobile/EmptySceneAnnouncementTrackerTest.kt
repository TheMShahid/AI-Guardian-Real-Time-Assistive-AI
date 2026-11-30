package org.aiguardian.mobile

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EmptySceneAnnouncementTrackerTest {
    @Test
    fun waitsForSixDistinctEmptyFramesBeforeConfirmingEmptyScene() {
        val tracker = EmptySceneAnnouncementTracker()
        tracker.observe(false, frameId = 1L, nowMs = 100L)
        tracker.observe(false, frameId = 2L, nowMs = 300L)
        tracker.observe(false, frameId = 3L, nowMs = 500L)
        assertFalse(tracker.shouldAnnounce(500L))

        tracker.observe(false, frameId = 4L, nowMs = 700L)
        tracker.observe(false, frameId = 5L, nowMs = 900L)
        assertFalse(tracker.hasConfirmedEmptyScene())
        tracker.observe(false, frameId = 6L, nowMs = 1_100L)
        assertTrue(tracker.hasConfirmedEmptyScene())
        assertTrue(tracker.shouldAnnounce(1_100L))
    }

    @Test
    fun duplicateFrameDoesNotCountTwice() {
        val tracker = EmptySceneAnnouncementTracker(requiredEmptyFrames = 2)
        tracker.observe(false, frameId = 7L, nowMs = 100L)
        tracker.observe(false, frameId = 7L, nowMs = 200L)
        assertFalse(tracker.hasConfirmedEmptyScene())
        assertFalse(tracker.shouldAnnounce(200L))
    }

    @Test
    fun detectionsResetTheEmptyEpisode() {
        val tracker = EmptySceneAnnouncementTracker(requiredEmptyFrames = 2)
        tracker.observe(false, 1L, 100L)
        tracker.observe(true, 2L, 200L)
        tracker.observe(false, 3L, 300L)
        assertFalse(tracker.hasConfirmedEmptyScene())
        assertFalse(tracker.shouldAnnounce(300L))
        tracker.observe(false, 4L, 400L)
        assertTrue(tracker.hasConfirmedEmptyScene())
        assertTrue(tracker.shouldAnnounce(400L))
    }

    @Test
    fun emptyFeedbackRepeatsOnlyAfterCooldown() {
        val tracker = EmptySceneAnnouncementTracker(requiredEmptyFrames = 1)
        tracker.observe(false, 1L, 100L)
        assertTrue(tracker.shouldAnnounce(100L))
        tracker.markAnnounced(100L)
        assertFalse(tracker.shouldAnnounce(29_999L))
        assertTrue(tracker.shouldAnnounce(30_100L))
    }

    @Test
    fun longFrameGapRequiresFreshStableObservations() {
        val tracker = EmptySceneAnnouncementTracker(requiredEmptyFrames = 2)
        tracker.observe(false, 1L, 100L)
        tracker.observe(false, 2L, 2_500L)
        assertFalse(tracker.hasConfirmedEmptyScene())
        tracker.observe(false, 3L, 2_700L)
        assertTrue(tracker.hasConfirmedEmptyScene())
        assertTrue(tracker.shouldAnnounce(2_700L))
    }
}
