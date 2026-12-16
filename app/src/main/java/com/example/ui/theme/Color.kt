package com.example.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// Core Orange + Amber Gold Premium Palette
val AuraOrangeNeon = Color(0xFFFF7A00)
val AuraOrangeHot = Color(0xFFFF4D00)
val AuraOrangeGold = Color(0xFFFFB300)
val AuraOrangeDim = Color(0xFFEA580C)
val AuraOrangeGlow = Color(0x33FF7A00)
val AuraOrangeGlowStrong = Color(0x66FF7A00)

// Backward-compatible semantic aliases mapped to Orange theme
val AuraCyanNeon = AuraOrangeNeon
val AuraCyanDim = AuraOrangeDim
val AuraCyanGlow = AuraOrangeGlow
val AuraCyanGlowStrong = AuraOrangeGlowStrong

// Warm Obsidian & Espresso Glass Surfaces
val AuraDarkBg = Color(0xFF0C0704)
val AuraSurfaceDark = Color(0xFF150D08)
val AuraCardDark = Color(0xFF1F130B)
// 90% opacity = 0xE6 alpha
val AuraGlass90 = Color(0xE6160D08)

val AuraKeyBg = Color(0xFF281910)
val AuraKeyHover = Color(0xFF3A2416)
val AuraKeyActive = AuraOrangeNeon

val AuraTextPrimary = Color(0xFFFFF8F3)
val AuraTextSecondary = Color(0xFFD6B8A3)
val AuraTextMuted = Color(0xFF9C7B65)

val AuraGreen = Color(0xFF10B981)
val AuraRed = Color(0xFFEF4444)
val AuraAmber = Color(0xFFFFB300)

// Premium Multi-Stop Orange Gradients
val AuraPrimaryGradient = Brush.linearGradient(
    colors = listOf(AuraOrangeHot, AuraOrangeNeon, AuraOrangeGold)
)

val AuraBackgroundGradient = Brush.verticalGradient(
    colors = listOf(Color(0xFF180C05), Color(0xFF0C0704), Color(0xFF070402))
)

val AuraSurfaceGradient = Brush.verticalGradient(
    colors = listOf(Color(0xFF20120A), Color(0xFF130A06))
)

val AuraHeaderGradient = Brush.horizontalGradient(
    colors = listOf(Color(0xFF271308), Color(0xFF160B06), Color(0xFF231107))
)

val AuraAccentBorderGradient = Brush.horizontalGradient(
    colors = listOf(AuraOrangeHot, AuraOrangeGold, AuraOrangeNeon)
)

val AuraGlassTileAccentGradient = Brush.linearGradient(
    colors = listOf(Color(0xFF3E1F0D), Color(0xFF231107))
)

val AuraGlassTileIdleGradient = Brush.linearGradient(
    colors = listOf(Color(0xFF25150C), Color(0xFF160C07))
)
