package `in`.ranford.schools.jarvis

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

class CompanionClient {
    suspend fun sendCommand(
        endpointUrl: String,
        action: String,
        payload: String
    ): Result<String> = withContext(Dispatchers.IO) {
        if (endpointUrl.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Khali endpoint URL."))
        }
        try {
            val url = URL(endpointUrl.trim())
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 10000
                readTimeout = 15000
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("Accept", "application/json")
            }

            val jsonBody = JSONObject().apply {
                put("action", action)
                put("payload", payload)
            }

            OutputStreamWriter(conn.outputStream, "UTF-8").use { it.write(jsonBody.toString()) }

            val code = conn.responseCode
            val rawText = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            conn.disconnect()

            if (code !in 200..299) {
                return@withContext Result.failure(RuntimeException("Server Error ($code): $rawText"))
            }

            val responseJson = JSONObject(rawText)
            val status = responseJson.optString("status", "").lowercase()
            if (status == "success") {
                Result.success(responseJson.optString("response", "OK"))
            } else {
                Result.failure(RuntimeException("Command Failed: ${responseJson.optString("error", rawText)}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
