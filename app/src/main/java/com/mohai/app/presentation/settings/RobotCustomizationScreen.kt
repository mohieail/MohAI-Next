package com.mohai.app.presentation.settings

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

private const val ROBOT_PREFS = "mohai_robot_customization"

private val robotColors = listOf(
    "الأبيض والفيروزي الأصلي" to 0xFF18D9E8,
    "أزرق سماوي" to 0xFF38A9FF,
    "بنفسجي" to 0xFF9B7BFF,
    "أخضر" to 0xFF35C98A,
    "وردي" to 0xFFFF79B8,
    "ذهبي" to 0xFFFFC857
)

private val movementModes = listOf(
    "عشوائي",
    "هادئ",
    "تفاعلي مع المستخدم",
    "رسم مسار باليد",
    "القفز والتعلّق بأيقونات التطبيقات والتسلق بحبل افتراضي"
)

@Composable
fun RobotCustomizationScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(ROBOT_PREFS, Context.MODE_PRIVATE) }
    var character by remember { mutableStateOf(prefs.getString("character", "MohAI الأساسي") ?: "MohAI الأساسي") }
    var color by remember { mutableStateOf(prefs.getString("color", robotColors.first().first) ?: robotColors.first().first) }
    var outfit by remember { mutableStateOf(prefs.getString("outfit", "الافتراضي") ?: "الافتراضي") }
    var shoes by remember { mutableStateOf(prefs.getString("shoes", "الحذاء الأصلي") ?: "الحذاء الأصلي") }
    var hat by remember { mutableStateOf(prefs.getString("hat", "بدون قبعة") ?: "بدون قبعة") }
    var size by remember { mutableStateOf(prefs.getFloat("size", 1f)) }
    var movement by remember { mutableStateOf(prefs.getString("movement", movementModes[1]) ?: movementModes[1]) }
    var newCharacterName by remember { mutableStateOf("") }
    val extraCharacters = remember {
        mutableStateListOf<String>().apply {
            addAll(prefs.getStringSet("extra_characters", emptySet())?.toList()?.sorted() ?: emptyList())
        }
    }

    fun saveString(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = onBack) { Text("رجوع") }
                Column {
                    Text("تخصيص الروبوت المنبثق", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text("كل خيارات مظهر الروبوت وحركته في مكان واحد", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            CustomizationCard("1 · شكل الروبوت المنبثق", "اختر الشخصية التي تظهر فوق التطبيقات.") {
                Text("الشخصية المعتمدة", style = MaterialTheme.typography.labelLarge)
                CharacterChoice("MohAI الأساسي", character == "MohAI الأساسي") {
                    character = "MohAI الأساسي"; saveString("character", character)
                }
                extraCharacters.forEach { name ->
                    CharacterChoice(name, character == name) {
                        character = name; saveString("character", character)
                    }
                }
                Text("إضافة شخصيات جديدة", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                OutlinedTextField(
                    value = newCharacterName,
                    onValueChange = { newCharacterName = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("اسم الشخصية الجديدة") },
                    singleLine = true
                )
                Button(
                    enabled = newCharacterName.isNotBlank() && newCharacterName.trim() !in extraCharacters,
                    onClick = {
                        val name = newCharacterName.trim()
                        extraCharacters.add(name)
                        prefs.edit().putStringSet("extra_characters", extraCharacters.toSet()).apply()
                        character = name
                        saveString("character", character)
                        newCharacterName = ""
                    }
                ) { Text("إضافة إلى قائمة الشخصيات") }
                Text(
                    "ملاحظة: هذه الخطوة تسجل اسم الشخصية في المعرض فقط. تفعيل مجسم GLB جديد واختياره فعلياً يحتاج استيراد ملف الشخصية وربطه بمحرك العرض في مرحلة لاحقة.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            CustomizationCard("2 · ألوان الروبوت المنبثق", "اختر لون الإضاءة الثانوية. تبقى الهوية البيضاء والفيروزية هي الوضع الأصلي.") {
                robotColors.forEach { (label, value) ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Surface(
                            modifier = Modifier.padding(end = 10.dp),
                            shape = RoundedCornerShape(50),
                            color = Color(value)
                        ) { Spacer(Modifier.height(22.dp).fillMaxWidth(0.08f)) }
                        FilterChip(selected = color == label, onClick = {
                            color = label; saveString("color", color)
                        }, label = { Text(label) })
                    }
                }
            }

            CustomizationCard("3 · ملابس الروبوت", "خصص الملابس والأحذية والقبعات بشكل مستقل.") {
                Text("الملابس", fontWeight = FontWeight.SemiBold)
                ChoiceRow(listOf("الافتراضي", "بدلة رسمية", "ملابس رياضية", "ملابس يومية", "زي رائد فضاء"), outfit) {
                    outfit = it; saveString("outfit", it)
                }
                Text("الأحذية", fontWeight = FontWeight.SemiBold)
                ChoiceRow(listOf("الحذاء الأصلي", "رياضي", "كلاسيكي", "مضيء"), shoes) {
                    shoes = it; saveString("shoes", it)
                }
                Text("القبعات", fontWeight = FontWeight.SemiBold)
                ChoiceRow(listOf("بدون قبعة", "قبعة رياضية", "قبعة رسمية", "خوذة فضاء"), hat) {
                    hat = it; saveString("hat", it)
                }
                Text("خيارات الملابس تظهر كاختيارات محفوظة؛ يلزم تجهيز نماذج/ملحقات ثلاثية الأبعاد متوافقة حتى تظهر على المجسم.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            CustomizationCard("4 · حجم الروبوت", "التكبير والتصغير مع الحفاظ على تناسب الأبعاد.") {
                Text("الحجم: ${(size * 100).toInt()}%")
                Slider(value = size, onValueChange = {
                    size = it
                    prefs.edit().putFloat("size", it).apply()
                }, valueRange = 0.65f..1.45f)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("أصغر"); Text("أكبر")
                }
            }

            CustomizationCard("5 · مسار وحركة الروبوت", "اختر أسلوب التنقل داخل حدود الشاشة فقط.") {
                movementModes.forEach { mode ->
                    CharacterChoice(mode, movement == mode) {
                        movement = mode; saveString("movement", movement)
                    }
                }
                Text(
                    "القفز والتعلّق والتسلق بالحبل مؤثرات مرئية داخل الشاشة، ولا تنفذ نقرات أو إجراءات داخل التطبيقات. اختيار النمط يُحفظ الآن؛ ربط كل نمط بمحرك الحركة الفعلي للنافذة العائمة خطوة تنفيذية تالية.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun CustomizationCard(title: String, subtitle: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            content()
        }
    }
}

@Composable
private fun CharacterChoice(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FilterChip(selected = selected, onClick = onClick, label = { Text(label) })
    }
}

@Composable
private fun ChoiceRow(options: List<String>, selected: String, onSelect: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        options.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { option ->
                    FilterChip(
                        selected = selected == option,
                        onClick = { onSelect(option) },
                        label = { Text(option) }
                    )
                }
            }
        }
    }
}
