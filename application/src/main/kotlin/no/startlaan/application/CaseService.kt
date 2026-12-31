package no.startlaan.application

import no.startlaan.domain.*
import java.time.Clock

enum class Role { OFFICER, APPLICANT }

data class Profile(val id: String, val name: String, val municipality: String, val role: Role, val fodselsnummer: String? = null) {
    fun officer() = role == Role.OFFICER
}

data class NewEvent(val type: EntryType, val text: String, val version: Long)
class UnknownCase : RuntimeException()
class StaleCase : RuntimeException()

class CaseService(
    private val store: CaseStore,
    private val contacts: ContactPort,
    private val documents: DocumentStore,
    private val identity: (String) -> String?,
    private val clock: Clock
) {
    fun list(actor: Profile): List<LoanCase> {
        val cases = if (actor.officer()) store.forMunicipality(actor.municipality)
                    else store.forApplicant(actor.id)
        return cases.map { it.visibleTo(actor) }.sortedByDescending { it.journal.first().at }
    }

    fun detail(actor: Profile, id: String) = authorized(actor, id).visibleTo(actor)

    fun pictures(actor: Profile, id: String) = documents.list(authorized(actor, id).id)

    fun picture(actor: Profile, id: String, index: Int) =
        documents.load(authorized(actor, id).id, index) ?: throw UnknownCase()

    fun contact(actor: Profile, id: String): Contact? {
        if (!actor.officer()) throw ForbiddenAction()
        val applicant = authorized(actor, id).applicantId
        return identity(applicant)?.let(contacts::lookup)
    }

    fun record(actor: Profile, id: String, event: NewEvent): LoanCase {
        val current = authorized(actor, id)
        if (event.version != current.version) throw StaleCase()
        val changed = CaseFlow.act(current, actor.officer(), actor.name, event.type, event.text, clock.instant())
        return store.update(changed).visibleTo(actor)
    }

    private fun authorized(actor: Profile, id: String) = store.find(id)?.takeIf {
        if (actor.officer()) it.municipality == actor.municipality else it.applicantId == actor.id
    } ?: throw UnknownCase()

    // Keep the full history for persistence, filter only the read model.
    private fun LoanCase.visibleTo(actor: Profile) = if (actor.officer()) this else
        copy(journal = journal.filterNot { it.type == EntryType.INTERNAL_NOTE })
}
