package no.startlaan.persistence

import no.startlaan.domain.CaseFlow
import no.startlaan.domain.EntryType
import no.startlaan.domain.Finances
import no.startlaan.domain.Household
import no.startlaan.domain.JournalEntry
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.time.Instant

class CaseRecordTest {
    @Test
    fun mappingPreservesHouseholdAndOrdersJournalByAppendSequence() {
        val time = Instant.parse("2026-01-08T00:00:00.123456Z")
        val item = CaseFlow.submit(
            "case", "Bergen", "demo", "Søker", Household(2, 2, "Leier", "Vei 1", listOf(6, 11)),
            Finances(25000, 15000, 2000, 1000000, 70000), "Nær skolen", time
        ).copy(extraInformation = "Kort skolevei")
        val note = JournalEntry(EntryType.INTERNAL_NOTE, "Kontor", "Tilbakedatert", time.minusSeconds(20))
        val withNote = item.copy(journal = item.journal + note)
        val record = withNote.record()
        assertEquals(listOf(1, 2), record.journal.map { it.ordinal })
        assertEquals(withNote, record.domain())
    }
}
