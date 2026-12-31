package no.startlaan.contact

import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import io.github.httpkt.dsl.HttpKt
import io.github.httpkt.dsl.bodyAsOrNull
import io.github.httpkt.dsl.header
import no.startlaan.domain.Contact
import no.startlaan.domain.ContactPort
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.http.InvalidMediaTypeException
import org.springframework.http.MediaType
import org.springframework.stereotype.Component
import java.io.IOException

@Component
class ContactRegistryClient(@param:Qualifier("registryHttp") private val http: HttpKt) : ContactPort {
    private val demoNumber = Regex("320190[0-9]{5}")

    override fun lookup(fodselsnummer: String): Contact? {
        // Send aldri reelle fødselsnumre til simulatoren.
        if (!demoNumber.matches(fodselsnummer)) return null
        return try {
            val response = http.post("/kontaktregister/oppslag") {
                json(Lookup(fodselsnummer))
            }
            if (response.statusCode() !in 200..299) return null
            val type = MediaType.parseMediaType(response.header("Content-Type") ?: return null)
            if (type.type != "application" || (type.subtype != "json" && type.subtypeSuffix != "json")) return null
            val record = response.bodyAsOrNull<RegisterContact>() ?: return null
            if (record.telefon.isBlank() || record.epost.isBlank()) return null
            Contact(record.telefon, record.epost)
        } catch (_: IOException) {
            // Kontaktdata er et tillegg. Resten av saken skal fortsatt kunne leses.
            null
        } catch (_: InvalidMediaTypeException) {
            null
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            null
        }
    }

    private data class Lookup(val fodselsnummer: String)

    @JsonIgnoreProperties(ignoreUnknown = true)
    private data class RegisterContact(val telefon: String, val epost: String)
}
