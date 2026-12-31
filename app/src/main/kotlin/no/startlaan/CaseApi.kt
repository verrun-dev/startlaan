package no.startlaan

import jakarta.servlet.http.HttpSession
import no.startlaan.application.*
import no.startlaan.domain.*
import no.startlaan.intake.ReceiptPending
import org.springframework.context.annotation.Profile as SpringProfile
import org.springframework.http.MediaType
import org.springframework.web.multipart.MaxUploadSizeExceededException
import org.springframework.dao.OptimisticLockingFailureException
import org.springframework.http.HttpStatus.*
import org.springframework.http.ResponseEntity
import org.springframework.http.converter.HttpMessageNotReadableException
import org.springframework.web.bind.annotation.*

data class Problem(val message: String)
class ContactUnavailable : RuntimeException()

@RestController
@SpringProfile("!portal")
@RequestMapping("/api")
class CaseApi(private val service: CaseService, private val profiles: DemoSession) {
    @GetMapping("/cases")
    fun list(session: HttpSession) = service.list(profiles.actor(session)).map { it.summary() }

    @GetMapping("/cases/{id}/pictures/{index}")
    fun picture(session: HttpSession, @PathVariable id: String, @PathVariable index: Int): ResponseEntity<ByteArray> {
        val image = service.picture(profiles.actor(session), id, index)
        return ResponseEntity.ok().header("X-Content-Type-Options", "nosniff")
            .contentType(MediaType.parseMediaType(image.contentType)).body(image.bytes)
    }

    @GetMapping("/cases/{id}")
    fun get(session: HttpSession, @PathVariable id: String): Map<String, Any?> {
        val actor = profiles.actor(session)
        return service.detail(actor, id).detail(actor)
    }

    @GetMapping("/cases/{id}/contact")
    fun contact(session: HttpSession, @PathVariable id: String) =
        service.contact(profiles.actor(session), id) ?: throw ContactUnavailable()

    @PostMapping("/cases/{id}/events")
    fun record(
        session: HttpSession,
        @RequestHeader("X-Profile", required = false) expected: String?,
        @PathVariable id: String,
        @RequestBody event: NewEvent
    ): Map<String, Any?> {
        val actor = profiles.writer(session, expected)
        return service.record(actor, id, event).detail(actor)
    }

    private fun LoanCase.summary() = mapOf(
        "id" to id, "applicantName" to applicantName, "municipality" to municipality,
        "submittedAt" to journal.first().at, "status" to status, "requested" to finances.requested
    )

    private fun LoanCase.detail(actor: Profile) = summary() + mapOf(
        "pictures" to service.pictures(actor, id), "extraInformation" to extraInformation,
        "household" to household, "finances" to finances, "motivation" to motivation,
        "journal" to journal, "version" to version
    )
}

@RestControllerAdvice
class Errors {
    @ExceptionHandler(DraftConflict::class)
    fun draftChanged() = ResponseEntity.status(CONFLICT).body(Problem("Utkastet er endret. Åpne det fra oversikten."))


    @ExceptionHandler(ReceiptPending::class)
    fun pending() = ResponseEntity.status(SERVICE_UNAVAILABLE)
        .body(Problem("Vi mangler bekreftelse. Se etter saken i oversikten før du sender på nytt."))

    @ExceptionHandler(MaxUploadSizeExceededException::class)
    fun tooLarge() = ResponseEntity.status(PAYLOAD_TOO_LARGE).body(Problem("Hvert bilde kan være på maks 1 MiB."))

    @ExceptionHandler(UnknownCase::class)
    fun missing() = ResponseEntity.status(NOT_FOUND).body(Problem("Fant ikke saken."))

    @ExceptionHandler(ForbiddenAction::class)
    fun denied() = ResponseEntity.status(FORBIDDEN).body(Problem("Kontroller aktiv profil og last inn siden på nytt."))

    @ExceptionHandler(ContactUnavailable::class)
    fun unavailable() = ResponseEntity.status(SERVICE_UNAVAILABLE).body(Problem("Kontaktinformasjon er utilgjengelig."))

    @ExceptionHandler(IllegalArgumentException::class)
    fun invalid(e: IllegalArgumentException) =
        ResponseEntity.badRequest().body(Problem(e.message ?: "Kontroller feltene."))

    @ExceptionHandler(HttpMessageNotReadableException::class)
    fun malformed() = ResponseEntity.badRequest().body(Problem("Kontroller feltene og bruk hele kroner."))

    @ExceptionHandler(IllegalStateException::class)
    fun transition(e: IllegalStateException) =
        ResponseEntity.status(CONFLICT).body(Problem(e.message ?: "Ugyldig steg i saken."))

    @ExceptionHandler(StaleCase::class, OptimisticLockingFailureException::class)
    fun changed() = ResponseEntity.status(CONFLICT).body(Problem("Saken har endret seg. Les siste versjon før du sender på nytt."))
}
