package com.mohai.app.data.ai

import com.mohai.app.domain.chat.AiChatService
import com.mohai.app.domain.chat.AiConversationMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

class GeminiApiException(val httpStatus: Int?, message: String) : Exception(message)

/** Direct Gemini adapter. It never changes models, retries, or attempts a paid route. */
class GeminiFreeTierChatService(
    private val apiKeyProvider: () -> String
) : AiChatService {
    override suspend fun reply(
        messages: List<AiConversationMessage>,
        modelId: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(modelId == MODEL_ID) { "اختيار النموذج غير مسموح." }
            val apiKey = apiKeyProvider()
            require(apiKey.isNotBlank()) { "أدخل مفتاح Gemini من الإعدادات." }

            val contents = JSONArray()
            messages.takeLast(MAX_CONTEXT_MESSAGES).forEach { message ->
                val role = if (message.role == "assistant" || message.role == "model") "model" else "user"
                contents.put(
                    JSONObject()
                        .put("role", role)
                        .put("parts", JSONArray().put(JSONObject().put("text", message.content)))
                )
            }
            val payload = JSONObject().put("contents", contents)
            val connection = URL("$ENDPOINT/$MODEL_ID:generateContent").openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "POST"
                connection.connectTimeout = CONNECT_TIMEOUT_MS
                connection.readTimeout = READ_TIMEOUT_MS
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.setRequestProperty("x-goog-api-key", apiKey)
                connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }

                val status = connection.responseCode
                val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                val responseText = stream?.use { input ->
                    BufferedReader(InputStreamReader(input, Charsets.UTF_8)).readText()
                }.orEmpty()

                if (status !in 200..299) {
                    val detail = runCatching {
                        JSONObject(responseText).optJSONObject("error")?.optString("message")
                    }.getOrNull().orEmpty()
                    val safeMessage = when (status) {
                        401 -> "مفتاح Gemini غير صالح. أوقفنا الاتصال؛ تحقق من المفتاح ثم أعد تفعيله يدوياً."
                        403 -> "حساب أو مشروع Gemini غير مؤهل أو لا يملك الصلاحية المطلوبة. أوقفنا الاتصال ولن نطلب تفعيل الفوترة."
                        429 -> "تم بلوغ حد الاستخدام أو الحصة. أوقفنا الاتصال ولن ننتقل إلى نموذج مدفوع."
                        else -> "فشل طلب Gemini (HTTP $status). لم نستخدم نموذجاً بديلاً أو مدفوعاً."
                    }
                    throw GeminiApiException(status, if (detail.isBlank()) safeMessage else "$safeMessage\n$detail")
                }

                val candidates = JSONObject(responseText).optJSONArray("candidates")
                    ?: throw GeminiApiException(status, "لم يُرجع Gemini إجابة قابلة للقراءة.")
                val parts = candidates.optJSONObject(0)
                    ?.optJSONObject("content")
                    ?.optJSONArray("parts")
                    ?: throw GeminiApiException(status, "استجابة Gemini لا تحتوي على نص.")
                val answer = buildString {
                    for (index in 0 until parts.length()) {
                        parts.optJSONObject(index)?.optString("text")?.takeIf { it.isNotBlank() }?.let {
                            if (isNotEmpty()) append('\n')
                            append(it)
                        }
                    }
                }.trim()
                if (answer.isBlank()) throw GeminiApiException(status, "أعاد Gemini إجابة فارغة.")
                answer
            } finally {
                connection.disconnect()
            }
        }
    }

    companion object {
        const val MODEL_ID = "gemini-3.8-flash"
        private const val ENDPOINT = "https://generativelanguage.googleapis.com/v1beta/models"
        private const val MAX_CONTEXT_MESSAGES = 24
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val READ_TIMEOUT_MS = 45_000
    }
}
