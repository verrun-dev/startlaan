package no.startlaan.domain

import java.time.Instant
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class CaseFlowTest {
    private val at = Instant.parse("2026-06-10T10:00:00Z")
    private val household = Household(1, 0, " Leier ")
    private val finances = Finances(30_000, 15_000, 0, 2_100_000)

    private fun submit(h: Household = household, f: Finances = finances, why: String = " Ønsker egen bolig. ") =
        CaseFlow.submit("SL-2026-1", "Trondheim", "A1", "Nora", h, f, why, at)

    @Test
    fun `innsending journalfører mottak og normaliserer fritekst`() {
        val item = submit()
        assertEquals(Status.RECEIVED, item.status)
        assertEquals("Leier", item.household.housing)
        assertEquals("Ønsker egen bolig.", item.motivation)
        assertEquals(listOf(JournalEntry(EntryType.SUBMITTED, "Nora", "Søknad mottatt.", at)), item.journal)
    }

    @Test
    fun `ny dialog etter svar beholder journal og lar lagringsadapteren håndtere versjon`() {
        val original = submit().copy(version = 4L)
        val started = CaseFlow.act(original, true, "Kari", EntryType.REVIEW_STARTED, "", at.plusSeconds(1))
        val question = CaseFlow.act(started, true, "Kari", EntryType.QUESTION, "Hva er husleien?", at.plusSeconds(2))
        val reply = CaseFlow.act(question, false, "Nora", EntryType.REPLY, " 9500 kr ", at.plusSeconds(3))
        val followUp = CaseFlow.act(reply, true, "Kari", EntryType.QUESTION, "Inkludert strøm?", at.plusSeconds(4))

        assertEquals(Status.IN_REVIEW, started.status)
        assertEquals(Status.AWAITING_REPLY, question.status)
        assertEquals(Status.REPLIED, reply.status)
        assertEquals(Status.AWAITING_REPLY, followUp.status)
        assertEquals(original.version, followUp.version)
        assertEquals(1, original.journal.size)
        assertEquals(reply.journal, followUp.journal.dropLast(1))
        assertEquals(5, followUp.journal.size)
        assertEquals(JournalEntry(EntryType.REPLY, "Nora", "9500 kr", at.plusSeconds(3)), followUp.journal[3])
    }

    @Test
    fun `interne notater endrer aldri status`() {
        for (status in Status.entries) {
            val item = submit().copy(status = status)
            val noted = CaseFlow.act(item, true, "Kari", EntryType.INTERNAL_NOTE, "Les vedlegget.", at)
            assertEquals(status, noted.status)
            assertEquals(EntryType.INTERNAL_NOTE, noted.journal.last().type)
        }
    }

    @Test
    fun `ingen kan sende inn på nytt og rollene kan ikke overta hverandres handlinger`() {
        val item = submit()
        for (type in EntryType.entries) {
            if (type != EntryType.REPLY) {
                assertThrows(ForbiddenAction::class.java) { CaseFlow.act(item, false, "Nora", type, "Test", at) }
            }
            if (type == EntryType.SUBMITTED || type == EntryType.REPLY) {
                assertThrows(ForbiddenAction::class.java) { CaseFlow.act(item, true, "Kari", type, "Test", at) }
            }
        }
    }

    @Test
    fun `handlinger avvises utenfor riktig fase`() {
        val allowed = mapOf(
            EntryType.REVIEW_STARTED to setOf(Status.RECEIVED),
            EntryType.QUESTION to setOf(Status.IN_REVIEW, Status.REPLIED),
            EntryType.REPLY to setOf(Status.AWAITING_REPLY)
        )
        for ((type, statuses) in allowed) {
            for (status in Status.entries - statuses) {
                val item = submit().copy(status = status)
                assertThrows(IllegalStateException::class.java) {
                    CaseFlow.act(item, type != EntryType.REPLY, "Test", type, "Test", at)
                }
            }
        }
    }

    @Test
    fun `ugyldige antall og beløp avvises`() {
        for (h in listOf(household.copy(adults = 0), household.copy(adults = 21),
            household.copy(children = -1), household.copy(children = 31))) {
            assertThrows(IllegalArgumentException::class.java) { submit(h = h) }
        }
        for (f in listOf(finances.copy(requested = 0), finances.copy(requested = 1_000_000_000),
            finances.copy(income = -1), finances.copy(expenses = -1), finances.copy(debt = -1))) {
            assertThrows(IllegalArgumentException::class.java) { submit(f = f) }
        }
    }

    @Test
    fun `tom for lang eller ugyldig tekst avvises`() {
        for (invalid in listOf("  ", "x".repeat(2001), "tekst\u0000verdi")) {
            assertThrows(IllegalArgumentException::class.java) { submit(why = invalid) }
            assertThrows(IllegalArgumentException::class.java) {
                CaseFlow.act(submit(), true, "Kari", EntryType.INTERNAL_NOTE, invalid, at)
            }
        }
        assertThrows(IllegalArgumentException::class.java) { submit(h = household.copy(housing = "x".repeat(101))) }
    }
}
