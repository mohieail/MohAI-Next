package com.mohai.app.presentation.testing

import android.content.Context
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.mohai.app.data.testing.PairedDeviceTokenVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

private const val BRIDGE_URL = "https://mohai-testing-bridge-15mt.onrender.com"
private suspend fun request(path: String, body: JSONObject? = null, token: String? = null): JSONObject =
    withContext(Dispatchers.IO) {
        val connection = (URL(BRIDGE_URL + path).openConnection() as HttpURLConnection).apply {
            requestMethod = if (body == null) "GET" else "POST"
            connectTimeout = 12_000
            readTimeout = 12_000
            setRequestProperty("Accept", "application/json")
            token?.let { setRequestProperty("Authorization", "Bearer $it") }
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
        }
        try {
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw IllegalStateException("HTTP $code: ${JSONObject(text).optString("error", "تعذر الاتصال")}")
            JSONObject(text)
        } finally { connection.disconnect() }
    }

@Composable
fun AndroidTestingAgentPanel(context: Context) {
    val vault = remember { PairedDeviceTokenVault(context.applicationContext) }
    val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf("") }
    var paired by remember { mutableStateOf(vault.read() != null) }
    var sessionChecked by remember { mutableStateOf(vault.read() == null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf(if (paired) "جارٍ التحقق من جلسة الجهاز…" else "غير مقترن. لا يتم الاتصال قبل إدخال رمز الاقتران.") }

    // A locally stored token is not proof that the server session is still valid.
    LaunchedEffect(Unit) {
        val token = vault.read()
        if (token != null) {
            try {
                val status = request("/device/status", token = token)
                message = "الجهاز مرتبط: ${status.optString("device_name", "MohAI")}."
            } catch (failure: Exception) {
                if (failure.message?.contains("HTTP 401") == true) {
                    vault.clear()
                    paired = false
                    message = "انتهت جلسة الاقتران أو أُلغيت. أعد الاقتران برمز جديد."
                } else {
                    message = "تعذر التحقق من الخادم حالياً؛ احتفظنا بالرمز وسنحاول مجدداً عند عودة الاتصال."
                }
            }
        }
        sessionChecked = true
    }

    LaunchedEffect(paired, sessionChecked) {
        while (paired && sessionChecked) {
            val token = vault.read()
            if (token != null) {
                runCatching {
                    request("/device/heartbeat", JSONObject()
                        .put("app_version", "0.3.0")
                        .put("android_version", Build.VERSION.RELEASE ?: "unknown")
                        .put("screen", "settings")
                        .put("overlay_running", false), token)
                }.onFailure { message = "تعذّر إرسال نبضة الوكيل: ${it.message ?: "انقطاع اتصال"}" }
            }
            delay(60_000)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("وكيل اختبار Android", style = MaterialTheme.typography.titleLarge)
        Text("يسمح الوكيل بإرسال حالة التطبيق الأساسية فقط. لا يقرأ الشاشة ولا يستخدم الكاميرا أو الميكروفون ولا ينفذ أوامر عن بُعد.")
        if (!paired) {
            OutlinedTextField(
                value = code, onValueChange = { code = it.filter(Char::isLetterOrDigit).uppercase().take(8) },
                modifier = Modifier.fillMaxWidth(), label = { Text("رمز الاقتران من ChatGPT") },
                visualTransformation = PasswordVisualTransformation(), singleLine = true
            )
            Button(
                enabled = code.length == 8 && !busy,
                onClick = {
                    busy = true
                    scope.launch {
                        try {
                            val response = request("/device/pair", JSONObject().put("code", code))
                            val token = response.getString("device_token")
                            vault.save(token)
                            paired = true
                            code = ""
                            message = "تم الاقتران. الجلسة صالحة لمدة 24 ساعة."
                        } catch (failure: Exception) {
                            message = failure.message ?: "فشل الاقتران."
                        } finally { busy = false }
                    }
                }
            ) { Text(if (busy) "جارٍ الاقتران…" else "اقتران الجهاز") }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(enabled = !busy, onClick = {
                    busy = true
                    scope.launch {
                        try {
                            val token = vault.read() ?: error("رمز الجهاز غير متاح")
                            request("/device/revoke", JSONObject(), token)
                            vault.clear()
                            paired = false
                            message = "تم إلغاء الاقتران من الخادم وحذف الرمز المحلي."
                        } catch (failure: Exception) {
                            // Clear locally even if offline; this device can no longer authenticate.
                            vault.clear()
                            paired = false
                            message = "حُذف الرمز محلياً. تعذّر تأكيد الإلغاء على الخادم: ${failure.message}"
                        } finally { busy = false }
                    }
                }) { Text("إلغاء الربط") }
            }
        }
        Text(message, color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.bodySmall)
    }
}
