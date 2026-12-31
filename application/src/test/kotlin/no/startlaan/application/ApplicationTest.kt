package no.startlaan.application

import no.startlaan.domain.Finances
import no.startlaan.domain.ForbiddenAction
import no.startlaan.domain.Household
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import java.time.Instant

class ApplicationTest {
    private val actor = Profile("test", "Demo", "Bergen", Role.APPLICANT)
    private val form = Application(
        Household(1, 1, "Leier", childAges = listOf(17)),
        Finances(25000, 15000, 0, 1000000),
        "Søker bolig i nærmiljøet.",
        "  Nær skolen.  "
    )

    @Test
    fun registrationDerivesIdentityAndMunicipalityFromProfile() {
        val item = form.toCase(actor, "case", Instant.EPOCH)
        assertEquals(actor.id, item.applicantId)
        assertEquals(actor.municipality, item.municipality)
        assertEquals("Nær skolen.", item.extraInformation)
        assertThrows(ForbiddenAction::class.java) {
            form.toCase(actor.copy(role = Role.OFFICER), "case", Instant.EPOCH)
        }
    }

    @Test
    fun optionalAgesMustMatchTheHouseholdWhenProvided() {
        for (ages in listOf(listOf(-1), listOf(18), listOf(12, 13))) {
            assertThrows(IllegalArgumentException::class.java) {
                form.copy(household = form.household.copy(childAges = ages)).toCase(actor, "case", Instant.EPOCH)
            }
        }
        val withoutAges = form.copy(household = form.household.copy(childAges = emptyList()))
        assertEquals(1, withoutAges.toCase(actor, "case", Instant.EPOCH).household.children)
    }
}
