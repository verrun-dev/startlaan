package no.startlaan.persistence

import jakarta.persistence.CascadeType
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.FetchType
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import jakarta.persistence.OneToMany
import jakarta.persistence.OrderBy
import jakarta.persistence.Table
import jakarta.persistence.Version
import no.startlaan.domain.EntryType
import no.startlaan.domain.Finances
import no.startlaan.domain.Household
import no.startlaan.domain.JournalEntry
import no.startlaan.domain.LoanCase
import no.startlaan.domain.Status
import org.hibernate.annotations.Immutable
import java.time.Instant
import java.time.temporal.ChronoUnit

@Entity
@Table(name = "loan_case")
open class CaseRecord(
    @Id open var id: String,
    open var municipality: String,
    open var applicantId: String,
    open var applicantName: String,
    open var adults: Int,
    open var children: Int,
    open var housing: String,
    open var address: String,
    open var childAges: IntArray,
    open var income: Long,
    open var expenses: Long,
    open var debt: Long,
    open var requested: Long,
    open var savings: Long,
    open var motivation: String,
    open var extraInformation: String,
    @Enumerated(EnumType.STRING) open var status: Status,
    open var entryCount: Int
) {
    @Version
    open var version: Long? = null

    @OneToMany(mappedBy = "caseFile", cascade = [CascadeType.PERSIST])
    @OrderBy("ordinal ASC")
    open var journal: MutableList<JournalRecord> = mutableListOf()

    fun append(entries: List<JournalEntry>) {
        for (entry in entries) {
            val timestamp = entry.at.truncatedTo(ChronoUnit.MICROS)
            journal.add(JournalRecord(this, journal.size + 1, entry.type, entry.author, entry.text, timestamp))
        }
    }

    fun domain() = LoanCase(
        id, municipality, applicantId, applicantName,
        Household(adults, children, housing, address, childAges.toList()),
        Finances(income, expenses, debt, requested, savings),
        motivation, status, journal.map { it.domain() }, version, extraInformation
    )
}

fun LoanCase.record() = CaseRecord(
    id, municipality, applicantId, applicantName,
    household.adults, household.children, household.housing, household.address, household.childAges.toIntArray(),
    finances.income, finances.expenses, finances.debt, finances.requested, finances.savings,
    motivation, extraInformation, status, journal.size
).also { it.append(journal) }

@Entity
@Immutable
@Table(name = "journal_entry")
open class JournalRecord(
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "case_id")
    open var caseFile: CaseRecord,
    open var ordinal: Int,
    @Enumerated(EnumType.STRING) open var type: EntryType,
    open var author: String,
    open var message: String,
    open var recordedAt: Instant
) {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    open var id: Long? = null

    fun domain() = JournalEntry(type, author, message, recordedAt)
}
