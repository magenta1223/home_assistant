package com.homeassistant.platform.liveupdate.usecase

import com.homeassistant.platform.liveupdate.api.domain.LiveUpdateTopic
import com.homeassistant.sharedkernel.UserId
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.channels.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

class LiveUpdateServiceTest {
    private val service = LiveUpdateService()

    @Test
    fun `every open page of a viewer is told, and no one else's`() {
        val phone = service.watch(SEUNGMIN)
        val laptop = service.watch(SEUNGMIN)
        val other = service.watch(GUEST)

        service.publish(TODOS, setOf(SEUNGMIN, DONGHOON))

        assertEquals(TODOS, phone.tryReceive().getOrNull())
        assertEquals(TODOS, laptop.tryReceive().getOrNull())
        assertTrue(other.tryReceive().isFailure)
    }

    @Test
    fun `a page that fell too far behind is closed so that it reads everything again`() {
        val stuck = service.watch(SEUNGMIN)

        repeat(MORE_THAN_WAIT) { service.publish(TODOS, setOf(SEUNGMIN)) }

        assertTrue(stuck.receivedUntilClosed().size < MORE_THAN_WAIT)
    }

    @Test
    fun `a page that watches again after falling too far behind is told again`() {
        service.watch(SEUNGMIN)
        repeat(MORE_THAN_WAIT) { service.publish(TODOS, setOf(SEUNGMIN)) }
        val reopened = service.watch(SEUNGMIN)

        service.publish(TODOS, setOf(SEUNGMIN))

        assertEquals(TODOS, reopened.tryReceive().getOrNull())
    }

    /** What the page reads before the channel closes, which fails when it stays open. */
    private fun ReceiveChannel<LiveUpdateTopic>.receivedUntilClosed(): List<LiveUpdateTopic> =
        runBlocking { withTimeout(1.seconds) { toList() } }

    private companion object {
        val TODOS = LiveUpdateTopic("todos")
        val SEUNGMIN = UserId("seungmin")
        val DONGHOON = UserId("donghoon")
        val GUEST = UserId("guest")
        const val MORE_THAN_WAIT = 1_000
    }
}
