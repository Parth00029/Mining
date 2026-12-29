package com.example.pool

import com.example.model.ConnectionState
import com.example.model.PoolConfig
import com.example.model.PoolConnectionResult
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.charset.StandardCharsets
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Performs a real Stratum TCP/TLS reachability and login handshake test using Android's
 * strict default TLS TrustManager and HTTPS hostname verification.
 *
 * Security & Honesty guarantees:
 * - NEVER disables certificate validation or hostname verification.
 * - NEVER starts mining or submits fabricated shares.
 * - Reports AUTHENTICATED only after the remote Stratum server actually returns a valid `result.id` / `job`.
 */
class PoolConnectionTester {

  suspend fun testConnection(config: PoolConfig, timeoutMs: Int = 8_000): PoolConnectionResult =
    withContext(Dispatchers.IO) {
      val validation = PoolValidator.validate(config)
      if (!validation.isValid) {
        val reason =
          listOfNotNull(
            validation.hostnameError,
            validation.portError,
            validation.walletError,
            validation.workerError,
          ).joinToString(" ")
        return@withContext PoolConnectionResult(
          connectionState = ConnectionState.FAILED,
          errorMessage = reason.ifBlank { "Invalid pool configuration." },
          statusMessage = "Validation failed",
          checkedAtMillis = System.currentTimeMillis(),
        )
      }

      val host = config.hostname.trim()
      val port = config.port.trim().toInt()
      val now = System.currentTimeMillis()
      var socket: Socket? = null

      try {
        val rawSocket = Socket()
        rawSocket.connect(InetSocketAddress(host, port), timeoutMs)
        rawSocket.soTimeout = timeoutMs

        var tlsProtocol: String? = null
        var tlsVerified = false

        socket =
          if (config.tlsEnabled) {
            val sslFactory = SSLSocketFactory.getDefault() as SSLSocketFactory
            val sslSocket = sslFactory.createSocket(rawSocket, host, port, true) as SSLSocket
            // Enforce strict RFC-2818 hostname verification against system CA certificates.
            val params = sslSocket.sslParameters
            params.endpointIdentificationAlgorithm = "HTTPS"
            sslSocket.sslParameters = params
            sslSocket.startHandshake()
            tlsProtocol = sslSocket.session.protocol
            tlsVerified = sslSocket.session.isValid
            sslSocket
          } else {
            rawSocket
          }

        val writer =
          BufferedWriter(OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8))
        val reader =
          BufferedReader(InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8))

        val workerLogin =
          if (config.workerName.isNotBlank()) config.workerName.trim() else "myminer"
        val loginPayload =
          JSONObject()
            .put("id", 1)
            .put("jsonrpc", "2.0")
            .put("method", "login")
            .put(
              "params",
              JSONObject()
                .put("login", config.walletAddress.trim())
                .put("pass", config.password)
                .put("rigid", workerLogin)
                .put("agent", "MyMiner-Android/1.0 (StratumCheck)"),
            )

        writer.write(loginPayload.toString())
        writer.write("\n")
        writer.flush()

        val responseLine = reader.readLine()
        if (responseLine.isNullOrBlank()) {
          return@withContext PoolConnectionResult(
            connectionState = ConnectionState.TCP_ONLY_REACHABLE,
            authenticated = false,
            tlsVerified = tlsVerified,
            tlsProtocol = tlsProtocol,
            errorMessage = "Pool closed connection without responding to Stratum login.",
            statusMessage = "No Stratum response",
            checkedAtMillis = now,
          )
        }

        val responseJson = JSONObject(responseLine)
        val errorObj = responseJson.optJSONObject("error")
        if (errorObj != null) {
          val errMsg = errorObj.optString("message", "Rejected by pool")
          return@withContext PoolConnectionResult(
            connectionState = ConnectionState.FAILED,
            authenticated = false,
            tlsVerified = tlsVerified,
            tlsProtocol = tlsProtocol,
            errorMessage = "Stratum login rejected: $errMsg",
            statusMessage = "Authentication rejected",
            checkedAtMillis = now,
          )
        }

        val resultObj = responseJson.optJSONObject("result")
        val sessionId = resultObj?.optString("id", "").orEmpty()
        val jobObj = resultObj?.optJSONObject("job")
        val targetHex = jobObj?.optString("target", "").orEmpty()
        val difficulty = parseMoneroDifficultyFromTargetHex(targetHex)

        if (sessionId.isNotBlank()) {
          PoolConnectionResult(
            connectionState = ConnectionState.AUTHENTICATED,
            authenticated = true,
            tlsVerified = tlsVerified,
            tlsProtocol = tlsProtocol,
            poolDifficulty = difficulty,
            statusMessage =
              if (tlsVerified) {
                "Stratum login accepted ($tlsProtocol verified)"
              } else {
                "Stratum login accepted (unencrypted TCP)"
              },
            checkedAtMillis = now,
          )
        } else {
          PoolConnectionResult(
            connectionState = ConnectionState.TCP_ONLY_REACHABLE,
            authenticated = false,
            tlsVerified = tlsVerified,
            tlsProtocol = tlsProtocol,
            errorMessage = "Server responded, but no Stratum session ID was returned.",
            statusMessage = "Unexpected response",
            checkedAtMillis = now,
          )
        }
      } catch (ex: SSLHandshakeException) {
        PoolConnectionResult(
          connectionState = ConnectionState.FAILED,
          authenticated = false,
          tlsVerified = false,
          errorMessage = "TLS certificate verification failed: ${ex.message ?: "Untrusted certificate"}",
          statusMessage = "TLS verification failed",
          checkedAtMillis = now,
        )
      } catch (ex: Exception) {
        PoolConnectionResult(
          connectionState = ConnectionState.FAILED,
          authenticated = false,
          tlsVerified = false,
          errorMessage = "${ex.javaClass.simpleName}: ${ex.message ?: "Connection failed"}",
          statusMessage = "Connection failed",
          checkedAtMillis = now,
        )
      } finally {
        runCatching { socket?.close() }
      }
    }

  companion object {
    /**
     * Converts a 32-bit little-endian Monero Stratum job target hex string into difficulty.
     * Returns null if target is missing or malformed.
     */
    fun parseMoneroDifficultyFromTargetHex(targetHex: String): Long? {
      val clean = targetHex.trim()
      if (clean.length != 8 && clean.length != 16) return null
      return runCatching {
        val bytes = clean.chunked(2).map { it.toInt(16).toLong() }
        var target = 0L
        if (bytes.size == 4) {
          for (i in 3 downTo 0) {
            target = (target shl 8) or bytes[i]
          }
          if (target <= 0L) null else (0xFFFFFFFFL / target)
        } else {
          var upper = 0L
          for (i in 7 downTo 4) {
            upper = (upper shl 8) or bytes[i]
          }
          if (upper <= 0L) null else (0xFFFFFFFFL / upper)
        }
      }.getOrNull()
    }
  }
}
