package no.startlaan.persistence

import no.startlaan.domain.SubmissionIds
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Component

@Component
class SubmissionReferences(private val jdbc: JdbcTemplate) : SubmissionIds {
    override fun existing(applicantId: String, version: Long, fingerprint: String): String? =
        jdbc.queryForList(
            "SELECT case_id FROM portal.submission WHERE applicant_id=? AND draft_version=? AND fingerprint=?",
            String::class.java, applicantId, version, fingerprint
        ).singleOrNull()

    override fun reserve(applicantId: String, version: Long, proposedId: String, fingerprint: String): String? =
        jdbc.queryForList(
            """
            INSERT INTO portal.submission (applicant_id, draft_version, case_id, fingerprint)
              VALUES (?, ?, ?, ?)
            ON CONFLICT (applicant_id, draft_version)
              DO UPDATE SET fingerprint = excluded.fingerprint
              WHERE submission.fingerprint = excluded.fingerprint
            RETURNING case_id
            """.trimIndent(), String::class.java, applicantId, version, proposedId, fingerprint
        ).singleOrNull()
}
