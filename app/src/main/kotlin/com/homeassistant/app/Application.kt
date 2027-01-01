package com.homeassistant.app

import com.homeassistant.app.http.ROUTE_CONTEXT_TOOLS
import com.homeassistant.app.http.configureRoutes
import com.homeassistant.app.services.ApplicationModules
import com.homeassistant.app.services.MemoryMethod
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
import java.time.Duration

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

    val httpApiKeys = config.propertyOrNull("homeassistant.httpMemberApiKeysJson")
        ?.getString()
        ?.takeIf(String::isNotBlank)
        ?.let(HttpApiKeyConfig::fromJson)
        .orEmpty()
    val modules = ApplicationModules(
        dbPath = dbPath,
        memoryMethod = MemoryMethod.named(config.property("homeassistant.memoryMethod").getString()),
        embeddingModel = config.property("homeassistant.embeddingModel").getString(),
        contextToolUrl = contextToolUrl(config),
        agentTimeout = Duration.ofSeconds(config.property("homeassistant.agentTimeoutSeconds").getString().toLong()),
        webPushSubject = config.property("homeassistant.webPushSubject").getString(),
    )
    try {
        modules.runtimes.start()
        configureRoutes(
            sourceImport = modules.sourceImport.sourceImport,
            knowledgeProposals = modules.sourceImport.knowledgeProposals,
            householdMemberships = modules.identity.households,
            httpApiKeys = httpApiKeys,
            authentication = modules.identity.authentication,
            chat = modules.chat.chat,
            importFinanceTransactions = modules.finance.importTransactions,
            findMonthlySpending = modules.finance.findMonthlySpending,
            findMonthlyRoutingFlow = modules.finance.findMonthlyRoutingFlow,
            paymentMethodSettings = modules.finance.paymentMethodSettings,
            routingAccounts = modules.finance.routingAccounts,
            households = modules.identity.households,
            importBacklog = modules.sourceImport.importBacklog,
            contextAccess = modules.chat.contextAccess,
            searchMemory = modules.memory.searchMemory,
            findTransactions = modules.finance.findTransactions,
            todos = modules.todo.todos,
            nudgeTodo = modules.todo.nudgeTodo,
            calendarEvents = modules.calendar.events,
            notificationCenter = modules.notification.center,
            pushSubscriptions = modules.notification.pushSubscriptions,
            watchLiveUpdates = modules.liveUpdates,
            readiness = { modules.runtimes.isReady },
        )
    } catch (failure: Exception) {
        modules.runtimes.close()
        throw failure
    }
    monitor.subscribe(ApplicationStopped) { modules.runtimes.close() }
}

/** Where an agent running on this machine reaches the context tools of this server. */
private fun contextToolUrl(config: ApplicationConfig): String {
    val host = config.property("ktor.deployment.host").getString()
    val port = config.property("ktor.deployment.port").getString()
    return "http://$host:$port$ROUTE_CONTEXT_TOOLS"
}

/** The settings of this server, each of which an environment variable of the same meaning may override. */
internal const val CONFIG_FILE = "application.yaml"
