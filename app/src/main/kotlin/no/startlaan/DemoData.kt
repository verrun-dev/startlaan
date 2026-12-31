package no.startlaan

import no.startlaan.domain.*
import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.context.annotation.Profile
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.ZonedDateTime

@Component
@Profile("!portal")
@ConditionalOnProperty(name = ["demo.seed"], havingValue = "true")
class DemoData(private val store: CaseStore, private val clock: Clock) : ApplicationRunner {
    @Transactional
    override fun run(args: ApplicationArguments) {
        if (DemoProfiles.officers.any { store.forMunicipality(it.municipality).isNotEmpty() }) return
        val values = listOf(2450L, 1850L, 3200L, 2100L, 2750L, 1590L, 2080L, 2250L, 1950L, 2500L, 1890L, 2400L)
        val statuses = listOf(
            Status.RECEIVED, Status.REPLIED, Status.IN_REVIEW, Status.AWAITING_REPLY, Status.RECEIVED,
            Status.IN_REVIEW, Status.AWAITING_REPLY, Status.REPLIED, Status.RECEIVED, Status.IN_REVIEW,
            Status.RECEIVED, Status.AWAITING_REPLY
        )
        val reasons = listOf(
            "Vi leier i dag og vil gjerne kjøpe en bolig i nærheten av skolen og familien.",
            "Jeg ønsker et mer stabilt boforhold når leiekontrakten går ut til våren.",
            "Vi trenger en bolig med bedre plass og kortere vei til jobb."
        )
        val now = ZonedDateTime.now(clock).withSecond(0).withNano(0)
        for (i in DemoProfiles.residents.indices.reversed()) {
            val person = DemoProfiles.residents[i]
            val received = now.minusDays(i.toLong()).minusMinutes(28 + i * 13L)
            var item = CaseFlow.submit(
                store.nextId(received.year), person.municipality, person.id, person.name,
                Household(1 + i % 2, (i + 2) % 4, "Leier privat"),
                Finances(34200 + i * 1730L, 16200 + i * 350L, 80000 + i * 15500L, values[i] * 1000),
                reasons[i % reasons.size], received.toInstant()
            )
            val officer = DemoProfiles.officers.first { it.municipality == person.municipality }
            fun add(type: EntryType, text: String, hours: Long) {
                val sender = if (type == EntryType.REPLY) person else officer
                item = CaseFlow.act(item, sender.officer(), sender.name, type, text, received.plusHours(hours).toInstant())
            }
            if (statuses[i] != Status.RECEIVED) add(EntryType.REVIEW_STARTED, "", 1)
            if (statuses[i] in listOf(Status.AWAITING_REPLY, Status.REPLIED)) {
                add(EntryType.QUESTION, "Er strøm og internett inkludert i utgiftene du har oppgitt?", 3)
            }
            if (statuses[i] == Status.REPLIED) add(EntryType.REPLY, "Ja, begge deler er inkludert i beløpet.", 6)
            store.insert(item)
        }
    }
}
