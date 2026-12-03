package org.aiguardian.mobile

import android.util.Log
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

data class MetricDepthResult(
    val distanceMeters: Float,
    val p10Meters: Float,
    val p90Meters: Float,
    val confidence: String,
    val sceneType: String,
    val latencyMs: Long
) {
    init {
        require(distanceMeters.isFinite() && distanceMeters > 0f)
        require(p10Meters.isFinite() && p10Meters > 0f)
        require(p90Meters.isFinite() && p90Meters >= p10Meters)
        require(confidence in setOf("higher", "moderate", "low"))
        require(sceneType in setOf("indoor", "outdoor"))
        require(latencyMs >= 0L)
    }
}

data class MetricDepthObservation(
    val label: String,
    val result: MetricDepthResult,
    val capturedAtElapsedMs: Long,
    val centerXRatio: Float,
    val centerYRatio: Float
)

internal class MetricDepthClient(
    private val endpoint: String = BuildConfig.DEPTH_API_URL,
    private val apiKey: String = BuildConfig.DEPTH_API_KEY,
    private val sceneType: String = BuildConfig.DEPTH_SCENE_TYPE
) {
    val isConfigured: Boolean
        get() = endpoint.startsWith("https://") &&
            apiKey.isNotBlank() &&
            sceneType in setOf("indoor", "outdoor")

    init {
        Log.i(
            "GuardianMetricDepth",
            if (isConfigured) {
                "Cloud metric depth enabled ($sceneType model)"
            } else {
                "Cloud metric depth disabled; configure DEPTH_API_URL, DEPTH_API_KEY and DEPTH_SCENE_TYPE"
            }
        )
    }

    fun estimate(
        jpegBytes: ByteArray,
        box: android.graphics.RectF,
        frameWidth: Int,
        frameHeight: Int
    ): MetricDepthResult {
        require(isConfigured) { "Metric depth API is not configured" }
        require(jpegBytes.isNotEmpty())
        require(frameWidth > 0 && frameHeight > 0)

        val left = (box.left / frameWidth).coerceIn(0f, 1f)
        val top = (box.top / frameHeight).coerceIn(0f, 1f)
        val right = (box.right / frameWidth).coerceIn(0f, 1f)
        val bottom = (box.bottom / frameHeight).coerceIn(0f, 1f)
        require(right > left && bottom > top)

        val boundary = "Guardian-${UUID.randomUUID()}"
        val connection = (URL(endpoint.trimEnd('/') + "/v1/depth/estimate")
            .openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 8_000
            readTimeout = 20_000
            doOutput = true
            setRequestProperty("Authorization", "Bearer $apiKey")
            setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
        }

        try {
            DataOutputStream(connection.outputStream).use { output ->
                fun field(name: String, value: String) {
                    output.writeBytes("--$boundary\r\n")
                    output.writeBytes("Content-Disposition: form-data; name=\"$name\"\r\n\r\n")
                    output.writeBytes(value)
                    output.writeBytes("\r\n")
                }
                field("left", left.toString())
                field("top", top.toString())
                field("right", right.toString())
                field("bottom", bottom.toString())
                field("scene_type", sceneType)
                output.writeBytes("--$boundary\r\n")
                output.writeBytes("Content-Disposition: form-data; name=\"image\"; filename=\"frame.jpg\"\r\n")
                output.writeBytes("Content-Type: image/jpeg\r\n\r\n")
                output.write(jpegBytes)
                output.writeBytes("\r\n--$boundary--\r\n")
                output.flush()
            }

            val status = connection.responseCode
            val body = (if (status in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader()
                ?.use { it.readText() }
                .orEmpty()
            if (status !in 200..299) {
                throw IllegalStateException("Depth API returned HTTP $status")
            }

            val json = JSONObject(body)
            return MetricDepthResult(
                distanceMeters = json.getDouble("distance_m").toFloat(),
                p10Meters = json.getDouble("p10_m").toFloat(),
                p90Meters = json.getDouble("p90_m").toFloat(),
                confidence = json.getString("confidence"),
                sceneType = json.getString("scene_type"),
                latencyMs = json.optLong("latency_ms", 0L)
            )
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        fun encodeJpeg(bitmap: android.graphics.Bitmap, quality: Int = 78): ByteArray {
            val output = ByteArrayOutputStream()
            check(bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, quality, output)) {
                "Could not encode camera frame"
            }
            return output.toByteArray()
        }
    }
}
