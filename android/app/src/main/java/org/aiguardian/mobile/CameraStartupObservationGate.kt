package org.aiguardian.mobile

/**
 * Uses a short startup confirmation window: two distinct frames over 300 ms by
 * default. This reduces first-announcement latency while filtering single-frame flicker.
 */
internal class CameraStartupObservationGate(
    private val requiredFrames: Int = 2,
    private val minimumWarmupMs: Long = 300L
) {
    private var startedAtMs: Long? = null
    private var lastFrameId: Long? = null
    private var observedFrames = 0

    init {
        require(requiredFrames >= 1)
        require(minimumWarmupMs >= 0L)
    }

    fun reset(nowMs: Long) {
        require(nowMs >= 0L)
        startedAtMs = nowMs
        lastFrameId = null
        observedFrames = 0
    }

    fun observe(frameId: Long, nowMs: Long): Boolean {
        require(nowMs >= 0L)
        val started = startedAtMs ?: nowMs.also { reset(it) }

        if (frameId != lastFrameId) {
            observedFrames += 1
            lastFrameId = frameId
        }

        return observedFrames >= requiredFrames &&
            nowMs >= started &&
            nowMs - started >= minimumWarmupMs
    }
}
