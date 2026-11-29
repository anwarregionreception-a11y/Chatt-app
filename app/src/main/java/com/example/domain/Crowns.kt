package com.example.domain

/** A jewel on a crown, in the crown's 100 x 70 drawing. */
data class CrownGem(val x: Float, val y: Float, val radius: Float)

/** [parts] are outlines as x,y pairs in a 100 wide, 70 high drawing. */
class CrownShape(val name: String, val parts: List<FloatArray>, val gems: List<CrownGem>)

/** One crown of the shop. Colours are ARGB: [light] to [dark] metal and the [gem]. */
class CrownStyle(
    val id: String,
    val name: String,
    val shape: CrownShape,
    val light: Long,
    val dark: Long,
    val gem: Long
)

/**
 * The 40 crowns: 8 shapes in 5 colours. Each costs [PRICE] coin once and stays for life. The ids
 * and the price are also in firestore.rules; change both together.
 */
object Crowns {
    const val PRICE = 1L

    private val shapes = listOf(
        CrownShape(
            "Classic",
            listOf(
                floatArrayOf(8f, 56f, 4f, 18f, 28f, 40f, 50f, 8f, 72f, 40f, 96f, 18f, 92f, 56f),
                floatArrayOf(10f, 54f, 90f, 54f, 88f, 66f, 12f, 66f)
            ),
            listOf(CrownGem(4f, 15f, 5f), CrownGem(50f, 7f, 6f), CrownGem(96f, 15f, 5f), CrownGem(30f, 60f, 3.5f), CrownGem(50f, 60f, 4.5f), CrownGem(70f, 60f, 3.5f))
        ),
        CrownShape(
            "Royal",
            listOf(
                floatArrayOf(14f, 52f, 10f, 28f, 20f, 18f, 34f, 22f, 44f, 34f, 46f, 20f, 54f, 20f, 56f, 34f, 66f, 22f, 80f, 18f, 90f, 28f, 86f, 52f),
                floatArrayOf(47f, 22f, 47f, 13f, 40f, 13f, 40f, 7f, 47f, 7f, 47f, 0f, 53f, 0f, 53f, 7f, 60f, 7f, 60f, 13f, 53f, 13f, 53f, 22f),
                floatArrayOf(10f, 50f, 90f, 50f, 88f, 66f, 12f, 66f)
            ),
            listOf(CrownGem(50f, 41f, 6f), CrownGem(26f, 59f, 3.5f), CrownGem(50f, 59f, 4.5f), CrownGem(74f, 59f, 3.5f))
        ),
        CrownShape(
            "Tiara",
            listOf(
                floatArrayOf(3f, 66f, 10f, 46f, 22f, 51f, 30f, 28f, 40f, 46f, 50f, 10f, 60f, 46f, 70f, 28f, 78f, 51f, 90f, 46f, 97f, 66f, 75f, 59f, 50f, 57f, 25f, 59f)
            ),
            listOf(CrownGem(50f, 36f, 6.5f), CrownGem(50f, 8f, 4f), CrownGem(30f, 45f, 3.5f), CrownGem(70f, 45f, 3.5f), CrownGem(30f, 26f, 2.5f), CrownGem(70f, 26f, 2.5f))
        ),
        CrownShape(
            "Spiked",
            listOf(
                floatArrayOf(10f, 68f, 2f, 22f, 18f, 42f, 24f, 8f, 36f, 40f, 50f, 0f, 64f, 40f, 76f, 8f, 82f, 42f, 98f, 22f, 90f, 68f)
            ),
            listOf(CrownGem(50f, 54f, 7f), CrownGem(26f, 57f, 3.5f), CrownGem(74f, 57f, 3.5f))
        ),
        CrownShape(
            "Laurel",
            listOf(
                floatArrayOf(48f, 62f, 34f, 68f, 22f, 58f, 38f, 54f),
                floatArrayOf(30f, 60f, 13f, 58f, 8f, 43f, 23f, 47f),
                floatArrayOf(17f, 48f, 3f, 38f, 6f, 21f, 17f, 33f),
                floatArrayOf(13f, 30f, 8f, 15f, 19f, 2f, 21f, 19f),
                floatArrayOf(27f, 49f, 23f, 33f, 33f, 23f, 36f, 40f),
                floatArrayOf(52f, 62f, 66f, 68f, 78f, 58f, 62f, 54f),
                floatArrayOf(70f, 60f, 87f, 58f, 92f, 43f, 77f, 47f),
                floatArrayOf(83f, 48f, 97f, 38f, 94f, 21f, 83f, 33f),
                floatArrayOf(87f, 30f, 92f, 15f, 81f, 2f, 79f, 19f),
                floatArrayOf(73f, 49f, 77f, 33f, 67f, 23f, 64f, 40f)
            ),
            listOf(CrownGem(50f, 59f, 7f))
        ),
        CrownShape(
            "Flame",
            listOf(
                floatArrayOf(12f, 68f, 3f, 36f, 15f, 46f, 13f, 16f, 28f, 40f, 32f, 5f, 43f, 32f, 50f, 0f, 60f, 28f, 71f, 6f, 73f, 40f, 89f, 16f, 85f, 46f, 97f, 34f, 88f, 68f)
            ),
            listOf(CrownGem(50f, 53f, 7f), CrownGem(28f, 58f, 3f), CrownGem(72f, 58f, 3f))
        ),
        CrownShape(
            "Star",
            listOf(
                floatArrayOf(19f, 54f, 26f, 28f, 33f, 54f),
                floatArrayOf(42f, 54f, 50f, 22f, 58f, 54f),
                floatArrayOf(67f, 54f, 74f, 28f, 81f, 54f),
                floatArrayOf(26f, 13f, 29f, 21f, 37f, 21f, 31f, 27f, 33f, 35f, 26f, 30f, 19f, 35f, 21f, 27f, 15f, 21f, 23f, 21f),
                floatArrayOf(50f, 0f, 54f, 11f, 66f, 12f, 57f, 19f, 60f, 31f, 50f, 25f, 40f, 31f, 43f, 19f, 34f, 12f, 46f, 11f),
                floatArrayOf(74f, 13f, 77f, 21f, 85f, 21f, 79f, 27f, 81f, 35f, 74f, 30f, 67f, 35f, 69f, 27f, 63f, 21f, 71f, 21f),
                floatArrayOf(10f, 52f, 90f, 52f, 88f, 66f, 12f, 66f)
            ),
            listOf(CrownGem(32f, 60f, 3.5f), CrownGem(50f, 60f, 4.5f), CrownGem(68f, 60f, 3.5f), CrownGem(50f, 18f, 3.5f))
        ),
        CrownShape(
            "Horned",
            listOf(
                floatArrayOf(30f, 60f, 8f, 46f, 2f, 24f, 10f, 2f, 13f, 24f, 22f, 37f, 40f, 48f),
                floatArrayOf(70f, 60f, 92f, 46f, 98f, 24f, 90f, 2f, 87f, 24f, 78f, 37f, 60f, 48f),
                floatArrayOf(22f, 50f, 50f, 42f, 78f, 50f, 74f, 68f, 50f, 61f, 26f, 68f),
                floatArrayOf(50f, 22f, 62f, 44f, 50f, 58f, 38f, 44f)
            ),
            listOf(CrownGem(50f, 42f, 6.5f), CrownGem(32f, 56f, 3f), CrownGem(68f, 56f, 3f))
        )
    )

    private class Colours(val name: String, val light: Long, val dark: Long, val gem: Long)

    private val colours = listOf(
        Colours("Golden", 0xFFFFF3B0, 0xFFC8900C, 0xFFE5173F),
        Colours("Silver", 0xFFFFFFFF, 0xFF8C98AA, 0xFF1E7BFF),
        Colours("Ruby", 0xFFFF8FA3, 0xFF9E0B27, 0xFFFFD76A),
        Colours("Emerald", 0xFFA8FFCB, 0xFF08743C, 0xFFFFFFFF),
        Colours("Obsidian", 0xFF77778C, 0xFF08080E, 0xFFC45CFF)
    )

    val shop: List<CrownStyle> = shapes.flatMapIndexed { shapeIndex, shape ->
        colours.mapIndexed { colourIndex, colour ->
            val number = shapeIndex * colours.size + colourIndex + 1
            CrownStyle(
                id = "cr_%02d".format(java.util.Locale.US, number),
                name = "${colour.name} ${shape.name}",
                shape = shape,
                light = colour.light,
                dark = colour.dark,
                gem = colour.gem
            )
        }
    }

    fun of(id: String): CrownStyle? = shop.firstOrNull { it.id == id }
}
