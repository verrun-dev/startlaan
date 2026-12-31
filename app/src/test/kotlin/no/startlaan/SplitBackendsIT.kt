package no.startlaan

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import io.github.httpkt.dsl.HttpKt
import io.github.httpkt.dsl.bodyAs
import org.awaitility.Awaitility.await
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.boot.builder.SpringApplicationBuilder
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext
import org.springframework.jdbc.core.JdbcTemplate
import org.testcontainers.containers.PostgreSQLContainer
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.kafka.KafkaContainer
import java.net.CookieManager
import java.net.http.HttpClient
import java.net.http.HttpResponse
import java.time.Duration
import java.util.concurrent.TimeUnit.SECONDS

@Testcontainers
class SplitBackendsIT {
    @Container
    @JvmField
    val postgres = PostgreSQLContainer<Nothing>("postgres:17-alpine")

    @Container
    @JvmField
    val kafka = KafkaContainer("apache/kafka:3.9.1")

    private fun start(profile: String) = SpringApplicationBuilder(StartlaanApplication::class.java)
        .run("--spring.profiles.active=$profile", "--server.port=0", "--server.address=127.0.0.1",
            "--spring.datasource.url=${postgres.jdbcUrl}", "--spring.datasource.username=${postgres.username}",
            "--spring.datasource.password=${postgres.password}",
            "--spring.kafka.bootstrap-servers=${kafka.bootstrapServers}") as ServletWebServerApplicationContext

    private fun HttpResponse<String>.expect(status: Int) = apply {
        assertEquals(status, statusCode())
    }

    @Test
    fun portalAndCasesShareLoginAndExchangeSubmissionsButOwnSeparateRoutes() {
        val cookies = CookieManager()
        val browser = HttpClient.newBuilder().cookieHandler(cookies).proxy(HttpClient.Builder.NO_PROXY).build()
        browser.use {
            fun ServletWebServerApplicationContext.client() = HttpKt(
                baseUrl = "http://127.0.0.1:${webServer.port}",
                httpClient = browser,
                objectMapper = getBean(ObjectMapper::class.java),
                requestTimeout = Duration.ofSeconds(15)
            )

            start("portal").use { portal ->
                val portalApi = portal.client()
                val db = portal.getBean(JdbcTemplate::class.java)
                assertTrue(portal.getBeansOfType(Registration::class.java).isEmpty())
                assertEquals(0, db.queryForObject("select count(*) from loan_case", Int::class.java))
                assertTrue(portalApi.get("/api/ready").expect(200).body().isEmpty())
                assertTrue(cookies.cookieStore.cookies.isEmpty())
                portalApi.get("/index.html").expect(404)
                portalApi.get("/api/cases").expect(404)
                portalApi.get("/api/session").expect(200)
                assertTrue(cookies.cookieStore.cookies.single().isHttpOnly)
                assertEquals(listOf("profile"), db.queryForList(
                    "select attribute_name from spring_session_attributes", String::class.java))

                // Restarting schema initialization in the second process must preserve the login.
                start("sak").use { sak ->
                    val caseApi = sak.client()
                    assertTrue(caseApi.get("/api/ready").expect(200).body().isEmpty())
                    caseApi.get("/index.html").expect(404)
                    caseApi.get("/api/session").expect(404)
                    caseApi.get("/api/draft").expect(404)
                    caseApi.post("/api/applications") { json(emptyMap<String, Any>()) }.expect(404)
                    assertFalse(caseApi.get("/api/cases").expect(200).bodyAs<JsonNode>().isEmpty)

                    portalApi.post("/api/session") { json(mapOf("profileId" to "applicant-1")) }.expect(200)
                    portalApi.get("/api/draft") { header("X-Profile", "applicant-1") }.expect(200)
                    val id = portalApi.post("/api/applications") {
                        header("X-Profile", "applicant-1")
                        json(mapOf(
                            "household" to mapOf("adults" to 1, "children" to 0, "housing" to "Leier"),
                            "finances" to mapOf("income" to 30000, "expenses" to 10000, "debt" to 0, "requested" to 1500000),
                            "motivation" to "Vi ønsker en fast bolig."
                        ))
                    }.expect(202).bodyAs<JsonNode>()["id"].asText()
                    val path = "/api/cases/{id}"
                    await().atMost(30, SECONDS).untilAsserted { caseApi.get(path, id).expect(200) }
                    caseApi.post("$path/events", id) {
                        header("X-Profile", "officer-trondheim")
                        json(mapOf("type" to "REVIEW_STARTED", "text" to "", "version" to 0))
                    }.expect(403)
                    assertEquals(0L, caseApi.get(path, id).expect(200).bodyAs<JsonNode>()["version"].longValue())
                    portalApi.post("/api/session") { json(mapOf("profileId" to "officer-bergen")) }.expect(200)
                    caseApi.get(path, id) { header("X-Profile", "applicant-1") }.expect(404)
                    cookies.cookieStore.removeAll()
                    caseApi.get("/api/cases") { header("X-Profile", "officer-trondheim") }.expect(403)
                }
            }
        }
    }
}
