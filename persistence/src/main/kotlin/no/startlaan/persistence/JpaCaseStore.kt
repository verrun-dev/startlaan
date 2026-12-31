package no.startlaan.persistence

import no.startlaan.domain.CaseStore
import no.startlaan.domain.LoanCase
import org.springframework.data.jpa.repository.EntityGraph
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.orm.ObjectOptimisticLockingFailureException
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional

interface CaseRecords : JpaRepository<CaseRecord, String> {
    @Query(value = "select nextval('case_number')", nativeQuery = true)
    fun nextNumber(): Long

    @EntityGraph(attributePaths = ["journal"])
    fun findByIdIs(id: String): CaseRecord?

    @EntityGraph(attributePaths = ["journal"])
    fun findByMunicipality(municipality: String): List<CaseRecord>

    @EntityGraph(attributePaths = ["journal"])
    fun findByApplicantId(applicantId: String): List<CaseRecord>
}

@Repository
@Transactional(readOnly = true)
class JpaCaseStore(private val records: CaseRecords) : CaseStore {
    @Transactional
    override fun nextId(year: Int) = "SL-$year-${records.nextNumber()}"

    override fun find(id: String) = records.findByIdIs(id)?.domain()

    override fun forMunicipality(municipality: String) =
        records.findByMunicipality(municipality).map { it.domain() }

    override fun forApplicant(applicantId: String) =
        records.findByApplicantId(applicantId).map { it.domain() }

    @Transactional
    override fun insert(item: LoanCase): LoanCase {
        require(item.version == null && item.journal.isNotEmpty())
        return records.saveAndFlush(item.record()).domain()
    }

    @Transactional
    override fun update(item: LoanCase): LoanCase {
        val record = records.findByIdIs(item.id)
        if (record == null || record.version != item.version) {
            throw ObjectOptimisticLockingFailureException(CaseRecord::class.java, item.id)
        }
        val previous = record.domain()
        val count = previous.journal.size
        require(item.journal.size > count && item.journal.take(count) == previous.journal) {
            "Tidligere journalposter kan ikke endres eller slettes."
        }
        require(item.copy(status = previous.status, journal = previous.journal) == previous) {
            "Den innsendte søknaden kan ikke endres."
        }

        // Flush the version check before allocating the next journal ordinal.
        // entryCount also advances the version for notes that leave status unchanged.
        record.status = item.status
        record.entryCount = item.journal.size
        records.flush()
        record.append(item.journal.drop(count))
        records.flush()
        return record.domain()
    }
}
