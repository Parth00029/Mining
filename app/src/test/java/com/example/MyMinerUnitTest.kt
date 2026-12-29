package com.example

import com.example.hardware.DeviceTelemetryMonitor
import com.example.model.PoolConfig
import com.example.model.ThermalLevel
import com.example.pool.PoolConnectionTester
import com.example.pool.PoolValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MyMinerUnitTest {

  // Real-length syntactically valid Monero Base58 mainnet format (starts with '4', 95 chars, no 0/O/I/l)
  private val validStandardWallet = "4" + "A".repeat(94)
  private val validSubaddress = "8" + "B".repeat(94)
  private val validIntegratedWallet = "4" + "C".repeat(105)

  @Test
  fun `validates standard, integrated, and subaddress Monero wallets`() {
    assertNull(PoolValidator.validateWalletAddress(validStandardWallet))
    assertNull(PoolValidator.validateWalletAddress(validSubaddress))
    assertNull(PoolValidator.validateWalletAddress(validIntegratedWallet))
  }

  @Test
  fun `rejects invalid wallet addresses and seed phrases`() {
    assertNotNull(PoolValidator.validateWalletAddress(""))
    assertNotNull(PoolValidator.validateWalletAddress("1BitcoinAddress"))
    assertNotNull(PoolValidator.validateWalletAddress("4" + "0".repeat(94))) // '0' disallowed in Base58
    assertNotNull(PoolValidator.validateWalletAddress("4" + "O".repeat(94))) // 'O' disallowed in Base58
    assertNotNull(PoolValidator.validateWalletAddress("4" + "A".repeat(50))) // wrong length
    val fakeSeed = "alpha beta gamma delta epsilon zeta eta theta iota kappa lambda mu"
    assertTrue(PoolValidator.looksLikeSeedPhrase(fakeSeed))
    assertNotNull(PoolValidator.validateWalletAddress(fakeSeed))
  }

  @Test
  fun `validates pool hostname and port strictly`() {
    assertNull(PoolValidator.validateHostname("pool.example.org"))
    assertNull(PoolValidator.validateHostname("192.168.1.10"))
    assertNotNull(PoolValidator.validateHostname(""))
    assertNotNull(PoolValidator.validateHostname("stratum+tcp://pool.example.org:3333"))
    assertNotNull(PoolValidator.validateHostname("not_a_host"))
    assertNotNull(PoolValidator.validateHostname("999.1.1.1"))

    assertNull(PoolValidator.validatePort("443"))
    assertNull(PoolValidator.validatePort("3333"))
    assertNotNull(PoolValidator.validatePort("0"))
    assertNotNull(PoolValidator.validatePort("70000"))
    assertNotNull(PoolValidator.validatePort("abc"))
  }

  @Test
  fun `pool config validation warns when TLS disabled and blocks seed phrase in password`() {
    val noTls =
      PoolValidator.validate(
        PoolConfig(
          hostname = "pool.example.org",
          port = "3333",
          walletAddress = validStandardWallet,
          tlsEnabled = false,
        )
      )
    assertTrue(noTls.isValid)
    assertNotNull(noTls.securityWarning)

    val seedInPass =
      PoolValidator.validate(
        PoolConfig(
          hostname = "pool.example.org",
          port = "443",
          walletAddress = validStandardWallet,
          password = "one two three four five six seven eight nine ten eleven twelve",
          tlsEnabled = true,
        )
      )
    assertFalse(seedInPass.isValid)
  }

  @Test
  fun `parses little endian Monero target hex into pool difficulty`() {
    // target = 0x00010000 -> difficulty = 0xFFFFFFFF / 0x00010000 = 65535
    assertEquals(65535L, PoolConnectionTester.parseMoneroDifficultyFromTargetHex("00000100"))
    assertNull(PoolConnectionTester.parseMoneroDifficultyFromTargetHex(""))
    assertNull(PoolConnectionTester.parseMoneroDifficultyFromTargetHex("00000000"))
    assertNull(PoolConnectionTester.parseMoneroDifficultyFromTargetHex("invalid"))
  }

  @Test
  fun `maps Android thermal statuses conservatively`() {
    assertFalse(DeviceTelemetryMonitor.mapThermalStatus(0).isElevated)
    assertTrue(DeviceTelemetryMonitor.mapThermalStatus(2).isElevated) // MODERATE
    assertFalse(DeviceTelemetryMonitor.mapThermalStatus(2).isSevere)
    assertTrue(DeviceTelemetryMonitor.mapThermalStatus(3).isSevere) // SEVERE
    assertEquals(ThermalLevel.CRITICAL, DeviceTelemetryMonitor.mapThermalStatus(4))
  }
}
