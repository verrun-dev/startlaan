package no.startlaan.intake

import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.util.Base64
import java.util.zip.CRC32
import javax.imageio.ImageIO

class ImagesTest {
    private fun fixture(format: String = "png"): ByteArray {
        val output = ByteArrayOutputStream()
        val image = BufferedImage(5, 4, BufferedImage.TYPE_INT_RGB)
        image.setRGB(2, 3, 0x5090af)
        check(ImageIO.write(image, format, output))
        return output.toByteArray()
    }

    @Test
    fun `JPEG og PNG bevarer alle byte via standard base64`() {
        for (format in listOf("jpeg", "png")) {
            val input = fixture(format)
            val encoded = Images.encode("image/$format", input)
            assertEquals(Base64.getEncoder().encodeToString(input), encoded.base64)
            val image = Images.decode(encoded)
            assertEquals("image/$format", image.contentType)
            assertArrayEquals(input, image.bytes)
        }
    }

    @Test
    fun `type signatur og bildeinnhold kontrolleres på begge sider`() {
        val png = fixture()
        for (type in listOf(null, "image/jpeg", "image/svg+xml")) {
            assertThrows(IllegalArgumentException::class.java) { Images.encode(type, png) }
        }
        rejectBoth("image/png", fixture("jpeg"))
        rejectBoth("image/png", png.copyOf(33))
        rejectBoth("image/jpeg", fixture("jpeg").copyOf(20))
    }

    @Test
    fun `en gyldig PNG-header kan ikke be om for mange piksler`() {
        val png = fixture()
        val header = ByteBuffer.wrap(png)
        header.putInt(16, 100_000)
        header.putInt(20, 100_000)
        header.putInt(29, CRC32().apply { update(png, 12, 17) }.value.toInt())
        rejectBoth("image/png", png)
    }

    @Test
    fun `en byte over grensen avvises selv med samme lengde i base64`() {
        val bytes = fixture().copyOf(1024 * 1024 + 1)
        rejectBoth("image/png", bytes)
        val tooLong = EncodedImage("image/png", "!".repeat(1_400_000))
        val error = assertThrows(IllegalArgumentException::class.java) { Images.decode(tooLong) }
        assertEquals("Hvert bilde kan være på maks 1 MiB.", error.message)
    }

    @Test
    fun `ugyldig base64 gir en melding uten filinnhold`() {
        val bad = EncodedImage("image/png", "privat-fil.jpg!")
        val error = assertThrows(IllegalArgumentException::class.java) { Images.decode(bad) }
        assertNull(error.cause)
        assertFalse(error.message.orEmpty().contains("privat"))
        assertFalse(bad.toString().contains("privat"))
    }

    private fun rejectBoth(type: String, bytes: ByteArray) {
        assertThrows(IllegalArgumentException::class.java) { Images.encode(type, bytes) }
        val message = EncodedImage(type, Base64.getEncoder().encodeToString(bytes))
        assertThrows(IllegalArgumentException::class.java) { Images.decode(message) }
    }
}
