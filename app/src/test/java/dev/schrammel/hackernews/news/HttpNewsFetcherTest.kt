package dev.schrammel.hackernews.news

import com.sun.net.httpserver.HttpServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.InetSocketAddress

class HttpNewsFetcherTest {

    @Test
    fun responseBodyIsBounded() {
        val server = HttpServer.create(InetSocketAddress(0), 0)
        server.createContext("/feed") { exchange ->
            val body = "x".repeat(32).toByteArray()
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.start()
        try {
            val url = "http://127.0.0.1:${server.address.port}/feed"
            val fetcher = HttpNewsFetcher(maxResponseBytes = 16)

            assertThrows(IOException::class.java) { fetcher.get(url) }
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun errorResponseBodyIsBounded() {
        val server = HttpServer.create(InetSocketAddress(0), 0)
        server.createContext("/feed") { exchange ->
            val body = "x".repeat(32).toByteArray()
            exchange.sendResponseHeaders(500, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.start()
        try {
            val url = "http://127.0.0.1:${server.address.port}/feed"
            val error = assertThrows(IOException::class.java) {
                HttpNewsFetcher(maxResponseBytes = 16).get(url)
            }

            assertTrue(error.message!!.contains("Response exceeds"))
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun responseAtLimitIsAccepted() {
        val server = HttpServer.create(InetSocketAddress(0), 0)
        server.createContext("/feed") { exchange ->
            val body = "x".repeat(16).toByteArray()
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.start()
        try {
            val url = "http://127.0.0.1:${server.address.port}/feed"

            assertEquals("x".repeat(16), HttpNewsFetcher(maxResponseBytes = 16).get(url))
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun slowDripResponseHonorsOverallDeadline() {
        val server = HttpServer.create(InetSocketAddress(0), 0)
        server.createContext("/slow") { exchange ->
            exchange.sendResponseHeaders(200, 0)
            exchange.responseBody.use { output ->
                try {
                    repeat(100) {
                        output.write(1)
                        output.flush()
                        Thread.sleep(20)
                    }
                } catch (_: Exception) {
                }
            }
        }
        server.start()
        try {
            val url = "http://127.0.0.1:${server.address.port}/slow"
            val started = System.nanoTime()

            assertThrows(IOException::class.java) {
                HttpNewsFetcher(totalTimeoutMillis = 50).get(url)
            }

            val elapsedMillis = (System.nanoTime() - started) / 1_000_000
            assertTrue("Overall deadline was not enforced", elapsedMillis < 1500)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun redirectChainHonorsOverallDeadline() {
        val server = HttpServer.create(InetSocketAddress(0), 0)
        fun delay() = Thread.sleep(120)
        server.createContext("/redirect1") { exchange ->
            delay()
            exchange.responseHeaders.add("Location", "/redirect2")
            exchange.sendResponseHeaders(302, -1)
            exchange.close()
        }
        server.createContext("/redirect2") { exchange ->
            delay()
            exchange.responseHeaders.add("Location", "/final")
            exchange.sendResponseHeaders(302, -1)
            exchange.close()
        }
        server.createContext("/final") { exchange ->
            val body = "ok".toByteArray()
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.start()
        try {
            val url = "http://127.0.0.1:${server.address.port}/redirect1"
            val started = System.nanoTime()

            assertThrows(IOException::class.java) {
                HttpNewsFetcher(totalTimeoutMillis = 200).get(url)
            }

            val elapsedMillis = (System.nanoTime() - started) / 1_000_000
            assertTrue("Redirect chain exceeded the overall deadline", elapsedMillis < 220)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun nonHttpUrlsAreRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            HttpNewsFetcher().get("file:///etc/passwd")
        }
    }
}
