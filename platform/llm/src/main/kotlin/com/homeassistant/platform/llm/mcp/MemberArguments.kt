package com.homeassistant.platform.llm.mcp

import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.RegisteredUser
import com.homeassistant.sharedkernel.UserId

/** The word an agent names the user it answers for with. */
const val ME = "me"

/** The word an agent names the whole household with. */
const val HOUSEHOLD = "household"

/** The members of a user's household, whom an agent answering for [owner] names by their display names. */
class NamedMembers(private val owner: UserId, private val members: List<RegisteredUser>) {
    /** The member named [name], which is [ME] for [owner]. */
    fun named(name: String): UserId =
        if (name == ME) {
            owner
        } else {
            requireNotNull(members.firstOrNull { it.displayName == name }) { "no household member is named $name" }
                .userId
        }

    /** The members named in [names], separated by commas. */
    fun allNamed(names: String): List<UserId> = names.split(',').map { named(it.trim()) }

    /** The access of what [HOUSEHOLD], or only the members named in [names], may see. */
    fun accessOf(names: String): AccessControl =
        if (names == HOUSEHOLD) AccessControl.HOUSEHOLD else AccessControl.restricted(allNamed(names))

    /** The name of [userId], or their id when they are no member any more. */
    fun nameOf(userId: UserId): String = members.firstOrNull { it.userId == userId }?.displayName ?: userId.value
}
