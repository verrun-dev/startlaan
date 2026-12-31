package no.startlaan.intake

import no.startlaan.domain.CaseImage
import java.io.ByteArrayInputStream
import java.io.IOException
import java.util.Base64
import javax.imageio.ImageIO
import javax.imageio.stream.MemoryCacheImageInputStream

data class EncodedImage(val contentType: String, val base64: String) {
    override fun toString() = "EncodedImage(skjult)"
}

object Images {
    private const val MAX_BYTES = 1024 * 1024
    private const val MAX_BASE64 = ((MAX_BYTES + 2) / 3) * 4
    private const val MAX_PIXELS = 12_000_000L
    private const val SIZE_ERROR = "Hvert bilde kan være på maks 1 MiB."
    private const val IMAGE_ERROR = "Velg et gyldig JPEG- eller PNG-bilde på maks 12 megapiksler."
    private val png = byteArrayOf(0x89.toByte(), 0x50, 0x4e, 0x47, 13, 10, 26, 10)
    private val jpeg = byteArrayOf(0xff.toByte(), 0xd8.toByte(), 0xff.toByte())

    fun encode(contentType: String?, bytes: ByteArray): EncodedImage {
        val type = validate(contentType, bytes)
        return EncodedImage(type, Base64.getEncoder().encodeToString(bytes))
    }

    fun decode(image: EncodedImage): CaseImage {
        val text = image.base64
        require(text.length <= MAX_BASE64) { SIZE_ERROR }
        val padding = when {
            text.endsWith("==") -> 2
            text.endsWith("=") -> 1
            else -> 0
        }
        require(text.length * 3 / 4 - padding <= MAX_BYTES) { SIZE_ERROR }
        val bytes = try {
            Base64.getDecoder().decode(text)
        } catch (_: IllegalArgumentException) {
            throw IllegalArgumentException("Ugyldig bildekoding.")
        }
        return CaseImage(validate(image.contentType, bytes), bytes)
    }

    private fun validate(contentType: String?, bytes: ByteArray): String {
        require(bytes.size <= MAX_BYTES) { SIZE_ERROR }
        val type = requireNotNull(contentType) { IMAGE_ERROR }
        val signature = when (type) {
            "image/png" -> png
            "image/jpeg" -> jpeg
            else -> throw IllegalArgumentException(IMAGE_ERROR)
        }
        require(bytes.size >= signature.size && signature.indices.all { bytes[it] == signature[it] }) { IMAGE_ERROR }
        require(readable(bytes)) { IMAGE_ERROR }
        return type
    }

    private fun readable(bytes: ByteArray): Boolean = try {
        // Unngå midlertidige bildefiler. Les dimensjonene før dekoderen får allokere pikslene.
        MemoryCacheImageInputStream(ByteArrayInputStream(bytes)).use { input ->
            val reader = ImageIO.getImageReaders(input).asSequence().firstOrNull() ?: return@use false
            try {
                reader.setInput(input, true, true)
                val width = reader.getWidth(0)
                val height = reader.getHeight(0)
                if (width <= 0 || height <= 0 || width.toLong() * height > MAX_PIXELS) return@use false
                var warning = false
                reader.addIIOReadWarningListener { _, _ -> warning = true }
                val decoded = reader.read(0)
                decoded.flush()
                !warning && decoded.width == width && decoded.height == height
            } finally {
                reader.dispose()
            }
        }
    } catch (_: IOException) {
        false
    } catch (_: RuntimeException) {
        false
    }
}
