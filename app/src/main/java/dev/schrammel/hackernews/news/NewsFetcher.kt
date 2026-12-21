package dev.schrammel.hackernews.news

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

fun interface NewsFetcher {
    fun get(url: String): String
}

class HttpNewsFetcher(
    private val connectTimeoutMillis: Int = 15000,
    private val readTimeoutMillis: Int = 15000,
    private val maxResponseBytes: Int = 1024 * 1024,
    private val totalTimeoutMillis: Int = 30000
) : NewsFetcher {
    init {
        require(connectTimeoutMillis > 0) { "connectTimeoutMillis must be positive" }
        require(readTimeoutMillis > 0) { "readTimeoutMillis must be positive" }
        require(maxResponseBytes > 0) { "maxResponseBytes must be positive" }
        require(totalTimeoutMillis > 0) { "totalTimeoutMillis must be positive" }
    }

    override fun get(url: String): String {
        val deadline = System.nanoTime() + totalTimeoutMillis.toLong() * 1_000_000L
        var currentUrl = URL(url)
        requireHttp(currentUrl)
        var redirectCount = 0

        while (true) {
            val connection = openConnection(currentUrl, deadline)
            try {
                remainingMillis(deadline)
                val responseCode = connection.responseCode
                remainingMillis(deadline)
                if (isRedirect(responseCode)) {
                    if (redirectCount >= MAX_REDIRECTS) {
                        throw IOException("Too many redirects")
                    }
                    val location = connection.getHeaderField("Location")
                    if (location.isNullOrBlank()) throw IOException("Redirect missing Location")
                    currentUrl = URL(currentUrl, location)
                    requireHttp(currentUrl)
                    redirectCount++
                    continue
                }
                if (responseCode == HttpURLConnection.HTTP_OK) {
                    return connection.inputStream.use { readBounded(it, connection, deadline) }
                }
                val errorMessage = connection.errorStream?.use { readBounded(it, connection, deadline) }
                    ?: "HTTP $responseCode"
                throw IOException("HTTP $responseCode: $errorMessage")
            } finally {
                connection.disconnect()
            }
        }
    }

    private fun openConnection(url: URL, deadlineNanos: Long): HttpURLConnection {
        requireHttp(url)
        val connection = url.openConnection() as? HttpURLConnection
            ?: throw IOException("Only HTTP(S) URLs are supported")
        val remaining = remainingMillis(deadlineNanos)
        connection.apply {
            requestMethod = "GET"
            connectTimeout = minOf(connectTimeoutMillis, remaining)
            readTimeout = minOf(readTimeoutMillis, remaining)
            instanceFollowRedirects = false
        }
        return connection
    }

    private fun requireHttp(url: URL) {
        require(
            url.protocol.equals("http", ignoreCase = true) ||
                url.protocol.equals("https", ignoreCase = true)
        ) { "Only HTTP(S) URLs are supported" }
    }

    private fun remainingMillis(deadlineNanos: Long): Int {
        val remaining = deadlineNanos - System.nanoTime()
        if (remaining <= 0) throw IOException("Request timed out")
        return (remaining / 1_000_000L)
            .coerceIn(1L, Int.MAX_VALUE.toLong())
            .toInt()
    }

    private fun isRedirect(responseCode: Int): Boolean =
        responseCode == HttpURLConnection.HTTP_MOVED_PERM ||
            responseCode == HttpURLConnection.HTTP_MOVED_TEMP ||
            responseCode == HttpURLConnection.HTTP_SEE_OTHER ||
            responseCode == 307 ||
            responseCode == 308

    private fun readBounded(
        input: InputStream,
        connection: HttpURLConnection,
        deadlineNanos: Long
    ): String {
        val output = ByteArrayOutputStream(minOf(maxResponseBytes, 8192))
        val buffer = ByteArray(8192)
        var total = 0L
        while (true) {
            val remaining = remainingMillis(deadlineNanos)
            connection.readTimeout = minOf(readTimeoutMillis.toLong(), remaining.toLong())
                .coerceIn(1L, Int.MAX_VALUE.toLong())
                .toInt()
            val count = input.read(buffer)
            if (count < 0) break
            if (count == 0) continue
            if (count > maxResponseBytes - total) {
                throw IOException("Response exceeds $maxResponseBytes bytes")
            }
            output.write(buffer, 0, count)
            total += count
        }
        remainingMillis(deadlineNanos)
        return String(output.toByteArray(), Charsets.UTF_8)
    }

    private companion object {
        const val MAX_REDIRECTS = 5
    }
}
