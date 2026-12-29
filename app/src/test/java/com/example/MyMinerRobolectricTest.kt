package com.example

import android.content.Context
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import com.example.nativebridge.NativeMinerBridge
import com.example.pool.PoolConnectionTester
import com.example.model.ConnectionState
import com.example.model.PoolConfig
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MyMinerRobolectricTest {

  @Test
  fun `app name matches MyMiner`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals("MyMiner", context.getString(R.string.app_name))
  }

  @Test
  fun `manifest declares required foreground service and notification permissions`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val pkgInfo =
      context.packageManager.getPackageInfo(
        context.packageName,
        PackageManager.GET_PERMISSIONS or PackageManager.GET_SERVICES,
      )
    val perms = pkgInfo.requestedPermissions?.toSet().orEmpty()
    assertTrue(perms.contains("android.permission.INTERNET"))
    assertTrue(perms.contains("android.permission.FOREGROUND_SERVICE"))
    assertTrue(perms.contains("android.permission.POST_NOTIFICATIONS"))
    val serviceNames = pkgInfo.services?.map { it.name }.orEmpty()
    assertTrue(serviceNames.any { it.endsWith("MiningForegroundService") })
  }

  @Test
  fun `native bridge honestly reports unintegrated engine without faking hashrate`() {
    val info = NativeMinerBridge.getEngineInfo()
    assertFalse(info.xmrigIntegrated)
    val benchError = NativeMinerBridge.startBenchmark(threads = 1, maxDurationSeconds = 15)
    assertNotNull(benchError)
    val snap = NativeMinerBridge.getSnapshot()
    assertEquals(0.0, snap.hashrateCurrent, 0.0)
    assertEquals(0L, snap.acceptedShares)
  }

  @Test
  fun `pool tester rejects invalid hostname without claiming connection`() = runTest {
    val tester = PoolConnectionTester()
    val res =
      tester.testConnection(
        PoolConfig(
          hostname = "http://invalid host",
          port = "443",
          walletAddress = "4" + "A".repeat(94),
          tlsEnabled = true,
        )
      )
    assertEquals(ConnectionState.FAILED, res.connectionState)
    assertFalse(res.authenticated)
    assertNotNull(res.errorMessage)
  }
}
