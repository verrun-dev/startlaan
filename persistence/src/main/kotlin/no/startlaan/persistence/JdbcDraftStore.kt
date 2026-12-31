package no.startlaan.persistence

import no.startlaan.domain.DraftStore
import no.startlaan.domain.StoredDraft
import org.springframework.dao.OptimisticLockingFailureException
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.RowMapper
import org.springframework.stereotype.Repository

@Repository
class JdbcDraftStore(private val jdbc: JdbcTemplate) : DraftStore {
    private val draft = RowMapper { rs, _ ->
        StoredDraft(rs.getString("payload"), rs.getLong("version"), rs.getTimestamp("updated_at").toInstant())
    }

    override fun read(applicantId: String): StoredDraft? = jdbc.query(
        "select payload, version, updated_at from portal.application_draft where applicant_id = ?",
        draft, applicantId
    ).singleOrNull()

    override fun save(applicantId: String, expectedVersion: Long, json: String): StoredDraft {
        val result = if (expectedVersion == 0L) {
            jdbc.query(
                """
                insert into portal.application_draft (applicant_id, payload)
                values (?, cast(? as jsonb))
                on conflict (applicant_id) do nothing
                returning payload, version, updated_at
                """,
                draft, applicantId, json
            )
        } else {
            jdbc.query(
                """
                update portal.application_draft
                   set payload = cast(? as jsonb), version = default, updated_at = default
                 where applicant_id = ? and version = ?
                returning payload, version, updated_at
                """,
                draft, json, applicantId, expectedVersion
            )
        }
        return result.singleOrNull() ?: throw OptimisticLockingFailureException(
            "Utkastet er endret eller slettet. Last inn siste versjon før du lagrer."
        )
    }

    override fun delete(applicantId: String, expectedVersion: Long): Boolean = jdbc.update(
        "delete from portal.application_draft where applicant_id = ? and version = ?",
        applicantId, expectedVersion
    ) == 1
}
