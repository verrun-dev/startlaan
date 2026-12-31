package no.kontaktregister

import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.post

@WebMvcTest(RegisterController::class)
class RegisterControllerTest(@Autowired private val mvc: MockMvc) {
    private fun lookup(body: String) = mvc.post("/kontaktregister/oppslag") {
        contentType = MediaType.APPLICATION_JSON
        content = body
    }

    @Test
    fun `oppslag gir kun fiktive kontaktopplysninger og kan ikke mellomlagres`() {
        lookup("""{"fodselsnummer":"32019000001"}""").andExpect {
            status { isOk() }
            header { string("Cache-Control", "no-store") }
            jsonPath("$.telefon") { value("+47 00 00 00 01") }
            jsonPath("$.epost") { value("nora.berg@example.invalid") }
            jsonPath("$.fodselsnummer") { doesNotExist() }
        }
        lookup("""{"fodselsnummer":"32019000012"}""").andExpect {
            status { isOk() }
            jsonPath("$.epost") { value("ivar.bakke@example.invalid") }
        }
    }

    @Test
    fun `ukjent person gir ingen kontaktdata`() {
        lookup("""{"fodselsnummer":"32019000013"}""").andExpect {
            status { isNotFound() }
            content { string("") }
        }
    }

    @Test
    fun `nummeret skal være en tekst med elleve siffer`() {
        listOf(
            "{}", """{"fodselsnummer":32019000001}""",
            """{"fodselsnummer":"3201900000a"}""", """{"fodselsnummer":"320190"}""",
            """{"fodselsnummer":"32019000001" """
        ).forEach {
            lookup(it).andExpect {
                status { isBadRequest() }
                content { string("") }
            }
        }
    }
}
