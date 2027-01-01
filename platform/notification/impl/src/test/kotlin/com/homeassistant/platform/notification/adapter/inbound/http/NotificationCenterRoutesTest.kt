package com.homeassistant.platform.notification.adapter.inbound.http

import com.homeassistant.platform.notification.api.domain.Notification
import com.homeassistant.platform.notification.api.domain.ReceivedNotification
import com.homeassistant.platform.notification.port.inbound.NotificationCenter
import com.homeassistant.platform.notification.port.inbound.NotificationPage
import com.homeassistant.platform.runtime.serialization.JsonSerializer
import com.homeassistant.platform.web.HTTP_AUTHENTICATION_NAMES
import com.homeassistant.platform.web.HttpApiKeyConfig
import com.homeassistant.platform.web.configureHttpAuthentication
import com.homeassistant.sharedkernel.UserId
import io.ktor.client.HttpClient
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.install
import io.ktor.server.auth.authenticate
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.Json
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals

class NotificationCenterRoutesTest {
    private val center = RecordingCenter()

    @Test
    fun `the caller's notifications are listed with how many are unseen`() = withCenter { client ->
        val response = client.get("/api/notifications") { bearerAuth(API_TOKEN) }

        assertEquals(
            Json.parseToJsonElement(
                """{"notifications":[{"id":7,"title":"할 일이 맡겨졌어요","body":"분리수거","path":"/todo?id=todo-1",""" +
                    """"receivedAt":"2027-01-01T00:00:00Z","read":false}],"unseenCount":1}""",
            ),
            Json.parseToJsonElement(response.bodyAsText()),
        )
        assertEquals(listOf("recent of operator before null"), center.calls)
    }

    @Test
    fun `older notifications are asked for by the last id listed`() = withCenter { client ->
        client.get("/api/notifications?before=7") { bearerAuth(API_TOKEN) }

        assertEquals(listOf("recent of operator before 7"), center.calls)
    }

    @Test
    fun `an id that is no number is refused`() = withCenter { client ->
        val response = client.get("/api/notifications?before=last") { bearerAuth(API_TOKEN) }

        assertEquals(HttpStatusCode.BadRequest, response.status)
    }

    @Test
    fun `the caller's notifications are taken as seen or read`() = withCenter { client ->
        val statuses = listOf(
            client.postJson("/api/notifications/seen", """{"upTo":7}"""),
            client.postJson("/api/notifications/read-by-path", """{"path":"/todo?id=todo-1"}"""),
            client.postJson("/api/notifications/read-all", """{"upTo":7}"""),
        )

        assertEquals(List(3) { HttpStatusCode.NoContent }, statuses)
        assertEquals(
            listOf("operator saw up to 7", "operator read /todo?id=todo-1", "operator read up to 7"),
            center.calls,
        )
    }

    private suspend fun HttpClient.postJson(route: String, body: String): HttpStatusCode = post(route) {
        bearerAuth(API_TOKEN)
        contentType(ContentType.Application.Json)
        setBody(body)
    }.status

    private fun withCenter(test: suspend (HttpClient) -> Unit) = testApplication {
        application {
            install(ContentNegotiation) { json(JsonSerializer.json) }
            configureHttpAuthentication(mapOf(HttpApiKeyConfig.hash(API_TOKEN) to UserId("operator"))) { null }
            routing { authenticate(*HTTP_AUTHENTICATION_NAMES) { notificationCenterRoutes(center) } }
        }
        test(client)
    }

    /** 아직 보지 않은 알림 하나를 가지고 있으며, 받은 요청을 기록한다. */
    private class RecordingCenter : NotificationCenter {
        val calls = mutableListOf<String>()

        override fun findRecent(recipient: UserId, before: Long?): NotificationPage {
            calls += "recent of ${recipient.value} before $before"
            val assigned = Notification(recipient, "할 일이 맡겨졌어요", "분리수거", "/todo?id=todo-1")
            return NotificationPage(
                listOf(ReceivedNotification(7, assigned, RECEIVED_AT, read = false)),
                unseenCount = 1,
            )
        }

        override fun markSeen(recipient: UserId, upTo: Long) {
            calls += "${recipient.value} saw up to $upTo"
        }

        override fun markReadByPath(recipient: UserId, path: String) {
            calls += "${recipient.value} read $path"
        }

        override fun markAllRead(recipient: UserId, upTo: Long) {
            calls += "${recipient.value} read up to $upTo"
        }
    }

    private companion object {
        const val API_TOKEN = "test-token"
        val RECEIVED_AT: Instant = Instant.parse("2027-01-01T00:00:00Z")
    }
}
