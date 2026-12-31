package no.startlaan.persistence

import no.startlaan.domain.CaseImage
import no.startlaan.domain.DocumentStore
import no.startlaan.domain.PictureInfo
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional

@Repository
@Transactional(readOnly = true)
class JdbcDocumentStore(private val jdbc: JdbcTemplate) : DocumentStore {
    @Transactional
    override fun save(caseId: String, images: List<CaseImage>) {
        images.forEachIndexed { index, image ->
            jdbc.update(
                "insert into case_picture (case_id, ordinal, content_type, bytes) values (?, ?, ?, ?)",
                caseId, index, image.contentType, image.bytes
            )
        }
    }

    override fun list(caseId: String): List<PictureInfo> = jdbc.query(
        "select ordinal, content_type, byte_count from case_picture where case_id = ? order by ordinal",
        { rs, _ -> PictureInfo(rs.getInt("ordinal"), rs.getString("content_type"), rs.getInt("byte_count")) },
        caseId
    )

    override fun load(caseId: String, index: Int): CaseImage? = jdbc.query(
        "select content_type, bytes from case_picture where case_id = ? and ordinal = ?",
        { rs, _ -> CaseImage(rs.getString("content_type"), rs.getBytes("bytes")) },
        caseId, index
    ).singleOrNull()
}
