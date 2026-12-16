package com.homeassistant.app.http

import io.ktor.http.HttpStatusCode
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get

internal const val ROUTE_HEALTH = "/health"

internal fun Route.healthRoutes(readiness: () -> Boolean) {
    get(ROUTE_HEALTH) {
        if (readiness()) {
            call.respond(HttpStatusCode.OK, mapOf("status" to "ok"))
        } else {
            call.respond(HttpStatusCode.ServiceUnavailable, mapOf("status" to "unavailable"))
        }
    }
}
