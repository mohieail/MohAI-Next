package com.mohai.app.presentation.companion

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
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
import io.github.sceneview.SceneView
import io.github.sceneview.rememberModelInstance

private enum class CompanionAnimation(val clipName: String, val arabicLabel: String) {
    IDLE("Idle", "هدوء"),
    WAVE("Wave", "ترحيب"),
    WALK("Walk", "مشي"),
    DANCE("Dance", "رقص"),
    TALK("Talk", "تحدث")
}

@Composable
fun Companion3DScreen(onBack: () -> Unit) {
    var animation by remember { mutableStateOf(CompanionAnimation.IDLE) }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = onBack) { Text("رجوع") }
                Text(
                    "شخصية موهاي ثلاثية الأبعاد",
                    style = MaterialTheme.typography.titleLarge
                )
            }

            Text(
                "اختر حركة الشخصية. تُحمّل الشخصية من ملفات التطبيق دون اتصال بالإنترنت.",
                style = MaterialTheme.typography.bodyMedium
            )

            SceneView(
                modifier = Modifier.fillMaxWidth().weight(1f)
            ) {
                rememberModelInstance(
                    modelLoader,
                    "models/mohai-main-rigged.glb"
                )?.let { instance ->
                    ModelNode(
                        modelInstance = instance,
                        autoAnimate = false,
                        animationName = animation.clipName,
                        animationLoop = true,
                        scaleToUnits = 1.2f
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CompanionAnimation.entries.forEach { option ->
                    if (animation == option) {
                        Button(onClick = { animation = option }) {
                            Text(option.arabicLabel)
                        }
                    } else {
                        OutlinedButton(onClick = { animation = option }) {
                            Text(option.arabicLabel)
                        }
                    }
                }
            }
        }
    }
}
