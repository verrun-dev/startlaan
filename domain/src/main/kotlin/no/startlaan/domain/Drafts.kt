package no.startlaan.domain

import java.time.Instant

data class StoredDraft(val json: String, val version: Long, val updatedAt: Instant) {
    override fun toString() = "StoredDraft(version=$version)"
}

interface DraftStore {
    fun read(applicantId: String): StoredDraft?
    fun save(applicantId: String, expectedVersion: Long, json: String): StoredDraft
    fun delete(applicantId: String, expectedVersion: Long): Boolean
}

// Reuse the same reference if a Kafka acknowledgement is delayed.
interface SubmissionIds {
    fun existing(applicantId: String, version: Long, fingerprint: String): String?
    fun reserve(applicantId: String, version: Long, proposedId: String, fingerprint: String): String?
}
