package app.vent.server

import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Base64
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull

class ImageStorageTest {
    @Test
    fun uploadsAreReencodedAsJpegWithoutAppendedContent() {
        val image = BufferedImage(20, 10, BufferedImage.TYPE_INT_RGB)
        val input =
            ByteArrayOutputStream().use { output ->
                ImageIO.write(image, "PNG", output)
                output.toByteArray() + "untrusted-appended-content".toByteArray()
            }
        val result = normalizePhoto(Base64.getEncoder().encodeToString(input))
        val decoded = ImageIO.read(ByteArrayInputStream(result))
        assertEquals(20, decoded.width)
        assertEquals(10, decoded.height)
        assertFalse(result.toString(Charsets.ISO_8859_1).contains("untrusted-appended-content"))
    }

    @Test
    fun activeFormatsAndOversizedUploadsAreRejected() {
        assertFailsWith<IllegalArgumentException> { normalizePhoto(Base64.getEncoder().encodeToString("<svg/>".toByteArray())) }
        assertFailsWith<IllegalArgumentException> { normalizePhoto("A".repeat(MAX_IMAGE_ENCODED + 1)) }
        assertFailsWith<IllegalArgumentException> { normalizePhoto("invalid!") }
        val corruptJpeg = byteArrayOf(0xff.toByte(), 0xd8.toByte(), 0xff.toByte(), 0xe0.toByte(), 0)
        assertFailsWith<IllegalArgumentException> { normalizePhoto(Base64.getEncoder().encodeToString(corruptJpeg)) }
    }

    @Test
    fun missingStorageCredentialsDoNotBreakApplicationStartup() {
        assertNull(ImageStorage.fromEnvironment(emptyMap()))
    }
}
