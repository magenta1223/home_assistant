package com.homeassistant.platform.liveupdate.adapter.inbound.http

import com.homeassistant.platform.liveupdate.port.inbound.WatchLiveUpdates
import com.homeassistant.platform.web.authenticatedUserId
import io.ktor.server.routing.Route
import io.ktor.server.sse.heartbeat
import io.ktor.server.sse.sse
import io.ktor.sse.ServerSentEvent
import kotlinx.coroutines.channels.consume
import kotlin.time.Duration.Companion.seconds

internal const val ROUTE_LIVE_UPDATES = "/api/live-updates"

/** Sent first, once no later update can be missed, so a page knows when to read what it shows. */
internal const val CONNECTED_EVENT = "connected"

/** Often enough that Cloudflare, which drops a connection silent for about 100 seconds, keeps this one. */
private val HEARTBEAT_PERIOD = 25.seconds

/**
 * Streams to an open page of the authenticated user, as Server-Sent Events, the name of each topic that changed. The
 * application must have Ktor's SSE plugin installed.
 */
fun Route.liveUpdateRoutes(watchLiveUpdates: WatchLiveUpdates) {
    sse(ROUTE_LIVE_UPDATES) {
        heartbeat {
            period = HEARTBEAT_PERIOD
            event = ServerSentEvent(comments = "heartbeat")
        }
        watchLiveUpdates.watch(call.authenticatedUserId()).consume {
            send(data = CONNECTED_EVENT, event = CONNECTED_EVENT)
            for (topic in this) send(data = topic.name)
        }
    }
}
