package no.startlaan

import com.fasterxml.jackson.databind.DeserializationFeature
import com.fasterxml.jackson.databind.ObjectMapper
import no.startlaan.domain.CaseStore
import no.startlaan.domain.DocumentStore
import no.startlaan.domain.DraftStore
import no.startlaan.intake.*
import org.apache.kafka.clients.consumer.ConsumerRecord
import org.apache.kafka.clients.producer.ProducerRecord
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Profile
import org.springframework.kafka.annotation.KafkaListener
import org.springframework.kafka.core.KafkaTemplate
import org.springframework.kafka.listener.DefaultErrorHandler
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import org.springframework.util.backoff.FixedBackOff
import java.util.concurrent.TimeUnit

@Component
@Profile("!portal")
class Registration(json: ObjectMapper, private val cases: CaseStore, private val pictures: DocumentStore,
                   private val drafts: DraftStore) {
    private val reader = json.readerFor(Submission::class.java)
        .without(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)

    // PostgreSQL commits before the Kafka offset. Re-delivery after a crash is harmless.
    @KafkaListener(topics = [TOPIC])
    @Transactional
    fun receive(record: ConsumerRecord<String, String>) {
        val event: Submission = reader.readValue(record.value())
        require(record.key() == event.id && event.id.matches(Regex("SL-[0-9]{4}-[0-9]{4,16}")))
        require(event.images.size <= 3)
        val applicant = DemoProfiles.residents.first { it.id == event.applicantId }
        val item = event.application.toCase(applicant, event.id, event.submittedAt)
        cases.find(item.id)?.let {
            require(it.applicantId == item.applicantId)
            return
        }
        val files = event.images.map(Images::decode)
        cases.insert(item)
        pictures.save(item.id, files)
        event.draftVersion?.let { drafts.delete(applicant.id, it) }
    }
}

@Configuration
@Profile("!portal")
class Recovery {
    @Bean
    fun failedSubmissions(template: KafkaTemplate<String, String>) =
        DefaultErrorHandler({ record, exception ->
            val message = ProducerRecord(FAILED, record.key() as String?, record.value() as String?)
            val cause = generateSequence<Throwable>(exception) { it.cause }.last()
            message.headers().add("reason", cause.javaClass.simpleName.toByteArray())
            template.send(message).get(12, TimeUnit.SECONDS)
        }, FixedBackOff(500, 2))
}
