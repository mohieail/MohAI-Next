package com.mohai.app.presentation.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mohai.app.presentation.companion.DraggableCompanion

@Composable
fun HomeScreen() {
    var companionVisible by remember { mutableStateOf(true) }
    var greeting by remember { mutableStateOf("مرحباً! أنا موهاي. اضغط عليّ لأتفاعل معك.") }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp, vertical = 36.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                Text(
                    text = "MohAI",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "مساعدك الشخصي، بطريقتك.",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(28.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                ) {
                    Column(Modifier.padding(20.dp)) {
                        Text(greeting, style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "هذه النسخة التأسيسية. نضيف الميزات بعد اجتياز الاختبارات.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(Modifier.height(16.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Button(onClick = {
                                greeting = "أنا جاهز للمحادثة. سيتم ربط المساعد الذكي في المرحلة التالية."
                            }) {
                                Text("ابدأ محادثة")
                            }
                            OutlinedButton(onClick = {
                                greeting = "ستجد تخصيص الروبوت والصوت والخصوصية ضمن الإعدادات القادمة."
                            }) {
                                Text("إعدادات")
                            }
                        }
                    }
                }

                Spacer(Modifier.weight(1f))

                if (companionVisible) {
                    OutlinedButton(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { companionVisible = false }
                    ) {
                        Text("إخفاء الروبوت")
                    }
                } else {
                    Button(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { companionVisible = true }
                    ) {
                        Text("إظهار الروبوت")
                    }
                }

                Text(
                    text = "النسخة التأسيسية · 0.1.0",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f)
                )
            }

            DraggableCompanion(
                visible = companionVisible,
                onTap = {
                    greeting = "أهلاً بك! 😊 أنا موهاي، سعيد بوجودك."
                },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
