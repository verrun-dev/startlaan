package no.startlaan.contact

import com.sun.net.httpserver.HttpServer
import no.startlaan.domain.Contact
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentLinkedQueue

class ContactRegistryClientTest {
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    private val client = ContactRegistryClient("http://127.0.0.1:${server.address.port}")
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
    fun stop() = server.stop(0)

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
