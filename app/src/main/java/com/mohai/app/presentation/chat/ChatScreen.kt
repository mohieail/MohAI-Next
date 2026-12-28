package com.mohai.app.presentation.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.weight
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
import kotlinx.coroutines.launch
import java.util.UUID

@Composable
fun ChatScreen(
    repository: LocalChatRepository,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val messages = remember { mutableStateListOf<StoredChatMessage>() }
    var draft by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    val threadId = remember { "local-default" }

    LaunchedEffect(repository) {
        repository.saveThread(
            ChatThread(threadId, "محادثة MohAI", System.currentTimeMillis())
        )
        messages.clear()
        messages.addAll(repository.getMessages(threadId))
        loading = false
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
                    "المحادثة المحلية جاهزة. لم يتم ربط مزود ذكاء اصطناعي بعد؛ لن نرسل رسائلك إلى أي خدمة خارجية.",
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
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("اكتب رسالتك") },
                maxLines = 4
            )
            Button(
                modifier = Modifier.fillMaxWidth(),
                enabled = draft.isNotBlank() && !loading,
                onClick = {
                    val content = draft.trim()
                    draft = ""
                    val message = StoredChatMessage(
                        UUID.randomUUID().toString(),
                        threadId,
                        "user",
                        content,
                        System.currentTimeMillis()
                    )
                    messages.add(message)
                    scope.launch {
                        repository.addMessage(message)
                    }
                }
            ) {
                Text("حفظ الرسالة")
            }
        }
    }
}