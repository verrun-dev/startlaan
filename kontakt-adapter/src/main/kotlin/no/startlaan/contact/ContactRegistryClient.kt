package no.startlaan.contact

import no.startlaan.domain.Contact
import no.startlaan.domain.ContactPort
import org.springframework.beans.factory.annotation.Value
import org.springframework.http.MediaType
import org.springframework.http.client.SimpleClientHttpRequestFactory
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestClientException

@Component
class ContactRegistryClient(
    @Value("\${kontaktregister.url:http://127.0.0.1:8091}") baseUrl: String
) : ContactPort {
    private val client = RestClient.builder()
        .baseUrl(baseUrl)
        .requestFactory(SimpleClientHttpRequestFactory().apply {
            setConnectTimeout(500)
            setReadTimeout(1000)
        })
        .build()

    override fun lookup(fodselsnummer: String): Contact? {
        // Send aldri reelle fødselsnumre til simulatoren.
        if (!fodselsnummer.matches(Regex("320190[0-9]{5}"))) return null
        return try {
            val record = client.post()
                .uri("/kontaktregister/oppslag")
                .contentType(MediaType.APPLICATION_JSON)
                .body(mapOf("fodselsnummer" to fodselsnummer))
                .retrieve()
                .body(RegisterContact::class.java) ?: return null
            if (record.telefon.isBlank() || record.epost.isBlank()) return null
            Contact(record.telefon, record.epost)
        } catch (_: RestClientException) {
            // Kontaktdata er et tillegg. Resten av saken skal fortsatt kunne leses.
            null
        }
    }

    private data class RegisterContact(val telefon: String, val epost: String)
}
