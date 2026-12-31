package no.startlaan

import com.fasterxml.jackson.databind.ObjectMapper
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
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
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

    @Test
    fun portalAndCasesShareLoginAndExchangeSubmissionsButOwnSeparateRoutes() {
        val cookies = CookieManager()
        HttpClient.newBuilder().cookieHandler(cookies).build().use { browser ->
            fun request(port: Int, path: String, status: Int, body: String? = null, profile: String? = null): String {
                val request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:$port$path"))
                    .timeout(Duration.ofSeconds(15))
                if (body != null) request.header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                if (profile != null) request.header("X-Profile", profile)
                val response = browser.send(request.build(), HttpResponse.BodyHandlers.ofString())
                assertEquals(status, response.statusCode())
                return response.body()
            }

            start("portal").use { portal ->
                val p = portal.webServer.port
                val json = portal.getBean(ObjectMapper::class.java)
                val db = portal.getBean(JdbcTemplate::class.java)
                assertTrue(portal.getBeansOfType(Registration::class.java).isEmpty())
                assertEquals(0, db.queryForObject("select count(*) from loan_case", Int::class.java))
                assertTrue(request(p, "/api/ready", 200).isEmpty())
                assertTrue(cookies.cookieStore.cookies.isEmpty())
                request(p, "/index.html", 404)
                request(p, "/api/cases", 404)
                request(p, "/api/session", 200)
                assertTrue(cookies.cookieStore.cookies.single().isHttpOnly)
                assertEquals(listOf("profile"), db.queryForList(
                    "select attribute_name from spring_session_attributes", String::class.java))

                // Restarting schema initialization in the second process must preserve the login.
                start("sak").use { sak ->
                    val s = sak.webServer.port
                    assertTrue(request(s, "/api/ready", 200).isEmpty())
                    request(s, "/index.html", 404)
                    request(s, "/api/session", 404)
                    request(s, "/api/draft", 404)
                    request(s, "/api/applications", 404, "{}")
                    assertFalse(json.readTree(request(s, "/api/cases", 200)).isEmpty)
                    request(p, "/api/session", 200, """{"profileId":"applicant-1"}""")
                    request(p, "/api/draft", 200, profile = "applicant-1")
                    val form = """
                        {"household":{"adults":1,"children":0,"housing":"Leier"},
                         "finances":{"income":30000,"expenses":10000,"debt":0,"requested":1500000},
                         "motivation":"Vi ønsker en fast bolig."}
                    """.trimIndent()
                    val id = json.readTree(request(p, "/api/applications", 202, form, "applicant-1"))["id"].asText()
                    val path = "/api/cases/$id"
                    await().atMost(30, SECONDS).untilAsserted { request(s, path, 200) }
                    val event = """{"type":"REVIEW_STARTED","text":"","version":0}"""
                    request(s, "$path/events", 403, event, "officer-trondheim")
                    assertEquals(0L, json.readTree(request(s, path, 200))["version"].longValue())
                    request(p, "/api/session", 200, """{"profileId":"officer-bergen"}""")
                    request(s, path, 404, profile = "applicant-1")
                    cookies.cookieStore.removeAll()
                    request(s, "/api/cases", 403, profile = "officer-trondheim")
                }
            }
        }
    }
}
