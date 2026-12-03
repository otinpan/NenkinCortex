package com.nenkincortex.network

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URI
import java.net.URL

class ServerAddress private constructor(val baseUrl: String) {
    val healthUrl: String get() = "$baseUrl/health"
    companion object {
        const val EMULATOR = "http://10.0.2.2:8080"
        fun parse(value: String, debug: Boolean): ServerAddress {
            val uri = try { URI(value.trim()) } catch (_: Exception) { throw IllegalArgumentException("Invalid URL") }
            require(uri.scheme in setOf("http", "https") && !uri.host.isNullOrBlank())
            require(uri.rawUserInfo == null && uri.rawQuery == null && uri.rawFragment == null)
            require(uri.rawPath.isNullOrEmpty() || uri.rawPath == "/")
            require(uri.port == -1 || uri.port in 1..65535)
            require(!uri.rawAuthority.endsWith(":"))
            if (uri.scheme == "http") require(debug && uri.host in setOf("10.0.2.2", "127.0.0.1", "localhost"))
            return ServerAddress("${uri.scheme}://${uri.rawAuthority}")
        }
    }
}

enum class ConnectionState { UNCHECKED, CHECKING, CONNECTED, OFFLINE, TIMEOUT, HTTP_ERROR, INVALID_RESPONSE, INCOMPATIBLE, CANCELED }
data class HealthResult(val state: ConnectionState, val httpStatus: Int? = null)
data class HealthPayload(val status: String, val apiVersion: String)
data class HttpReply(val status: Int, val contentType: String?, val body: String)
fun interface HealthParser { fun parse(body: String): HealthPayload }
fun interface HealthTransport { fun get(url: String): HttpReply }
fun interface ServerClient { suspend fun check(address: ServerAddress): HealthResult }

class HttpServerClient(
    private val transport: HealthTransport,
    private val parser: HealthParser
) : ServerClient {
    override suspend fun check(address: ServerAddress): HealthResult = withContext(Dispatchers.IO) {
        try {
            currentCoroutineContext().ensureActive()
            val response = transport.get(address.healthUrl)
            currentCoroutineContext().ensureActive()
            when {
                response.status != 200 -> HealthResult(ConnectionState.HTTP_ERROR, response.status)
                response.contentType?.substringBefore(';')?.trim()?.lowercase() != "application/json" -> HealthResult(ConnectionState.INVALID_RESPONSE)
                else -> {
                    val payload = parser.parse(response.body)
                    when {
                        payload.status != "ok" -> HealthResult(ConnectionState.INVALID_RESPONSE)
                        payload.apiVersion != "v1" -> HealthResult(ConnectionState.INCOMPATIBLE)
                        else -> HealthResult(ConnectionState.CONNECTED)
                    }
                }
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: SocketTimeoutException) {
            HealthResult(ConnectionState.TIMEOUT)
        } catch (_: IOException) {
            HealthResult(ConnectionState.OFFLINE)
        } catch (_: IllegalArgumentException) {
            HealthResult(ConnectionState.INVALID_RESPONSE)
        }
    }
}

/** No redirects/retries; bounded response and socket waits. Runs only through Coroutine IO. */
class UrlConnectionTransport(
    private val timeoutMs: Int = 3000,
    private val totalTimeoutMs: Int = 6000,
    private val maxBytes: Int = 4096
) : HealthTransport {
    init { require(timeoutMs > 0 && totalTimeoutMs > 0 && maxBytes > 0) }
    override fun get(url: String): HttpReply {
        val connection = URL(url).openConnection() as HttpURLConnection
        val started = System.nanoTime()
        fun remaining(): Int {
            val left = totalTimeoutMs - (System.nanoTime() - started) / 1_000_000
            if (left <= 0) throw SocketTimeoutException()
            return minOf(timeoutMs.toLong(), left).toInt().coerceAtLeast(1)
        }
        try {
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.requestMethod = "GET"
            connection.connectTimeout = remaining()
            connection.readTimeout = remaining()
            connection.setRequestProperty("Accept", "application/json")
            val status = connection.responseCode
            if (status != 200) return HttpReply(status, connection.contentType, "")
            require(connection.contentLengthLong <= maxBytes) { "Response too large" }
            val output = java.io.ByteArrayOutputStream()
            connection.inputStream.use { stream ->
                val buffer = ByteArray(512)
                while (true) {
                    connection.readTimeout = remaining()
                    val count = stream.read(buffer)
                    if (count == -1) break
                    require(output.size() + count <= maxBytes) { "Response too large" }
                    output.write(buffer, 0, count)
                }
            }
            return HttpReply(status, connection.contentType, output.toString("UTF-8"))
        } finally {
            connection.disconnect()
        }
    }
}
