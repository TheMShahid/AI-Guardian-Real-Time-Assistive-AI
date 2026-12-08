package org.aiguardian.mobile

import android.content.Context
import android.util.Log
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.Future

/**
 * Owns one process-wide YOLO session.
 *
 * Preloading begins when the app opens, so camera startup does not need to
 * construct the ONNX session and run its first inference before detection.
 * The detector stays alive for the process and is shared by camera analyzers.
 */
internal object YoloDetectorProvider {
    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "guardian-yolo-preload").apply {
            priority = Thread.NORM_PRIORITY - 1
        }
    }

    @Volatile
    private var detectorFuture: Future<YoloDetector>? = null

    fun preload(context: Context) {
        detectorFuture(context.applicationContext)
    }

    fun get(context: Context): YoloDetector {
        return try {
            detectorFuture(context.applicationContext).get()
        } catch (error: ExecutionException) {
            throw IllegalStateException(
                "YOLO model preload failed",
                error.cause ?: error
            )
        }
    }

    @Synchronized
    private fun detectorFuture(context: Context): Future<YoloDetector> {
        detectorFuture?.let { return it }

        return executor.submit<YoloDetector> {
            val detector = YoloDetector(context)
            try {
                val warmupResult = detector.runSmokeTest()
                Log.i(
                    "GuardianPerformance",
                    "YOLO background preload and warmup completed: $warmupResult"
                )
                detector
            } catch (error: Exception) {
                detector.close()
                Log.e(
                    "GuardianPerformance",
                    "YOLO background preload failed",
                    error
                )
                throw error
            }
        }.also { detectorFuture = it }
    }
}
