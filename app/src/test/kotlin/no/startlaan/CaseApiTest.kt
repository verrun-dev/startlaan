package no.startlaan

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.node.ObjectNode
import org.awaitility.Awaitility.await
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.http.MediaType
import org.springframework.kafka.core.KafkaTemplate
import org.springframework.mock.web.MockHttpSession
import org.springframework.mock.web.MockMultipartFile
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActions
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.testcontainers.containers.PostgreSQLContainer
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.kafka.KafkaContainer
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit.SECONDS
import javax.imageio.ImageIO

@SpringBootTest(classes = [StartlaanApplication::class], properties = ["demo.seed=false"])
@AutoConfigureMockMvc
@Testcontainers
class CaseApiTest @Autowired constructor(
    private val mvc: MockMvc,
    private val json: ObjectMapper,
    private val producer: KafkaTemplate<String, String>
) {
    companion object {
        @Container
        @JvmField
        val postgres = PostgreSQLContainer<Nothing>("postgres:17-alpine")

        @Container
        @JvmField
        val kafka = KafkaContainer("apache/kafka:3.9.1")

        @JvmStatic
        @DynamicPropertySource
        fun connection(registry: DynamicPropertyRegistry) {
            registry.add("spring.kafka.bootstrap-servers", kafka::getBootstrapServers)
            registry.add("spring.datasource.url", postgres::getJdbcUrl)
            registry.add("spring.datasource.username", postgres::getUsername)
            registry.add("spring.datasource.password", postgres::getPassword)
        }
    }

    private val session = MockHttpSession()
    private var profile = "officer-trondheim"
    private val application = """
        {"household":{"adults":1,"children":2,"housing":"Leier","address":"Testveien 3","childAges":[5,8]},
         "finances":{"income":490000,"expenses":18000,"debt":50000,"requested":1600000,"savings":120000},
         "motivation":"Vi ønsker en stabil bosituasjon.","extraInformation":"Vi bor nær skolen."}
    """.trimIndent()

    private val extendedApplication = (json.readTree(application) as ObjectNode).apply {
        put("futureApplicationField", "v2")
        (get("household") as ObjectNode).put("futureHouseholdField", 7)
        (get("finances") as ObjectNode).put("futureFinanceField", true)
    }.toString()

    private fun read(path: String) = mvc.perform(get(path).session(session))

    private fun write(path: String, body: String, header: String = profile) = mvc.perform(
        post(path).session(session).header("X-Profile", header).contentType(MediaType.APPLICATION_JSON).content(body)
    )

    private fun ResultActions.body(code: Int = 200): JsonNode =
        json.readTree(andExpect(status().`is`(code)).andReturn().response.contentAsByteArray)

    private fun choose(id: String) {
        mvc.perform(post("/api/session").session(session).contentType(MediaType.APPLICATION_JSON)
            .content("""{"profileId":"$id"}""")).andExpect(status().is2xxSuccessful)
        profile = id
        assertEquals(id, read("/api/session").body()["active"]["id"].asText())
    }

    private fun awaitCase(id: String): JsonNode {
        val path = "/api/cases/$id"
        await().atMost(30, SECONDS).untilAsserted { read(path).andExpect(status().isOk) }
        return read(path).body()
    }

    private fun assertApplication(item: JsonNode) {
        assertEquals("Testveien 3", item["household"]["address"].asText())
        assertEquals(listOf(5, 8), item["household"]["childAges"].map { it.intValue() })
        assertEquals(120000, item["finances"]["savings"].intValue())
        assertEquals("Vi bor nær skolen.", item["extraInformation"].asText())
    }

    private fun submit(id: String = "applicant-1"): String {
        choose(id)
        val receipt = write("/api/applications", application).body(202)
        val item = awaitCase(receipt["id"].asText())
        assertApplication(item)
        assertEquals("RECEIVED", item["status"].asText())
        assertEquals(0L, item["version"].longValue())
        assertEquals(2, item["household"]["children"].intValue())
        assertEquals(1600000, item["finances"]["requested"].intValue())
        return item["id"].asText()
    }

    private fun event(id: String, version: Int, type: String, text: String = "") =
        write("/api/cases/$id/events", json.writeValueAsString(mapOf("type" to type, "version" to version, "text" to text)))

    private fun visibleIds() = read("/api/cases").body().map { it["id"].asText() }

    @Test
    fun `dialog preserves the officers journal and hides internal notes from applicant responses`() {
        assertEquals(profile, read("/api/session").body()["active"]["id"].asText())
        val id = submit()
        choose("officer-trondheim")
        assertTrue(id in visibleIds())
        assertEquals("IN_REVIEW", event(id, 0, "REVIEW_STARTED").body()["status"].asText())
        event(id, 1, "INTERNAL_NOTE", "Kun for kommunen").body()
        event(id, 1, "QUESTION", "Utdatert spørsmål").andExpect(status().isConflict)
        val question = event(id, 2, "QUESTION", "Hva er husleien?").body()
        assertEquals("AWAITING_REPLY", question["status"].asText())

        choose("applicant-1")
        val detail = read("/api/cases/$id").body()
        assertEquals("Nora Berg", detail["applicantName"].asText())
        assertEquals("Hva er husleien?", detail["journal"].last()["text"].asText())
        val reply = event(id, 3, "REPLY", "12 000 kr").body()
        assertEquals("REPLIED", reply["status"].asText())
        for (view in listOf(detail, reply, read("/api/cases").body())) {
            assertFalse(view.toString().contains("Kun for kommunen"))
            assertFalse(view.toString().contains("INTERNAL_NOTE"))
        }

        choose("officer-trondheim")
        val journal = read("/api/cases/$id").body()["journal"]
        assertEquals(listOf("SUBMITTED", "REVIEW_STARTED", "INTERNAL_NOTE", "QUESTION", "REPLY"),
            journal.map { it["type"].asText() })
        assertEquals("Kun for kommunen", journal[2]["text"].asText())
        assertEquals("12 000 kr", journal.last()["text"].asText())
    }

    @Test
    fun `neither another applicant nor an officer from another municipality can access a case`() {
        val trondheim = submit()
        val bergen = submit("applicant-11")
        for (other in listOf("applicant-2", "officer-bergen")) {
            choose(other)
            assertFalse(trondheim in visibleIds())
            read("/api/cases/$trondheim").andExpect(status().isNotFound)
            event(trondheim, 0, if (other == "applicant-2") "REPLY" else "REVIEW_STARTED", "Hei")
                .andExpect(status().isNotFound)
        }
        assertTrue(bergen in visibleIds())
        choose("officer-trondheim")
        assertFalse(bergen in visibleIds())
        assertEquals("RECEIVED", read("/api/cases/$trondheim").body()["status"].asText())
    }

    @Test
    fun `invalid submissions forbidden roles and stale tabs have no side effects`() {
        write("/api/applications", application).andExpect(status().isForbidden)
        val id = submit()
        val before = visibleIds().toSet()
        write("/api/applications", application.replace("1600000", "0")).andExpect(status().isBadRequest)
        event(id, 0, "REVIEW_STARTED").andExpect(status().isForbidden)
        choose("applicant-2")
        val secondBefore = visibleIds().toSet()
        write("/api/applications", application, "applicant-1").andExpect(status().isForbidden)
        assertEquals(secondBefore, visibleIds().toSet())
        choose("officer-trondheim")
        val stale = """{"type":"REVIEW_STARTED","text":"","version":0}"""
        write("/api/cases/$id/events", stale, "applicant-2").andExpect(status().isForbidden)
        choose("applicant-1")
        assertEquals(before, visibleIds().toSet())
        assertEquals(1, read("/api/cases/$id").body()["journal"].size())
    }

    @Test
    fun `multipart submission preserves picture order and restricts downloads by municipality`() {
        choose("applicant-1")
        fun png(rgb: Int): ByteArray {
            val pixel = BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB)
            pixel.setRGB(0, 0, rgb)
            val output = ByteArrayOutputStream()
            check(ImageIO.write(pixel, "png", output))
            return output.toByteArray()
        }
        val pictures = listOf(png(0xaaffbb), png(0x110033))
        val request = multipart("/api/applications")
            .file(MockMultipartFile("application", "body.json", "application/json", extendedApplication.toByteArray()))
        pictures.forEachIndexed { index, picture ->
            request.file(MockMultipartFile("images", "bilde-$index.png", "image/png", picture))
        }
        val receipt = mvc.perform(request.session(session).header("X-Profile", profile)).body(202)
        val id = receipt["id"].asText()
        choose("officer-trondheim")
        assertApplication(awaitCase(id))
        pictures.forEachIndexed { index, picture ->
            val response = read("/api/cases/$id/pictures/$index").andExpect(status().isOk).andReturn().response
            assertEquals("image/png", response.contentType)
            assertArrayEquals(picture, response.contentAsByteArray)
        }
        choose("officer-bergen")
        read("/api/cases/$id/pictures/0").andExpect(status().isNotFound)
    }

    @Test
    fun `Kafka accepts extra fields and replay preserves the existing case and journal`() {
        fun send(id: String) {
            val payload = """
                {"id":"$id","applicantId":"applicant-1","submittedAt":"2026-01-01T12:00:00Z",
                 "application":$extendedApplication,"images":[],"futureField":{"producer":"v2"}}
            """.trimIndent()
            producer.send("startlaan.soknader.v1", 0, id, payload).get(20, SECONDS)
        }

        val id = "SL-2026-9001"
        send(id)
        val first = awaitCase(id)
        assertApplication(first)
        assertEquals("2026-01-01T12:00:00Z", first["submittedAt"].asText())
        val reviewed = event(id, 0, "REVIEW_STARTED").body()
        send(id)
        // The next record on the same partition guarantees the consumer has reached the replay.
        send("SL-2026-9002")
        assertApplication(awaitCase("SL-2026-9002"))
        assertEquals(1, visibleIds().count { it == id })
        assertEquals(reviewed, read("/api/cases/$id").body())
    }
}
