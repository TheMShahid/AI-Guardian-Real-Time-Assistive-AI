package org.aiguardian.mobile

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.view.transform.ImageProxyTransformFactory
import androidx.camera.view.transform.OutputTransform
import android.os.SystemClock
import android.util.Log
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

class YoloImageAnalyzer(
    context: Context,
    private val onDetections: (
        List<Detection>,
        Long,
        OutputTransform
    ) -> Unit,
    private val onError: (String) -> Unit,
    private val onMetricDepth: (MetricDepthObservation) -> Unit = {}
) : ImageAnalysis.Analyzer, AutoCloseable {

    companion object {
        private const val MIN_INTERVAL_MS = 300L
    }

    // Load the ONNX model while the camera preview starts, instead of making
    // the first camera frame pay the model initialization cost.
    private val detectorExecutor = Executors.newSingleThreadExecutor()

    @Volatile
    private var detectorInstance: YoloDetector? = null

    @Volatile
    private var detectorLoadFailed = false

    private val transformFactory =
        ImageProxyTransformFactory().apply {
            setUsingCropRect(true)
            setUsingRotationDegrees(true)
        }

    private var lastAnalysisTime = 0L
    private var lastMetricDepthRequestAtMs = 0L
    private val metricDepthClient = MetricDepthClient()
    private val metricDepthExecutor = Executors.newSingleThreadExecutor()
    private val metricDepthRequestInFlight = AtomicBoolean(false)
    private var rgbaRowBuffer = ByteArray(0)
    private var pixelBuffer = IntArray(0)

    @Volatile
    private var closed = false

    init {
        detectorExecutor.execute {
            try {
                val loadedDetector = YoloDetector(context.applicationContext)
                // Run one dummy inference off the camera thread so ONNX Runtime
                // performs its first execution before the first real camera frame.
                val warmupResult = loadedDetector.runSmokeTest()
                Log.i("GuardianPerformance", "YOLO warmup completed: $warmupResult")
                synchronized(this) {
                    if (closed) {
                        loadedDetector.close()
                    } else {
                        detectorInstance = loadedDetector
                        Log.i("GuardianPerformance", "YOLO model initialization completed")
                    }
                }
            } catch (exception: Exception) {
                detectorLoadFailed = true
                Log.e("GuardianPerformance", "YOLO model initialization failed", exception)
                if (!closed) {
                    onError(exception.message ?: "Could not initialize object detector")
                }
            }
        }
    }

    @Synchronized
    override fun analyze(image: ImageProxy) {
        try {
            if (closed) return

            // Frames arriving during model initialization are intentionally
            // dropped; CameraX KEEP_ONLY_LATEST prevents a stale frame backlog.
            val activeDetector = detectorInstance ?: run {
                if (detectorLoadFailed) {
                    Log.w("GuardianPerformance", "YOLO detector unavailable after initialization failure")
                }
                return
            }

            val currentTime = SystemClock.elapsedRealtime()
            if (currentTime - lastAnalysisTime < MIN_INTERVAL_MS) return
            lastAnalysisTime = currentTime

            val startTime = SystemClock.elapsedRealtime()
            val sourceTransform = transformFactory.getOutputTransform(image)

            val conversionStart = SystemClock.elapsedRealtime()
            val bitmap = imageToBitmap(image)
            val conversionTime = SystemClock.elapsedRealtime() - conversionStart

            try {
                val detectionStart = SystemClock.elapsedRealtime()
                val detections = activeDetector.detect(bitmap)
                val detectionTime = SystemClock.elapsedRealtime() - detectionStart
                val totalTime = SystemClock.elapsedRealtime() - startTime

                Log.d(
                    "GuardianPerformance",
                    "frame=${image.width}x${image.height}, " +
                        "bitmapConversionMs=$conversionTime, " +
                        "yoloDetectionMs=$detectionTime, totalMs=$totalTime, " +
                        "detections=${detections.size}"
                )

                onDetections(detections, totalTime, sourceTransform)
                requestMetricDepthIfDue(detections, bitmap, currentTime)
            } finally {
                bitmap.recycle()
            }
        } catch (exception: Exception) {
            onError(exception.message ?: "Unknown camera inference error")
        } finally {
            image.close()
        }
    }

    /**
     * Metric depth runs asynchronously and at a low cadence so it never blocks
     * the local YOLO obstacle pipeline. Only the highest-confidence box is sent.
     */
    private fun requestMetricDepthIfDue(
        detections: List<Detection>,
        bitmap: Bitmap,
        nowMs: Long
    ) {
        if (!metricDepthClient.isConfigured || nowMs - lastMetricDepthRequestAtMs < 3_000L) return
        val target = detections.maxByOrNull { it.confidence } ?: return
        if (!metricDepthRequestInFlight.compareAndSet(false, true)) return

        lastMetricDepthRequestAtMs = nowMs
        val jpeg = try {
            MetricDepthClient.encodeJpeg(bitmap)
        } catch (error: Exception) {
            metricDepthRequestInFlight.set(false)
            Log.w("GuardianMetricDepth", "Could not encode depth frame", error)
            return
        }

        metricDepthExecutor.execute {
            try {
                val result = metricDepthClient.estimate(
                    jpegBytes = jpeg,
                    box = target.boundingBox,
                    frameWidth = target.frameWidth,
                    frameHeight = target.frameHeight
                )
                onMetricDepth(
                    MetricDepthObservation(
                        label = target.label,
                        result = result,
                        capturedAtElapsedMs = nowMs,
                        centerXRatio = target.boundingBox.centerX() / target.frameWidth.toFloat(),
                        centerYRatio = target.boundingBox.centerY() / target.frameHeight.toFloat()
                    )
                )
                Log.i(
                    "GuardianMetricDepth",
                    "Metric depth response received for ${target.label}: " +
                        "${result.distanceMeters}m (${result.confidence})"
                )
            } catch (error: Exception) {
                Log.w("GuardianMetricDepth", "Cloud metric depth request failed", error)
            } finally {
                metricDepthRequestInFlight.set(false)
            }
        }
    }

    /**
     * Uses bulk row reads instead of four ByteBuffer.get() calls per pixel.
     * Row padding is handled explicitly; reusable buffers reduce GC pressure.
     */
    private fun imageToBitmap(image: ImageProxy): Bitmap {
        val plane = image.planes[0]
        val buffer = plane.buffer.duplicate()
        val width = image.width
        val height = image.height
        val rowStride = plane.rowStride
        val pixelStride = plane.pixelStride
        val bufferStart = buffer.position()

        require(pixelStride >= 4) { "Expected RGBA camera output" }

        val rowByteCount = width * pixelStride
        if (rgbaRowBuffer.size < rowByteCount) {
            rgbaRowBuffer = ByteArray(rowByteCount)
        }
        if (pixelBuffer.size < width * height) {
            pixelBuffer = IntArray(width * height)
        }

        for (y in 0 until height) {
            val rowStart = bufferStart + y * rowStride
            require(rowStart + rowByteCount <= buffer.limit()) {
                "Invalid camera image buffer"
            }

            buffer.position(rowStart)
            buffer.get(rgbaRowBuffer, 0, rowByteCount)

            val outputRow = y * width
            for (x in 0 until width) {
                val offset = x * pixelStride
                val red = rgbaRowBuffer[offset].toInt() and 0xFF
                val green = rgbaRowBuffer[offset + 1].toInt() and 0xFF
                val blue = rgbaRowBuffer[offset + 2].toInt() and 0xFF
                val alpha = rgbaRowBuffer[offset + 3].toInt() and 0xFF

                pixelBuffer[outputRow + x] =
                    (alpha shl 24) or
                        (red shl 16) or
                        (green shl 8) or
                        blue
            }
        }

        val source = Bitmap.createBitmap(
            pixelBuffer,
            width,
            height,
            Bitmap.Config.ARGB_8888
        )

        val rotation = image.imageInfo.rotationDegrees
        if (rotation == 0) return source

        val matrix = Matrix().apply {
            postRotate(rotation.toFloat())
        }

        return try {
            Bitmap.createBitmap(source, 0, 0, width, height, matrix, true)
        } finally {
            source.recycle()
        }
    }

    @Synchronized
    override fun close() {
        if (!closed) {
            closed = true
            detectorInstance?.close()
            detectorInstance = null
            detectorExecutor.shutdown()
            rgbaRowBuffer = ByteArray(0)
            pixelBuffer = IntArray(0)
            metricDepthExecutor.shutdownNow()
        }
    }
}
