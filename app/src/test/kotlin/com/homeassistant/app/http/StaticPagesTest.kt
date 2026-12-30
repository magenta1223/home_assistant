package com.homeassistant.app.http

import com.homeassistant.app.serveAppRoutes
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StaticPagesTest {
    @Test
    fun `every page is served by the web app document`() = testApplication {
        application { serveAppRoutes() }

        val pages = listOf(
            "/login",
            "/conversation",
            "/finance",
            "/schedule",
            "/schedule/calendar",
            "/schedule/todos",
            "/todo",
            "/family",
            "/knowledge",
            "/admin",
        )
        for (path in pages) {
            val page = client.get(path)
            assertEquals(HttpStatusCode.OK, page.status, path)
            assertTrue(page.contentType()!!.match(ContentType.Text.Html), path)
            assertTrue(page.bodyAsText().contains("<div id=\"app\"></div>"), path)
            assertEquals("no-cache", page.headers[HttpHeaders.CacheControl], path)
            for (bundle in BUNDLE.findAll(page.bodyAsText())) {
                assertContains(client.get(bundle.value).headers[HttpHeaders.CacheControl].orEmpty(), "immutable")
            }
        }
        assertEquals(HttpStatusCode.OK, client.get("/manifest.json").status)
        assertEquals(HttpStatusCode.OK, client.get("/sw.js").status)
    }

    @Test
    fun `classpath files outside the static folder are not served`() = testApplication {
        application { serveAppRoutes() }

        for (path in listOf(
            "/com/homeassistant/adapter/inbound/http/AppRoutesKt.class",
            "/assets/%2E%2E/%2E%2E/com/homeassistant/adapter/inbound/http/AppRoutesKt.class",
        )) {
            assertFalse(client.get(path).status.isSuccess(), path)
        }
    }

    @Test
    fun `episode answers are not exposed over HTTP`() = testApplication {
        application { serveAppRoutes() }

        assertEquals(HttpStatusCode.NotFound, client.post("/api/episodes/answer").status)
    }

    @Test
    fun `the bare address leads to the conversation page`() = testApplication {
        application { serveAppRoutes() }
        val client = createClient { followRedirects = false }

        val response = client.get("/")

        assertEquals(HttpStatusCode.Found, response.status)
        assertEquals("/conversation", response.headers[HttpHeaders.Location])
    }
}

private val BUNDLE = Regex("/app/[^\"]+")
