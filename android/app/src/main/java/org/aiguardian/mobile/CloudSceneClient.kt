package org.aiguardian.mobile

import android.graphics.Bitmap
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

/**
 * Optional cloud VLM client. Local VLM remains the fallback when no HTTPS
 * endpoint and API key are configured.
 */
internal class CloudSceneClient(
    private val endpoint: String = BuildConfig.SCENE_API_URL,
    private val apiKey: String = BuildConfig.SCENE_API_KEY
) {
    val isConfigured: Boolean
        get() = endpoint.startsWith("https://") && apiKey.isNotBlank()

    fun describeScene(bitmap: Bitmap, language: String): String {
        require(isConfigured) { "Cloud scene API is not configured" }
        require(!bitmap.isRecycled) { "Camera snapshot is no longer available" }

        val jpeg = ByteArrayOutputStream().use { output ->
            check(bitmap.compress(Bitmap.CompressFormat.JPEG, 78, output)) {
                "Could not encode scene image"
            }
            output.toByteArray()
        }
        require(jpeg.isNotEmpty() && jpeg.size <= 8 * 1024 * 1024) {
            "Scene image exceeds the 8 MB upload limit"
        }

        val boundary = "GuardianScene-${UUID.randomUUID()}"
        val connection = (URL(endpoint.trimEnd('/') + "/v1/scene/analyze")
            .openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 8_000
            readTimeout = 35_000
            doOutput = true
            setRequestProperty("Authorization", "Bearer $apiKey")
            setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
        }

        try {
            DataOutputStream(connection.outputStream).use { output ->
                output.writeBytes("--$boundary\r\n")
                output.writeBytes("Content-Disposition: form-data; name=\"language\"\r\n\r\n")
                output.write(language.toByteArray(Charsets.UTF_8))
                output.writeBytes("\r\n")
                output.writeBytes("--$boundary\r\n")
                output.writeBytes("Content-Disposition: form-data; name=\"image\"; filename=\"scene.jpg\"\r\n")
                output.writeBytes("Content-Type: image/jpeg\r\n\r\n")
                output.write(jpeg)
                output.writeBytes("\r\n--$boundary--\r\n")
                output.flush()
            }

            val status = connection.responseCode
            val body = (if (status in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader(Charsets.UTF_8)
                ?.use { it.readText() }
                .orEmpty()
            if (status !in 200..299) {
                val detail = runCatching { JSONObject(body).optString("detail") }.getOrNull()
                throw IllegalStateException(
                    detail?.takeIf { it.isNotBlank() } ?: "Scene API returned HTTP $status"
                )
            }

            return JSONObject(body).getString("description").trim()
                .also { require(it.isNotBlank()) { "Cloud scene model returned an empty description" } }
        } finally {
            connection.disconnect()
        }
    }
}
