package no.startlaan

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import jakarta.servlet.http.HttpSession
import no.startlaan.application.Profile
import no.startlaan.domain.*
import no.startlaan.intake.EncodedImage
import no.startlaan.intake.Images
import no.startlaan.intake.Intake
import org.springframework.context.annotation.Profile as SpringProfile
import org.springframework.http.HttpStatus
import org.springframework.dao.OptimisticLockingFailureException
import org.springframework.web.bind.annotation.*
import org.springframework.web.multipart.MultipartFile
import java.time.Instant

data class SelectProfile(val profileId: String? = null, val fodselsnummer: String? = null)
data class Session(val active: Profile, val profiles: List<Profile>)
data class Draft(
    val version: Long, val step: Int, val fields: Map<String, JsonNode>,
    val images: List<EncodedImage>, val updatedAt: Instant? = null
)

@RestController
@SpringProfile("!sak")
@RequestMapping("/api")
class Portal(
    private val drafts: DraftStore,
    private val json: ObjectMapper,
    private val intake: Intake,
    private val profiles: DemoSession
) {
    @GetMapping("/session")
    fun current(session: HttpSession) = profiles.current(session)

    @PostMapping("/session", consumes = ["application/json"])
    fun select(@RequestBody input: SelectProfile, session: HttpSession): Session {
        require((input.profileId == null) != (input.fodselsnummer == null)) { "Velg én demoprofil." }
        val chosen = DemoProfiles.all.firstOrNull {
            it.id == input.profileId || input.fodselsnummer != null && it.fodselsnummer == input.fodselsnummer
        } ?: throw IllegalArgumentException("Ukjent demoprofil.")
        return profiles.select(session, chosen)
    }

    @PostMapping("/applications", consumes = ["application/json"])
    @ResponseStatus(HttpStatus.ACCEPTED)
    fun submit(
        session: HttpSession,
        @RequestHeader("X-Profile", required = false) expected: String?,
        @RequestHeader("X-Draft-Version", required = false) version: Long?,
        @RequestBody body: ByteArray
    ) = intake.accept(profiles.writer(session, expected), body, emptyList(), version)

    @PostMapping("/applications", consumes = ["multipart/form-data"])
    @ResponseStatus(HttpStatus.ACCEPTED)
    fun withPictures(
        session: HttpSession,
        @RequestHeader("X-Profile", required = false) expected: String?,
        @RequestHeader("X-Draft-Version", required = false) version: Long?,
        @RequestPart("application") body: ByteArray,
        @RequestPart("images", required = false) images: List<MultipartFile>?
    ) = intake.accept(profiles.writer(session, expected), body, images.orEmpty(), version)

    private fun applicant(session: HttpSession, expected: String?) =
        profiles.writer(session, expected).takeUnless { it.officer() }?.id ?: throw ForbiddenAction()

    private fun StoredDraft.dto() = this@Portal.json.readValue(this.json, Draft::class.java)
        .copy(version = version, updatedAt = updatedAt)

    @GetMapping("/draft")
    fun load(session: HttpSession, @RequestHeader("X-Profile", required = false) expected: String?) =
        drafts.read(applicant(session, expected))?.dto() ?: Draft(0, 0, emptyMap(), emptyList())

    @PutMapping("/draft")
    fun save(
        session: HttpSession,
        @RequestHeader("X-Profile", required = false) expected: String?,
        @RequestBody draft: Draft
    ): Draft {
        val id = applicant(session, expected)
        require(draft.step in 0..3 && draft.version >= 0 && draft.images.size <= 3) { "Ugyldig utkast." }
        require(draft.fields.size <= 30 && draft.fields.all { (name, value) ->
            name.matches(Regex("[a-zA-Z]{1,40}")) && if (name == "ages")
                value.isArray && value.size() <= 30 && value.all { it.isTextual && it.asText().length <= 8 }
            else value.isTextual && value.asText().length <= 4000
        } && !json.writeValueAsString(draft.fields).contains("\\u0000")) { "Kontroller feltene i utkastet." }
        draft.images.forEach { Images.decode(it) }
        return try {
            drafts.save(id, draft.version, json.writeValueAsString(draft)).dto()
        } catch (_: OptimisticLockingFailureException) {
            throw DraftConflict()
        }
    }

    @DeleteMapping("/draft")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun discard(
        session: HttpSession,
        @RequestHeader("X-Profile", required = false) expected: String?,
        @RequestParam version: Long
    ) {
        if (!drafts.delete(applicant(session, expected), version)) throw DraftConflict()
    }
}

class DraftConflict : RuntimeException()
