package com.ipodlauncher

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

data class Palette(
    val dark: Boolean,
    val bg: Color,
    val screen: Color,
    val screenFg: Color,
    val highlight: Color,
    val highlightFg: Color,
    val wheel: Color,
    val center: Color,
    val label: Color
)

fun makePalette(base: Color, dark: Boolean): Palette =
    if (dark) {
        Palette(
            dark = true,
            bg = lerp(base, Color.Black, 0.84f),
            screen = lerp(base, Color.Black, 0.70f),
            screenFg = Color(0xFFEDEDF0),
            highlight = lerp(base, Color.White, 0.20f),
            highlightFg = Color.White,
            wheel = lerp(base, Color.Black, 0.62f),
            center = lerp(base, Color.Black, 0.80f),
            label = lerp(base, Color.White, 0.78f)
        )
    } else {
        Palette(
            dark = false,
            bg = base,
            screen = lerp(base, Color.White, 0.6f),
            screenFg = Color(0xFF1A1A1A),
            highlight = Color(0xFF1B58C8),
            highlightFg = Color.White,
            wheel = lerp(base, Color.Black, 0.82f),
            center = base,
            label = Color.White
        )
    }

class ThemePreset(val name: String, val base: Color, val dark: Boolean)

val ThemePresets = listOf(
    ThemePreset("Graphite", Color(0xFF74747E), true),
    ThemePreset("Lavender", Color(0xFF7A6BB0), true),
    ThemePreset("Red", Color(0xFFB02A2A), true),
    ThemePreset("Rose", Color(0xFFD9CCD6), false),
    ThemePreset("Silver", Color(0xFFC4C7CE), false)
)
