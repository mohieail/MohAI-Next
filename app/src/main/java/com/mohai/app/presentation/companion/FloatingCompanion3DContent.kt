package com.mohai.app.presentation.companion

import android.opengl.EGLContext
import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import kotlinx.coroutines.delay
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mohai.app.domain.companion.MohAICharacterCatalogRepository
import com.google.android.filament.Engine
import io.github.sceneview.SceneView
import io.github.sceneview.rememberEngine
import io.github.sceneview.rememberModelInstance
import io.github.sceneview.model.model
import io.github.sceneview.model.renderableInstances
import io.github.sceneview.model.renderableManager
import androidx.compose.ui.graphics.colorspace.ColorSpaces

private enum class FloatingAnimation(val clipName: String, val label: String) {
    IDLE("Idle", "هدوء"), WAVE("Wave", "ترحيب"), WALK("Walk", "مشي"),
    DANCE("Dance", "رقص"), TALK("Talk", "تحدث"),
    JUMP("Jump", "قفز"), CLIMB("Climb", "تسلق")
}

/** Rigged GLB avatar rendered inside the user-started Android system overlay. */
@Composable
fun FloatingCompanion3DContent() {
    val context = LocalContext.current
    val catalogRepository = remember(context) { MohAICharacterCatalogRepository(context) }
    val catalogPrefs = remember {
        context.getSharedPreferences("mohai_character_catalog", android.content.Context.MODE_PRIVATE)
    }
    var selectedCharacter by remember { mutableStateOf(catalogRepository.selectedProfile()) }
    val characterModelPath = selectedCharacter?.modelAssetPath ?: "models/mohai-v2-rigged.glb"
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
    var accentColor by remember { mutableStateOf(readRobotAccent(robotPrefs.getString("color", "الأبيض والفيروزي الأصلي"))) }
    var movementMode by remember { mutableStateOf(robotPrefs.getString("movement", "هادئ") ?: "هادئ") }
    var outfit by remember { mutableStateOf(robotPrefs.getString("outfit", "الافتراضي") ?: "الافتراضي") }
    var shoes by remember { mutableStateOf(robotPrefs.getString("shoes", "الحذاء الأصلي") ?: "الحذاء الأصلي") }
    var hat by remember { mutableStateOf(robotPrefs.getString("hat", "بدون قبعة") ?: "بدون قبعة") }
    DisposableEffect(robotPrefs) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
            when (key) {
                "size" -> robotScale = prefs.getFloat("size", 1f)
                "color" -> accentColor = readRobotAccent(prefs.getString("color", "الأبيض والفيروزي الأصلي"))
                "movement" -> movementMode = prefs.getString("movement", "هادئ") ?: "هادئ"
                "outfit" -> outfit = prefs.getString("outfit", "الافتراضي") ?: "الافتراضي"
                "shoes" -> shoes = prefs.getString("shoes", "الحذاء الأصلي") ?: "الحذاء الأصلي"
                "hat" -> hat = prefs.getString("hat", "بدون قبعة") ?: "بدون قبعة"
            }
        }
        robotPrefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { robotPrefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val engineCreator = remember {
        { sharedContext: EGLContext ->
            try {
                Engine.create(Engine.Backend.VULKAN).also {
                    Log.i("MohAI3D", "Floating avatar renderer initialized with Vulkan")
                }
            } catch (failure: RuntimeException) {
                Log.w("MohAI3D", "Floating avatar Vulkan unavailable; using OpenGL", failure)
                Engine.create(sharedContext)
            } catch (failure: LinkageError) {
                Log.w("MohAI3D", "Floating avatar Vulkan libraries unavailable; using OpenGL", failure)
                Engine.create(sharedContext)
            }
        }
    }
    val engine = rememberEngine(engineCreator = engineCreator)
    var animation by remember { mutableStateOf(FloatingAnimation.IDLE) }
    var modelLoaded by remember { mutableStateOf(false) }

    LaunchedEffect(characterModelPath) {
        modelLoaded = false
    }
    LaunchedEffect(animation) {
        Log.i("MohAI3D", "Floating animation state: ${animation.clipName}")
    }
    LaunchedEffect(movementMode) {
        when (movementMode) {
            "عشوائي" -> {
                val sequence = listOf(
                    FloatingAnimation.IDLE,
                    FloatingAnimation.WAVE,
                    FloatingAnimation.WALK,
                    FloatingAnimation.DANCE,
                    FloatingAnimation.TALK
                )
                var index = 0
                while (true) {
                    animation = sequence[index % sequence.size]
                    index++
                    delay(4_000)
                }
            }
            "القفز والتعلّق بأيقونات التطبيقات والتسلق بحبل افتراضي" -> {
                while (true) {
                    animation = FloatingAnimation.JUMP
                    delay(2_500)
                    animation = FloatingAnimation.CLIMB
                    delay(2_500)
                }
            }
            "هادئ" -> animation = FloatingAnimation.IDLE
            "تفاعلي مع المستخدم" -> animation = FloatingAnimation.WAVE
            "رسم مسار باليد" -> animation = FloatingAnimation.IDLE
        }
    }

    MaterialTheme {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 36.dp, bottom = 2.dp)
                .semantics {
                    contentDescription = if (modelLoaded) {
                        "تم تحميل شخصية موهاي ثلاثية الأبعاد؛ حركة الروبوت الحالية: ${animation.label}"
                    } else {
                        "جاري تحميل شخصية موهاي ثلاثية الأبعاد"
                    }
                },
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(selectedCharacter?.displayName ?: "MohAI", modifier = Modifier.fillMaxWidth(), color = accentColor, style = MaterialTheme.typography.labelSmall)
            SceneView(
                engine = engine,
                autoFitContent = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                rememberModelInstance(modelLoader = modelLoader, fileLocation = characterModelPath)?.let { instance ->
                    // SceneView 4.18 does not dispose a previous Model when its file key changes.
                    // Dispose this screen-owned instance on replacement and screen exit, after
                    // the ModelNode below has detached from the Filament scene.
                    DisposableEffect(modelLoader, instance) {
                        onDispose {
                            runCatching { modelLoader.destroyModel(instance.model) }
                                .onFailure { Log.w("MohAI3D", "Could not release replaced floating model", it) }
                        }
                    }
                    LaunchedEffect(instance) {
                        modelLoaded = true
                        Log.i("MohAI3D", "Floating rigged GLB model loaded successfully")
                    }
                    LaunchedEffect(instance, outfit, shoes, hat) {
                        // Accessory meshes are separate named GLB renderables. Put them on
                        // Filament's hidden layer, then expose only the chosen variant.
                        val selectedOutfit = when (outfit) {
                            "بدلة رسمية" -> "Formal"
                            "ملابس رياضية" -> "Sport"
                            "ملابس يومية" -> "Casual"
                            "زي رائد فضاء" -> "Space"
                            else -> null
                        }
                        val selectedShoes = when (shoes) {
                            "رياضي" -> "Sport"
                            "كلاسيكي" -> "Classic"
                            "مضيء" -> "Light"
                            else -> null
                        }
                        val selectedHat = when (hat) {
                            "قبعة رياضية" -> "Sport"
                            "قبعة رسمية" -> "Formal"
                            "خوذة فضاء" -> "Space"
                            else -> null
                        }
                        var accessoryCount = 0
                        var visibleAccessoryCount = 0
                        instance.entities.forEach { entity ->
                            val name = instance.model.getName(entity) ?: return@forEach
                            val categoryAndVariant = when {
                                name.startsWith("Accessory_Outfit_") -> "outfit" to name.removePrefix("Accessory_Outfit_").substringBefore("_")
                                name.startsWith("Accessory_Shoes_") -> "shoes" to name.removePrefix("Accessory_Shoes_").substringBefore("_")
                                name.startsWith("Accessory_Hat_") -> "hat" to name.removePrefix("Accessory_Hat_").substringBefore("_")
                                else -> null
                            } ?: return@forEach
                            if (!instance.renderableManager.hasComponent(entity)) return@forEach
                            val visible = when (categoryAndVariant.first) {
                                "outfit" -> categoryAndVariant.second == selectedOutfit
                                "shoes" -> categoryAndVariant.second == selectedShoes
                                else -> categoryAndVariant.second == selectedHat
                            }
                            val renderable = instance.renderableManager.getInstance(entity)
                            instance.renderableManager.setLayerMask(renderable, 0x01, if (visible) 0x01 else 0x00)
                            accessoryCount++
                            if (visible) visibleAccessoryCount++
                        }
                        Log.i("MohAI3D", "Applied 3D accessories: outfit=$outfit shoes=$shoes hat=$hat renderables=$accessoryCount visible=$visibleAccessoryCount")
                    }
                    LaunchedEffect(instance, accentColor) {
                        // Match the named GLB material instead of relying on array order:
                        // Blender/glTF exporters may reorder material instances between builds.
                        // This keeps the approved pearl shell and black face unchanged.
                        runCatching {
                            // glTF material factors are linear multipliers. Convert Compose's
                            // sRGB UI color before passing channels into Filament's glTF material.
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
                            Log.i("MohAI3D", "Applied robot accent to ${accentMaterials.size} named GLB material instance(s)")
                        }.onFailure {
                            Log.w("MohAI3D", "Could not apply selected robot accent material", it)
                        }
                    }
                    ModelNode(
                        modelInstance = instance,
                        autoAnimate = false,
                        animationName = animation.clipName,
                        animationLoop = true,
                        scaleToUnits = 1.55f * robotScale,
                        centerOrigin = io.github.sceneview.math.Position(0f, 0f, 0f)
                    )
                }
            }
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                listOf(
                    FloatingAnimation.entries.take(3),
                    FloatingAnimation.entries.drop(3)
                ).forEach { rowOptions ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (rowOptions.size == 1) {
                            Arrangement.Center
                        } else {
                            Arrangement.spacedBy(4.dp)
                        }
                    ) {
                        if (rowOptions.size == 2) {
                            Spacer(modifier = Modifier.weight(0.5f))
                        }
                        rowOptions.forEach { option ->
                            // Expose the active clip on its actual button so Android
                            // accessibility/UI automation can reliably observe state changes.
                            val buttonModifier = Modifier.weight(1f).then(
                                if (animation == option) {
                                    Modifier.semantics(mergeDescendants = true) {
                                        contentDescription = "حركة الروبوت الحالية: ${option.label}"
                                    }
                                } else {
                                    Modifier
                                }
                            )
                            val selectAnimation = {
                                Log.i("MohAI3D", "Floating animation selected: ${option.clipName}")
                                animation = option
                            }
                            if (animation == option) {
                                Button(
                                    modifier = buttonModifier,
                                    onClick = selectAnimation,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = accentColor.copy(alpha = 0.88f),
                                        contentColor = Color.White
                                    )
                                ) {
                                    Text(option.label, style = MaterialTheme.typography.labelMedium)
                                }
                            } else {
                                OutlinedButton(
                                    modifier = buttonModifier,
                                    onClick = selectAnimation,
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = Color.White
                                    ),
                                    border = BorderStroke(1.dp, accentColor)
                                ) {
                                    Text(option.label, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                        if (rowOptions.size == 2) {
                            Spacer(modifier = Modifier.weight(0.5f))
                        }
                    }
                }
            }
        }
    }
}


private fun readRobotAccent(label: String?): Color = when (label) {
    "أزرق سماوي" -> Color(0xFF38A9FF)
    "بنفسجي" -> Color(0xFF9B7BFF)
    "أخضر" -> Color(0xFF35C98A)
    "وردي" -> Color(0xFFFF79B8)
    "ذهبي" -> Color(0xFFFFC857)
    else -> Color(0xFF18D9E8)
}
