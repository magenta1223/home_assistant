package com.homeassistant.platform.liveupdate.adapter.inbound.http

import com.homeassistant.platform.liveupdate.api.domain.LiveUpdateTopic
import com.homeassistant.platform.liveupdate.port.inbound.WatchLiveUpdates
import com.homeassistant.platform.web.HTTP_AUTHENTICATION_NAMES
import com.homeassistant.platform.web.HttpApiKeyConfig
import com.homeassistant.platform.web.configureHttpAuthentication
import com.homeassistant.sharedkernel.UserId
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.application.install
import io.ktor.server.auth.authenticate
import io.ktor.server.routing.routing
import io.ktor.server.sse.SSE
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlinx.coroutines.channels.Channel
import kotlin.test.Test
import kotlin.test.assertEquals

class LiveUpdateRoutesTest {
    @Test
    fun `an open page is told it is connected and then of each change`() = testApplication {
        serveRoutes { viewer -> updatesOf(viewer) }

        val response = client.get(ROUTE_LIVE_UPDATES) { bearerAuth(API_TOKEN) }

        assertEquals(ContentType.Text.EventStream, response.contentType()?.withoutParameters())
        assertEquals(
            listOf("event: connected", "data: connected", "data: todos-of-seungmin"),
            response.bodyAsText().lines().filterNot { it.isEmpty() || it.startsWith(COMMENT) },
        )
    }

    @Test
    fun `a caller who is not logged in hears of no change`() = testApplication {
        serveRoutes { error("nobody may watch") }

        assertEquals(HttpStatusCode.Unauthorized, client.get(ROUTE_LIVE_UPDATES).status)
    }

    /** One change, named after [viewer], and then the end of the stream. */
    private fun updatesOf(viewer: UserId) =
        Channel<LiveUpdateTopic>(capacity = 1).apply {
            trySend(LiveUpdateTopic("todos-of-${viewer.value}"))
            close()
        }

    private fun ApplicationTestBuilder.serveRoutes(watchLiveUpdates: WatchLiveUpdates) {
        application {
            install(SSE)
            configureHttpAuthentication(mapOf(HttpApiKeyConfig.hash(API_TOKEN) to UserId("seungmin"))) { null }
            routing { authenticate(*HTTP_AUTHENTICATION_NAMES) { liveUpdateRoutes(watchLiveUpdates) } }
        }
    }

    private companion object {
        /** Starts a line a browser ignores, such as a heartbeat. */
        const val COMMENT = ":"
        const val API_TOKEN = "test-token"
    }
}
