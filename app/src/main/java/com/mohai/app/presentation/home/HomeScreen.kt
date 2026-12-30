package com.mohai.app.presentation.home

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.mohai.app.data.local.LocalChatRepository
import com.mohai.app.data.local.LocalSettingsRepository
import com.mohai.app.presentation.chat.ChatScreen
import com.mohai.app.presentation.settings.SettingsScreen
import com.mohai.app.presentation.companion.CompanionOverlayService
import com.mohai.app.presentation.companion.Companion3DScreen

@Composable
fun HomeScreen(onDarkThemeChanged: (Boolean) -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var destination by remember { mutableStateOf("home") }
    var overlayPermission by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var overlayRunning by remember { mutableStateOf(CompanionOverlayService.isRunning(context)) }
    val chatRepository = remember { LocalChatRepository(context) }
    val settingsRepository = remember { LocalSettingsRepository(context) }

    BackHandler(enabled = destination != "home") {
        destination = "home"
    }

    if (destination == "chat") {
        ChatScreen(
            repository = chatRepository,
            settingsRepository = settingsRepository,
            onBack = { destination = "home" }
        )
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

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                overlayPermission = Settings.canDrawOverlays(context)
                overlayRunning = CompanionOverlayService.isRunning(context)
            }
        }
        val stateReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action == CompanionOverlayService.ACTION_STATE) {
                    overlayRunning = intent.getBooleanExtra(
                        CompanionOverlayService.EXTRA_RUNNING,
                        false
                    )
                }
            }
        }
        val filter = IntentFilter(CompanionOverlayService.ACTION_STATE)
        ContextCompat.registerReceiver(
            context,
            stateReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            runCatching { context.unregisterReceiver(stateReceiver) }
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize().testTag("home_screen_root"),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = "MohAI",
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.testTag("home_brand")
                    )
                    Text(
                        text = "مساعدك الذكي، دائماً بالقرب منك",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.72f)
                    )
                }
                OutlinedButton(onClick = { destination = "settings" }) {
                    Text("الإعدادات")
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(30.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                )
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        "مرحباً، أنا موهاي",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        "أنا هنا لمساعدتك في التفكير، والتعلّم، وإنجاز مهامك. ابدأ محادثة وسأكون معك خطوة بخطوة.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Button(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { destination = "chat" }
                    ) {
                        Text("ابدأ محادثة")
                    }
                }
            }

            Text(
                "مساحتك مع موهاي",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground
            )

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        "شخصية موهاي ثلاثية الأبعاد",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        "شاهد الشخصية وحركاتها قبل تشغيلها كرفيق عائم فوق التطبيقات.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
                    )
                    OutlinedButton(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { destination = "companion" }
                    ) {
                        Text("فتح معاينة الشخصية")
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
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "الرفيق العائم",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            if (overlayRunning) "قيد التشغيل" else "متوقف",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (overlayRunning) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        if (overlayPermission) {
                            "إذن الظهور فوق التطبيقات متاح. يمكنك تشغيل موهاي وإبقاؤه ظاهراً أثناء استخدام تطبيقات أخرى."
                        } else {
                            "لإظهار موهاي فوق التطبيقات الأخرى، امنحه الإذن من إعدادات Android أولاً."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f)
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
                                try {
                                    val serviceIntent = Intent(context, CompanionOverlayService::class.java)
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                        context.startForegroundService(serviceIntent)
                                    } else {
                                        context.startService(serviceIntent)
                                    }
                                    Toast.makeText(context, "تم إرسال طلب تشغيل موهاي؛ ستتحدث الحالة بعد ظهور النافذة فعلياً.", Toast.LENGTH_SHORT).show()
                                } catch (failure: RuntimeException) {
                                    overlayRunning = false
                                    Toast.makeText(context, "تعذر تشغيل الروبوت: ${failure.localizedMessage ?: "خطأ في النظام"}", Toast.LENGTH_LONG).show()
                                }
                            }
                        ) {
                            Text(if (overlayRunning) "إعادة تشغيل الروبوت العائم" else "تشغيل الروبوت العائم")
                        }
                        OutlinedButton(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                context.stopService(Intent(context, CompanionOverlayService::class.java))
                            }
                        ) {
                            Text("إيقاف الروبوت العائم")
                        }
                    }
                    Text(
                        "يمكنك سحبه من مقبض الحركة أو إغلاقه من زر الإغلاق أو من إشعار Android. لا تُستخدم الكاميرا أو الميكروفون.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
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
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "محادثاتك تبقى على جهازك",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        "يمكنك استخدام المحادثة المحلية، والتحكم بشكل منفصل في اتصال الذكاء الاصطناعي من الإعدادات.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { destination = "chat" }
                    ) {
                        Text("العودة إلى المحادثة")
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
        }
    }
}
