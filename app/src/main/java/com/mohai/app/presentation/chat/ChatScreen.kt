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
    val scope = rememberCoroutineScope()
    val messages = remember { mutableStateListOf<StoredChatMessage>() }
    // Only messages explicitly submitted while Gemini is enabled enter this
    // in-memory context. Persisted local-only history is never uploaded later.
    val aiContext = remember { mutableStateListOf<AiConversationMessage>() }
    var draft by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var aiEnabled by remember { mutableStateOf(false) }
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
            aiEnabled = settings.geminiConnectionEnabled &&
                settings.freeTierOnlyConsent && settings.externalApiCostConsent && vault.hasKey()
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
                    if (aiEnabled) "Gemini مفعّل بعد تأكيد الأهلية والموافقة الصريحة على احتمال الرسوم. يمكنك إيقافه من الإعدادات."
                    else "الوضع المحلي نشط. لن تُرسل رسائلك إلى أي جهة خارجية. لتفعيل Gemini راجع الإعدادات.",
                    Modifier.padding(12.dp),
                    style = MaterialTheme.typography.bodyMedium
                )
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
                                        // Authentication/permission failures require a fresh user
                                        // decision. Network, server and quota errors are temporary
                                        // and must not silently revoke the user's connection choice.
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
                            } catch (exception: Exception) {
                                if (exception is CancellationException) throw exception
                                errorMessage = exception.message ?: "تعذر إكمال العملية. بقيت الرسالة محفوظة محلياً."
                            } finally {
                                saving = false
                            }
                        }
                    }
                }
            ) {
                Text(if (saving) "جارٍ الإرسال…" else if (aiEnabled) "إرسال إلى Gemini" else "حفظ محلياً")
            }
        }
    }
}
