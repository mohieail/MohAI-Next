package com.mohai.app.domain.moments

data class NormalizedRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    init {
        require(left in 0f..1f && top in 0f..1f)
        require(right in 0f..1f && bottom in 0f..1f)
        require(right > left && bottom > top)
    }

    val centerY: Float get() = (top + bottom) / 2f
    val height: Float get() = bottom - top
}

data class NormalizedPoint(val x: Float, val y: Float) {
    init {
        require(x in 0f..1f && y in 0f..1f)
    }
}

enum class CompanionSide { LEFT, RIGHT }

data class CompanionAnchor(
    val position: NormalizedPoint,
    val scaleRelativeToFace: Float,
    val side: CompanionSide
)

/**
 * Positions the companion beside the tracked person rather than over the face.
 * Coordinates are normalized camera-frame coordinates. This policy uses
 * geometry only; it does not identify a person or retain biometric data.
 */
object CompanionPlacementPolicy {
    fun placeBesideFace(
        face: NormalizedRect,
        leftShoulder: NormalizedPoint? = null,
        rightShoulder: NormalizedPoint? = null
    ): CompanionAnchor {
        val leftSpace = face.left
        val rightSpace = 1f - face.right
        val side = if (rightSpace >= leftSpace) CompanionSide.RIGHT else CompanionSide.LEFT

        val shoulderY = when (side) {
            CompanionSide.RIGHT -> rightShoulder?.y
            CompanionSide.LEFT -> leftShoulder?.y
        }

        val y = (shoulderY ?: (face.bottom + face.height * 0.45f))
            .coerceIn(0.05f, 0.95f)

        val x = when (side) {
            CompanionSide.RIGHT -> (face.right + minOf(0.12f, rightSpace * 0.5f))
                .coerceIn(0.02f, 0.98f)
            CompanionSide.LEFT -> (face.left - minOf(0.12f, leftSpace * 0.5f))
                .coerceIn(0.02f, 0.98f)
        }

        return CompanionAnchor(
            position = NormalizedPoint(x, y),
            scaleRelativeToFace = (face.height * 1.25f).coerceIn(0.08f, 0.45f),
            side = side
        )
    }
}
