package com.mohai.app.presentation.companion

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import android.opengl.EGLContext
import android.util.Log
import com.mohai.app.domain.companion.MohAICharacterCatalogRepository
import com.google.android.filament.Engine
import io.github.sceneview.SceneView
import io.github.sceneview.rememberModelInstance
import io.github.sceneview.rememberEngine
import io.github.sceneview.model.model

private enum class CompanionAnimation(val clipName: String, val arabicLabel: String) {
    IDLE("Idle", "هدوء"),
    WAVE("Wave", "ترحيب"),
    WALK("Walk", "مشي"),
    DANCE("Dance", "رقص"),
    TALK("Talk", "تحدث"),
    JUMP("Jump", "قفز"),
    CLIMB("Climb", "تسلق")
}

@Composable
fun Companion3DScreen(onBack: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val catalogRepository = remember(context) { MohAICharacterCatalogRepository(context) }
    val catalogPrefs = remember {
        context.getSharedPreferences("mohai_character_catalog", android.content.Context.MODE_PRIVATE)
    }
    var selectedCharacter by remember { mutableStateOf(catalogRepository.selectedProfile()) }
    DisposableEffect(catalogPrefs) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == "selected_character_id") selectedCharacter = catalogRepository.selectedProfile()
        }
        catalogPrefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { catalogPrefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val robotPrefs = remember {
        context.getSharedPreferences("mohai_robot_customization", android.content.Context.MODE_PRIVATE)
    }
    var robotScale by remember { mutableStateOf(robotPrefs.getFloat("size", 1f)) }
    var accentColor by remember {
        mutableStateOf(readPreviewRobotAccent(robotPrefs.getString("color", "الأبيض والفيروزي الأصلي")))
    }
    DisposableEffect(robotPrefs) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
            when (key) {
                "size" -> robotScale = prefs.getFloat("size", 1f)
                "color" -> accentColor = readPreviewRobotAccent(prefs.getString("color", "الأبيض والفيروزي الأصلي"))
            }
        }
        robotPrefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { robotPrefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val characterModelPath = selectedCharacter?.modelAssetPath ?: "models/mohai-v2-rigged.glb"
    // Vulkan avoids the OpenGL uniform-vector ceiling that crashed the rigged avatar
    // on the Android emulator's SwiftShader driver. Keep OpenGL as a compatibility
    // fallback for devices that cannot initialize Vulkan.
    val engineCreator = remember {
        { sharedContext: EGLContext ->
            try {
                Engine.create(Engine.Backend.VULKAN).also {
                    Log.i("MohAI3D", "Filament renderer initialized with Vulkan")
                }
            } catch (failure: RuntimeException) {
                Log.w("MohAI3D", "Vulkan is unavailable; falling back to OpenGL", failure)
                Engine.create(sharedContext)
            } catch (failure: LinkageError) {
                Log.w("MohAI3D", "Vulkan libraries are unavailable; falling back to OpenGL", failure)
                Engine.create(sharedContext)
            }
        }
    }
    val engine = rememberEngine(engineCreator = engineCreator)
    var animation by remember { mutableStateOf(CompanionAnimation.IDLE) }
    var modelLoaded by remember { mutableStateOf(false) }

    LaunchedEffect(characterModelPath) {
        modelLoaded = false
    }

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
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        "شخصية موهاي ثلاثية الأبعاد",
                        style = MaterialTheme.typography.titleLarge
                    )
                    selectedCharacter?.displayName?.let { name ->
                        Text(name, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            Text(
                "اختر حركة الشخصية. تُحمّل الشخصية من ملفات التطبيق دون اتصال بالإنترنت.",
                style = MaterialTheme.typography.bodyMedium
            )

            SceneView(
                engine = engine,
                autoFitContent = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .semantics {
                        contentDescription = if (modelLoaded) {
                            "تم تحميل شخصية موهاي ثلاثية الأبعاد"
                        } else {
                            "جاري تحميل شخصية موهاي ثلاثية الأبعاد"
                        }
                    }
            ) {
                rememberModelInstance(
                    modelLoader = modelLoader,
                    fileLocation = characterModelPath
                )?.let { instance ->
                    LaunchedEffect(instance) {
                        modelLoaded = true
                        Log.i("MohAI3D", "Preview loaded GLB: $characterModelPath")
                    }
                    // Release replaced/imported GLB resources when this preview changes
                    // character or leaves composition (SceneView 4.18 has no per-key disposal).
                    DisposableEffect(modelLoader, instance) {
                        onDispose {
                            runCatching { modelLoader.destroyModel(instance.model) }
                                .onFailure { Log.w("MohAI3D", "Could not release preview model", it) }
                        }
                    }
                    LaunchedEffect(instance, accentColor) {
                        runCatching {
                            val linearAccent = accentColor.convert(ColorSpaces.LinearSrgb)
                            val accentMaterials = instance.materialInstances.filter {
                                it.material.name == "MohAI_Turquoise_Emission"
                            }
                            check(accentMaterials.isNotEmpty()) {
                                "GLB is missing MohAI_Turquoise_Emission material"
                            }
                            accentMaterials.forEach { cyanMaterial ->
                                cyanMaterial.setParameter(
                                    "baseColorFactor",
                                    linearAccent.red,
                                    linearAccent.green,
                                    linearAccent.blue,
                                    linearAccent.alpha
                                )
                                cyanMaterial.setParameter(
                                    "emissiveFactor",
                                    linearAccent.red,
                                    linearAccent.green,
                                    linearAccent.blue
                                )
                            }
                        }.onFailure {
                            Log.w("MohAI3D", "Could not apply selected preview accent color", it)
                        }
                    }
                    ModelNode(
                        modelInstance = instance,
                        autoAnimate = false,
                        animationName = animation.clipName,
                        animationLoop = true,
                        scaleToUnits = 1.8f * robotScale,
                        centerOrigin = io.github.sceneview.math.Position(0f, 0f, 0f)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(CompanionAnimation.entries.take(3), CompanionAnimation.entries.drop(3)).forEach { rowOptions ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowOptions.forEach { option ->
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
    }
}

private fun readPreviewRobotAccent(label: String?): Color = when (label) {
    "أزرق سماوي" -> Color(0xFF38A9FF)
    "بنفسجي" -> Color(0xFF9B7BFF)
    "أخضر" -> Color(0xFF35C98A)
    "وردي" -> Color(0xFFFF79B8)
    "ذهبي" -> Color(0xFFFFC857)
    else -> Color(0xFF18D9E8)
}
