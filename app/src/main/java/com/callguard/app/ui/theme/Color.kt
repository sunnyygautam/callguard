package com.callguard.app.ui.theme

import androidx.compose.ui.graphics.Color

// Light Theme — Crisp Cobalt Security Palette
val CobaltPrimary = Color(0xFF0E4B82)
val CobaltOnPrimary = Color(0xFFFFFFFF)
val CobaltPrimaryContainer = Color(0xFFD5E7FF)
val CobaltOnPrimaryContainer = Color(0xFF001C38)

val TealSecondary = Color(0xFF0D7D72)
val TealOnSecondary = Color(0xFFFFFFFF)
val TealSecondaryContainer = Color(0xFFC4F3EC)
val TealOnSecondaryContainer = Color(0xFF00201C)

val SlateTertiary = Color(0xFF3E5673)
val SlateOnTertiary = Color(0xFFFFFFFF)
val SlateTertiaryContainer = Color(0xFFD8E4F3)
val SlateOnTertiaryContainer = Color(0xFF102033)

val CrimsonError = Color(0xFFC62828)
val CrimsonOnError = Color(0xFFFFFFFF)
val CrimsonErrorContainer = Color(0xFFFFDAD6)
val CrimsonOnErrorContainer = Color(0xFF410002)

val LightBackground = Color(0xFFF4F7FB)
val LightOnBackground = Color(0xFF0F172A)
val LightSurface = Color(0xFFFFFFFF)
val LightOnSurface = Color(0xFF0F172A)
val LightSurfaceVariant = Color(0xFFE6EDF6)
val LightOnSurfaceVariant = Color(0xFF475569)
val LightOutline = Color(0xFFCBD5E1)
val LightOutlineVariant = Color(0xFFE2E8F0)

// Dark Theme — Deep Midnight Radar Palette
val CobaltPrimaryDark = Color(0xFF7CC0FF)
val CobaltOnPrimaryDark = Color(0xFF00315B)
val CobaltPrimaryContainerDark = Color(0xFF0B3A66)
val CobaltOnPrimaryContainerDark = Color(0xFFD5E7FF)

val TealSecondaryDark = Color(0xFF4FD6C7)
val TealOnSecondaryDark = Color(0xFF003731)
val TealSecondaryContainerDark = Color(0xFF074F48)
val TealOnSecondaryContainerDark = Color(0xFFC4F3EC)

val SlateTertiaryDark = Color(0xFFA9C3E3)
val SlateOnTertiaryDark = Color(0xFF1A314A)
val SlateTertiaryContainerDark = Color(0xFF28415D)
val SlateOnTertiaryContainerDark = Color(0xFFD8E4F3)

val CrimsonErrorDark = Color(0xFFFFB4AB)
val CrimsonOnErrorDark = Color(0xFF690005)
val CrimsonErrorContainerDark = Color(0xFF93000A)
val CrimsonOnErrorContainerDark = Color(0xFFFFDAD6)

val DarkBackground = Color(0xFF09111E)
val DarkOnBackground = Color(0xFFE8F0FA)
val DarkSurface = Color(0xFF101B2E)
val DarkOnSurface = Color(0xFFE8F0FA)
val DarkSurfaceVariant = Color(0xFF1B2B44)
val DarkOnSurfaceVariant = Color(0xFFA3B4CC)
val DarkOutline = Color(0xFF334766)
val DarkOutlineVariant = Color(0xFF22334D)

// Semantic Hero Banner Accents
val BannerNavyDeep = Color(0xFF091B30)
val BannerNavyMid = Color(0xFF0E2A47)
val ShieldActiveEmerald = Color(0xFF14B8A6)
val ShieldWarningAmber = Color(0xFFF59E0B)
val DialerCallGreen = Color(0xFF1F9D47)

// Surface Container hierarchy for fallback color schemes (API < 31)
val LightSurfaceContainerLowest = Color(0xFFFFFFFF)
val LightSurfaceContainerLow = Color(0xFFF3F4F6)
val LightSurfaceContainer = Color(0xFFECEFF3)
val LightSurfaceContainerHigh = Color(0xFFE3E8EE)

val DarkSurfaceContainerLowest = Color(0xFF0C1524)
val DarkSurfaceContainerLow = Color(0xFF111C2F)
val DarkSurfaceContainer = Color(0xFF17243B)
val DarkSurfaceContainerHigh = Color(0xFF20304C)

// Contact Avatar Pastel Pairs (Light & Dark)
val AvatarPastelLightPairs: List<Pair<Color, Color>> = listOf(
    Color(0xFFF9B8D0) to Color(0xFF5D1333), // Soft Pink
    Color(0xFFF5CC59) to Color(0xFF4A3500), // Warm Amber
    Color(0xFFB3E5FC) to Color(0xFF00364D), // Sky Blue
    Color(0xFFB9F0C8) to Color(0xFF0A3D1D), // Soft Mint
    Color(0xFFD7C4FA) to Color(0xFF331966), // Lavender
    Color(0xFFFFCCB6) to Color(0xFF59200A)  // Warm Peach
)

val AvatarPastelDarkPairs: List<Pair<Color, Color>> = listOf(
    Color(0xFF6E2945) to Color(0xFFFFD8E6),
    Color(0xFF5E470A) to Color(0xFFFFE599),
    Color(0xFF124A63) to Color(0xFFCDEEFF),
    Color(0xFF17522B) to Color(0xFFC8F7D6),
    Color(0xFF452C75) to Color(0xFFE9DDFF),
    Color(0xFF6B2F18) to Color(0xFFFFDBCC)
)
