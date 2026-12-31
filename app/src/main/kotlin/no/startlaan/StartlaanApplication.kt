package no.startlaan

import no.startlaan.application.CaseService
import no.startlaan.domain.CaseStore
import no.startlaan.domain.ContactPort
import no.startlaan.domain.DocumentStore
import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication
import org.springframework.context.annotation.Bean
import java.time.Clock
import java.time.ZoneId

@SpringBootApplication
class StartlaanApplication {
    @Bean
    fun clock(): Clock = Clock.system(ZoneId.of("Europe/Oslo"))

    @Bean
    fun caseService(store: CaseStore, contacts: ContactPort, documents: DocumentStore, clock: Clock) =
        CaseService(store, contacts, documents, DemoProfiles::identifier, clock)
}

fun main(args: Array<String>) {
    runApplication<StartlaanApplication>(*args)
}
