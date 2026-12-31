package no.startlaan

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DemoProfilesTest {
    @Test
    fun profilesAreFictionalAndDistinct() {
        val numbers = DemoProfiles.residents.map { requireNotNull(DemoProfiles.identifier(it.id)) }
        assertTrue(numbers.all { it.matches(Regex("32[0-9]{9}")) })
        assertEquals(numbers.size, numbers.distinct().size)
        assertEquals(DemoProfiles.all.size, DemoProfiles.all.map { it.id }.distinct().size)
    }

    @Test
    fun everyMunicipalityHasAnOfficerAndResidents() {
        val towns = DemoProfiles.officers.map { it.municipality }
        assertEquals(towns.toSet(), DemoProfiles.residents.map { it.municipality }.toSet())
        assertTrue(towns.size >= 2)
        assertTrue(DemoProfiles.officers.all { it.officer() && it.fodselsnummer == null })
    }
}
