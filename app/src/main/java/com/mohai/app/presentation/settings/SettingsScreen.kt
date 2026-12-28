package com.mohai.app.presentation.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mohai.app.data.local.LocalSettingsRepository
import com.mohai.app.domain.settings.UserSettings
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    repository: LocalSettingsRepository,
    onBack: () -> Unit,
    onDarkThemeChanged: (Boolean) -> Unit
) {
    val scope = rememberCoroutineScope()
    var settings by remember { mutableStateOf(UserSettings()) }
    var loaded by remember { mutableStateOf(false) }

    LaunchedEffect(repository) {
        settings = repository.getSettings()
        loaded = true
    }

    fun save(next: UserSettings) {
        settings = next
        scope.launch { repository.updateSettings(next) }
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxSize().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = onBack) { Text("رجوع") }
                Text(
                    "الإعدادات",
                    Modifier.padding(start = 12.dp),
                    style = MaterialTheme.typography.headlineSmall
                )
            }
            if (!loaded) {
                Text("جارٍ تحميل الإعدادات…")
            } else {
                SettingSwitch(
                    title = "المظهر الداكن",
                    checked = settings.darkThemeEnabled,
                    onCheckedChange = {
                        save(settings.copy(darkThemeEnabled = it))
                        onDarkThemeChanged(it)
                    }
                )
                SettingSwitch(
                    title = "تفضيل تشغيل الروبوت العائم",
                    checked = settings.floatingCompanionEnabled,
                    onCheckedChange = { save(settings.copy(floatingCompanionEnabled = it)) }
                )
                SettingSwitch(
                    title = "كلمة التنبيه الصوتية",
                    checked = settings.wakePhraseEnabled,
                    onCheckedChange = { save(settings.copy(wakePhraseEnabled = it)) }
                )
                Text(
                    "ملاحظة: خيار كلمة التنبيه يحفظ تفضيلك فقط حالياً؛ لا يوجد استماع أو تشغيل للميكروفون في هذه النسخة.",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    "الإعدادات محفوظة محلياً على هذا الجهاز. لم تتم إضافة حساب أو مزامنة سحابية.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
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
