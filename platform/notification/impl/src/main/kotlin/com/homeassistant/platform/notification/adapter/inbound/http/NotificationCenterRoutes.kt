package com.homeassistant.platform.notification.adapter.inbound.http

import com.homeassistant.platform.notification.api.domain.ReceivedNotification
import com.homeassistant.platform.notification.port.inbound.NotificationCenter
import com.homeassistant.platform.notification.port.inbound.NotificationPage
import com.homeassistant.platform.web.authenticatedUserId
import io.ktor.http.HttpStatusCode
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.util.getOrFail
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

internal const val ROUTE_NOTIFICATIONS = "/api/notifications"
internal const val ROUTE_NOTIFICATIONS_SEEN = "/api/notifications/seen"
internal const val ROUTE_NOTIFICATIONS_READ_BY_PATH = "/api/notifications/read-by-path"
internal const val ROUTE_NOTIFICATIONS_READ_ALL = "/api/notifications/read-all"

/**
 * 로그인한 사용자의 알림을 돌려주고 seen·read로 표시한다. 쿼리 파라미터 `before`에 id를 주면 그보다 오래된 알림을
 * 돌려준다.
 */
fun Route.notificationCenterRoutes(center: NotificationCenter) {
    get(ROUTE_NOTIFICATIONS) {
        val userId = call.authenticatedUserId()
        val query = call.request.queryParameters
        val before = if ("before" in query) query.getOrFail<Long>("before") else null
        val page = withContext(Dispatchers.IO) { center.findRecent(userId, before) }
        call.respond(HttpStatusCode.OK, page.toResponse())
    }
    post(ROUTE_NOTIFICATIONS_SEEN) {
        val userId = call.authenticatedUserId()
        val upTo = call.receive<ListedNotificationsMessage>().upTo
        withContext(Dispatchers.IO) { center.markSeen(userId, upTo) }
        call.respond(HttpStatusCode.NoContent)
    }
    post(ROUTE_NOTIFICATIONS_READ_BY_PATH) {
        val userId = call.authenticatedUserId()
        val path = call.receive<OpenedPathMessage>().path
        withContext(Dispatchers.IO) { center.markReadByPath(userId, path) }
        call.respond(HttpStatusCode.NoContent)
    }
    post(ROUTE_NOTIFICATIONS_READ_ALL) {
        val userId = call.authenticatedUserId()
        val upTo = call.receive<ListedNotificationsMessage>().upTo
        withContext(Dispatchers.IO) { center.markAllRead(userId, upTo) }
        call.respond(HttpStatusCode.NoContent)
    }
}

private fun NotificationPage.toResponse() = NotificationPageResponse(notifications.map { it.toResponse() }, unseenCount)

private fun ReceivedNotification.toResponse() = NotificationResponse(
    id = id,
    title = notification.title,
    body = notification.body,
    path = notification.path,
    receivedAt = receivedAt.toString(),
    read = read,
)

@Serializable
private data class NotificationPageResponse(val notifications: List<NotificationResponse>, val unseenCount: Long)

@Serializable
private data class NotificationResponse(
    val id: Long,
    val title: String,
    val body: String,
    val path: String,
    val receivedAt: String,
    val read: Boolean,
)

/** 화면이 보여 준 가장 최신 알림의 id로, 여기까지를 seen이나 read로 표시한다. */
@Serializable
private data class ListedNotificationsMessage(val upTo: Long)

@Serializable
private data class OpenedPathMessage(val path: String)
