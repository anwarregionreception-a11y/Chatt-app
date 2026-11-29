package com.example.domain

/** How a teleport moves. */
enum class TeleportKind { RINGS, SPARKS, SPIRAL, PORTAL, LIGHTNING }

/** The effect a user appears and leaves with. [color] and [second] are ARGB. */
data class TeleportStyle(
    val id: String,
    val name: String,
    val kind: TeleportKind,
    val color: Long,
    val second: Long,
    val price: Long
)

/**
 * The teleports of the shop. The free one needs no purchase. The ids and prices are also in
 * firestore.rules (teleportOffer); change both together.
 */
object Teleports {
    const val DAYS = 15L

    val classic = TeleportStyle("", "Classic Blue", TeleportKind.RINGS, 0xFF7FE7FF, 0xFF7FE7FF, 0L)

    private fun style(number: Int, name: String, kind: TeleportKind, color: Long, second: Long = color) =
        TeleportStyle(
            id = "tp_%02d".format(java.util.Locale.US, number),
            name = name,
            kind = kind,
            color = color,
            second = second,
            price = when {
                number <= 5 -> 1L
                number <= 10 -> 2L
                number <= 15 -> 3L
                else -> 5L
            }
        )

    val shop: List<TeleportStyle> = listOf(
        style(1, "Emerald Rings", TeleportKind.RINGS, 0xFF2BFF88),
        style(2, "Ruby Sparks", TeleportKind.SPARKS, 0xFFFF2E4D),
        style(3, "Violet Spiral", TeleportKind.SPIRAL, 0xFFA24BFF),
        style(4, "Orange Portal", TeleportKind.PORTAL, 0xFFFF8A00),
        style(5, "Sky Lightning", TeleportKind.LIGHTNING, 0xFF3AA8FF),
        style(6, "Golden Rings", TeleportKind.RINGS, 0xFFFFC21A, 0xFFFFF1B0),
        style(7, "Pink Sparks", TeleportKind.SPARKS, 0xFFFF4FC3, 0xFFFFD1EE),
        style(8, "Aqua Spiral", TeleportKind.SPIRAL, 0xFF00FFD5, 0xFF2B8CFF),
        style(9, "Toxic Portal", TeleportKind.PORTAL, 0xFFA6FF00, 0xFF00C46A),
        style(10, "Purple Storm", TeleportKind.LIGHTNING, 0xFFC04BFF, 0xFF5A6BFF),
        style(11, "Phoenix Rings", TeleportKind.RINGS, 0xFFFF3B00, 0xFFFFD000),
        style(12, "Snow Stars", TeleportKind.SPARKS, 0xFFFFFFFF, 0xFF9FD8FF),
        style(13, "Candy Spiral", TeleportKind.SPIRAL, 0xFFFF3FA4, 0xFF3FE0FF),
        style(14, "Ocean Portal", TeleportKind.PORTAL, 0xFF0066FF, 0xFF00F0FF),
        style(15, "Golden Thunder", TeleportKind.LIGHTNING, 0xFFFFD400, 0xFFFFFFFF),
        style(16, "Royal Rings", TeleportKind.RINGS, 0xFFFFD76A, 0xFF8E2DE2),
        style(17, "Galaxy Stars", TeleportKind.SPARKS, 0xFF7A5CFF, 0xFFFF40FF),
        style(18, "Dragon Spiral", TeleportKind.SPIRAL, 0xFFFF1A1A, 0xFFFFB000),
        style(19, "Black Hole", TeleportKind.PORTAL, 0xFF000000, 0xFFB44BFF),
        style(20, "King Thunder", TeleportKind.LIGHTNING, 0xFFFFD76A, 0xFFFF2E4D)
    )

    fun of(id: String): TeleportStyle? = shop.firstOrNull { it.id == id }
}
