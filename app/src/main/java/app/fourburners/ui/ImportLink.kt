package app.fourburners.ui

import java.io.ByteArrayInputStream
import java.net.URI
import java.net.URLDecoder
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.util.Base64
import java.util.zip.GZIPInputStream

object ImportLink {
    private const val LIMIT = 1024 * 1024
    /** j is the decoded JSON query value; parse handles URL decoding exactly once. */
    fun decode(d: String?, j: String?): String? { return try {
        if (d != null) {
            if (d.length > LIMIT * 2) null else {
                val bytes = Base64.getUrlDecoder().decode(d)
                GZIPInputStream(ByteArrayInputStream(bytes)).use { stream ->
                    val output = java.io.ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    var count = stream.read(buffer)
                    while (count >= 0) {
                        if (output.size() + count > LIMIT) return null
                        output.write(buffer, 0, count)
                        count = stream.read(buffer)
                    }
                    Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                        .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(output.toByteArray())).toString()
                }
            }
        } else j?.takeIf { it.toByteArray(Charsets.UTF_8).size <= LIMIT }
    } catch (_: Exception) { null } }

    fun parse(url: String): String? { return try {
        if (url.length > LIMIT * 6 + 1024) return null
        val uri = URI(url)
        if (uri.scheme != "cookplan" || uri.host != "import" || !uri.path.isNullOrEmpty()) return null
        val query = uri.rawQuery?.split('&')?.associate { part ->
            val pair = part.split('=', limit = 2)
            URLDecoder.decode(pair[0], "UTF-8") to URLDecoder.decode(pair.getOrElse(1) { "" }, "UTF-8")
        } ?: return null
        decode(query["d"], query["j"])
    } catch (_: Exception) { null } }
}
