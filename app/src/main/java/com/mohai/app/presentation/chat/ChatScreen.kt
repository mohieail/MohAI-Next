package com.mohai.app.presentation.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.mohai.app.data.ai.GeminiApiKeyVault
import com.mohai.app.data.ai.GeminiApiException
import com.mohai.app.data.ai.GeminiFreeTierChatService
import com.mohai.app.data.ai.OpenAiGatewayChatService
import com.mohai.app.data.testing.PairedDeviceTokenVault
import com.mohai.app.data.local.LocalChatRepository
import com.mohai.app.data.local.LocalSettingsRepository
import com.mohai.app.data.local.StoredChatMessage
import com.mohai.app.domain.chat.AiConversationMessage
import com.mohai.app.domain.chat.ChatThread
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.util.UUID

private const val MAX_MESSAGE_LENGTH = 20_000

@Composable
fun ChatScreen(
    repository: LocalChatRepository,
    settingsRepository: LocalSettingsRepository,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val vault = remember { GeminiApiKeyVault(context) }
    val aiService = remember { GeminiFreeTierChatService { vault.read() } }
    val openAiService = remember { OpenAiGatewayChatService() }
    val deviceTokenVault = remember { PairedDeviceTokenVault(context.applicationContext) }
    val scope = rememberCoroutineScope()
    val messages = remember { mutableStateListOf<StoredChatMessage>() }
    // Only messages explicitly submitted while Gemini is enabled enter this
    // in-memory context. Persisted local-only history is never uploaded later.
    val aiContext = remember { mutableStateListOf<AiConversationMessage>() }
    // Keep provider contexts separate to prevent silently forwarding Gemini history to OpenAI.
    val openAiContext = remember { mutableStateListOf<AiConversationMessage>() }
    var draft by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var aiEnabled by remember { mutableStateOf(false) }
    var openAiConnectionEnabled by remember { mutableStateOf(false) }
    var openAiPaidConsent by remember { mutableStateOf(false) }
    var openAiRequestConsent by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val threadId = remember { "local-default" }

    LaunchedEffect(repository, settingsRepository) {
        loading = true
        errorMessage = null
        try {
            repository.saveThread(ChatThread(threadId, "محادثة MohAI", System.currentTimeMillis()))
            messages.clear()
            messages.addAll(repository.getMessages(threadId))
            val settings = settingsRepository.getSettings()
            aiEnabled = !settings.openAiConnectionEnabled && settings.geminiConnectionEnabled &&
                settings.freeTierOnlyConsent && settings.externalApiCostConsent && vault.hasKey()
            openAiConnectionEnabled = settings.openAiConnectionEnabled
            openAiPaidConsent = settings.openAiPaidUsageConsent
        } catch (exception: Exception) {
            if (exception is CancellationException) throw exception
            errorMessage = "تعذر تحميل المحادثة أو إعدادات الاتصال المحلية."
        } finally {
            loading = false
        }
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = onBack) { Text("رجوع") }
                Text("محادثة MohAI", style = MaterialTheme.typography.headlineSmall)
            }
            Card(Modifier.fillMaxWidth()) {
                Text(
                    if (openAiConnectionEnabled) {
                        if (openAiPaidConsent) "OpenAI محدد. لن تُرسل هذه الرسالة إلا بعد تحديد موافقة الطلب المدفوع أدناه، ويجب أن تكون بوابة الخادم مفعّلة."
                        else "اتصال OpenAI محدد لكن موافقة الرسوم غير مفعّلة؛ ستُحفظ الرسائل محلياً فقط."
                    } else if (aiEnabled) "Gemini مفعّل بعد تأكيد الأهلية والموافقة المنفصلة على احتمال الرسوم."
                    else "الوضع المحلي نشط. لن تُرسل رسائلك إلى أي جهة خارجية.",
                    Modifier.padding(12.dp),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            if (openAiConnectionEnabled) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Checkbox(
                        checked = openAiRequestConsent,
                        onCheckedChange = { openAiRequestConsent = it },
                        enabled = !saving && openAiPaidConsent
                    )
                    Text(
                        "أوافق على إرسال هذه الرسالة وسياق محادثة OpenAI إلى API مع احتمال احتساب رسوم لهذا الطلب.",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(messages, key = { it.id }) { message ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Text(if (message.role == "user") "أنت" else "MohAI", style = MaterialTheme.typography.labelMedium)
                            Text(message.content)
                        }
                    }
                }
                if (loading) item { Text("جارٍ تحميل المحادثة…") }
            }
            errorMessage?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            OutlinedTextField(
                value = draft,
                onValueChange = {
                    if (it.length <= MAX_MESSAGE_LENGTH) {
                        draft = it
                        errorMessage = null
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("اكتب رسالة") },
                supportingText = { Text("${draft.length}/$MAX_MESSAGE_LENGTH") },
                maxLines = 4,
                enabled = !loading && !saving
            )
            Button(
                modifier = Modifier.fillMaxWidth(),
                enabled = draft.isNotBlank() && draft.length <= MAX_MESSAGE_LENGTH && !loading && !saving,
                onClick = {
                    val content = draft.trim()
                    if (content.isNotEmpty() && !saving) {
                        val userMessage = StoredChatMessage(
                            UUID.randomUUID().toString(), threadId, "user", content, System.currentTimeMillis()
                        )
                        saving = true
                        errorMessage = null
                        scope.launch {
                            try {
                                repository.addMessage(userMessage)
                                messages.add(userMessage)
                                draft = ""
                                val settings = settingsRepository.getSettings()
                                openAiConnectionEnabled = settings.openAiConnectionEnabled
                                openAiPaidConsent = settings.openAiPaidUsageConsent
                                if (settings.openAiConnectionEnabled) {
                                    // No Gemini fallback when OpenAI was selected. Every paid request
                                    // requires a fresh checkbox confirmation in this chat screen.
                                    val allowed = settings.openAiPaidUsageConsent &&
                                        openAiRequestConsent && deviceTokenVault.read() != null
                                    aiEnabled = allowed
                                    if (allowed) {
                                        val nextContext = openAiContext.toList() + AiConversationMessage(
                                            role = "user",
                                            content = content
                                        )
                                        val result = openAiService.reply(
                                            nextContext,
                                            deviceTokenVault.read(),
                                            paidRequestConsent = true
                                        )
                                        val answer = result.getOrElse { failure -> throw failure }
                                        val assistantMessage = StoredChatMessage(
                                            UUID.randomUUID().toString(), threadId, "assistant", answer, System.currentTimeMillis()
                                        )
                                        repository.addMessage(assistantMessage)
                                        messages.add(assistantMessage)
                                        openAiContext.clear()
                                        openAiContext.addAll(nextContext)
                                        openAiContext.add(AiConversationMessage(role = "assistant", content = answer))
                                    } else if (!settings.openAiPaidUsageConsent) {
                                        errorMessage = "موافقة OpenAI المدفوعة غير مفعّلة؛ حُفظت الرسالة محلياً ولم يُرسل أي طلب."
                                    } else if (!openAiRequestConsent) {
                                        errorMessage = "لم توافق على هذا الطلب تحديداً؛ حُفظت الرسالة محلياً."
                                    } else {
                                        errorMessage = "اربط الجهاز من إعدادات وكيل الاختبار أولاً؛ حُفظت الرسالة محلياً."
                                    }
                                } else {
                                    val allowed = settings.geminiConnectionEnabled &&
                                        settings.freeTierOnlyConsent && settings.externalApiCostConsent && vault.hasKey()
                                    aiEnabled = allowed
                                    if (allowed) {
                                        val nextContext = aiContext.toList() + AiConversationMessage(
                                            role = "user",
                                            content = content
                                        )
                                        val result = aiService.reply(nextContext, GeminiFreeTierChatService.MODEL_ID)
                                        val answer = result.getOrElse { failure ->
                                            if (failure is GeminiApiException && failure.httpStatus in setOf(401, 403)) {
                                                settingsRepository.updateSettings(settings.copy(geminiConnectionEnabled = false))
                                                aiEnabled = false
                                            }
                                            throw failure
                                        }
                                        val assistantMessage = StoredChatMessage(
                                            UUID.randomUUID().toString(), threadId, "assistant", answer, System.currentTimeMillis()
                                        )
                                        repository.addMessage(assistantMessage)
                                        messages.add(assistantMessage)
                                        aiContext.clear()
                                        aiContext.addAll(nextContext)
                                        aiContext.add(AiConversationMessage(role = "model", content = answer))
                                    }
                                }
                            } catch (exception: Exception) {
                                if (exception is CancellationException) throw exception
                                errorMessage = exception.message ?: "تعذر إكمال العملية. بقيت الرسالة محفوظة محلياً."
                            } finally {
                                openAiRequestConsent = false
                                saving = false
                            }
                        }
                    }
                }
            ) {
                Text(if (saving) "جارٍ الإرسال…" else if (openAiConnectionEnabled && aiEnabled) "إرسال إلى OpenAI" else if (!openAiConnectionEnabled && aiEnabled) "إرسال إلى Gemini" else "حفظ محلياً")
            }
        }
    }
}
