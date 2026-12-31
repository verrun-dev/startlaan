package no.startlaan.contact

import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import com.sun.net.httpserver.HttpServer
import no.startlaan.domain.Contact
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit

class ContactRegistryClientTest {
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    private val config = ContactRegistryHttp()
    private val transport = config.registryTransport()
    private val mapper = jacksonObjectMapper()
    private val url = "http://127.0.0.1:${server.address.port}"
    private val client = ContactRegistryClient(config.registryHttp(url, transport, mapper))
    private val requests = ConcurrentLinkedQueue<String>()

    private fun respond(status: Int, body: String, mediaType: String = "application/json") {
        server.createContext("/") { exchange ->
            exchange.use {
                val payload = it.requestBody.bufferedReader().readText()
                val type = it.requestHeaders.getFirst("Content-Type")?.substringBefore(';')
                requests.add("${it.requestMethod} ${it.requestURI} $type $payload")
                it.responseHeaders.add("Content-Type", mediaType)
                if (status == 307 && it.requestURI.path != "/other") it.responseHeaders.add("Location", "/other")
                val bytes = body.toByteArray()
                it.sendResponseHeaders(status, bytes.size.toLong())
                it.responseBody.write(bytes)
            }
        }
        server.start()
    }

    @AfterEach
    fun stop() {
        server.stop(0)
        transport.close()
    }

    @Test
    fun `konfigurasjonen avgrenser oppslag til den lokale simulatoren`() {
        val http = config.registryHttp("http://kontaktregister:8091", transport, mapper)
        assertEquals(500L, transport.connectTimeout().orElseThrow().toMillis())
        assertEquals(1000L, http.requestTimeout.toMillis())
        assertThrows(IllegalArgumentException::class.java) {
            config.registryHttp("http://example.invalid", transport, mapper)
        }
    }

    @Test
    fun `avbrutt oppslag bevarer avbruddet`() {
        respond(200, "{}")
        Thread.currentThread().interrupt()
        try {
            assertNull(client.lookup("32019000001"))
            assertTrue(Thread.currentThread().isInterrupted)
        } finally {
            Thread.interrupted()
        }
    }

    @Test
    fun `stengt forbindelse gir ingen kontakt`() {
        server.createContext("/") { it.close() }
        server.start()
        assertNull(client.lookup("32019000001"))
    }

    @Test
    fun `oppslag avbrytes også når bare starten på svaret er mottatt`() {
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        server.createContext("/") { exchange ->
            exchange.use {
                it.requestBody.readAllBytes()
                it.responseHeaders.add("Content-Type", "application/json")
                it.sendResponseHeaders(200, 0)
                it.responseBody.write('{'.code)
                it.responseBody.flush()
                started.countDown()
                release.await(10, TimeUnit.SECONDS)
            }
        }
        server.start()
        val lookup = FutureTask { client.lookup("32019000001") }
        Thread.startVirtualThread(lookup)
        try {
            assertTrue(started.await(5, TimeUnit.SECONDS))
            assertNull(lookup.get(3, TimeUnit.SECONDS))
        } finally {
            release.countDown()
            lookup.cancel(true)
        }
    }

    @Test
    fun `adapteren sender nummeret i POST-kroppen og leser svaret`() {
        respond(200, "{\"telefon\":\"+47 00 00 00 01\",\"epost\":\"nora.berg@example.invalid\"}")
        assertEquals(Contact("+47 00 00 00 01", "nora.berg@example.invalid"), client.lookup("32019000001"))
        assertEquals("POST /kontaktregister/oppslag application/json {\"fodselsnummer\":\"32019000001\"}", requests.single())
    }

    @ParameterizedTest
    @ValueSource(strings = ["", "null", "not json", "{}", """{"telefon":" ","epost":"demo@example.invalid"}""",
        """{"telefon":"000","epost":""}"""])
    fun `tomme eller ugyldige svar gir ingen kontakt`(body: String) {
        respond(200, body)
        assertNull(client.lookup("32019000001"))
        assertEquals(1, requests.size)
    }

    @Test
    fun `godtar utvidet JSON med ukjente felter`() {
        respond(200, """{"telefon":"000","epost":"demo@example.invalid","ekstra":true}""",
            "application/vnd.demo+json; charset=UTF-8")
        assertEquals(Contact("000", "demo@example.invalid"), client.lookup("32019000001"))
    }

    @Test
    fun `tolker ikke tekst som kontaktdata`() {
        respond(200, """{"telefon":"000","epost":"demo@example.invalid"}""", "text/plain")
        assertNull(client.lookup("32019000001"))
    }

    @ParameterizedTest
    @ValueSource(ints = [307, 404, 503])
    fun `følger ikke omdirigeringer eller bruker kontakt fra feilsvar`(status: Int) {
        respond(status, if (status == 307) "" else """{"telefon":"000","epost":"demo@example.invalid"}""")
        assertNull(client.lookup("32019000001"))
        assertEquals(1, requests.size)
    }

    @Test
    fun `andre nummerserier forlater aldri adapteren`() {
        respond(404, "{}")
        assertNull(client.lookup("00000000000"))
        assertNull(client.lookup("320190"))
        assertEquals(0, requests.size)
    }

    @Test
    fun `registerfeil blokkerer ikke lesing av saken`() {
        respond(503, "{}")
        assertNull(client.lookup("32019000001"))
        assertEquals(1, requests.size)
    }

    @Test
    fun `ufullstendige kontaktopplysninger blir ikke vist`() {
        respond(200, "{\"telefon\":\"+47 00 00 00 01\"}")
        assertNull(client.lookup("32019000001"))
    }
}
