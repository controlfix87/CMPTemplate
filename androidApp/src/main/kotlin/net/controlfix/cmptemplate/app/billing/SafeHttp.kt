package net.controlfix.cmptemplate.app.billing

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

/**
 * The one way CMPTemplate opens a network connection: HTTPS only, no redirects (an answer from the owner's own server
 * never sends the app somewhere else), timeouts, and a neutral User-Agent ("CMPTemplate": Android's default one names
 * the phone model and build). Answers are read with a size cap ([readCapped]); nothing is held in memory unbounded.
 */
object SafeHttp {
    const val USER_AGENT = "CMPTemplate"

    /** An HTTPS connection to [url] ([IllegalArgumentException] for anything else). Not connected yet. */
    fun open(url: String, method: String = "GET", connectMs: Int = 10_000, readMs: Int = 10_000): HttpURLConnection {
        require(url.startsWith("https://")) { "https only" }
        return (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = connectMs
            readTimeout = readMs
            instanceFollowRedirects = false
            useCaches = false
            setRequestProperty("User-Agent", USER_AGENT)
        }
    }

    /** The whole body as text, or null when it is larger than [max] bytes (InputStream.readNBytes needs API 33). */
    fun readCapped(input: InputStream, max: Int): String? {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(2048)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) return out.toString(Charsets.UTF_8.name())
            if (out.size() + n > max) return null
            out.write(buffer, 0, n)
        }
    }

    /**
     * A link that may be opened from a banner: parsed (not prefix-matched), `https`, a real host, no user info
     * (`https://trusted.example@evil.example/` is a link to evil.example).
     */
    fun isSafeHttpsLink(link: String): Boolean {
        if (link.length > 2000 || link.any { it.isWhitespace() || it.isISOControl() }) return false
        val uri = runCatching { URI(link) }.getOrNull() ?: return false
        return uri.scheme == "https" && !uri.host.isNullOrBlank() && uri.rawUserInfo == null
    }
}
