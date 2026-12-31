package no.startlaan.persistence

import no.startlaan.domain.CaseImage
import no.startlaan.domain.CaseStore
import no.startlaan.domain.DocumentStore
import no.startlaan.domain.DraftStore
import no.startlaan.domain.EntryType
import no.startlaan.domain.Finances
import no.startlaan.domain.Household
import no.startlaan.domain.JournalEntry
import no.startlaan.domain.LoanCase
import no.startlaan.domain.PictureInfo
import no.startlaan.domain.Status
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.autoconfigure.EnableAutoConfiguration
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Import
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.dao.InvalidDataAccessApiUsageException
import org.springframework.dao.OptimisticLockingFailureException
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.transaction.support.TransactionTemplate
import org.testcontainers.containers.PostgreSQLContainer
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import java.time.Instant

@Configuration(proxyBeanMethods = false)
@EnableAutoConfiguration
@Import(JpaCaseStore::class, JdbcDocumentStore::class, JdbcDraftStore::class)
class PersistenceTestConfiguration

@Testcontainers
@SpringBootTest(
    classes = [PersistenceTestConfiguration::class],
    webEnvironment = SpringBootTest.WebEnvironment.NONE,
    properties = ["spring.sql.init.mode=always", "spring.jpa.hibernate.ddl-auto=validate"]
)
class JpaCaseStoreTest @Autowired constructor(
    private val store: CaseStore,
    private val documents: DocumentStore,
    private val drafts: DraftStore,
    private val transaction: TransactionTemplate,
    private val jdbc: JdbcTemplate
) {
    companion object {
        @Container
        @JvmField
        val postgres = PostgreSQLContainer<Nothing>("postgres:17-alpine")

        @JvmStatic
        @DynamicPropertySource
        fun connection(registry: DynamicPropertyRegistry) {
            registry.add("spring.datasource.url", postgres::getJdbcUrl)
            registry.add("spring.datasource.username", postgres::getUsername)
            registry.add("spring.datasource.password", postgres::getPassword)
        }
    }

    private val time = Instant.parse("2026-10-25T01:30:00.123456Z")

    private fun application(applicant: String, town: String = "Testvik") = LoanCase(
        id = store.nextId(2026),
        municipality = town,
        applicantId = applicant,
        applicantName = "Ada Ødegård",
        household = Household(2, 3, "Leier bolig"),
        finances = Finances(720000, 25000, 200000, 2500000),
        motivation = "Vi trenger en bolig nær skolen.",
        status = Status.RECEIVED,
        journal = listOf(JournalEntry(EntryType.SUBMITTED, "Ada Ødegård", "Sendt", time))
    )

    private fun LoanCase.note(text: String) = copy(
        journal = journal + JournalEntry(EntryType.INTERNAL_NOTE, "Ola", text, time)
    )

    @Test
    fun `round trip retains household finances timestamps and journal`() {
        val item = application("person-1").copy(
            household = Household(2, 3, "Leier bolig", "Testveien 1", listOf(8, 3, 3)),
            finances = Finances(720000, 25000, 200000, 2500000, savings = 123456),
            extraInformation = "Tilleggsinformasjon om husstanden."
        )
        assertTrue(item.id.matches(Regex("SL-2026-[0-9]+")))
        assertNotEquals(item.id, store.nextId(2026))
        store.insert(item)
        assertEquals(item.copy(version = 0L), store.find(item.id))
    }

    @Test
    fun `list queries select the right municipality and applicant`() {
        val first = store.insert(application("person-2", "Østvik"))
        val second = store.insert(application("person-3", "Østvik"))
        val other = store.insert(application("person-2", "Vestvik"))
        assertEquals(setOf(first, second), store.forMunicipality("Østvik").toSet())
        assertEquals(setOf(first, other), store.forApplicant("person-2").toSet())
        assertTrue(store.forMunicipality("Ingensteds").isEmpty())
    }

    @Test
    fun `equal timestamps preserve order and existing journal row identity`() {
        val original = store.insert(application("person-4"))
        fun firstId() = jdbc.queryForObject(
            "select id from journal_entry where case_id = ? and ordinal = 1",
            Long::class.java, original.id
        )
        val submittedId = firstId()
        val review = original.copy(
            status = Status.IN_REVIEW,
            journal = original.journal + JournalEntry(EntryType.REVIEW_STARTED, "Ola", "Startet", time)
        )
        val change = review.note("Første merknad").note("Andre merknad")
        val saved = store.update(change)
        assertEquals(original.version!! + 1, saved.version)
        assertEquals(change.copy(version = saved.version), store.find(saved.id))
        assertEquals(submittedId, firstId())
    }

    @Test
    fun `a note alone advances the version and prevents a stale write`() {
        val original = store.insert(application("person-5"))
        val saved = store.update(original.note("Fra første fane"))
        assertEquals(1L, saved.version)
        assertThrows(OptimisticLockingFailureException::class.java) {
            store.update(original.note("Fra andre fane"))
        }
        assertEquals(saved, store.find(original.id))
    }

    @Test
    fun `replacing history or rewriting the submitted application rolls back`() {
        val saved = store.insert(application("person-6"))
        val changed = saved.copy(journal = listOf(saved.journal.single().copy(text = "Omskrevet")))
        assertThrows(InvalidDataAccessApiUsageException::class.java) { store.update(changed.note("Merknad")) }
        assertThrows(InvalidDataAccessApiUsageException::class.java) {
            store.update(saved.copy(municipality = "Feilvik").note("Merknad"))
        }
        assertEquals(saved, store.find(saved.id))
    }

    @Test
    fun `pictures retain byte order and are located by both case and index`() {
        val first = store.insert(application("person-7"))
        val other = store.insert(application("person-8"))
        val jpeg = CaseImage("image/jpeg", byteArrayOf(-1, 0, 34, 0))
        val png = CaseImage("image/png", byteArrayOf(9, 1, 8))
        documents.save(first.id, listOf(jpeg, png))
        documents.save(other.id, listOf(png))

        assertEquals(listOf(PictureInfo(0, "image/jpeg", 4), PictureInfo(1, "image/png", 3)),
            documents.list(first.id))
        assertArrayEquals(jpeg.bytes, documents.load(first.id, 0)!!.bytes)
        assertArrayEquals(png.bytes, documents.load(other.id, 0)!!.bytes)
        assertEquals("image/png", documents.load(first.id, 1)!!.contentType)
        assertNull(documents.load(other.id, 1))
        assertNull(documents.load(first.id, -1))
    }

    @Test
    fun `an invalid picture rolls back the submission and every prior picture`() {
        val item = application("person-9")
        val pictures = listOf(CaseImage("image/jpeg", byteArrayOf(1)), CaseImage("image/png", byteArrayOf()))
        assertThrows(DataIntegrityViolationException::class.java) {
            transaction.executeWithoutResult {
                store.insert(item)
                documents.save(item.id, pictures)
            }
        }
        assertNull(store.find(item.id))
        assertTrue(documents.list(item.id).isEmpty())
    }

    @Test
    fun `a draft retains nested JSON and images privately for each applicant`() {
        val payload = """{"household":{"address":"Østveien 8"},"images":[{"base64":"AAECAw=="}]}"""
        val first = drafts.save("person-10", 0, payload)
        assertTrue(first.version > 0)
        assertEquals(first, drafts.read("person-10"))
        assertEquals(true, jdbc.queryForObject(
            "select cast(? as jsonb) = cast(? as jsonb)", Boolean::class.java, payload, first.json
        ))
        assertNull(drafts.read("person-11"))
        val second = drafts.save("person-11", 0, "{}")
        assertThrows(OptimisticLockingFailureException::class.java) {
            drafts.save("person-11", first.version, payload)
        }
        assertFalse(drafts.delete("person-11", first.version))
        assertEquals(second, drafts.read("person-11"))
        assertEquals(first, drafts.read("person-10"))
    }

    @Test
    fun `stale tabs cannot overwrite or remove a newer draft even after recreation`() {
        val id = "person-12"
        val first = drafts.save(id, 0, """{"step":1}""")
        assertThrows(OptimisticLockingFailureException::class.java) { drafts.save(id, 0, "{}") }
        val updated = drafts.save(id, first.version, """{"step":2}""")
        assertTrue(updated.version > first.version)
        assertThrows(OptimisticLockingFailureException::class.java) { drafts.save(id, first.version, "{}") }
        assertFalse(drafts.delete(id, first.version))
        assertEquals(updated, drafts.read(id))

        assertTrue(drafts.delete(id, updated.version))
        assertNull(drafts.read(id))
        assertFalse(drafts.delete(id, updated.version))
        assertThrows(OptimisticLockingFailureException::class.java) { drafts.save(id, updated.version, "{}") }
        assertNull(drafts.read(id))
        val recreated = drafts.save(id, 0, """{"step":3}""")
        assertTrue(recreated.version > updated.version)
        assertFalse(drafts.delete(id, updated.version))
        assertThrows(OptimisticLockingFailureException::class.java) { drafts.save(id, first.version, "{}") }
        assertEquals(recreated, drafts.read(id))
    }

    @Test
    fun `invalid JSON cannot corrupt a saved draft`() {
        val id = "person-13"
        val saved = drafts.save(id, 0, "{}")
        assertThrows(DataIntegrityViolationException::class.java) { drafts.save(id, saved.version, "{") }
        assertEquals(saved, drafts.read(id))
    }
}
