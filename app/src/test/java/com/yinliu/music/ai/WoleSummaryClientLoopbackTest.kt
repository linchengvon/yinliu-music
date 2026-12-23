package com.yinliu.music.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/**
 * Loopback-only tests for [OpenAiCompatibleSummaryClient]. A tiny raw-socket HTTP server binds to
 * 127.0.0.1 with an ephemeral port so these JVM tests need only java.base (no jdk.httpserver on
 * the Android unit-test compile classpath) and never contact an external network or provider.
 */
class WoleSummaryClientLoopbackTest {
    private val executor = Executors.newCachedThreadPool { runnable ->
        Thread(runnable, "ai-loopback-test").apply { isDaemon = true }
    }
    private lateinit var loopback: LoopbackServer
    private lateinit var handler: AtomicReference<(LoopbackExchange) -> Unit>
    private lateinit var client: OpenAiCompatibleSummaryClient

    private val apiKey = "sk-loopback-test-key-123456"

    private val config: AiConfig
        get() = AiConfig(
            baseUrl = "http://127.0.0.1:${loopback.port}/v1",
            apiKey = apiKey,
            model = "loopback-model"
        )

    @Before
    fun setUp() {
        handler = AtomicReference { exchange -> exchange.respond(500, "") }
        loopback = LoopbackServer(handler, executor)
        loopback.start()
        client = OpenAiCompatibleSummaryClient(connectTimeoutMs = 1_000, readTimeoutMs = 5_000)
    }

    @After
    fun tearDown() {
        loopback.stop()
        executor.shutdownNow()
    }

    @Test
    fun `posts one authorized request with merged json and parses string content`() {
        val seen = AtomicReference<RecordedRequest>()
        handler.set { exchange ->
            seen.set(
                RecordedRequest(
                    method = exchange.request.method,
                    path = exchange.request.path,
                    authorization = exchange.request.headers["authorization"],
                    contentType = exchange.request.headers["content-type"],
                    body = exchange.request.body
                )
            )
            exchange.respond(
                200,
                """{"id":"chatcmpl-local","choices":[{"message":{"role":"assistant","content":"  今天听了 3 首歌，很棒。  "}}]}"""
            )
        }

        val input = config.copy(extraBodyJson = """{"temperature":0.4,"metadata":{"source":"local-test"}}""")
        val result = runBlocking { client.summarize(input, "系统提示", "本地统计：3 首歌") }

        assertTrue(result is SummaryResult.Success)
        assertEquals("今天听了 3 首歌，很棒。", (result as SummaryResult.Success).content)

        val request = seen.get()
        assertNotNull(request)
        assertEquals("POST", request.method)
        assertEquals("/v1/chat/completions", request.path)
        assertEquals("Bearer $apiKey", request.authorization)
        assertEquals("application/json; charset=utf-8", request.contentType)
        val root = AiJson.parseObject(request.body, 100_000)
        assertEquals(JsonStringNode("loopback-model"), root.entries["model"])
        assertEquals(JsonNumberNode("0.4"), root.entries["temperature"])
        assertEquals(JsonBooleanNode(false), root.entries["stream"])
        val messages = (root.entries["messages"] as JsonArrayNode).items
        assertEquals(JsonStringNode("系统提示"), (messages[0] as JsonObjectNode).entries["content"])
        assertEquals(JsonStringNode("本地统计：3 首歌"), (messages[1] as JsonObjectNode).entries["content"])
        assertFalse(request.body.contains(apiKey))
    }

    @Test
    fun `classifies 401 429 and 500 without retries or secret echo`() {
        val status = AtomicInteger(401)
        val requests = AtomicInteger(0)
        handler.set { exchange ->
            requests.incrementAndGet()
            val current = status.get()
            val body = when (current) {
                401 -> """{"error":{"message":"Incorrect API key provided: $apiKey. Authorization: Bearer $apiKey"}}"""
                429 -> """{"error":{"message":"Rate limit reached for requests"}}"""
                else -> """{"error":{"message":"upstream failed, see <b>logs</b> and sk-abcdefghijklmnop"}}"""
            }
            exchange.respond(current, body, mapOf("x-request-id" to "req-loopback-1"))
        }

        fun callWith(nextStatus: Int): SummaryResult.Error {
            status.set(nextStatus)
            return runBlocking { client.summarize(config, "s", "u") } as SummaryResult.Error
        }

        val unauthorized = callWith(401)
        assertEquals(SummaryErrorCode.UNAUTHORIZED, unauthorized.code)
        assertEquals(401, unauthorized.httpStatus)
        assertTrue(unauthorized.message.contains("HTTP 401"))
        assertTrue(unauthorized.message.contains("req-loopback-1"))
        assertFalse(unauthorized.message.contains(apiKey))
        assertEquals(1, requests.get())

        val rateLimited = callWith(429)
        assertEquals(SummaryErrorCode.RATE_LIMITED, rateLimited.code)
        assertEquals(429, rateLimited.httpStatus)
        assertTrue(rateLimited.message.contains("Rate limit reached for requests"))
        assertFalse(rateLimited.message.contains(apiKey))
        assertEquals(2, requests.get())

        val failed = callWith(500)
        assertEquals(SummaryErrorCode.HTTP_ERROR, failed.code)
        assertEquals(500, failed.httpStatus)
        assertTrue(failed.message.contains("HTTP 500"))
        assertTrue(failed.message.contains("upstream failed"))
        assertFalse(failed.message.contains("<b>"))
        assertFalse(failed.message.contains("sk-abcdefghijklmnop"))
        assertEquals(3, requests.get())
    }

    @Test
    fun `classifies connection failure as network`() {
        val port = ServerSocket(0).use { it.localPort }
        val fastClient = OpenAiCompatibleSummaryClient(connectTimeoutMs = 500, readTimeoutMs = 500)
        val result = runBlocking {
            fastClient.summarize(
                config.copy(baseUrl = "http://127.0.0.1:$port/v1"),
                "s",
                "u"
            )
        }
        val error = result as SummaryResult.Error
        assertEquals(SummaryErrorCode.NETWORK, error.code)
    }

    @Test
    fun `maps read timeout and sends no retry`() {
        val requests = AtomicInteger(0)
        handler.set { exchange ->
            requests.incrementAndGet()
            try {
                Thread.sleep(900)
            } catch (_: InterruptedException) {
                return@set
            }
            try {
                exchange.respond(200, """{"choices":[{"message":{"content":"too late"}}]}""")
            } catch (_: IOException) {
                // Expected when the client has already timed out.
            }
        }
        val fastClient = OpenAiCompatibleSummaryClient(connectTimeoutMs = 500, readTimeoutMs = 150)
        val result = runBlocking { fastClient.summarize(config, "s", "u") }

        val error = result as SummaryResult.Error
        assertEquals(SummaryErrorCode.TIMEOUT, error.code)
        assertEquals(1, requests.get())
    }

    @Test
    fun `rejects oversized successful response at the one megabyte cap`() {
        val oversized = " ".repeat(SummaryProtocol.MAX_RESPONSE_BYTES) + "x"
        handler.set { exchange ->
            try {
                exchange.respond(200, oversized)
            } catch (_: IOException) {
                // The client closes the socket once it detects the cap.
            }
        }
        val result = runBlocking { client.summarize(config, "s", "u") }

        val error = result as SummaryResult.Error
        assertEquals(SummaryErrorCode.INVALID_RESPONSE, error.code)
        assertTrue(error.message.contains("1 MB"))
    }

    @Test
    fun `rejects unexpected response shape from a 200 without echoing body`() {
        handler.set { exchange ->
            exchange.respond(200, """{"choices":[{"message":{"content":[{"type":"text","text":"sk-not-echoed"}]}}]}""")
        }
        val result = runBlocking { client.summarize(config, "s", "u") }

        val error = result as SummaryResult.Error
        assertEquals(SummaryErrorCode.INVALID_RESPONSE, error.code)
        assertTrue(error.message.contains("不是字符串"))
        assertFalse(error.message.contains("sk-not-echoed"))
    }

    @Test
    fun `does not follow redirects to another endpoint`() {
        val followed = AtomicInteger(0)
        handler.set { exchange ->
            if (exchange.request.path == "/other") {
                followed.incrementAndGet()
                exchange.respond(200, """{"choices":[{"message":{"content":"redirected"}}]}""")
            } else {
                exchange.respond(
                    302,
                    "",
                    mapOf("Location" to "http://127.0.0.1:${loopback.port}/other")
                )
            }
        }
        val result = runBlocking { client.summarize(config, "s", "u") }

        val error = result as SummaryResult.Error
        assertEquals(SummaryErrorCode.HTTP_ERROR, error.code)
        assertEquals(302, error.httpStatus)
        assertEquals(0, followed.get())
    }

    @Test
    fun `cancelling coroutine disconnects an in-flight request promptly`() {
        val received = CountDownLatch(1)
        val finished = CountDownLatch(1)
        val disconnected = CountDownLatch(1)
        val space = byteArrayOf(' '.code.toByte())
        handler.set { exchange ->
            try {
                exchange.startChunkedOk()
                received.countDown()
                while (!finished.await(40, TimeUnit.MILLISECONDS)) {
                    exchange.writeChunk(space)
                }
            } catch (_: InterruptedException) {
                // Test teardown interrupted the handler.
            } catch (_: IOException) {
                disconnected.countDown()
            } finally {
                exchange.closeQuietly()
            }
        }

        val resultRef = AtomicReference<SummaryResult?>(null)
        runBlocking {
            val job = launch(Dispatchers.Default) {
                resultRef.set(client.summarize(config, "s", "u"))
            }
            assertTrue("Server did not receive the request", received.await(3, TimeUnit.SECONDS))
            job.cancelAndJoin()
            assertTrue(job.isCancelled)
        }

        val wasDisconnected = try {
            disconnected.await(3, TimeUnit.SECONDS)
        } finally {
            finished.countDown()
        }
        assertNull("Cancelled call must not return a result", resultRef.get())
        assertTrue(
            "Cancellation must disconnect the in-flight HTTP connection",
            wasDisconnected
        )
    }

    private data class RecordedRequest(
        val method: String,
        val path: String,
        val authorization: String?,
        val contentType: String?,
        val body: String
    )
}

private data class LoopbackRequest(
    val method: String,
    val path: String,
    val headers: Map<String, String>,
    val body: String
)

/**
 * Minimal HTTP/1.1 server over a loopback-only ServerSocket. Each accepted connection handles one
 * request; keep-alive is disabled with `Connection: close`.
 */
private class LoopbackServer(
    private val handler: AtomicReference<(LoopbackExchange) -> Unit>,
    private val executor: Executor
) {
    private val serverSocket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    val port: Int get() = serverSocket.localPort
    @Volatile
    private var running = true
    private val acceptThread = Thread({
        while (running) {
            val socket = try {
                serverSocket.accept()
            } catch (_: IOException) {
                break
            }
            try {
                executor.execute {
                    try {
                        val request = readLoopbackRequest(socket)
                        handler.get()(LoopbackExchange(request, socket))
                    } catch (_: IOException) {
                        closeSocketQuietly(socket)
                    } catch (_: Exception) {
                        closeSocketQuietly(socket)
                    }
                }
            } catch (_: Exception) {
                closeSocketQuietly(socket)
            }
        }
    }, "ai-loopback-accept").apply { isDaemon = true }

    fun start() {
        acceptThread.start()
    }

    fun stop() {
        running = false
        try {
            serverSocket.close()
        } catch (_: IOException) {
            // Already closed.
        }
    }
}

private class LoopbackExchange(
    val request: LoopbackRequest,
    private val socket: Socket
) {
    private val output: OutputStream = socket.getOutputStream()
    @Volatile
    private var closed = false

    fun respond(status: Int, body: String, headers: Map<String, String> = emptyMap()) {
        try {
            val bytes = body.toByteArray(StandardCharsets.UTF_8)
            val head = StringBuilder()
            head.append("HTTP/1.1 ").append(status).append(' ').append(reason(status)).append("\r\n")
            var hasContentType = false
            for ((name, value) in headers) {
                if (name.equals("Content-Type", ignoreCase = true)) hasContentType = true
                head.append(name).append(": ").append(value).append("\r\n")
            }
            if (!hasContentType) {
                head.append("Content-Type: application/json; charset=utf-8\r\n")
            }
            head.append("Content-Length: ").append(bytes.size).append("\r\n")
            head.append("Connection: close\r\n\r\n")
            output.write(head.toString().toByteArray(StandardCharsets.ISO_8859_1))
            output.write(bytes)
            output.flush()
        } finally {
            closeQuietly()
        }
    }

    fun startChunkedOk() {
        val head = "HTTP/1.1 200 OK\r\n" +
            "Content-Type: application/json; charset=utf-8\r\n" +
            "Transfer-Encoding: chunked\r\n" +
            "Connection: close\r\n\r\n"
        output.write(head.toByteArray(StandardCharsets.ISO_8859_1))
        output.flush()
    }

    fun writeChunk(bytes: ByteArray) {
        output.write((Integer.toHexString(bytes.size) + "\r\n").toByteArray(StandardCharsets.ISO_8859_1))
        output.write(bytes)
        output.write("\r\n".toByteArray(StandardCharsets.ISO_8859_1))
        output.flush()
    }

    fun closeQuietly() {
        if (closed) return
        closed = true
        try {
            output.close()
        } catch (_: IOException) {
            // Client already closed.
        }
        closeSocketQuietly(socket)
    }

    private fun reason(status: Int): String = when (status) {
        200 -> "OK"
        302 -> "Found"
        401 -> "Unauthorized"
        429 -> "Too Many Requests"
        500 -> "Internal Server Error"
        else -> "Status"
    }
}

private fun readLoopbackRequest(socket: Socket): LoopbackRequest {
    val input = socket.getInputStream()
    val header = ByteArrayOutputStream()
    val delimiter = byteArrayOf(13, 10, 13, 10)
    var matched = 0
    while (matched < delimiter.size) {
        val next = input.read()
        if (next < 0) throw EOFException("connection closed while reading request headers")
        header.write(next)
        if (header.size() > 64 * 1024) throw IOException("request headers too large")
        val value = next.toByte()
        if (value == delimiter[matched]) {
            matched++
        } else {
            matched = if (value == delimiter[0]) 1 else 0
        }
    }
    val headText = String(header.toByteArray(), StandardCharsets.ISO_8859_1)
    val lines = headText.split("\r\n")
    val requestLine = lines[0].split(" ")
    val headers = LinkedHashMap<String, String>()
    for (line in lines.drop(1)) {
        val colon = line.indexOf(':')
        if (colon > 0) {
            headers[line.substring(0, colon).trim().lowercase()] = line.substring(colon + 1).trim()
        }
    }
    val length = headers["content-length"]?.toIntOrNull() ?: 0
    if (length < 0 || length > 2 * 1024 * 1024) throw IOException("invalid content length")
    val body = ByteArray(length)
    var offset = 0
    while (offset < length) {
        val count = input.read(body, offset, length - offset)
        if (count < 0) break
        offset += count
    }
    return LoopbackRequest(
        method = requestLine.getOrElse(0) { "" },
        path = requestLine.getOrElse(1) { "" },
        headers = headers,
        body = String(body, 0, offset, StandardCharsets.UTF_8)
    )
}

private fun closeSocketQuietly(socket: Socket) {
    try {
        socket.close()
    } catch (_: IOException) {
        // Already closed.
    }
}
