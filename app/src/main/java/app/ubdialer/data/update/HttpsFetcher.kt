package app.ubdialer.data.update

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

class HttpsFetcher(private val maxBytes: Int = 25 * 1024 * 1024) {

    class Response(
        val status: Int,
        val body: ByteArray?,
        val etag: String?,
        val lastModified: String?
    )

    /** Downloads [url] over HTTPS only. Returns status 304 with no body when nothing changed. */
    fun get(url: String, etag: String?, lastModified: String?): Response {
        if (!url.startsWith("https://")) throw IOException("Refusing to download over an insecure connection.")
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 15_000
            conn.readTimeout = 30_000
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", "UB-Dialer/0.1 (open-source dialer; +https://github.com/itsubayed-hash/-ub-dialer)")
            etag?.let { conn.setRequestProperty("If-None-Match", it) }
            lastModified?.let { conn.setRequestProperty("If-Modified-Since", it) }

            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_NOT_MODIFIED) return Response(304, null, etag, lastModified)
            if (code !in 200..299) throw IOException("The server answered HTTP $code.")
            if (conn.url.protocol != "https") throw IOException("The download was redirected to an insecure address.")
            if (conn.contentLengthLong > maxBytes) throw IOException("The file is larger than the safety limit.")

            val out = ByteArrayOutputStream()
            conn.inputStream.use { input ->
                val buf = ByteArray(16 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    if (out.size() > maxBytes) throw IOException("The file is larger than the safety limit.")
                }
            }
            return Response(code, out.toByteArray(), conn.getHeaderField("ETag"), conn.getHeaderField("Last-Modified"))
        } finally {
            conn.disconnect()
        }
    }
}
