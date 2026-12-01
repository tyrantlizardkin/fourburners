package app.fourburners.ui

import app.fourburners.referenceText
import java.io.ByteArrayOutputStream
import java.net.URLEncoder
import java.util.Base64
import java.util.zip.GZIPOutputStream
import org.junit.Assert.*
import org.junit.Test

class ImportLinkTest {
    private fun compressed(text: String): String {
        val bytes = ByteArrayOutputStream()
        GZIPOutputStream(bytes).use { it.write(text.toByteArray()) }
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes.toByteArray())
    }
    @Test fun `both supported links preserve the reference JSON`() {
        val text = referenceText()
        assertEquals(text, ImportLink.decode(compressed(text), null))
        assertEquals(text, ImportLink.parse("cookplan://import?j=" + URLEncoder.encode(text, "UTF-8")))
        assertEquals(text, ImportLink.parse("cookplan://import?d=" + compressed(text)))
    }
    @Test fun `malformed input and wrong route fail without throwing`() {
        assertNull(ImportLink.decode("!broken", null))
        assertNull(ImportLink.parse("https://import?j=hello"))
        assertNull(ImportLink.parse("cookplan://other?j=hello"))
        assertNull(ImportLink.parse("cookplan://import?j=%ZZ"))
    }
    @Test fun `expanded and plain payloads are limited to one MiB`() {
        val large = "x".repeat(1024 * 1024 + 1)
        assertNull(ImportLink.decode(compressed(large), null))
        assertNull(ImportLink.decode(null, large))
    }
}
