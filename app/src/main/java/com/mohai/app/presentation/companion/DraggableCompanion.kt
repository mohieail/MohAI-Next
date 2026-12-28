package com.mohai.app.presentation.companion

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.roundToInt

/**
 * In-app draggable companion surface.
 *
 * System-wide overlay permission and the foreground wake-phrase service are
 * intentionally separate platform features and are not implied by this UI.
 */
@Composable
fun DraggableCompanion(
    visible: Boolean,
    onTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!visible) return

    BoxWithConstraints(modifier = modifier) {
        val density = LocalDensity.current
        val bubbleSizePx = with(density) { 72.dp.roundToPx() }
        val maxWidthPx = with(density) { maxWidth.roundToPx() }
        val maxHeightPx = with(density) { maxHeight.roundToPx() }

        var dragOffset by remember { mutableStateOf(IntOffset.Zero) }

        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offsetCompat(dragOffset)
                .pointerInput(maxWidthPx, maxHeightPx) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        val nextX = dragOffset.x + dragAmount.x.roundToInt()
                        val nextY = dragOffset.y + dragAmount.y.roundToInt()
                        dragOffset = IntOffset(
                            x = nextX.coerceIn(-maxWidthPx + bubbleSizePx, 0),
                            y = nextY.coerceIn(0, (maxHeightPx - bubbleSizePx).coerceAtLeast(0))
                        )
                    }
                }
                .clickable(onClick = onTap)
        ) {
            Surface(
                modifier = Modifier.size(72.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                shadowElevation = 12.dp
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("🤖", style = MaterialTheme.typography.headlineLarge)
                }
            }
        }
    }
}

private fun Modifier.offsetCompat(offset: IntOffset): Modifier =
    androidx.compose.foundation.layout.offset { offset }
