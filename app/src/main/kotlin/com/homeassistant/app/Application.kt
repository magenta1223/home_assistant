package com.homeassistant.app

import com.homeassistant.app.http.ROUTE_CONTEXT_TOOLS
import com.homeassistant.app.http.configureRoutes
import com.homeassistant.app.services.ApplicationServicesFactory
import com.homeassistant.platform.runtime.serialization.JsonSerializer
import com.homeassistant.platform.web.HttpApiKeyConfig
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationStopped
import io.ktor.server.application.install
import io.ktor.server.config.ApplicationConfig
import io.ktor.server.engine.applicationEnvironment
import io.ktor.server.engine.connector
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.calllogging.CallLogging
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import org.slf4j.LoggerFactory
import org.slf4j.event.Level
import java.io.PrintStream

private val log = LoggerFactory.getLogger("Application")

/** Starts the server on the host and port of [CONFIG_FILE], with the rest of that file as the application's config. */
fun main() {
    System.setOut(PrintStream(System.out, true, Charsets.UTF_8))
    System.setErr(PrintStream(System.err, true, Charsets.UTF_8))
    val config = ApplicationConfig(CONFIG_FILE)
    embeddedServer(
        Netty,
        environment = applicationEnvironment { this.config = config },
        configure = {
            connector {
                host = config.property("ktor.deployment.host").getString()
                port = config.property("ktor.deployment.port").getString().toInt()
            }
        },
        module = Application::module,
    ).start(wait = true)
}

fun Application.module() {
    install(ContentNegotiation) {
        json(JsonSerializer.json)
    }

    install(CallLogging) {
        level = Level.INFO
    }

    val config = environment.config
    val dbPath = config.property("homeassistant.dbPath").getString()
    log.info("Database: $dbPath")

    val httpApiKeys = HttpApiKeyConfig.fromEnv()
    val services = ApplicationServicesFactory.create(
        dbPath = dbPath,
        contextToolUrl = contextToolUrl(config),
        webPushSubject = config.property("homeassistant.webPushSubject").getString(),
    )
    try {
        services.start()
        configureRoutes(
            sourceImport = services.sourceImport,
            householdMemberships = services.householdMemberships,
            httpApiKeys = httpApiKeys,
            authentication = services.authentication,
            chat = services.chat,
            importFinanceTransactions = services.importFinanceTransactions,
            findMonthlySpending = services.findMonthlySpending,
            findMonthlyRoutingFlow = services.findMonthlyRoutingFlow,
            paymentMethodSettings = services.paymentMethodSettings,
            routingAccounts = services.routingAccounts,
            households = services.households,
            importBacklog = services.importBacklog,
            contextAccess = services.contextAccess,
            searchMemory = services.searchMemory,
            findTransactions = services.findTransactions,
            todos = services.todos,
            pushSubscriptions = services.pushSubscriptions,
            readiness = { services.isReady },
        )
    } catch (failure: Exception) {
        services.close()
        throw failure
    }
    monitor.subscribe(ApplicationStopped) { services.close() }
}

/** Where an agent running on this machine reaches the context tools of this server. */
private fun contextToolUrl(config: ApplicationConfig): String {
    val host = config.property("ktor.deployment.host").getString()
    val port = config.property("ktor.deployment.port").getString()
    return "http://$host:$port$ROUTE_CONTEXT_TOOLS"
}

private const val CONFIG_FILE = "application.yaml"
