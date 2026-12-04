package com.example.domain

/** What each authority level gives, in words. The numbers come from [AuthorityEngine]. */
object AuthorityBenefits {

    fun of(level: Int): List<String> {
        if (level < 1) {
            return listOf("No benefits yet. Level 1 starts at ${AuthorityEngine.minimumFor(1)} authority.")
        }
        val benefits = mutableListOf("Chat in public groups.")
        if (AuthorityEngine.canBeSupervisor(level)) {
            benefits += "Can be appointed Group Supervisor."
        }
        val kick = AuthorityEngine.kickDurationMinutes(level)
        if (kick > 0) {
            benefits += "Kick an abusive user out of a group for ${words(kick)}. " +
                "You must be in the same group."
            benefits += "The kicked user can send a complaint with the last 10 chat messages to the " +
                "group owner, who can kick you from that group for 24 hours or ignore it."
            benefits += "After a kick, your next kick is available after " +
                "${words(AuthorityEngine.kickCooldownMinutes(level))}."
        }
        val protected = AuthorityEngine.unfairKickImmunityCount(level)
        if (protected > 0) {
            val first = if (protected == 1) "Your 1st unfair kick" else "Your first $protected unfair kicks"
            benefits += "$first in a group cannot be punished by its owner. " +
                "Punishment applies from the ${ordinal(protected + 1)} one."
        }
        if (AuthorityEngine.canEnterPrivateGroup(level)) {
            benefits += "Can enter private groups."
        }
        val mute = AuthorityEngine.ownerChatBanHours(level)
        if (mute > 0) {
            benefits += "Mute the group owner in their group's chat for $mute hours, once every " +
                "${AuthorityEngine.ownerChatBanCooldownHours(level)} hours. You must be in the same " +
                "group. The owner can still chat in other groups and in direct messages."
        }
        if (AuthorityEngine.onlyOwnerCanBlacklist(level)) {
            benefits += "Only a group owner can blacklist you; supervisors cannot."
        }
        if (level >= AuthorityEngine.PASS_LEVEL) {
            benefits += "If blacklisted, pay ${AuthorityEngine.PASS_PRICE} coins to enter that group " +
                "for 1 hour. Kick and mute do not work for you there."
        }
        if (level >= AuthorityEngine.PASS_LEVEL) {
            benefits += "Hide gifts from your Info: open your Gifts, tap See all, then Hide from Info."
        }
        return benefits
    }

    private fun words(minutes: Int): String {
        val hours = minutes / 60
        val rest = minutes % 60
        val parts = mutableListOf<String>()
        if (hours > 0) parts += if (hours == 1) "1 hour" else "$hours hours"
        if (rest > 0) parts += if (rest == 1) "1 minute" else "$rest minutes"
        return parts.joinToString(" ")
    }

    private fun ordinal(number: Int): String = when (number) {
        1 -> "1st"
        2 -> "2nd"
        3 -> "3rd"
        else -> "${number}th"
    }
}
