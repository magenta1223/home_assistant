package com.homeassistant.platform.notification.adapter.inbound.http

import com.homeassistant.platform.notification.api.domain.PushSubscription
import com.homeassistant.platform.notification.api.port.inbound.PushSubscriptions
import com.homeassistant.platform.web.authenticatedUserId
import io.ktor.http.HttpStatusCode
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

internal const val ROUTE_PUSH_KEY = "/api/push/key"
internal const val ROUTE_PUSH_SUBSCRIPTIONS = "/api/push/subscriptions"

/**
 * Gives browsers the key to subscribe to pushed notifications with, and keeps or forgets the subscription a browser of
 * the authenticated user sends as the Push API's `PushSubscription.toJSON()` gives it.
 */
fun Route.pushSubscriptionRoutes(pushSubscriptions: PushSubscriptions) {
    get(ROUTE_PUSH_KEY) {
        val key = withContext(Dispatchers.IO) { pushSubscriptions.applicationServerKey() }
        call.respond(HttpStatusCode.OK, PushKeyResponse(key))
    }
    post(ROUTE_PUSH_SUBSCRIPTIONS) {
        val userId = call.authenticatedUserId()
        val subscription = try {
            call.receive<BrowserSubscriptionMessage>().let {
                PushSubscription(userId, it.endpoint, it.keys.p256dh, it.keys.auth)
            }
        } catch (error: Exception) {
            call.respond(HttpStatusCode.BadRequest, mapOf("error" to (error.message ?: "invalid subscription")))
            return@post
        }
        withContext(Dispatchers.IO) { pushSubscriptions.subscribe(subscription) }
        call.respond(HttpStatusCode.Created)
    }
    delete(ROUTE_PUSH_SUBSCRIPTIONS) {
        val userId = call.authenticatedUserId()
        val endpoint = try {
            call.receive<BrowserUnsubscriptionMessage>().endpoint
        } catch (error: Exception) {
            call.respond(HttpStatusCode.BadRequest, mapOf("error" to (error.message ?: "invalid request")))
            return@delete
        }
        withContext(Dispatchers.IO) { pushSubscriptions.unsubscribe(userId, endpoint) }
        call.respond(HttpStatusCode.NoContent)
    }
}

@Serializable
private data class PushKeyResponse(val applicationServerKey: String)

@Serializable
private data class BrowserSubscriptionMessage(val endpoint: String, val keys: BrowserSubscriptionKeys)

@Serializable
private data class BrowserSubscriptionKeys(val p256dh: String, val auth: String)

@Serializable
private data class BrowserUnsubscriptionMessage(val endpoint: String)
