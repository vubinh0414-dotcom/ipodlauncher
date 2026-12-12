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
    val label: Color,
    val shadow: Float
)

fun makePalette(base: Color, dark: Boolean): Palette =
    if (dark) {
        Palette(
            dark = true,
            bgTop = lerp(base, Color.Black, 0.32f),
            bg = lerp(base, Color.Black, 0.60f),
            screenTop = lerp(base, Color.Black, 0.50f),
            screenBottom = lerp(base, Color.Black, 0.64f),
            headerTop = lerp(base, Color.Black, 0.34f),
            headerBottom = lerp(base, Color.Black, 0.46f),
            screenFg = Color(0xFFEDEDF0),
            highlight = Color(0xFF2F7FE8),
            highlightFg = Color.White,
            wheel = lerp(base, Color.Black, 0.40f), // = màu thanh banner "Apps"
            center = lerp(base, Color.Black, 0.57f), // = màu nền app list
            label = lerp(base, Color.White, 0.80f),
            shadow = 0.16f
        )
    } else {
        Palette(
            dark = false,
            bgTop = lerp(base, Color.White, 0.40f),
            bg = lerp(base, Color.White, 0.10f),
            screenTop = lerp(base, Color.White, 0.90f),
            screenBottom = lerp(base, Color.White, 0.55f),
            headerTop = lerp(base, Color.White, 0.97f),
            headerBottom = lerp(base, Color.White, 0.65f),
            screenFg = Color(0xFF1A1A1A),
            highlight = Color(0xFF2A56B0),
            highlightFg = Color.White,
            wheel = lerp(base, Color.White, 0.81f),
            center = lerp(base, Color.White, 0.725f),
            label = lerp(base, Color.Black, 0.55f),
            shadow = 0.08f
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
