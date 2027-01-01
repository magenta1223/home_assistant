package com.homeassistant.platform.notification.adapter.outbound.push

import com.homeassistant.platform.notification.api.domain.Notification
import com.homeassistant.platform.notification.api.domain.PushSubscription
import com.homeassistant.platform.notification.port.outbound.PushResult
import com.homeassistant.sharedkernel.UserId
import com.interaso.webpush.VapidKeys
import com.sun.net.httpserver.HttpsConfigurator
import com.sun.net.httpserver.HttpsServer
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.nio.file.Files
import java.security.KeyStore
import java.util.Base64
import java.util.concurrent.TimeUnit
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManagerFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WebPushSenderTest {
    @Test
    fun `a notification is pushed with high urgency, so a phone saving power is not left waiting`() {
        val urgencies = mutableListOf<String?>()

        withPushService(onPush = { headers -> urgencies += headers["Urgency"]?.single() }) { endpoint ->
            val phone = PushSubscription(OWNER, endpoint, base64Url(VapidKeys.generate().applicationServerKey), AUTH)
            val sender = WebPushSender("https://example.com", VapidKeys.generate())

            assertEquals(PushResult.Accepted, sender.send(phone, id = 1, NUDGE))
        }

        assertEquals(listOf<String?>("high"), urgencies)
    }

    /** Runs [test] with the endpoint of a local push service that accepts every push, whose certificate is trusted. */
    private fun withPushService(onPush: (Map<String, List<String>>) -> Unit, test: (String) -> Unit) {
        val trusted = SSLContext.getDefault()
        val local = localhostContext()
        val server = HttpsServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        server.httpsConfigurator = HttpsConfigurator(local)
        server.createContext("/") { exchange ->
            onPush(exchange.requestHeaders)
            exchange.sendResponseHeaders(CREATED, NO_BODY)
            exchange.close()
        }
        server.start()
        SSLContext.setDefault(local)
        try {
            test("https://localhost:${server.address.port}/phone")
        } finally {
            SSLContext.setDefault(trusted)
            server.stop(0)
        }
    }

    /** A TLS context that presents and trusts one new self-signed certificate of localhost. */
    private fun localhostContext(): SSLContext {
        val file = Files.createTempDirectory("push-service").resolve("localhost.p12").toFile()
        try {
            createCertificate(file)
            val store = KeyStore.getInstance(file, PASSWORD.toCharArray())
            val keys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
            keys.init(store, PASSWORD.toCharArray())
            val trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
            trust.init(store)
            return SSLContext.getInstance("TLS").apply { init(keys.keyManagers, trust.trustManagers, null) }
        } finally {
            file.parentFile.deleteRecursively()
        }
    }

    private fun createCertificate(file: File) {
        val keytool = File(System.getProperty("java.home"), "bin/keytool").path
        val created = ProcessBuilder(
            keytool, "-genkeypair", "-alias", "localhost", "-keyalg", "EC", "-dname", "CN=localhost",
            "-ext", "SAN=dns:localhost", "-storetype", "PKCS12", "-keystore", file.path, "-storepass", PASSWORD,
        ).inheritIO().start()
        assertTrue(created.waitFor(30, TimeUnit.SECONDS) && created.exitValue() == 0, "keytool failed")
    }

    private companion object {
        const val CREATED = 201
        const val NO_BODY = -1L
        const val PASSWORD = "localhost"
        val OWNER = UserId("donghoon")
        val AUTH: String = base64Url(ByteArray(16))
        val NUDGE = Notification(OWNER, "승민님이 재촉했어요", "분리수거", "/todo?id=todo-1")

        fun base64Url(bytes: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }
}
