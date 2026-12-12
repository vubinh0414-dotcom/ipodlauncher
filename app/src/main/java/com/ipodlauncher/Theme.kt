package com.ipodlauncher

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

data class Palette(
    val dark: Boolean,
    val bgTop: Color,
    val bg: Color,
    val screenTop: Color,
    val screenBottom: Color,
    val headerTop: Color,
    val headerBottom: Color,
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
            bgTop = lerp(base, Color.Black, 0.50f),
            bg = lerp(base, Color.Black, 0.76f),
            screenTop = lerp(base, Color.Black, 0.68f),
            screenBottom = lerp(base, Color.Black, 0.88f),
            headerTop = lerp(base, Color.Black, 0.48f),
            headerBottom = lerp(base, Color.Black, 0.68f),
            screenFg = Color(0xFFEDEDF0),
            highlight = lerp(base, Color.White, 0.22f),
            highlightFg = Color.White,
            wheel = lerp(base, Color.Black, 0.90f),
            center = lerp(base, Color.Black, 0.38f),
            label = lerp(base, Color.White, 0.80f)
        )
    } else {
        Palette(
            dark = false,
            bgTop = lerp(base, Color.White, 0.35f),
            bg = base,
            screenTop = lerp(base, Color.White, 0.88f),
            screenBottom = lerp(base, Color.White, 0.55f),
            headerTop = lerp(base, Color.White, 0.95f),
            headerBottom = lerp(base, Color.White, 0.65f),
            screenFg = Color(0xFF1A1A1A),
            highlight = Color(0xFF1B58C8),
            highlightFg = Color.White,
            wheel = lerp(base, Color.Black, 0.88f),
            center = lerp(base, Color.White, 0.10f),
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
