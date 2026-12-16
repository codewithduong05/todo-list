package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Primary brand palette: Deep Slate + Warm Amber + Sage
val SlateInk = Color(0xFF1E293B)
val WarmAmber = Color(0xFFD97706)
val WarmAmberLight = Color(0xFFFEF3C7)
val WarmAmberDark = Color(0xFFF59E0B)
val SageLeaf = Color(0xFF4D7C0F)
val SageLeafLight = Color(0xFFECFCCB)
val TerracottaAccent = Color(0xFFC2410C)
val TerracottaLight = Color(0xFFFFEDD5)

// Light Surface Tokens (Warm Paper Stationery)
val LightBackground = Color(0xFFFAF7F2)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFF1ECE3)
val LightOutline = Color(0xFFE2D9CC)
val LightOnSurface = Color(0xFF1C1917)
val LightOnSurfaceVariant = Color(0xFF57534E)

// Dark Surface Tokens (Charcoal Studio)
val DarkBackground = Color(0xFF121417)
val DarkSurface = Color(0xFF1B1F24)
val DarkSurfaceVariant = Color(0xFF262B33)
val DarkOutline = Color(0xFF373E49)
val DarkOnSurface = Color(0xFFF5F3EF)
val DarkOnSurfaceVariant = Color(0xFFB3ACA3)

// Semantic Status Colors
val StatusSynced = Color(0xFF15803D)
val StatusPending = Color(0xFFD97706)
val StatusOffline = Color(0xFF64748B)
val StatusError = Color(0xFFDC2626)

// Pastel Note/Product Card Tints (Light & Dark pairs)
enum class CardTint(
    val key: String,
    val label: String,
    val lightBg: Color,
    val darkBg: Color,
    val swatch: Color
) {
    DEFAULT("default", "Paper", Color(0xFFFFFFFF), Color(0xFF1E2329), Color(0xFFE7E2D8)),
    CREAM("cream", "Butter", Color(0xFFFEF9C3), Color(0xFF383217), Color(0xFFFACC15)),
    PEACH("peach", "Apricot", Color(0xFFFFEDD5), Color(0xFF3B2418), Color(0xFFFB923C)),
    MINT("mint", "Sage", Color(0xFFDCFCE7), Color(0xFF193324), Color(0xFF4ADE80)),
    SKY("sky", "Mist", Color(0xFFE0F2FE), Color(0xFF172D3D), Color(0xFF38BDF8)),
    LAVENDER("lavender", "Iris", Color(0xFFF3E8FF), Color(0xFF2D203B), Color(0xFFC084FC)),
    ROSE("rose", "Blush", Color(0xFFFFE4E6), Color(0xFF3B1B22), Color(0xFFFB7185));

    fun resolve(isDark: Boolean): Color = if (isDark) darkBg else lightBg

    companion object {
        fun fromKey(key: String?): CardTint =
            entries.firstOrNull { it.key == key } ?: DEFAULT
    }
}
