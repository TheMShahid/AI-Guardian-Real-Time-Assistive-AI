package org.aiguardian.mobile

/**
 * Startup gate does not add a second warmup delay. The downstream obstacle
 * stability tracker still requires repeated detections before normal narration.
 */
internal class CameraStartupObservationGate(
    private val requiredFrames: Int = 1,
    private val minimumWarmupMs: Long = 0L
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
