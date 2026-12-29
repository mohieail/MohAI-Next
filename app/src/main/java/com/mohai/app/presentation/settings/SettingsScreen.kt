package com.mohai.app.presentation.settings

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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.mohai.app.data.ai.GeminiApiKeyVault
import com.mohai.app.data.local.LocalSettingsRepository
import com.mohai.app.domain.settings.UserSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    repository: LocalSettingsRepository,
    onBack: () -> Unit,
    onDarkThemeChanged: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val vault = remember { GeminiApiKeyVault(context) }
    val scope = rememberCoroutineScope()
    var settings by remember { mutableStateOf(UserSettings()) }
    var loaded by remember { mutableStateOf(false) }
    var keyDraft by remember { mutableStateOf("") }
    var hasGeminiKey by remember { mutableStateOf(vault.hasKey()) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var infoMessage by remember { mutableStateOf<String?>(null) }
    var showRobotCustomization by remember { mutableStateOf(false) }

    if (showRobotCustomization) {
        RobotCustomizationScreen(onBack = { showRobotCustomization = false })
        return
    }

    LaunchedEffect(repository) {
        loaded = false
        errorMessage = null
        try {
            settings = repository.getSettings()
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
                Button(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { showRobotCustomization = true }
                ) {
                    Text("🤖 تخصيص الروبوت المنبثق")
                }
                Text(
                    "الشخصيات والألوان والملابس والأحذية والقبعات والحجم ومسارات الحركة.",
                    style = MaterialTheme.typography.bodySmall
                )
                SettingSwitch("المظهر الداكن", settings.darkThemeEnabled) {
                    save(settings.copy(darkThemeEnabled = it))
                    onDarkThemeChanged(it)
                }
                SettingSwitch("تفضيل تشغيل الروبوت العائم", settings.floatingCompanionEnabled) {
                    save(settings.copy(floatingCompanionEnabled = it))
                }
                SettingSwitch("كلمة التنبيه الصوتية (تفضيل فقط حالياً)", settings.wakePhraseEnabled) {
                    save(settings.copy(wakePhraseEnabled = it))
                }
                Text("الاتصال بالذكاء الاصطناعي · Gemini", style = MaterialTheme.typography.titleLarge)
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
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(title, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
