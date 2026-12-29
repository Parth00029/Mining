package com.example.pool

import com.example.model.ConnectionState
import com.example.model.PoolConfig
import com.example.model.PoolConnectionResult
import com.example.nativebridge.NativeFoundShare
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class StratumJob(
  val jobId: String,
  val blobHex: String,
  val seedHashHex: String,
  val targetHex: String,
  val difficulty: Long?,
)

interface StratumListener {
  fun onConnectionUpdate(result: PoolConnectionResult)
  fun onJobReceived(job: StratumJob)
  fun onShareResult(accepted: Boolean, errorMessage: String?)
  fun onDisconnected(reason: String)
}

/**
 * Persistent Monero Stratum JSON-RPC 2.0 client using Android's native Conscrypt TLS store.
 *
 * Security guarantees:
 * - Strict CA certificate verification and HTTPS hostname verification are ALWAYS enabled when TLS is on.
 * - Never disables TrustManager or HostnameVerifier.
 * - Submits only genuine RandomX hashes found by the native engine.
 */
class StratumMiningClient(private val listener: StratumListener) {

  private val connected = AtomicBoolean(false)
  private val nextRpcId = AtomicInteger(1)
  private val writeLock = Any()

  @Volatile private var socket: Socket? = null
  @Volatile private var writer: BufferedWriter? = null
  @Volatile private var sessionId: String = ""
  @Volatile private var lastAcceptedShareTs: Long? = null
  @Volatile private var rejectedCount: Long = 0L
  @Volatile private var currentTlsVerified: Boolean = false
  @Volatile private var currentTlsProtocol: String? = null
  @Volatile private var currentDifficulty: Long? = null

  private val pendingShareIds = mutableSetOf<Int>()

  val isConnected: Boolean
    get() = connected.get()

  suspend fun connectAndRun(config: PoolConfig, connectTimeoutMs: Int = 10_000) =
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
        listener.onConnectionUpdate(
          PoolConnectionResult(
            connectionState = ConnectionState.FAILED,
            errorMessage = reason.ifBlank { "Invalid pool configuration." },
            statusMessage = "Validation failed",
            checkedAtMillis = System.currentTimeMillis(),
          )
        )
        listener.onDisconnected(reason.ifBlank { "Invalid pool configuration." })
        return@withContext
      }

      val host = config.hostname.trim()
      val port = config.port.trim().toInt()
      var localSocket: Socket? = null

      try {
        listener.onConnectionUpdate(
          PoolConnectionResult(
            connectionState = ConnectionState.TESTING,
            statusMessage = "Connecting via ${if (config.tlsEnabled) "TLS" else "TCP"} to $host:$port…",
          )
        )

        val rawSocket = Socket()
        rawSocket.connect(InetSocketAddress(host, port), connectTimeoutMs)
        rawSocket.soTimeout = 180_000 // Allow idle periods between Stratum job pushes

        var tlsVerified = false
        var tlsProtocol: String? = null
        localSocket =
          if (config.tlsEnabled) {
            val sslFactory = SSLSocketFactory.getDefault() as SSLSocketFactory
            val sslSocket = sslFactory.createSocket(rawSocket, host, port, true) as SSLSocket
            // Strict RFC-2818 hostname verification against Android's system CA certificates.
            val params = sslSocket.sslParameters
            params.endpointIdentificationAlgorithm = "HTTPS"
            sslSocket.sslParameters = params
            sslSocket.startHandshake()
            tlsVerified = sslSocket.session.isValid
            tlsProtocol = sslSocket.session.protocol
            sslSocket
          } else {
            rawSocket
          }

        socket = localSocket
        currentTlsVerified = tlsVerified
        currentTlsProtocol = tlsProtocol
        rejectedCount = 0L
        lastAcceptedShareTs = null
        sessionId = ""
        synchronized(pendingShareIds) { pendingShareIds.clear() }

        val localWriter =
          BufferedWriter(OutputStreamWriter(localSocket.getOutputStream(), StandardCharsets.UTF_8))
        val reader =
          BufferedReader(InputStreamReader(localSocket.getInputStream(), StandardCharsets.UTF_8))
        writer = localWriter
        connected.set(true)

        val loginId = nextRpcId.getAndIncrement()
        val loginPayload =
          JSONObject()
            .put("id", loginId)
            .put("jsonrpc", "2.0")
            .put("method", "login")
            .put(
              "params",
              JSONObject()
                .put("login", config.walletAddress.trim())
                .put("pass", config.password)
                .put("rigid", config.workerName.trim().ifBlank { "myminer" })
                .put("agent", "MyMiner-Android/1.0 (RandomX/1.2.1)"),
            )
        sendJson(loginPayload)

        while (connected.get()) {
          val line = reader.readLine() ?: break
          if (line.isBlank()) continue
          handleServerMessage(line, loginId)
        }

        if (connected.getAndSet(false)) {
          listener.onDisconnected("Pool closed the Stratum connection.")
        }
      } catch (ex: SSLHandshakeException) {
        connected.set(false)
        val msg = "TLS certificate verification failed: ${ex.message ?: "Untrusted certificate"}"
        listener.onConnectionUpdate(
          PoolConnectionResult(
            connectionState = ConnectionState.FAILED,
            tlsVerified = false,
            errorMessage = msg,
            statusMessage = "TLS verification failed",
            checkedAtMillis = System.currentTimeMillis(),
          )
        )
        listener.onDisconnected(msg)
      } catch (ex: Exception) {
        val wasConnected = connected.getAndSet(false)
        val msg = "${ex.javaClass.simpleName}: ${ex.message ?: "Connection failed"}"
        if (wasConnected || sessionId.isBlank()) {
          listener.onConnectionUpdate(
            PoolConnectionResult(
              connectionState = ConnectionState.FAILED,
              tlsVerified = currentTlsVerified,
              tlsProtocol = currentTlsProtocol,
              errorMessage = msg,
              statusMessage = "Disconnected",
              checkedAtMillis = System.currentTimeMillis(),
            )
          )
          listener.onDisconnected(msg)
        }
      } finally {
        connected.set(false)
        writer = null
        runCatching { localSocket?.close() }
        socket = null
      }
    }

  private fun handleServerMessage(line: String, loginId: Int) {
    val json = runCatching { JSONObject(line) }.getOrNull() ?: return
    val id = json.optInt("id", -1)
    val method = json.optString("method", "")
    val errorObj = json.optJSONObject("error")
    val resultObj = json.optJSONObject("result")

    // Pool-pushed job notification
    if (method == "job") {
      val params = json.optJSONObject("params") ?: return
      parseAndDispatchJob(params)
      return
    }

    // Login response
    if (id == loginId) {
      if (errorObj != null) {
        val errMsg = errorObj.optString("message", "Rejected by pool")
        listener.onConnectionUpdate(
          PoolConnectionResult(
            connectionState = ConnectionState.FAILED,
            authenticated = false,
            tlsVerified = currentTlsVerified,
            tlsProtocol = currentTlsProtocol,
            errorMessage = "Stratum login rejected: $errMsg",
            statusMessage = "Authentication rejected",
            checkedAtMillis = System.currentTimeMillis(),
          )
        )
        disconnect()
        return
      }
      val sid = resultObj?.optString("id", "").orEmpty()
      if (sid.isBlank()) {
        listener.onConnectionUpdate(
          PoolConnectionResult(
            connectionState = ConnectionState.TCP_ONLY_REACHABLE,
            authenticated = false,
            tlsVerified = currentTlsVerified,
            tlsProtocol = currentTlsProtocol,
            errorMessage = "Pool replied without a Stratum session ID.",
            statusMessage = "Unexpected response",
            checkedAtMillis = System.currentTimeMillis(),
          )
        )
        disconnect()
        return
      }
      sessionId = sid
      val initialJob = resultObj?.optJSONObject("job")
      if (initialJob != null) {
        parseAndDispatchJob(initialJob)
      }
      emitAuthenticatedStatus()
      return
    }

    // Share submission response
    val isShareAck = synchronized(pendingShareIds) { pendingShareIds.remove(id) }
    if (isShareAck) {
      if (errorObj != null) {
        rejectedCount += 1
        val errMsg = errorObj.optString("message", "Share rejected")
        listener.onShareResult(accepted = false, errorMessage = errMsg)
        emitAuthenticatedStatus(lastError = errMsg)
      } else {
        val status = resultObj?.optString("status", "").orEmpty()
        if (status.equals("OK", ignoreCase = true)) {
          lastAcceptedShareTs = System.currentTimeMillis()
          listener.onShareResult(accepted = true, errorMessage = null)
          emitAuthenticatedStatus()
        } else {
          rejectedCount += 1
          val errMsg = "Unexpected share status: ${status.ifBlank { "empty" }}"
          listener.onShareResult(accepted = false, errorMessage = errMsg)
          emitAuthenticatedStatus(lastError = errMsg)
        }
      }
    }
  }

  private fun parseAndDispatchJob(jobObj: JSONObject) {
    val jobId = jobObj.optString("job_id", "")
    val blob = jobObj.optString("blob", "")
    val seedHash = jobObj.optString("seed_hash", "")
    val target = jobObj.optString("target", "")
    if (jobId.isBlank() || blob.isBlank() || seedHash.isBlank() || target.isBlank()) return
    val difficulty = PoolConnectionTester.parseMoneroDifficultyFromTargetHex(target)
    currentDifficulty = difficulty
    listener.onJobReceived(
      StratumJob(
        jobId = jobId,
        blobHex = blob,
        seedHashHex = seedHash,
        targetHex = target,
        difficulty = difficulty,
      )
    )
    if (sessionId.isNotBlank()) {
      emitAuthenticatedStatus()
    }
  }

  private fun emitAuthenticatedStatus(lastError: String? = null) {
    listener.onConnectionUpdate(
      PoolConnectionResult(
        connectionState = ConnectionState.AUTHENTICATED,
        authenticated = true,
        tlsVerified = currentTlsVerified,
        tlsProtocol = currentTlsProtocol,
        poolDifficulty = currentDifficulty,
        lastAcceptedShareTimestamp = lastAcceptedShareTs,
        rejectedShareCount = rejectedCount,
        errorMessage = lastError,
        statusMessage =
          if (currentTlsVerified) "Authenticated (${currentTlsProtocol ?: "TLS"} verified)"
          else "Authenticated (unencrypted TCP)",
        checkedAtMillis = System.currentTimeMillis(),
      )
    )
  }

  fun submitShare(share: NativeFoundShare): Boolean {
    if (!connected.get() || sessionId.isBlank()) return false
    val rpcId = nextRpcId.getAndIncrement()
    synchronized(pendingShareIds) { pendingShareIds.add(rpcId) }
    val payload =
      JSONObject()
        .put("id", rpcId)
        .put("jsonrpc", "2.0")
        .put("method", "submit")
        .put(
          "params",
          JSONObject()
            .put("id", sessionId)
            .put("job_id", share.jobId)
            .put("nonce", share.nonceHex)
            .put("result", share.resultHashHex),
        )
    return sendJson(payload).also { sent ->
      if (!sent) {
        synchronized(pendingShareIds) { pendingShareIds.remove(rpcId) }
      }
    }
  }

  fun sendKeepAlive(): Boolean {
    if (!connected.get() || sessionId.isBlank()) return false
    val payload =
      JSONObject()
        .put("id", nextRpcId.getAndIncrement())
        .put("jsonrpc", "2.0")
        .put("method", "keepalived")
        .put("params", JSONObject().put("id", sessionId))
    return sendJson(payload)
  }

  private fun sendJson(payload: JSONObject): Boolean {
    return runCatching {
        synchronized(writeLock) {
          val w = writer ?: return false
          w.write(payload.toString())
          w.write("\n")
          w.flush()
        }
        true
      }
      .getOrDefault(false)
  }

  fun disconnect() {
    connected.set(false)
    runCatching { socket?.close() }
  }
}
