package com.homeassistant.feature.finance.collaborator

import com.homeassistant.feature.finance.port.outbound.HouseholdMembers
import com.homeassistant.platform.liveupdate.api.domain.LiveUpdateTopic
import com.homeassistant.platform.liveupdate.api.port.inbound.PublishLiveUpdate
import com.homeassistant.sharedkernel.RegisteredUser
import com.homeassistant.sharedkernel.UserId

/** Tells open pages through [publishLiveUpdate] when spending they may show changed. */
class SpendingUpdates(
    private val household: HouseholdMembers,
    private val publishLiveUpdate: PublishLiveUpdate,
) {
    /**
     * Makes [change] to the spending of [owners], then tells the open pages of the owners and of their households. Who
     * they are is looked up first, so a failing lookup refuses the change instead of failing one already saved.
     */
    fun <T> publishAfter(owners: Set<UserId>, change: () -> T): T {
        val viewers = owners + owners.flatMap(household::findMembersOf).map(RegisteredUser::userId)
        return change().also { publishLiveUpdate.publish(SPENDING, viewers) }
    }

    private companion object {
        val SPENDING = LiveUpdateTopic("spending")
    }
}
