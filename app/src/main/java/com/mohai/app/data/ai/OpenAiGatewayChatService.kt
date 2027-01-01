package com.mohai.app.data.ai

import com.mohai.app.domain.chat.AiConversationMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class OpenAiGatewayException(val httpStatus: Int?, message: String) : Exception(message)

/** Calls only the MohAI backend. The OpenAI secret never enters the Android app. */
class OpenAiGatewayChatService(
    private val baseUrl: String = BRIDGE_URL
) {
    suspend fun reply(
        messages: List<AiConversationMessage>,
        deviceToken: String?,
        paidRequestConsent: Boolean
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(paidRequestConsent) { "لم تمنح موافقتك على هذا الطلب المدفوع." }
            val token = deviceToken?.takeIf { it.isNotBlank() }
                ?: throw OpenAiGatewayException(401, "اربط الجهاز أولاً من لوحة وكيل الاختبار.")
            require(messages.isNotEmpty()) { "لا توجد رسالة لإرسالها." }

            val status = request("/ai/status", token, null)
            if (!status.optBoolean("enabled", false) || !status.optBoolean("paid_requests_enabled", false)) {
                throw OpenAiGatewayException(503, "اتصال OpenAI متوقف على الخادم. لم يُرسل أي طلب مدفوع.")
            }
            val payloadMessages = JSONArray()
            messages.takeLast(MAX_CONTEXT_MESSAGES).forEach { message ->
                val role = if (message.role == "assistant" || message.role == "model") "assistant" else "user"
                payloadMessages.put(JSONObject().put("role", role).put("content", message.content))
            }
            val body = JSONObject()
                .put("consent", true)
                .put("messages", payloadMessages)
            val response = request("/ai/openai/chat", token, body)
            response.optString("answer").takeIf { it.isNotBlank() }
                ?: throw OpenAiGatewayException(502, "لم يُرجع الخادم إجابة نصية.")
        }
    }

    private fun request(path: String, token: String, body: JSONObject?): JSONObject {
        val connection = (URL(baseUrl.trimEnd('/') + path).openConnection() as HttpURLConnection).apply {
            requestMethod = if (body == null) "GET" else "POST"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
        }
        return try {
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val raw = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val json = runCatching { JSONObject(raw) }.getOrElse { JSONObject() }
            if (status !in 200..299) {
                val message = json.optString("error").takeIf { it.isNotBlank() }
                    ?: "تعذر الاتصال ببوابة MohAI (HTTP $status)."
                throw OpenAiGatewayException(status, message)
            }
            json
        } finally {
            connection.disconnect()
        }
    }

    private companion object {
        const val BRIDGE_URL = "https://mohai-testing-bridge-15mt.onrender.com"
        const val MAX_CONTEXT_MESSAGES = 24
        const val CONNECT_TIMEOUT_MS = 12_000
        const val READ_TIMEOUT_MS = 50_000
    }
}
