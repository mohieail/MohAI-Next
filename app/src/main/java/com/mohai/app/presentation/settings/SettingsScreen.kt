package com.mohai.app.presentation.settings

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.mohai.app.data.ai.GeminiApiKeyVault
import com.mohai.app.data.local.LocalSettingsRepository
import com.mohai.app.domain.settings.UserSettings
import com.mohai.app.presentation.companion.CompanionOverlayService
import com.mohai.app.presentation.testing.AndroidTestingAgentPanel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    repository: LocalSettingsRepository,
    onBack: () -> Unit,
    onDarkThemeChanged: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val vault = remember { GeminiApiKeyVault(context) }
    val scope = rememberCoroutineScope()
    var settings by remember { mutableStateOf(UserSettings()) }
    var loaded by remember { mutableStateOf(false) }
    var keyDraft by remember { mutableStateOf("") }
    var hasGeminiKey by remember { mutableStateOf(vault.hasKey()) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var infoMessage by remember { mutableStateOf<String?>(null) }
    var showRobotCustomization by remember { mutableStateOf(false) }
    var overlayRunning by remember { mutableStateOf(CompanionOverlayService.isRunning(context)) }
    var overlayPermission by remember { mutableStateOf(AndroidSettings.canDrawOverlays(context)) }

    BackHandler(enabled = showRobotCustomization) {
        showRobotCustomization = false
    }

    if (showRobotCustomization) {
        RobotCustomizationScreen(onBack = { showRobotCustomization = false })
        return
    }

    LaunchedEffect(repository) {
        loaded = false
        errorMessage = null
        try {
            settings = repository.getSettings()
            overlayRunning = CompanionOverlayService.isRunning(context)
            overlayPermission = AndroidSettings.canDrawOverlays(context)
            loaded = true
        } catch (exception: Exception) {
            if (exception is CancellationException) throw exception
            errorMessage = "تعذر تحميل الإعدادات المحلية. أعد فتح الشاشة وحاول مجدداً."
        }
    }

    fun save(next: UserSettings) {
        val previous = settings
        settings = next
        errorMessage = null
        scope.launch {
            try {
                repository.updateSettings(next)
            } catch (exception: Exception) {
                if (exception is CancellationException) throw exception
                settings = previous
                errorMessage = "تعذر حفظ الإعداد. أعد المحاولة."
                onDarkThemeChanged(previous.darkThemeEnabled)
            }
        }
    }

    // Keep long-lived Android callbacks in sync with the latest Compose state.
    // DisposableEffect itself should not be restarted for every preference edit.
    val latestSettings = rememberUpdatedState(settings)
    val latestSave = rememberUpdatedState<(UserSettings) -> Unit> { next -> save(next) }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                overlayPermission = AndroidSettings.canDrawOverlays(context)
                overlayRunning = CompanionOverlayService.isRunning(context)
            }
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action == CompanionOverlayService.ACTION_STATE) {
                    val running = intent.getBooleanExtra(CompanionOverlayService.EXTRA_RUNNING, false)
                    overlayRunning = running
                    if (loaded && latestSettings.value.floatingCompanionEnabled != running) {
                        latestSave.value(latestSettings.value.copy(floatingCompanionEnabled = running))
                    }
                }
            }
        }
        val filter = IntentFilter(CompanionOverlayService.ACTION_STATE)
        ContextCompat.registerReceiver(
            context,
            receiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = onBack) { Text("رجوع") }
                Text("الإعدادات", Modifier.padding(start = 12.dp), style = MaterialTheme.typography.headlineSmall)
            }
            if (!loaded && errorMessage == null) {
                Text("جارٍ تحميل الإعدادات…")
            } else if (loaded) {
                Text("الحساب", style = MaterialTheme.typography.titleLarge)
                Text(
                    "الحسابات وتسجيل الدخول واستعادة كلمة المرور غير موصولة بخدمة خلفية بعد. التطبيق يعمل حالياً محلياً ولا ينشئ حساباً وهمياً.",
                    style = MaterialTheme.typography.bodySmall
                )
                Text("الاستخدام والحدود", style = MaterialTheme.typography.titleLarge)
                Text(
                    "عداد الطلبات وحدود الفيديو وسجل الاستخدام والتنبيهات المرتبطة بالحساب لم تُربط بعد بخدمة حساب أو نظام حصص.",
                    style = MaterialTheme.typography.bodySmall
                )
                Text("المظهر واللغة", style = MaterialTheme.typography.titleLarge)
                SettingSwitch("المظهر الداكن", settings.darkThemeEnabled) {
                    save(settings.copy(darkThemeEnabled = it))
                    onDarkThemeChanged(it)
                }
                Text("الواجهة العربية هي اللغة المفعّلة حالياً؛ لم يُربط تبديل كامل إلى الإنجليزية بعد.", style = MaterialTheme.typography.bodySmall)

                Text("الروبوت المنبثق", style = MaterialTheme.typography.titleLarge)
                Button(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { showRobotCustomization = true }
                ) {
                    Text("🤖 تخصيص الروبوت المنبثق")
                }
                Text(
                    "تخصيص اللون والحجم والحركة واختيار الشخصية. الملابس والأحذية والقبعات تحتاج ملحقات ثلاثية الأبعاد فعلية قبل أن تغيّر شكل المجسم.",
                    style = MaterialTheme.typography.bodySmall
                )
                SettingSwitch("تشغيل الروبوت العائم فوق التطبيقات", overlayRunning) { enabled ->
                    if (enabled) {
                        overlayPermission = AndroidSettings.canDrawOverlays(context)
                        if (!overlayPermission) {
                            errorMessage = "يجب منح إذن الظهور فوق التطبيقات أولاً. لم يتم تشغيل الخدمة."
                            runCatching {
                                context.startActivity(
                                    Intent(
                                        AndroidSettings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                        Uri.parse("package:${context.packageName}")
                                    )
                                )
                            }.onFailure {
                                errorMessage = "تعذر فتح إعداد إذن الظهور فوق التطبيقات."
                            }
                        } else {
                            try {
                                val serviceIntent = Intent(context, CompanionOverlayService::class.java)
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                    context.startForegroundService(serviceIntent)
                                } else {
                                    context.startService(serviceIntent)
                                }
                                infoMessage = "أُرسل طلب التشغيل. ستتغير الحالة بعد إضافة النافذة فعلياً."
                                errorMessage = null
                            } catch (failure: RuntimeException) {
                                overlayRunning = false
                                errorMessage = "تعذر بدء الروبوت العائم: ${failure.localizedMessage ?: "خطأ في Android"}"
                            }
                        }
                    } else {
                        context.stopService(Intent(context, CompanionOverlayService::class.java))
                        overlayRunning = false
                        infoMessage = "أُرسل طلب إيقاف الروبوت العائم."
                    }
                }
                if (!overlayPermission) {
                    Text("إذن الظهور فوق التطبيقات غير ممنوح.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                SettingSwitch("كلمة التنبيه الصوتية (غير موصولة بعد)", settings.wakePhraseEnabled) {
                    save(settings.copy(wakePhraseEnabled = it))
                }

                AndroidTestingAgentPanel(context)

                Text("نماذج الذكاء الاصطناعي", style = MaterialTheme.typography.titleLarge)
                Text("المزود المتاح في هذا الإصدار: Gemini بمفتاح يضيفه المستخدم. لا يوجد تبديل تلقائي إلى نماذج مدفوعة.", style = MaterialTheme.typography.bodySmall)
                Text("الاتصال بالذكاء الاصطناعي · Gemini", style = MaterialTheme.typography.titleMedium)
                Text(
                    "أدخل مفتاحك هنا داخل التطبيق فقط. سيُشفّر باستخدام Android Keystore ولا يُحفظ كنص عادي.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = keyDraft,
                    onValueChange = { keyDraft = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("مفتاح Gemini API") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        enabled = keyDraft.isNotBlank(),
                        onClick = {
                            try {
                                vault.save(keyDraft)
                                keyDraft = ""
                                hasGeminiKey = true
                                infoMessage = "تم حفظ المفتاح مشفراً على هذا الجهاز."
                                errorMessage = null
                            } catch (exception: Exception) {
                                errorMessage = "تعذر تشفير المفتاح وحفظه. لم يتم تفعيله."
                            }
                        }
                    ) { Text("حفظ المفتاح المشفر") }
                    OutlinedButton(
                        enabled = hasGeminiKey,
                        onClick = {
                            vault.delete()
                            hasGeminiKey = false
                            save(settings.copy(geminiConnectionEnabled = false))
                            infoMessage = "تم حذف المفتاح وإيقاف الاتصال."
                        }
                    ) { Text("حذف المفتاح") }
                }
                Text(
                    if (hasGeminiKey) "حالة المفتاح: محفوظ ومشفّر" else "حالة المفتاح: لم تتم إضافة مفتاح",
                    style = MaterialTheme.typography.bodySmall
                )
                SettingSwitch(
                    "أؤكد أنني تحققت من أهلية مشروعي للطبقة المجانية في Google AI Studio",
                    settings.freeTierOnlyConsent
                ) {
                    save(settings.copy(freeTierOnlyConsent = it, geminiConnectionEnabled = false))
                }
                SettingSwitch(
                    "أوافق صراحةً على احتمال احتساب رسوم من Google إذا كان مشروعي أو استخدامي خاضعاً للفوترة",
                    settings.externalApiCostConsent
                ) {
                    save(settings.copy(externalApiCostConsent = it, geminiConnectionEnabled = false))
                }
                SettingSwitch("السماح بإرسال رسائلي إلى Gemini", settings.geminiConnectionEnabled) {
                    if (it && (!hasGeminiKey || !settings.freeTierOnlyConsent || !settings.externalApiCostConsent)) {
                        errorMessage = "يلزم حفظ المفتاح وتأكيد أهلية الطبقة المجانية والموافقة المنفصلة على احتمال الرسوم."
                    } else {
                        save(settings.copy(geminiConnectionEnabled = it))
                    }
                }
                Text(
                    "الحماية المالية: التطبيق يثبت نموذجاً واحداً ولا يبدّل إلى نموذج مدفوع، ولا يعيد المحاولة بعد نفاد الحصة أو رفض الطلب. لكنه لا يستطيع قراءة إعدادات فوترة مشروع Google ولا فرض سقف مالي على حسابك. لذلك يبقى الاتصال معطلاً افتراضياً، ولا يُفتح إلا بعد موافقتين منفصلتين: تأكيد الأهلية المجانية، وموافقة صريحة على احتمال الرسوم إذا كانت الفوترة مفعّلة. لإيقاف أي احتمال للرسوم، عطّل الفوترة من Google Cloud ولا تفعّل موافقة احتمال الرسوم هنا.",
                    style = MaterialTheme.typography.bodySmall
                )
                Text("الاتصال بـ OpenAI · عبر خادم MohAI", style = MaterialTheme.typography.titleMedium)
                Text(
                    "هذا تكامل منفصل عن اشتراك ChatGPT. استخدام OpenAI API قد يترتب عليه دفع مستقل. المفتاح يبقى على الخادم ولا يُحفظ داخل التطبيق.",
                    style = MaterialTheme.typography.bodySmall
                )
                SettingSwitch(
                    "أوافق صراحةً على احتمال احتساب رسوم لاستخدام OpenAI API",
                    settings.openAiPaidUsageConsent
                ) { enabled ->
                    save(settings.copy(
                        openAiPaidUsageConsent = enabled,
                        openAiConnectionEnabled = if (enabled) settings.openAiConnectionEnabled else false
                    ))
                }
                SettingSwitch(
                    "السماح باتصال MohAI مع OpenAI",
                    settings.openAiConnectionEnabled
                ) { enabled ->
                    if (enabled && !settings.openAiPaidUsageConsent) {
                        errorMessage = "فعّل موافقة الرسوم بشكل مستقل أولاً. لم يتم إرسال أي طلب."
                    } else {
                        save(settings.copy(openAiConnectionEnabled = enabled))
                    }
                }
                Text(
                    if (settings.openAiConnectionEnabled && settings.openAiPaidUsageConsent)
                        "OpenAI محدد. سيظل كل طلب متوقفاً ما لم تمنح موافقة مستقلة من شاشة المحادثة، كما يجب أن تكون البوابة مفعّلة على الخادم."
                    else
                        "OpenAI متوقف افتراضياً. لا يوجد مفتاح API على الخادم حالياً، ولن تُرسل طلبات مدفوعة.",
                    style = MaterialTheme.typography.bodySmall
                )
                Text("الخصوصية والأمان", style = MaterialTheme.typography.titleLarge)
                Text(
                    "مفتاح Gemini محفوظ مشفراً على الجهاز. اتصال OpenAI متوقف افتراضياً ويحتاج موافقة مستقلة لكل طلب. الإرسال إلى Google متوقف افتراضياً ويحتاج الموافقات المنفصلة أعلاه. لا تعمل الكاميرا أو الميكروفون في الخلفية.",
                    style = MaterialTheme.typography.bodySmall
                )
                Text("استوديو الفيديو", style = MaterialTheme.typography.titleLarge)
                Text(
                    "تحرير الفيديو وإعدادات الدقة ومعدل الإطارات وجودة التصدير غير متاحة في هذا الإصدار؛ لم أضع مفاتيح شكلية توحي بأنها تعمل.",
                    style = MaterialTheme.typography.bodySmall
                )
                Text("التخزين والمزامنة", style = MaterialTheme.typography.titleLarge)
                Text(
                    "المحادثات والإعدادات والشخصيات المستوردة محفوظة محلياً على هذا الجهاز. الحساب السحابي ومزامنة Android–Windows والنسخ الاحتياطي غير مفعّلة بعد.",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    "المحادثات والإعدادات محفوظة محلياً. عند تفعيل Gemini فقط، تُرسل الرسائل والسياق المختار إلى Google لمعالجتها.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            infoMessage?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
            errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }
}

@Composable
private fun SettingSwitch(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onCheckedChange
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(title, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = null)
    }
}
