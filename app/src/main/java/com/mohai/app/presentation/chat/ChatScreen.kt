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
import androidx.compose.ui.unit.dp
import com.mohai.app.data.local.LocalChatRepository
import com.mohai.app.data.local.StoredChatMessage
import com.mohai.app.domain.chat.ChatThread
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.util.UUID

private const val MAX_MESSAGE_LENGTH = 20_000

@Composable
fun ChatScreen(
    repository: LocalChatRepository,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val messages = remember { mutableStateListOf<StoredChatMessage>() }
    var draft by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val threadId = remember { "local-default" }

    LaunchedEffect(repository) {
        loading = true
        errorMessage = null
        try {
            repository.saveThread(
                ChatThread(threadId, "محادثة MohAI", System.currentTimeMillis())
            )
            val storedMessages = repository.getMessages(threadId)
            messages.clear()
            messages.addAll(storedMessages)
        } catch (exception: Exception) {
            if (exception is CancellationException) throw exception
            errorMessage = "تعذر تحميل المحادثة المحلية. أعد فتح الشاشة وحاول مرة أخرى."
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
                    "المحادثة محلية على هذا الجهاز. لم يتم ربط مزود ذكاء اصطناعي بعد، ولن نرسل رسائلك إلى أي خدمة خارجية.",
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
                            Text(
                                if (message.role == "user") "أنت" else "MohAI",
                                style = MaterialTheme.typography.labelMedium
                            )
                            Text(message.content)
                        }
                    }
                }
                if (loading) item { Text("جارٍ تحميل المحادثة…") }
            }

            errorMessage?.let { message ->
                Text(
                    message,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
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
                label = { Text("اكتب رسالة لحفظها محلياً") },
                supportingText = { Text("${draft.length}/${MAX_MESSAGE_LENGTH}") },
                maxLines = 4,
                enabled = !loading && !saving
            )
            Button(
                modifier = Modifier.fillMaxWidth(),
                enabled = draft.isNotBlank() &&
                    draft.length <= MAX_MESSAGE_LENGTH &&
                    !loading &&
                    !saving,
                onClick = {
                    val content = draft.trim()
                    if (content.isNotEmpty() && !saving) {
                        val message = StoredChatMessage(
                            UUID.randomUUID().toString(),
                            threadId,
                            "user",
                            content,
                            System.currentTimeMillis()
                        )
                        saving = true
                        errorMessage = null
                        scope.launch {
                            try {
                                repository.addMessage(message)
                                messages.add(message)
                                draft = ""
                            } catch (exception: Exception) {
                                if (exception is CancellationException) throw exception
                                errorMessage = "لم تُحفظ الرسالة. بقي النص في الحقل؛ حاول مجدداً."
                            } finally {
                                saving = false
                            }
                        }
                    }
                }
            ) {
                Text(if (saving) "جارٍ الحفظ…" else "حفظ الرسالة")
            }
        }
    }
}
