package com.yinliu.music.ai

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.InternalCoroutinesApi
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.MalformedURLException
import java.net.SocketTimeoutException
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import javax.net.ssl.HttpsURLConnection

/**
 * One-shot, OpenAI-compatible Chat Completions client for the optional XINLE AI summary.
 *
 * This class performs network I/O only inside an explicit [summarize] call. It has no background
 * worker, retry loop, fallback endpoint or telemetry. The request goes solely to the endpoint
 * resolved from the user-supplied [AiConfig.baseUrl].
 *
 * Timeouts are constructor parameters so local tests can use short values; defaults are 10 s
 * connect and 30 s read. `WoleSummaryClient` is a type alias of this class.
 */
class OpenAiCompatibleSummaryClient(
    private val connectTimeoutMs: Int = DEFAULT_CONNECT_TIMEOUT_MS,
    private val readTimeoutMs: Int = DEFAULT_READ_TIMEOUT_MS
) {
    init {
        require(connectTimeoutMs in 1..MAX_TIMEOUT_MS) {
            "connectTimeoutMs must be between 1 and $MAX_TIMEOUT_MS"
        }
        require(readTimeoutMs in 1..MAX_TIMEOUT_MS) {
            "readTimeoutMs must be between 1 and $MAX_TIMEOUT_MS"
        }
    }

    /**
     * Sends exactly one POST to `<normalized base URL>/chat/completions` and parses
     * `choices[0].message.content`.
     *
     * Non-cancellation transport/HTTP/protocol failures are returned as [SummaryResult.Error]
     * with a Chinese message; cancellation is rethrown so structured concurrency works normally.
     * No automatic retry and no silent provider/model fallback are performed.
     */
    suspend fun summarize(
        config: AiConfig,
        systemPrompt: String,
        userPrompt: String
    ): SummaryResult {
        val request = try {
            SummaryProtocol.buildRequest(config, systemPrompt, userPrompt)
        } catch (error: SummaryException) {
            return error.toUserError()
        }

        return try {
            val response = executeBlocking(request)
            if (response.statusCode !in 200..299) {
                throw SummaryProtocol.classifyHttpError(response, listOf(request.apiKey))
            }
            SummaryResult.Success(SummaryProtocol.parseResponseBody(response.body))
        } catch (error: CancellationException) {
            throw error
        } catch (error: SummaryException) {
            error.toUserError()
        } catch (_: SocketTimeoutException) {
            SummaryResult.Error(SummaryErrorCode.TIMEOUT, SummaryErrorCode.TIMEOUT.userMessage)
        } catch (_: MalformedURLException) {
            SummaryResult.Error(SummaryErrorCode.INVALID_URL, SummaryErrorCode.INVALID_URL.userMessage)
        } catch (_: IOException) {
            SummaryResult.Error(SummaryErrorCode.NETWORK, SummaryErrorCode.NETWORK.userMessage)
        } catch (_: Exception) {
            // Never let a transport-library/runtime failure crash the UI caller or leak details.
            SummaryResult.Error(SummaryErrorCode.NETWORK, SummaryErrorCode.NETWORK.userMessage)
        }
    }

    /**
     * Runs blocking HttpURLConnection work on a dedicated daemon I/O thread and bridges it to
     * structured concurrency with [suspendCancellableCoroutine].
     *
     * Cancelling the caller invokes `disconnect()` and interrupts the worker immediately, even
     * while `read()` is blocked. (A Job completion handler would only run after this coroutine
     * finishes, which is too late to unblock socket I/O.) The worker never touches the
     * continuation after cancellation and never exposes transport exceptions to the UI raw.
     */
    @OptIn(InternalCoroutinesApi::class)
    private suspend fun executeBlocking(request: SummaryRequest): HttpResponseData =
        suspendCancellableCoroutine { continuation ->
            val connectionRef = AtomicReference<HttpURLConnection?>(null)
            val active = AtomicBoolean(true)
            val worker = Thread({
                try {
                    val result = performBlocking(request, connectionRef, active)
                    if (continuation.isActive) {
                        val token = continuation.tryResume(result)
                        if (token != null) continuation.completeResume(token)
                    }
                } catch (_: CancellationException) {
                    // Cancellation is delivered by the continuation itself.
                } catch (error: Throwable) {
                    if (continuation.isActive) {
                        val token = continuation.tryResumeWithException(error)
                        if (token != null) continuation.completeResume(token)
                    }
                }
            }, "WoleSummaryIo")
            worker.isDaemon = true

            continuation.invokeOnCancellation {
                active.set(false)
                try {
                    worker.interrupt()
                } catch (_: Exception) {
                    // Best effort; disconnect below is the primary unblock mechanism.
                }
                try {
                    connectionRef.get()?.disconnect()
                } catch (_: Exception) {
                    // Best effort release of a blocked socket.
                }
            }

            try {
                worker.start()
            } catch (error: Throwable) {
                if (continuation.isActive) {
                    val token = continuation.tryResumeWithException(error)
                    if (token != null) continuation.completeResume(token)
                }
            }
        }

    private fun performBlocking(
        request: SummaryRequest,
        connectionRef: AtomicReference<HttpURLConnection?>,
        active: AtomicBoolean
    ): HttpResponseData {
        val url = URL(request.endpointUrl)
        val connection = (url.openConnection() as? HttpURLConnection)
            ?: throw SummaryException(SummaryErrorCode.INVALID_URL)
        connectionRef.set(connection)
        if (connection !is HttpsURLConnection &&
            !(url.protocol.equals("http", ignoreCase = true) && isLoopbackHost(url.host))
        ) {
            connection.disconnectSafely()
            throw SummaryException(SummaryErrorCode.INVALID_URL)
        }

        try {
            ensureActive(active)
            connection.connectTimeout = connectTimeoutMs
            connection.readTimeout = readTimeoutMs
            connection.useCaches = false
            connection.instanceFollowRedirects = false
            connection.doInput = true
            connection.doOutput = true
            connection.requestMethod = "POST"
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.setRequestProperty("Accept", "application/json")
            // apiKey is validated to token-safe characters before reaching this point.
            connection.setRequestProperty("Authorization", "Bearer ${request.apiKey}")
            connection.setRequestProperty("Connection", "close")

            val payload = request.bodyJson.toByteArray(StandardCharsets.UTF_8)
            connection.setFixedLengthStreamingMode(payload.size)
            try {
                connection.outputStream.use { output ->
                    output.write(payload)
                    output.flush()
                }
            } catch (error: Exception) {
                ensureActive(active)
                throw error
            }

            val status = try {
                connection.responseCode
            } catch (error: Exception) {
                ensureActive(active)
                throw error
            }
            val isSuccess = status in 200..299
            val maxBytes = if (isSuccess) {
                SummaryProtocol.MAX_RESPONSE_BYTES
            } else {
                SummaryProtocol.MAX_ERROR_BODY_BYTES
            }
            val stream = try {
                if (isSuccess) connection.inputStream else connection.errorStream
            } catch (error: IOException) {
                ensureActive(active)
                throw error
            }
            val limited = readLimited(stream, maxBytes, active)
            ensureActive(active)

            val headers = HashMap<String, List<String>>()
            val headerFields = connection.headerFields
            if (headerFields != null) {
                for ((name, values) in headerFields) {
                    if (name != null && values != null) {
                        headers[name] = values.filterNotNull()
                    }
                }
            }

            if (isSuccess) {
                if (limited.truncated) {
                    throw SummaryException(
                        SummaryErrorCode.INVALID_RESPONSE,
                        "${SummaryErrorCode.INVALID_RESPONSE.userMessage}（响应超过 1 MB 上限）"
                    )
                }
                val body = limited.text ?: throw SummaryException(
                    SummaryErrorCode.INVALID_RESPONSE,
                    "${SummaryErrorCode.INVALID_RESPONSE.userMessage}（响应不是有效的 UTF-8 文本）"
                )
                return HttpResponseData(statusCode = status, headers = headers, body = body)
            }
            // Error bodies are capped at 8 KB and decoded tolerantly; invalid UTF-8 is treated
            // as absent rather than blocking HTTP status classification.
            return HttpResponseData(
                statusCode = status,
                headers = headers,
                body = limited.text ?: ""
            )
        } finally {
            active.set(false)
            connection.disconnectSafely()
        }
    }

    private fun ensureActive(active: AtomicBoolean) {
        if (!active.get()) throw CancellationException("AI request cancelled")
    }

    private fun HttpURLConnection.disconnectSafely() {
        try {
            disconnect()
        } catch (_: Exception) {
            // Nothing useful to do; the response/error or cancellation is already decided.
        }
    }

    /**
     * Reads at most [maxBytes] from [stream]. A response that exceeds the cap is not buffered in
     * full and is flagged as truncated; the caller rejects oversized 2xx bodies.
     */
    private fun readLimited(
        stream: InputStream?,
        maxBytes: Int,
        active: AtomicBoolean
    ): LimitedRead {
        if (stream == null) return LimitedRead(text = "", truncated = false)
        return try {
            stream.use { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(8_192)
                var truncated = false
                while (true) {
                    if (!active.get()) throw CancellationException("AI request cancelled")
                    val count = input.read(buffer)
                    if (!active.get()) throw CancellationException("AI request cancelled")
                    if (count == -1) break
                    if (count == 0) continue
                    val remaining = maxBytes - output.size()
                    if (remaining <= 0) {
                        truncated = true
                        break
                    }
                    if (count > remaining) {
                        output.write(buffer, 0, remaining)
                        truncated = true
                        break
                    }
                    output.write(buffer, 0, count)
                }
                LimitedRead(
                    text = decodeUtf8Strict(output.toByteArray()),
                    truncated = truncated
                )
            }
        } catch (error: IOException) {
            if (!active.get()) throw CancellationException("AI request cancelled")
            throw error
        }
    }

    private fun isLoopbackHost(host: String): Boolean {
        val normalized = host.lowercase(Locale.ROOT)
        return normalized == "localhost" || normalized == "127.0.0.1"
    }

    private data class LimitedRead(
        val text: String?,
        val truncated: Boolean
    )

    companion object {
        const val DEFAULT_CONNECT_TIMEOUT_MS = 10_000
        const val DEFAULT_READ_TIMEOUT_MS = 30_000
        private const val MAX_TIMEOUT_MS = 300_000
    }
}

/**
 * XINLE-facing name. It is the exact same type as [OpenAiCompatibleSummaryClient], so both names
 * can be used interchangeably in Kotlin call sites.
 */
typealias WoleSummaryClient = OpenAiCompatibleSummaryClient
