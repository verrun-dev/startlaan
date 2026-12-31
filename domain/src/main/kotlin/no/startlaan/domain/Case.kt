package no.startlaan.domain

import java.time.Instant

enum class Status { RECEIVED, IN_REVIEW, AWAITING_REPLY, REPLIED }
enum class EntryType { SUBMITTED, REVIEW_STARTED, QUESTION, REPLY, INTERNAL_NOTE }

data class Household(val adults: Int, val children: Int, val housing: String,
                     val address: String = "", val childAges: List<Int> = emptyList())
data class Finances(val income: Long, val expenses: Long, val debt: Long, val requested: Long, val savings: Long = 0)
data class JournalEntry(val type: EntryType, val author: String, val text: String, val at: Instant)

data class LoanCase(
    val id: String,
    val municipality: String,
    val applicantId: String,
    val applicantName: String,
    val household: Household,
    val finances: Finances,
    val motivation: String,
    val status: Status,
    val journal: List<JournalEntry>,
    val version: Long? = null,
    val extraInformation: String = ""
)

interface CaseStore {
    fun nextId(year: Int): String
    fun insert(item: LoanCase): LoanCase
    fun update(item: LoanCase): LoanCase
    fun find(id: String): LoanCase?
    fun forMunicipality(municipality: String): List<LoanCase>
    fun forApplicant(applicantId: String): List<LoanCase>
}
