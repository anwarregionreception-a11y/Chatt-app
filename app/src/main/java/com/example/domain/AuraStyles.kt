package com.example.domain

/**
 * The look of one authority level's aura. [glow] and [ring] are ARGB colours, [cycleMs] is one
 * full pulse, [scale] the size at the top of the pulse and [boost] the extra brightness there.
 */
data class AuraStyle(
    val glow: Long,
    val ring: Long,
    val cycleMs: Int,
    val scale: Float,
    val boost: Float
)

object Auras {
    private fun style(glow: Long, cycleMs: Int, scale: Float, boost: Float, ring: Long = glow) =
        AuraStyle(glow, ring, cycleMs, scale, boost)

    // In level order. The colours match the pictures aura_01 to aura_16.
    private val styles = listOf(
        style(0xFFDCECFF, 2400, 1.015f, 0.09f), // silver dragon
        style(0xFF008CFF, 2200, 1.020f, 0.11f), // royal blue dragon
        style(0xFF39FF00, 2100, 1.022f, 0.13f), // neon green
        style(0xFFBB00FF, 2000, 1.025f, 0.15f), // purple
        style(0xFFFFB000, 1900, 1.028f, 0.17f), // gold wings
        style(0xFF00B4FF, 1800, 1.030f, 0.18f), // ice blue wings
        style(0xFFFF00B7, 1750, 1.032f, 0.20f), // magenta wings
        style(0xFF00FF57, 1700, 1.035f, 0.21f), // emerald gold
        style(0xFF8B3DFF, 1650, 1.038f, 0.23f), // violet wings
        style(0xFFFF5A00, 1600, 1.040f, 0.24f), // fire
        style(0xFF00FFD5, 1550, 1.042f, 0.26f), // teal dragon
        style(0xFFFF1A1A, 1500, 1.045f, 0.28f), // crimson
        style(0xFFFFF0C8, 1450, 1.048f, 0.22f), // angel white
        style(0xFF7A5CFF, 1400, 1.050f, 0.31f), // cosmic
        style(0xFFFF40FF, 1350, 1.052f, 0.28f), // rainbow
        style(0xFF8E2DE2, 1300, 1.055f, 0.33f, ring = 0xFF000000) // void black
    )

    /** Null for level 0, which has no aura. */
    fun of(level: Int): AuraStyle? = styles.getOrNull(level - 1)
}
