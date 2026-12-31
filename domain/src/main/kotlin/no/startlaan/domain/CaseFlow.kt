package no.startlaan.domain

import java.time.Instant

class ForbiddenAction : RuntimeException("Rollen din kan ikke utføre denne handlingen.")

object CaseFlow {
    private const val MAX_NOK = 999_999_999L

    fun submit(
        id: String,
        municipality: String,
        applicantId: String,
        applicantName: String,
        household: Household,
        finances: Finances,
        motivation: String,
        at: Instant
    ): LoanCase {
        require(household.adults in 1..20) { "Oppgi mellom 1 og 20 voksne." }
        require(household.children in 0..30) { "Oppgi mellom 0 og 30 barn." }
        require(finances.income in 0L..MAX_NOK) { "Oppgi inntekt fra 0 til 999 999 999 kr." }
        require(finances.expenses in 0L..MAX_NOK) { "Oppgi utgifter fra 0 til 999 999 999 kr." }
        require(finances.debt in 0L..MAX_NOK) { "Oppgi gjeld fra 0 til 999 999 999 kr." }
        require(finances.requested in 1L..MAX_NOK) { "Oppgi et lånebeløp fra 1 til 999 999 999 kr." }
        val received = JournalEntry(EntryType.SUBMITTED, applicantName, "Søknad mottatt.", at)
        return LoanCase(
            id, municipality, applicantId, applicantName,
            household.copy(housing = checkedText(household.housing, "Bosituasjon", 100)),
            finances, checkedText(motivation, "Begrunnelse"),
            Status.RECEIVED, listOf(received)
        )
    }

    fun act(
        item: LoanCase,
        officer: Boolean,
        author: String,
        type: EntryType,
        text: String,
        at: Instant
    ): LoanCase {
        val next = when (type) {
            EntryType.SUBMITTED -> throw ForbiddenAction()
            EntryType.REVIEW_STARTED -> {
                if (!officer) throw ForbiddenAction()
                check(item.status == Status.RECEIVED) { "Saksbehandlingen har allerede startet." }
                Status.IN_REVIEW
            }
            EntryType.QUESTION -> {
                if (!officer) throw ForbiddenAction()
                check(item.status == Status.IN_REVIEW || item.status == Status.REPLIED) {
                    "Start saksbehandlingen eller vent på svar før du sender et nytt spørsmål."
                }
                Status.AWAITING_REPLY
            }
            EntryType.REPLY -> {
                if (officer) throw ForbiddenAction()
                check(item.status == Status.AWAITING_REPLY) { "Du har ingen ubesvarte spørsmål i denne saken." }
                Status.REPLIED
            }
            EntryType.INTERNAL_NOTE -> {
                if (!officer) throw ForbiddenAction()
                item.status
            }
        }
        val message = if (type == EntryType.REVIEW_STARTED) "Saksbehandling startet." else checkedText(text, "Tekst")
        val entry = JournalEntry(type, author, message, at)
        return item.copy(status = next, journal = item.journal + entry)
    }

    private fun checkedText(value: String, field: String, max: Int = 2000): String {
        val trimmed = value.trim()
        require(trimmed.length in 1..max) { "$field må inneholde mellom 1 og $max tegn." }
        require(trimmed.none { it.isISOControl() && it !in "\r\n\t" }) { "$field inneholder ugyldige tegn." }
        return trimmed
    }
}
