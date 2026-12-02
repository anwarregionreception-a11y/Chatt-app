package com.example.domain

/** How an animated gift moves. */
enum class GiftMotion { BEAT, FLOAT, SWING, BOUNCE, WIGGLE, FLUTTER, FLY }

/**
 * A gift drawn for this app (tools/gift_art.py). The picture is inside the app, so the shop
 * record needs none. [glow] is the colour of the light behind it, as 0xAARRGGBB.
 */
data class LiveGift(
    val id: String,
    val name: String,
    val motion: GiftMotion,
    val glow: Long,
    /** A diamond that turns round and round (its pictures are in the app); this is its colour as 0xAARRGGBB. */
    val gem: Long? = null
)

object LiveGifts {
    val all: List<LiveGift> = listOf(
        LiveGift("live_midnight_rose", "Midnight Rose", GiftMotion.SWING, 0xFF6C6BFF),
        LiveGift("live_sunrise_tulips", "Sunrise Tulips", GiftMotion.SWING, 0xFFFF8A3D),
        LiveGift("live_sky_hearts", "Sky Hearts", GiftMotion.FLOAT, 0xFFFF5C8A),
        LiveGift("live_sealed_wish", "Sealed Wish", GiftMotion.FLOAT, 0xFFFFC46B),
        LiveGift("live_cuddle_buddy", "Cuddle Buddy", GiftMotion.BEAT, 0xFFE0914F),
        LiveGift("live_cherry_swirl", "Cherry Swirl", GiftMotion.BOUNCE, 0xFFFF6FB0),
        LiveGift("live_party_tower", "Party Tower", GiftMotion.BEAT, 0xFFB07CFF),
        LiveGift("live_cozy_cocoa", "Cozy Cocoa", GiftMotion.FLOAT, 0xFF2FD3C0),
        LiveGift("live_choco_treats", "Choco Treats", GiftMotion.WIGGLE, 0xFFE0467F),
        LiveGift("live_mango_pop", "Mango Pop", GiftMotion.SWING, 0xFFFFA726),
        LiveGift("live_sapphire_tiara", "Sapphire Tiara", GiftMotion.FLOAT, 0xFF5A8CFF),
        LiveGift("live_frost_crystal", "Frost Crystal", GiftMotion.BEAT, 0xFF45D6FF),
        LiveGift("live_treasure_chest", "Treasure Chest", GiftMotion.BOUNCE, 0xFFFFB300),
        LiveGift("live_golden_cup", "Golden Cup", GiftMotion.BOUNCE, 0xFFFFD23F),
        LiveGift("live_wishing_star", "Wishing Star", GiftMotion.WIGGLE, 0xFFFFC21A),
        LiveGift("live_moonlight_nap", "Moonlight Nap", GiftMotion.SWING, 0xFFFFD66B),
        LiveGift("live_aurora_butterfly", "Aurora Butterfly", GiftMotion.FLUTTER, 0xFF8E5BFF),
        LiveGift("live_lucky_clover", "Lucky Clover", GiftMotion.WIGGLE, 0xFF4FD96A),
        LiveGift("live_wish_lamp", "Wish Lamp", GiftMotion.FLOAT, 0xFFC77BFF),
        LiveGift("live_glow_lantern", "Glow Lantern", GiftMotion.SWING, 0xFFFF5A36),
        LiveGift("live_dream_rocket", "Dream Rocket", GiftMotion.FLY, 0xFF4FA8FF),
        LiveGift("live_rainbow_smile", "Rainbow Smile", GiftMotion.FLOAT, 0xFF59C8FF),
        LiveGift("live_snow_globe", "Snow Globe", GiftMotion.BEAT, 0xFF8FD8FF),
        LiveGift("live_surprise_box", "Surprise Box", GiftMotion.BOUNCE, 0xFFA65BFF),
        LiveGift("live_diamond_blue", "Blue Diamond", GiftMotion.FLOAT, 0xFF3A74FF, 0xFF2F6BFF),
        LiveGift("live_diamond_red", "Red Diamond", GiftMotion.FLOAT, 0xFFFF4560, 0xFFE0243C),
        LiveGift("live_diamond_green", "Green Diamond", GiftMotion.FLOAT, 0xFF3DDC84, 0xFF1FBF5B),
        LiveGift("live_diamond_purple", "Purple Diamond", GiftMotion.FLOAT, 0xFFA45CFF, 0xFF9448FF),
        LiveGift("live_diamond_pink", "Pink Diamond", GiftMotion.FLOAT, 0xFFFF6FB5, 0xFFFF5FA8),
        LiveGift("live_diamond_orange", "Orange Diamond", GiftMotion.FLOAT, 0xFFFF9A3D, 0xFFFF8A1F),
        LiveGift("live_diamond_yellow", "Yellow Diamond", GiftMotion.FLOAT, 0xFFFFDB4D, 0xFFFFD21F),
        LiveGift("live_diamond_cyan", "Cyan Diamond", GiftMotion.FLOAT, 0xFF4DDFF5, 0xFF22D3EE),
        LiveGift("live_diamond_clear", "Clear Diamond", GiftMotion.FLOAT, 0xFFDDF1FF, 0xFFE8F6FF)
    )

    private val byId = all.associateBy { it.id }

    fun of(itemId: String): LiveGift? = byId[itemId]
}
