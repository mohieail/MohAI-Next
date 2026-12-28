package com.mohai.app.presentation.companion

import android.opengl.EGLContext
import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.BorderStroke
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
                        scaleToUnits = 1.8f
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
                        horizontalArrangement = if (rowOptions.size == 1) {
                            Arrangement.Center
                        } else {
                            Arrangement.spacedBy(4.dp)
                        }
                    ) {
                        rowOptions.forEach { option ->
                            val buttonModifier = if (rowOptions.size == 1) {
                                Modifier.fillMaxWidth(0.56f)
                            } else {
                                Modifier.weight(1f)
                            }
                            if (animation == option) {
                                Button(
                                    modifier = buttonModifier,
                                    onClick = { animation = option },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color(0xFF245B9B),
                                        contentColor = Color.White
                                    )
                                ) {
                                    Text(option.label, style = MaterialTheme.typography.labelMedium)
                                }
                            } else {
                                OutlinedButton(
                                    modifier = buttonModifier,
                                    onClick = { animation = option },
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = Color.White
                                    ),
                                    border = BorderStroke(1.dp, Color(0xFF77B9FF))
                                ) {
                                    Text(option.label, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
