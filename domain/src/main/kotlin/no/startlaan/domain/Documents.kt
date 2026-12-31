package no.startlaan.domain

data class CaseImage(val contentType: String, val bytes: ByteArray)
data class PictureInfo(val index: Int, val contentType: String, val size: Int)

interface DocumentStore {
    fun save(caseId: String, images: List<CaseImage>)
    fun list(caseId: String): List<PictureInfo>
    fun load(caseId: String, index: Int): CaseImage?
}
