package com.mohai.app.presentation.home

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.mohai.app.data.local.LocalChatRepository
import com.mohai.app.data.local.LocalSettingsRepository
import com.mohai.app.presentation.chat.ChatScreen
import com.mohai.app.presentation.settings.SettingsScreen
import com.mohai.app.presentation.companion.CompanionOverlayService
import com.mohai.app.presentation.companion.Companion3DScreen
import com.mohai.app.presentation.companion.DraggableCompanion

@Composable
fun HomeScreen(onDarkThemeChanged: (Boolean) -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var companionVisible by remember { mutableStateOf(true) }
    var destination by remember { mutableStateOf("home") }
    val chatRepository = remember { LocalChatRepository(context) }
    val settingsRepository = remember { LocalSettingsRepository(context) }

    if (destination == "chat") {
        ChatScreen(repository = chatRepository, settingsRepository = settingsRepository, onBack = { destination = "home" })
        return
    }
    if (destination == "settings") {
        SettingsScreen(
            repository = settingsRepository,
            onBack = { destination = "home" },
            onDarkThemeChanged = onDarkThemeChanged
        )
        return
    }
    if (destination == "companion") {
        Companion3DScreen(onBack = { destination = "home" })
        return
    }
    var greeting by remember { mutableStateOf("مرحباً! أنا موهاي. اضغط عليّ لأتفاعل معك.") }
    var overlayPermission by remember {
        mutableStateOf(Settings.canDrawOverlays(context))
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                overlayPermission = Settings.canDrawOverlays(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 36.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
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
                            Button(onClick = { destination = "chat" }) {
                                Text("ابدأ محادثة")
                            }
                            OutlinedButton(onClick = { destination = "settings" }) {
                                Text("إعدادات")
                            }
                        }
                    }
                }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("الروبوت العائم", style = MaterialTheme.typography.titleLarge)
                        Text(
                            if (overlayPermission) {
                                "إذن الظهور فوق التطبيقات متاح على هذا الجهاز."
                            } else {
                                "لإظهار موهاي فوق التطبيقات، اسمح له بهذا الإذن من إعدادات Android."
                            },
                            style = MaterialTheme.typography.bodyMedium
                        )
                        if (!overlayPermission) {
                            Button(
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    val intent = Intent(
                                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                        Uri.parse("package:${context.packageName}")
                                    )
                                    context.startActivity(intent)
                                }
                            ) {
                                Text("منح إذن الظهور فوق التطبيقات")
                            }
                        } else {
                            Button(
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    val serviceIntent = Intent(
                                        context,
                                        CompanionOverlayService::class.java
                                    )
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                        context.startForegroundService(serviceIntent)
                                    } else {
                                        context.startService(serviceIntent)
                                    }
                                }
                            ) {
                                Text("تشغيل الروبوت العائم")
                            }
                            OutlinedButton(
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    context.stopService(
                                        Intent(context, CompanionOverlayService::class.java)
                                    )
                                }
                            ) {
                                Text("إيقاف الروبوت العائم")
                            }
                        }
                        OutlinedButton(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { destination = "companion" }
                        ) {
                            Text("معاينة الشخصية ثلاثية الأبعاد")
                        }
                        Text(
                            "يبقى الروبوت نشطاً بإشعار واضح أثناء التشغيل. يمكنك إيقافه من هنا أو من علامة الإغلاق أو من الإشعار. لا يستخدم الكاميرا أو الميكروفون.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                if (companionVisible) {
                    OutlinedButton(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { companionVisible = false }
                    ) {
                        Text("إخفاء الروبوت داخل التطبيق")
                    }
                } else {
                    Button(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { companionVisible = true }
                    ) {
                        Text("إظهار الروبوت داخل التطبيق")
                    }
                }

                Text(
                    text = "النسخة التأسيسية · 0.3.0",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f)
                )
            }

            DraggableCompanion(
                visible = companionVisible,
                onTap = { greeting = "أهلاً بك! 😊 أنا موهاي، سعيد بوجودك." },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
