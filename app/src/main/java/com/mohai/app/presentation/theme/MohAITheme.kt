package com.mohai.app.presentation.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val MohAIDarkColors = darkColorScheme(
    primary = Color(0xFF8CE8FF),
    secondary = Color(0xFFB9A7FF),
    background = Color(0xFF080D18),
    surface = Color(0xFF111A2B),
    onPrimary = Color(0xFF06202A),
    onBackground = Color(0xFFEAF2FF),
    onSurface = Color(0xFFEAF2FF)
)

private val MohAILightColors = lightColorScheme(
    primary = Color(0xFF006B80),
    secondary = Color(0xFF6553A5),
    background = Color(0xFFF5F8FC),
    surface = Color(0xFFFFFFFF)
)

@Composable
fun MohAITheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) MohAIDarkColors else MohAILightColors,
        content = content
    )
}
