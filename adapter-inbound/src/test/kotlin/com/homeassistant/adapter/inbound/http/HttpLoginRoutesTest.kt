package com.homeassistant.adapter.inbound.http

import com.homeassistant.adapter.inbound.common.UnusedChat
import com.homeassistant.adapter.inbound.common.UnusedContextAccess
import com.homeassistant.adapter.inbound.common.UnusedFindTransactions
import com.homeassistant.adapter.inbound.common.UnusedSearchMemory
import com.homeassistant.adapter.inbound.common.FixedHouseholds
import com.homeassistant.adapter.inbound.common.UnusedAuthentication
import com.homeassistant.adapter.inbound.common.UnusedFinanceImport
import com.homeassistant.adapter.inbound.common.UnusedImportBacklog
import com.homeassistant.adapter.inbound.common.UnusedMonthlySpending
import com.homeassistant.adapter.inbound.common.UnusedPaymentMethodSettings
import com.homeassistant.application.port.inbound.household.HouseholdMembershipCheck
import com.homeassistant.application.port.inbound.identity.UserRegistry
import com.homeassistant.application.port.inbound.sourceimport.SourceImport
import com.homeassistant.application.port.inbound.sourceimport.SourceImportRequest
import com.homeassistant.feature.identity.port.outbound.PasswordHash
import com.homeassistant.feature.identity.port.outbound.PasswordHasher
import com.homeassistant.feature.identity.port.outbound.StoredCredential
import com.homeassistant.feature.identity.port.outbound.StoredSession
import com.homeassistant.feature.identity.port.outbound.UserNameConflict
import com.homeassistant.feature.identity.port.outbound.UserRegistration
import com.homeassistant.feature.identity.port.outbound.UserRepository
import com.homeassistant.feature.identity.port.outbound.UserSessionRepository
import com.homeassistant.feature.identity.usecase.UserAuthenticationService
import com.homeassistant.infrastructure.serialization.JsonSerializer
import com.homeassistant.configuration.AppConfig
import com.homeassistant.domain.identity.Password
import com.homeassistant.domain.identity.RegisteredUser
import com.homeassistant.domain.identity.UserId
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class HttpLoginRoutesTest {
    @Test
    fun `a user signs up and logs in with a secure session cookie`() = testApplication {
        application { configure() }

        assertEquals(HttpStatusCode.Created, postCredentials(HTTP_SIGNUP_ROUTE, "김동훈").status)

        val login = postCredentials(HTTP_LOGIN_ROUTE, "김동훈")

        assertEquals(HttpStatusCode.NoContent, login.status)
        val setCookie = login.headers[HttpHeaders.SetCookie].orEmpty()
        assertTrue(setCookie.startsWith("$HTTP_SESSION_COOKIE="))
        assertContains(setCookie, "Max-Age=7776000")
        assertContains(setCookie, "Path=/")
        assertContains(setCookie, "Secure")
        assertContains(setCookie, "HttpOnly")
        assertContains(setCookie, "SameSite=Strict")
    }

    @Test
    fun `everyone signs up directly but a name is used only once`() = testApplication {
        application { configure() }

        assertEquals(HttpStatusCode.Created, postCredentials(HTTP_SIGNUP_ROUTE, "김동훈").status)
        assertEquals(HttpStatusCode.Created, postCredentials(HTTP_SIGNUP_ROUTE, "홍승민").status)
        assertEquals(HttpStatusCode.Conflict, postCredentials(HTTP_SIGNUP_ROUTE, "홍승민").status)
        assertEquals(HttpStatusCode.NoContent, postCredentials(HTTP_LOGIN_ROUTE, "홍승민").status)
    }

    @Test
    fun `a short password is rejected at signup`() = testApplication {
        application { configure() }

        assertEquals(HttpStatusCode.BadRequest, postCredentials(HTTP_SIGNUP_ROUTE, "김동훈", password = "short").status)
    }

    @Test
    fun `a wrong password gets no cookie`() = testApplication {
        application { configure() }
        postCredentials(HTTP_SIGNUP_ROUTE, "김동훈")

        for (password in listOf("wrong-password", "short")) {
            val login = postCredentials(HTTP_LOGIN_ROUTE, "김동훈", password)

            assertEquals(HttpStatusCode.Unauthorized, login.status)
            assertEquals(null, login.headers[HttpHeaders.SetCookie])
        }
    }

    @Test
    fun `requests without a credential are unauthorized`() = testApplication {
        application { configure() }

        assertEquals(HttpStatusCode.Unauthorized, client.get(HTTP_SESSION_ROUTE).status)
        assertEquals(HttpStatusCode.Unauthorized, client.get(AppConfig.ROUTE_KNOWLEDGE_USERS).status)
    }

    @Test
    fun `the session cookie opens protected routes until logout`() = testApplication {
        application { configure() }
        postCredentials(HTTP_SIGNUP_ROUTE, "김동훈")
        val cookie = sessionCookie(postCredentials(HTTP_LOGIN_ROUTE, "김동훈"))

        assertEquals(HttpStatusCode.NoContent, client.get(HTTP_SESSION_ROUTE) { header(HttpHeaders.Cookie, cookie) }.status)
        assertEquals(HttpStatusCode.OK, client.get(AppConfig.ROUTE_KNOWLEDGE_USERS) { header(HttpHeaders.Cookie, cookie) }.status)

        val logout = client.post(HTTP_LOGOUT_ROUTE) { header(HttpHeaders.Cookie, cookie) }

        assertEquals(HttpStatusCode.NoContent, logout.status)
        assertContains(logout.headers[HttpHeaders.SetCookie].orEmpty(), "Max-Age=0")
        assertEquals(HttpStatusCode.Unauthorized, client.get(HTTP_SESSION_ROUTE) { header(HttpHeaders.Cookie, cookie) }.status)
    }

    @Test
    fun `machine clients keep using a bearer key and an unknown key is rejected`() = testApplication {
        application { configure() }

        assertEquals(HttpStatusCode.OK, client.get(AppConfig.ROUTE_KNOWLEDGE_USERS) { bearerAuth(API_KEY) }.status)
        assertEquals(HttpStatusCode.Unauthorized, client.get(AppConfig.ROUTE_KNOWLEDGE_USERS) { bearerAuth("unknown") }.status)
    }

    @Test
    fun `a bearer key of an unregistered user stops startup`() {
        assertFailsWith<IllegalArgumentException> {
            testApplication {
                application {
                    configureRoutes(
                        sourceImport = unusedSourceImport(),
                        httpApiKeys = mapOf(HttpApiKeyConfig.hash(API_KEY) to UserId("not-registered")),
                        householdMembership = EVERYONE_IN_A_HOUSEHOLD,
                        households = FixedHouseholds(),
                        users = object : UserRegistry {
                            override fun list() = emptyList<RegisteredUser>()
                        },
                        authentication = UnusedAuthentication,
                        importFinanceTransactions = UnusedFinanceImport,
                        findMonthlySpending = UnusedMonthlySpending,
                        paymentMethodSettings = UnusedPaymentMethodSettings,
                        importBacklog = UnusedImportBacklog,
                        chat = UnusedChat,
                        contextAccess = UnusedContextAccess,
                        searchMemory = UnusedSearchMemory,
                        findTransactions = UnusedFindTransactions,
                    )
                }
                startApplication()
            }
        }
    }

    private fun Application.configure() {
        install(ContentNegotiation) { json(JsonSerializer.json) }
        configureRoutes(
            sourceImport = unusedSourceImport(),
            httpApiKeys = mapOf(HttpApiKeyConfig.hash(API_KEY) to MACHINE.userId),
            users = object : UserRegistry {
                override fun list() = listOf(MACHINE)
            },
            authentication = UserAuthenticationService(InMemoryUsers(), InMemorySessions(), PlainHasher),
            householdMembership = EVERYONE_IN_A_HOUSEHOLD,
            households = FixedHouseholds(),
            importFinanceTransactions = UnusedFinanceImport,
            findMonthlySpending = UnusedMonthlySpending,
            paymentMethodSettings = UnusedPaymentMethodSettings,
            importBacklog = UnusedImportBacklog,
            chat = UnusedChat,
            contextAccess = UnusedContextAccess,
            searchMemory = UnusedSearchMemory,
            findTransactions = UnusedFindTransactions,
        )
    }

    private suspend fun ApplicationTestBuilder.postCredentials(
        route: String,
        name: String,
        password: String = PASSWORD,
    ): HttpResponse = client.post(route) {
        contentType(ContentType.Application.Json)
        setBody("""{"name":"$name","password":"$password"}""")
    }

    private fun sessionCookie(login: HttpResponse): String =
        login.headers[HttpHeaders.SetCookie].orEmpty().substringBefore(';')

    private fun unusedSourceImport() = object : SourceImport {
        override fun submit(request: SourceImportRequest) = error("unused")
        override fun findJob(userId: String, jobId: Int) = error("unused")
    }

    private object PlainHasher : PasswordHasher {
        override fun hash(password: Password) = PasswordHash("hashed:${password.value}")

        override fun matches(password: Password, hash: PasswordHash) = hash == hash(password)
    }

    private class InMemoryUsers : UserRepository {
        private val registrations = mutableMapOf<String, UserRegistration>()

        override fun findAll() = registrations.values.map { it.user }

        override fun findById(userId: UserId) = registrations.values.map { it.user }.find { it.userId == userId }

        override fun findCredentialByName(name: String) =
            registrations[name]?.let { StoredCredential(it.user.userId, it.passwordHash) }

        override fun save(registration: UserRegistration): RegisteredUser {
            val name = registration.user.displayName
            if (name in registrations) throw UserNameConflict(name)
            registrations[name] = registration
            return registration.user
        }
    }

    private class InMemorySessions : UserSessionRepository {
        private val stored = mutableMapOf<String, StoredSession>()

        override fun findUnexpired(idHash: String, now: Long) = stored[idHash]?.takeIf { it.expiresAt > now }

        override fun save(session: StoredSession): StoredSession {
            stored[session.idHash] = session
            return session
        }

        override fun deleteByIdHash(idHash: String) {
            stored.remove(idHash)
        }

        override fun deleteExpiredBy(now: Long) {
            stored.values.removeIf { it.expiresAt <= now }
        }
    }

    private companion object {
        const val PASSWORD = "correct-password"
        const val API_KEY = "machine-key"
        val MACHINE = RegisteredUser(UserId("kakao-exporter"), "카카오 내보내기")
    }
}

/** Every caller of these tests is in a household. */
private val EVERYONE_IN_A_HOUSEHOLD = HouseholdMembershipCheck { true }
