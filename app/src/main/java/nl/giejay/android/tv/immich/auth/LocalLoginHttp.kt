package nl.giejay.android.tv.immich.auth

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URLDecoder

private const val MAX_BODY_BYTES = 16 * 1024
private const val MAX_LINE_BYTES = 8 * 1024
private const val HTTP_TOO_MANY_REQUESTS = 429

private val STATUS_TEXT = mapOf(
    HttpURLConnection.HTTP_OK to "OK",
    HttpURLConnection.HTTP_MOVED_TEMP to "Found",
    HttpURLConnection.HTTP_NOT_FOUND to "Not Found",
    HttpURLConnection.HTTP_BAD_METHOD to "Method Not Allowed",
    HttpURLConnection.HTTP_ENTITY_TOO_LARGE to "Payload Too Large",
    HTTP_TOO_MANY_REQUESTS to "Too Many Requests",
)

/** [form] is null when the body was larger than the server accepts. */
internal data class HttpRequest(val method: String, val target: String, val form: Map<String, String>? = emptyMap()) {
    val path: String get() = target.substringBefore('?')
    val query: Map<String, String> get() = parseForm(target.substringAfter('?', ""))
}

internal data class HttpResponse(val status: Int, val body: String, val location: String? = null) {

    fun writeTo(output: OutputStream) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        val head = "HTTP/1.1 $status ${STATUS_TEXT[status] ?: "OK"}\r\n" +
            "Content-Type: text/html; charset=utf-8\r\n" +
            "Content-Length: ${bytes.size}\r\n" +
            (location?.let { "Location: $it\r\n" } ?: "") +
            "Cache-Control: no-store\r\n" +
            "Referrer-Policy: no-referrer\r\n" +
            "Connection: close\r\n\r\n"
        output.write(head.toByteArray(Charsets.UTF_8))
        output.write(bytes)
        output.flush()
    }

    companion object {
        fun ok(body: String) = HttpResponse(HttpURLConnection.HTTP_OK, body)
        fun redirect(location: String) = HttpResponse(HttpURLConnection.HTTP_MOVED_TEMP, "", location)
        fun notFound() = HttpResponse(HttpURLConnection.HTTP_NOT_FOUND, "Not found")
        fun methodNotAllowed() = HttpResponse(HttpURLConnection.HTTP_BAD_METHOD, "Method not allowed")
        fun tooLarge() = HttpResponse(HttpURLConnection.HTTP_ENTITY_TOO_LARGE, "Request too large")
        fun tooManyRequests(body: String) = HttpResponse(HTTP_TOO_MANY_REQUESTS, body)
    }
}

/** Reads one HTTP request; null when the client sent nothing usable. */
internal fun readHttpRequest(stream: InputStream): HttpRequest? {
    val input = BufferedInputStream(stream)
    val requestLine = readLine(input) ?: return null
    val headers = generateSequence { readLine(input)?.takeIf { it.isNotEmpty() } }
        .mapNotNull { line -> line.split(":", limit = 2).takeIf { it.size == 2 } }
        .associate { (name, value) -> name.trim().lowercase() to value.trim() }
    val length = headers["content-length"]?.toIntOrNull() ?: 0
    val parts = requestLine.split(" ")
    return HttpRequest(
        method = parts.first(),
        target = parts.getOrNull(1).orEmpty(),
        form = if (length in 0..MAX_BODY_BYTES) {
            parseForm(String(readBytes(input, length), Charsets.UTF_8))
        } else {
            null
        },
    )
}

/** One line without its line break; null at the end of the stream or when the line is too long. */
private fun readLine(input: InputStream): String? {
    val buffer = ByteArrayOutputStream()
    var byte = input.read()
    val endOfStream = byte == -1
    while (byte != -1 && byte != '\n'.code && buffer.size() < MAX_LINE_BYTES) {
        buffer.write(byte)
        byte = input.read()
    }
    val tooLong = byte != -1 && byte != '\n'.code
    return if (endOfStream || tooLong) null else buffer.toString("ISO-8859-1").trimEnd('\r')
}

private fun readBytes(input: InputStream, length: Int): ByteArray {
    val bytes = ByteArray(length)
    var read = 0
    while (read < length) {
        val count = input.read(bytes, read, length - read)
        if (count == -1) break
        read += count
    }
    return bytes.copyOf(read)
}

private fun parseForm(body: String): Map<String, String> = body.split("&")
    .mapNotNull { it.split("=", limit = 2).takeIf { pair -> pair.size == 2 } }
    .associate { (key, value) -> URLDecoder.decode(key, "UTF-8") to URLDecoder.decode(value, "UTF-8") }
