package no.startlaan.application

import no.startlaan.domain.*
import java.time.Instant

data class Application(
    val household: Household,
    val finances: Finances,
    val motivation: String,
    val extraInformation: String = ""
) {
    fun toCase(actor: Profile, id: String, at: Instant): LoanCase {
        if (actor.officer()) throw ForbiddenAction()
        require(household.address.length <= 200 && '\u0000' !in household.address) { "Kontroller adressen." }
        require(household.childAges.isEmpty() ||
            (household.childAges.size == household.children && household.childAges.all { it in 0..17 })) {
            "Oppgi alder mellom 0 og 17 år for hvert barn."
        }
        require(finances.savings in 0L..999_999_999L) { "Kontroller sparebeløpet." }
        require(extraInformation.length <= 3000 && '\u0000' !in extraInformation) {
            "Tilleggsopplysninger kan inneholde opptil 3000 tegn."
        }
        return CaseFlow.submit(id, actor.municipality, actor.id, actor.name, household, finances, motivation, at)
            .copy(extraInformation = extraInformation.trim())
    }
}
