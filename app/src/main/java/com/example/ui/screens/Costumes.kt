package com.example.ui.screens

import com.example.data.remote.AvatarItem
import com.rabbta.chatapp.v1.R

/** A costume that comes with the app: 20 for boys ("costume_m01"...) and 20 for girls ("costume_f01"...). */
class Costume(val id: String, val name: String, val boy: Boolean, val drawable: Int)

object Costumes {
    /** Every built-in costume costs this much for this many days, like the other avatars. */
    const val PRICE = 1L
    const val DAYS = 15L

    val all: List<Costume> = listOf(
        Costume("costume_m01", "Royal Suit", true, R.drawable.costume_m01),
        Costume("costume_m02", "Street Hoodie", true, R.drawable.costume_m02),
        Costume("costume_m03", "Cool Jacket", true, R.drawable.costume_m03),
        Costume("costume_m04", "Sports Star", true, R.drawable.costume_m04),
        Costume("costume_m05", "Desi Kurta", true, R.drawable.costume_m05),
        Costume("costume_m06", "Black Tee", true, R.drawable.costume_m06),
        Costume("costume_m07", "Gold Crown King", true, R.drawable.costume_m07),
        Costume("costume_m08", "Cap Boy", true, R.drawable.costume_m08),
        Costume("costume_m09", "White Kurta", true, R.drawable.costume_m09),
        Costume("costume_m10", "Biker", true, R.drawable.costume_m10),
        Costume("costume_m11", "Blue Blazer", true, R.drawable.costume_m11),
        Costume("costume_m12", "Green Hoodie", true, R.drawable.costume_m12),
        Costume("costume_m13", "Long Hair Rocker", true, R.drawable.costume_m13),
        Costume("costume_m14", "Afro Style", true, R.drawable.costume_m14),
        Costume("costume_m15", "Mohawk Punk", true, R.drawable.costume_m15),
        Costume("costume_m16", "Man Bun", true, R.drawable.costume_m16),
        Costume("costume_m17", "Turban King", true, R.drawable.costume_m17),
        Costume("costume_m18", "Red Jersey", true, R.drawable.costume_m18),
        Costume("costume_m19", "Sky Tee", true, R.drawable.costume_m19),
        Costume("costume_m20", "Night Suit", true, R.drawable.costume_m20),
        Costume("costume_f01", "Pink Princess", false, R.drawable.costume_f01),
        Costume("costume_f02", "Summer Dress", false, R.drawable.costume_f02),
        Costume("costume_f03", "Denim Girl", false, R.drawable.costume_f03),
        Costume("costume_f04", "Red Gown", false, R.drawable.costume_f04),
        Costume("costume_f05", "Desi Kurti", false, R.drawable.costume_f05),
        Costume("costume_f06", "Cute Buns", false, R.drawable.costume_f06),
        Costume("costume_f07", "Blue Hijab", false, R.drawable.costume_f07),
        Costume("costume_f08", "Cat Headphones", false, R.drawable.costume_f08),
        Costume("costume_f09", "Golden Gown", false, R.drawable.costume_f09),
        Costume("costume_f10", "White Dress", false, R.drawable.costume_f10),
        Costume("costume_f11", "Lilac Hijab", false, R.drawable.costume_f11),
        Costume("costume_f12", "School Girl", false, R.drawable.costume_f12),
        Costume("costume_f13", "Rock Girl", false, R.drawable.costume_f13),
        Costume("costume_f14", "Green Shalwar", false, R.drawable.costume_f14),
        Costume("costume_f15", "Sky Dress", false, R.drawable.costume_f15),
        Costume("costume_f16", "Sports Girl", false, R.drawable.costume_f16),
        Costume("costume_f17", "Black Evening", false, R.drawable.costume_f17),
        Costume("costume_f18", "Orange Hoodie", false, R.drawable.costume_f18),
        Costume("costume_f19", "Rose Kurti", false, R.drawable.costume_f19),
        Costume("costume_f20", "Queen", false, R.drawable.costume_f20)
    )

    private val byId = all.associateBy { it.id }

    fun of(id: String): Costume? = byId[id]

    fun isCostume(id: String): Boolean = id in byId

    /** The shop entries of these costumes. */
    val shopItems: List<AvatarItem> = all.map { AvatarItem(it.id, (if (it.boy) "Boy: " else "Girl: ") + it.name, PRICE, DAYS, true, null) }
}
