package com.example.pool

import com.example.model.PoolConfig
import java.net.InetAddress

data class PoolValidationResult(
  val isValid: Boolean,
  val hostnameError: String? = null,
  val portError: String? = null,
  val walletError: String? = null,
  val workerError: String? = null,
  val securityWarning: String? = null,
)

/**
 * Pure Kotlin validation rules for Monero Stratum pool configuration.
 * Fully unit-testable on the JVM without Android dependencies.
 */
object PoolValidator {

  private val MONERO_BASE58_REGEX = Regex("^[123456789ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz]+$")
  private val HOSTNAME_LABEL_REGEX = Regex("^[a-zA-Z0-9]([a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?$")
  private val WORKER_REGEX = Regex("^[a-zA-Z0-9._-]{0,32}$")
  private val IPV4_REGEX = Regex("^(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})$")

  fun validate(config: PoolConfig): PoolValidationResult {
    val hostError = validateHostname(config.hostname)
    val portError = validatePort(config.port)
    val walletError = validateWalletAddress(config.walletAddress)
    val workerError = validateWorkerName(config.workerName)
    val seedWarning =
      if (looksLikeSeedPhrase(config.password) || looksLikeSeedPhrase(config.workerName)) {
        "Never enter a wallet seed phrase or private key in pool fields."
      } else if (!config.tlsEnabled) {
        "TLS is disabled. Credentials and job traffic travel unencrypted."
      } else {
        null
      }

    val isSeedBlocked =
      looksLikeSeedPhrase(config.walletAddress) ||
        looksLikeSeedPhrase(config.password) ||
        looksLikeSeedPhrase(config.workerName)

    val valid = hostError == null && portError == null && walletError == null && workerError == null && !isSeedBlocked
    return PoolValidationResult(
      isValid = valid,
      hostnameError = hostError,
      portError = portError,
      walletError = if (looksLikeSeedPhrase(config.walletAddress)) "Never enter a wallet seed phrase. Use only your public Monero address." else walletError,
      workerError = workerError,
      securityWarning = seedWarning,
    )
  }

  fun validateHostname(raw: String): String? {
    val host = raw.trim()
    if (host.isEmpty()) return "Pool hostname is required."
    if (host.contains("://") || host.contains("/") || host.contains(" ") || host.contains(":")) {
      return "Enter only the hostname or IPv4 address (no scheme, path, or port)."
    }
    if (host.length > 253) return "Hostname exceeds 253 characters."

    val ipv4Match = IPV4_REGEX.matchEntire(host)
    if (ipv4Match != null) {
      val validOctets = ipv4Match.groupValues.drop(1).all { it.toIntOrNull() in 0..255 }
      return if (validOctets) null else "Invalid IPv4 address."
    }

    val labels = host.split(".")
    if (labels.size < 2 || labels.any { !HOSTNAME_LABEL_REGEX.matches(it) }) {
      return "Invalid pool hostname format (example: pool.example.org)."
    }
    return null
  }

  fun validatePort(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return "Pool port is required."
    val port = trimmed.toIntOrNull() ?: return "Port must be a number between 1 and 65535."
    if (port !in 1..65535) return "Port must be between 1 and 65535."
    return null
  }

  /**
   * Validates Monero mainnet/stagenet/testnet public wallet address format:
   * - Standard primary address: starts with '4', length 95, Base58
   * - Integrated address: starts with '4', length 106, Base58
   * - Subaddress: starts with '8', length 95, Base58
   */
  fun validateWalletAddress(raw: String): String? {
    val addr = raw.trim()
    if (addr.isEmpty()) return "Public Monero wallet address is required."
    if (looksLikeSeedPhrase(addr)) {
      return "Seed phrases are never accepted. Enter only a public Monero address."
    }
    val validPrefixAndLength =
      when (addr.first()) {
        '4' -> addr.length == 95 || addr.length == 106
        '8' -> addr.length == 95
        else -> false
      }
    if (!validPrefixAndLength) {
      return "Must be a valid Monero public address (starts with 4 [95/106 chars] or 8 [95 chars])."
    }
    if (!MONERO_BASE58_REGEX.matches(addr)) {
      return "Address contains invalid Base58 characters (0, O, I, l are disallowed)."
    }
    return null
  }

  fun validateWorkerName(raw: String): String? {
    val worker = raw.trim()
    if (worker.isEmpty()) return null
    if (!WORKER_REGEX.matches(worker)) {
      return "Use up to 32 letters, digits, '.', '_', or '-'."
    }
    return null
  }

  fun looksLikeSeedPhrase(text: String): Boolean {
    val words = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    return words.size >= 12 && words.all { word -> word.all { it.isLetter() } }
  }

  fun resolveHostname(host: String): InetAddress {
    return InetAddress.getByName(host.trim())
  }
}
