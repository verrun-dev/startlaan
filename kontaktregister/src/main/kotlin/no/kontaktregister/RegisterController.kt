package no.kontaktregister

import com.fasterxml.jackson.databind.JsonNode
import org.springframework.http.CacheControl
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.http.converter.HttpMessageNotReadableException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RestController

data class RegisterContact(val telefon: String, val epost: String)

@RestController
class RegisterController {
    // Dag 32, ugyldige telefonnumre og et reservert domene holder alle data fiktive.
    private val contacts = listOf(
        "nora.berg", "jonas.holm", "sara.nilsen", "marius.dahl",
        "amina.ali", "thea.strand", "erik.moen", "ingrid.lund",
        "oliver.vik", "vilde.hansen", "ida.solberg", "ivar.bakke"
    ).mapIndexed { index, alias ->
        val suffix = (index + 1).toString().padStart(2, '0')
        "320190000$suffix" to RegisterContact("+47 00 00 00 $suffix", "$alias@example.invalid")
    }.toMap()

    @PostMapping("/kontaktregister/oppslag", consumes = [MediaType.APPLICATION_JSON_VALUE])
    fun lookup(@RequestBody request: JsonNode): ResponseEntity<RegisterContact> {
        val id = request.path("fodselsnummer").textValue()
        if (id == null || !id.matches(Regex("[0-9]{11}"))) {
            return ResponseEntity.badRequest().build()
        }
        val contact = contacts[id] ?: return ResponseEntity.notFound().build()
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(contact)
    }

    @ExceptionHandler(HttpMessageNotReadableException::class)
    fun malformedBody(): ResponseEntity<Void> = ResponseEntity.badRequest().build()
}
