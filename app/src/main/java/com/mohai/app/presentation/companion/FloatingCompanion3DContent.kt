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
import androidx.compose.foundation.layout.weight
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.google.android.filament.Engine
import io.github.sceneview.SceneView
import io.github.sceneview.rememberEngine
import io.github.sceneview.rememberModelInstance

private enum class FloatingAnimation(val clipName: String, val label: String) {
    IDLE("Idle", "هدوء"), WAVE("Wave", "ترحيب"), WALK("Walk", "مشي"),
    DANCE("Dance", "رقص"), TALK("Talk", "تحدث")
}

/** Rigged GLB avatar rendered inside the user-started Android system overlay. */
@Composable
fun FloatingCompanion3DContent() {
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

    MaterialTheme {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 40.dp, bottom = 4.dp)
                .semantics {
                    contentDescription = if (modelLoaded) {
                        "تم تحميل شخصية موهاي ثلاثية الأبعاد"
                    } else {
                        "جاري تحميل شخصية موهاي ثلاثية الأبعاد"
                    }
                },
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            SceneView(
                engine = engine,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                rememberModelInstance(modelLoader, "models/mohai-main-rigged.glb")?.let { instance ->
                    LaunchedEffect(instance) {
                        modelLoaded = true
                        Log.i("MohAI3D", "Floating rigged GLB model loaded successfully")
                    }
                    ModelNode(
                        modelInstance = instance,
                        autoAnimate = false,
                        animationName = animation.clipName,
                        animationLoop = true,
                        scaleToUnits = 1.2f
                    )
                }
            }
            Column(
                modifier = Modifier.fillMaxWidth()
                    .semantics {
                        contentDescription = "حركة الروبوت الحالية: " + animation.label
                    },
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                FloatingAnimation.entries.toList().chunked(2).forEach { rowOptions ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        rowOptions.forEach { option ->
                            OutlinedButton(
                                modifier = Modifier.weight(1f),
                                onClick = { animation = option }
                            ) {
                                Text(option.label, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        if (rowOptions.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}
