package com.homeassistant.app.http

import com.homeassistant.app.serveAppRoutes
import io.ktor.client.request.get
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.testApplication
import kotlin.test.*

class RetiredEpisodeTreeRoutesTest {
    @Test
    fun `tree routes are retired but the remaining pages stay available`() = testApplication {
        application { serveAppRoutes() }
        assertEquals(HttpStatusCode.NotFound, client.get("/episodes").status)
        assertEquals(HttpStatusCode.NotFound, client.get("/api/episode/tree").status)
        for (path in listOf("/knowledge", "/conversation")) {
            assertEquals(HttpStatusCode.OK, client.get(path).status)
        }
    }
}
