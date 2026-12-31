package no.startlaan

import jakarta.servlet.http.HttpSession
import no.startlaan.application.*
import no.startlaan.domain.*
import no.startlaan.intake.Intake
import no.startlaan.intake.ReceiptPending
import org.springframework.http.MediaType
import org.springframework.web.multipart.MaxUploadSizeExceededException
import org.springframework.web.multipart.MultipartFile
import org.springframework.dao.OptimisticLockingFailureException
import org.springframework.http.HttpStatus.*
import org.springframework.http.ResponseEntity
import org.springframework.http.converter.HttpMessageNotReadableException
import org.springframework.web.bind.annotation.*

data class SelectProfile(val profileId: String)
data class Session(val active: Profile, val profiles: List<Profile>)
data class Problem(val message: String)
class ContactUnavailable : RuntimeException()

@RestController
@RequestMapping("/api")
class CaseApi(private val service: CaseService, private val intake: Intake) {
    private fun actor(session: HttpSession) = DemoProfiles.all.firstOrNull {
        it.id == session.getAttribute("profile")
    } ?: DemoProfiles.officers.first()

    private fun writer(session: HttpSession, expected: String?): Profile =
        actor(session).takeIf { it.id == expected } ?: throw ForbiddenAction()

    @GetMapping("/session")
    fun current(session: HttpSession) = Session(actor(session), DemoProfiles.all)

    @PostMapping("/session", consumes = ["application/json"])
    fun select(@RequestBody input: SelectProfile, session: HttpSession): Session {
        val chosen = DemoProfiles.all.firstOrNull { it.id == input.profileId }
            ?: throw IllegalArgumentException("Ukjent demoprofil.")
        session.setAttribute("profile", chosen.id)
        return Session(chosen, DemoProfiles.all)
    }

    @GetMapping("/cases")
    fun list(session: HttpSession) = service.list(actor(session)).map { it.summary() }

    @PostMapping("/applications", consumes = ["application/json"])
    @ResponseStatus(ACCEPTED)
    fun submit(
        session: HttpSession,
        @RequestHeader("X-Profile", required = false) expected: String?,
        @RequestBody body: ByteArray
    ) = intake.accept(writer(session, expected), body, emptyList())

    @PostMapping("/applications", consumes = ["multipart/form-data"])
    @ResponseStatus(ACCEPTED)
    fun withPictures(
        session: HttpSession,
        @RequestHeader("X-Profile", required = false) expected: String?,
        @RequestPart("application") body: ByteArray,
        @RequestPart("images", required = false) images: List<MultipartFile>?
    ) = intake.accept(writer(session, expected), body, images.orEmpty())

    @GetMapping("/cases/{id}/pictures/{index}")
    fun picture(session: HttpSession, @PathVariable id: String, @PathVariable index: Int): ResponseEntity<ByteArray> {
        val image = service.picture(actor(session), id, index)
        return ResponseEntity.ok().header("X-Content-Type-Options", "nosniff")
            .contentType(MediaType.parseMediaType(image.contentType)).body(image.bytes)
    }

    @GetMapping("/cases/{id}")
    fun get(session: HttpSession, @PathVariable id: String): Map<String, Any?> {
        val actor = actor(session)
        return service.detail(actor, id).detail(actor)
    }

    @GetMapping("/cases/{id}/contact")
    fun contact(session: HttpSession, @PathVariable id: String) =
        service.contact(actor(session), id) ?: throw ContactUnavailable()

    @PostMapping("/cases/{id}/events")
    fun record(
        session: HttpSession,
        @RequestHeader("X-Profile", required = false) expected: String?,
        @PathVariable id: String,
        @RequestBody event: NewEvent
    ): Map<String, Any?> {
        val actor = writer(session, expected)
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
