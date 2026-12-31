package no.startlaan.intake

import com.fasterxml.jackson.databind.DeserializationFeature
import com.fasterxml.jackson.databind.ObjectMapper
import no.startlaan.application.Application
import no.startlaan.application.Profile
import no.startlaan.application.StaleCase
import no.startlaan.domain.DraftStore
import no.startlaan.domain.SubmissionIds
import no.startlaan.domain.CaseStore
import java.security.MessageDigest
import no.startlaan.domain.ForbiddenAction
import org.springframework.kafka.core.KafkaTemplate
import org.springframework.kafka.config.TopicBuilder
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.stereotype.Service
import org.springframework.web.multipart.MultipartFile
import java.time.Clock
import java.time.Instant
import java.time.Year
import java.util.concurrent.TimeUnit

const val TOPIC = "startlaan.soknader.v1"
const val FAILED = "startlaan.soknader.feil.v1"

@Configuration
class Topics {
    @Bean fun applications() = topic(TOPIC)
    @Bean fun rejected() = topic(FAILED)

    private fun topic(name: String) = TopicBuilder.name(name).partitions(1).replicas(1)
        .config("max.message.bytes", "5242880").build()
}

data class Submission(
    val id: String,
    val applicantId: String,
    val submittedAt: Instant,
    val application: Application,
    val images: List<EncodedImage> = emptyList(),
    val draftVersion: Long? = null
) {
    override fun toString() = "Submission($id)"
}

data class Accepted(val id: String)
class ReceiptPending : RuntimeException()

@Service
class Intake(
    private val producer: KafkaTemplate<String, String>,
    private val json: ObjectMapper,
    private val store: CaseStore,
    private val drafts: DraftStore,
    private val references: SubmissionIds,
    private val clock: Clock
) {
    // Only the incoming application contract is tolerant. Other API commands stay strict.
    private val reader = json.readerFor(Application::class.java)
        .without(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)

    fun accept(actor: Profile, raw: ByteArray, uploads: List<MultipartFile>, draftVersion: Long?): Accepted {
        if (actor.officer()) throw ForbiddenAction()
        require(raw.size <= 65536) { "Søknadsteksten er for stor." }
        require(uploads.size <= 3) { "Du kan legge ved opptil tre bilder." }
        val form = try {
            reader.readValue<Application>(raw)
        } catch (_: java.io.IOException) {
            null
        } ?: throw IllegalArgumentException("Kontroller søknadsfeltene og bruk hele kroner.")
        val at = clock.instant()
        val proposed = store.nextId(Year.now(clock).value)
        form.toCase(actor, proposed, at)
        val images = uploads.map { Images.encode(it.contentType, it.bytes) }
        val id = if (draftVersion == null) proposed else {
            val bytes = json.writeValueAsBytes(listOf(form, images))
            val digest = java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes))
            // A retry may arrive after registration removed the original draft.
            val existing = references.existing(actor.id, draftVersion, digest)
            if (existing != null && store.find(existing)?.applicantId == actor.id) return Accepted(existing)
            if (drafts.read(actor.id)?.version != draftVersion) {
                if (existing != null && store.find(existing)?.applicantId == actor.id) return Accepted(existing)
                throw StaleCase()
            }
            existing ?: references.reserve(actor.id, draftVersion, proposed, digest) ?: throw StaleCase()
        }
        val event = Submission(id, actor.id, at, form, images, draftVersion)
        val payload = json.writeValueAsString(event)
        try {
            producer.send(TOPIC, id, payload).get(12, TimeUnit.SECONDS)
        } catch (e: Exception) {
            if (e is InterruptedException) Thread.currentThread().interrupt()
            throw ReceiptPending()
        }
        return Accepted(id)
    }
}
