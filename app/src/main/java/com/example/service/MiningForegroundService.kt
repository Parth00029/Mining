package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.MyMinerApplication
import com.example.R
import com.example.data.local.MiningSessionEntity
import com.example.hardware.DeviceTelemetryMonitor
import com.example.model.MinerSettings
import com.example.model.MiningStatus
import com.example.model.PoolConnectionResult
import com.example.model.ThermalLevel
import com.example.nativebridge.NativeMinerBridge
import com.example.pool.StratumJob
import com.example.pool.StratumListener
import com.example.pool.StratumMiningClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Foreground service strictly started by explicit user action.
 * Coordinates:
 * - Strict-TLS Monero Stratum JSON-RPC 2.0 session (StratumMiningClient)
 * - Real native RandomX v1.2.1 Light Mode worker threads (NativeMinerBridge)
 * - Android thermal & battery safety protections
 *
 * Never restarts automatically (START_NOT_STICKY), never hides mining, and never fabricates metrics.
 */
class MiningForegroundService : Service() {

  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
  private var sessionJob: Job? = null
  private var stratumJob: Job? = null
  private var stratumClient: StratumMiningClient? = null
  private var wakeLock: PowerManager.WakeLock? = null
  private var powerManager: PowerManager? = null
  private var thermalListener: Any? = null
  private var batteryReceiverRegistered = false

  private var currentStatus: MiningStatus = MiningStatus.STOPPED
  private var currentSettings: MinerSettings = MinerSettings()
  private var activeSessionId: Long? = null
  private var sessionStartedAtMillis: Long = 0L
  private var lastReason: String = "Stopped"

  private val batteryReceiver =
    object : BroadcastReceiver() {
      override fun onReceive(context: Context?, intent: Intent?) {
        if (intent == null || currentStatus == MiningStatus.STOPPED) return
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val isCharging =
          status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        val percent =
          if (level >= 0 && scale > 0) ((level * 100f) / scale).toInt() else return

        if (percent <= currentSettings.criticalBatteryCutoffPercent) {
          stopWithReason("Stopped: Battery critically low ($percent%).")
          return
        }
        if (currentSettings.pauseWhileCharging && isCharging && currentStatus == MiningStatus.MINING) {
          pauseWithReason("Paused: Device is charging (safety setting).")
        }
      }
    }

  override fun onCreate() {
    super.onCreate()
    powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
    createNotificationChannel()
    registerThermalAndBatteryMonitors()
  }

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    when (intent?.action) {
      ACTION_START_MINING -> handleStartMining()
      ACTION_PAUSE -> pauseWithReason("Paused by user.")
      ACTION_RESUME -> handleResume()
      ACTION_STOP -> stopWithReason("Stopped by user.")
      else -> stopSelf()
    }
    return START_NOT_STICKY
  }

  private fun handleStartMining() {
    val repo = (application as MyMinerApplication).repository
    promoteToForeground(buildNotification(MiningStatus.INITIALIZING, "Checking device & RandomX…"))

    sessionJob?.cancel()
    stratumJob?.cancel()
    stratumClient?.disconnect()

    sessionJob =
      serviceScope.launch {
        currentSettings = repo.settingsFlow.first()
        sessionStartedAtMillis = System.currentTimeMillis()
        currentStatus = MiningStatus.INITIALIZING
        lastReason = "Initializing RandomX safety checks…"
        repo.updateLiveTelemetry(
          currentStatus,
          currentSettings.selectedThreads,
          currentSettings.lowPerformanceMode,
          lastReason,
        )

        // Battery safety check
        val battery = DeviceTelemetryMonitor(applicationContext).readBatterySnapshot()
        if (battery.levelPercent != null && battery.levelPercent <= currentSettings.criticalBatteryCutoffPercent) {
          stopWithReason("Refused to start: battery is critically low (${battery.levelPercent}%).")
          return@launch
        }
        if (currentSettings.pauseWhileCharging && battery.isCharging) {
          stopWithReason("Refused to start: device is charging and Pause While Charging is enabled.")
          return@launch
        }

        // Thermal safety check
        val thermal = DeviceTelemetryMonitor(applicationContext).readThermalSnapshot(battery.temperatureCelsius)
        if (thermal.level.isSevere) {
          stopWithReason("Refused to start: device thermal status is ${thermal.level.label}.")
          return@launch
        }
        if (currentSettings.thermalPauseEnabled && thermal.level.isElevated) {
          stopWithReason("Refused to start: device thermal status is ${thermal.level.label}.")
          return@launch
        }

        val sessionId =
          repo.recordSession(
            MiningSessionEntity(
              startedAtMillis = sessionStartedAtMillis,
              mode = "Pool Mining (RandomX rx/0 Light)",
              threads = currentSettings.selectedThreads,
              lowPerformanceMode = currentSettings.lowPerformanceMode,
              poolHostname = currentSettings.poolConfig.hostname.ifBlank { "Unconfigured" },
              exitStatus = "Initializing",
              notes = "User-initiated foreground session.",
            )
          )
        activeSessionId = sessionId

        // Start native RandomX v1.2.1 coordinator (non-blocking)
        val configJson = repo.buildMiningConfigJson(currentSettings)
        val nativeError = NativeMinerBridge.startMining(configJson)
        if (nativeError != null) {
          currentStatus = MiningStatus.ERROR
          lastReason = nativeError
          repo.updateLiveTelemetry(
            status = MiningStatus.ERROR,
            threads = currentSettings.selectedThreads,
            lowPerf = currentSettings.lowPerformanceMode,
            message = nativeError,
          )
          finalizeSessionRecord("Error", nativeError, 0L)
          notifyStatus(MiningStatus.ERROR, "RandomX unavailable — stopped")
          releaseWakeLock()
          stopForegroundCompat()
          stopSelf()
          return@launch
        }

        acquireWakeLock()
        currentStatus = MiningStatus.CONNECTING
        lastReason = "Connecting to Stratum pool…"
        notifyStatus(currentStatus, "Connecting to ${currentSettings.poolConfig.hostname}…")

        val client =
          StratumMiningClient(
            object : StratumListener {
              override fun onConnectionUpdate(result: PoolConnectionResult) {
                repo.updatePoolConnection(result)
              }

              override fun onJobReceived(job: StratumJob) {
                val jobErr =
                  NativeMinerBridge.setMiningJob(
                    jobId = job.jobId,
                    blobHex = job.blobHex,
                    seedHashHex = job.seedHashHex,
                    targetHex = job.targetHex,
                  )
                if (jobErr != null) {
                  lastReason = "Job rejected: $jobErr"
                } else if (currentStatus != MiningStatus.PAUSED) {
                  currentStatus = MiningStatus.MINING
                  lastReason =
                    "RandomX Light active · diff ${job.difficulty ?: "N/A"}"
                }
              }

              override fun onShareResult(accepted: Boolean, errorMessage: String?) {
                NativeMinerBridge.recordShareOutcome(accepted, errorMessage.orEmpty())
                if (!accepted && !errorMessage.isNullOrBlank()) {
                  lastReason = "Share rejected: $errorMessage"
                }
              }

              override fun onDisconnected(reason: String) {
                if (currentStatus != MiningStatus.STOPPED && currentStatus != MiningStatus.ERROR) {
                  stopWithReason("Error: Stratum disconnected ($reason)")
                }
              }
            }
          )
        stratumClient = client

        stratumJob =
          serviceScope.launch(Dispatchers.IO) {
            client.connectAndRun(currentSettings.poolConfig)
          }

        var tick = 0
        while (isActive && currentStatus != MiningStatus.STOPPED && currentStatus != MiningStatus.ERROR) {
          // Submit any genuine RandomX shares found by native worker threads
          val shares = NativeMinerBridge.pollFoundShares()
          for (share in shares) {
            client.submitShare(share)
          }

          // Send Stratum keepalived every ~60 seconds
          if (tick > 0 && tick % 120 == 0 && client.isConnected) {
            serviceScope.launch(Dispatchers.IO) { client.sendKeepAlive() }
          }

          // Update telemetry every ~2 seconds
          if (tick % 4 == 0) {
            val snap = NativeMinerBridge.getSnapshot()
            if (snap.state == MiningStatus.ERROR && !snap.lastError.isNullOrBlank()) {
              stopWithReason("Error: ${snap.lastError}")
              break
            }
            val elapsed = ((System.currentTimeMillis() - sessionStartedAtMillis) / 1000L).coerceAtLeast(0L)
            val displayStatus =
              when {
                currentStatus == MiningStatus.PAUSED -> MiningStatus.PAUSED
                snap.state == MiningStatus.MINING -> MiningStatus.MINING
                snap.state == MiningStatus.INITIALIZING -> MiningStatus.INITIALIZING
                else -> currentStatus
              }
            currentStatus = displayStatus
            repo.updateLiveTelemetry(
              status = displayStatus,
              threads = currentSettings.selectedThreads,
              lowPerf = currentSettings.lowPerformanceMode,
              message = snap.lastError ?: lastReason,
              durationSeconds = elapsed,
            )
            val hrText =
              if (snap.hashrateCurrent > 0.0) String.format("%.1f H/s", snap.hashrateCurrent)
              else "Initializing…"
            notifyStatus(
              displayStatus,
              "$hrText · ${snap.acceptedShares} acc / ${snap.rejectedShares} rej",
            )
          }

          tick++
          delay(500L)
        }
      }
  }

  private fun pauseWithReason(reason: String) {
    if (currentStatus == MiningStatus.STOPPED || currentStatus == MiningStatus.ERROR) return
    NativeMinerBridge.pauseMining()
    currentStatus = MiningStatus.PAUSED
    lastReason = reason
    releaseWakeLock()
    val repo = (application as MyMinerApplication).repository
    val elapsed =
      if (sessionStartedAtMillis > 0L) ((System.currentTimeMillis() - sessionStartedAtMillis) / 1000L).coerceAtLeast(0L)
      else 0L
    repo.updateLiveTelemetry(currentStatus, currentSettings.selectedThreads, currentSettings.lowPerformanceMode, reason, elapsed)
    notifyStatus(currentStatus, reason)
  }

  private fun handleResume() {
    if (currentStatus != MiningStatus.PAUSED) return
    val battery = DeviceTelemetryMonitor(applicationContext).readBatterySnapshot()
    val thermal = DeviceTelemetryMonitor(applicationContext).readThermalSnapshot(battery.temperatureCelsius)
    if (thermal.level.isSevere || (currentSettings.thermalPauseEnabled && thermal.level.isElevated)) {
      pauseWithReason("Cannot resume: thermal status is ${thermal.level.label}.")
      return
    }
    if (currentSettings.pauseWhileCharging && battery.isCharging) {
      pauseWithReason("Cannot resume while charging (safety setting).")
      return
    }
    NativeMinerBridge.resumeMining()
    acquireWakeLock()
    currentStatus = MiningStatus.MINING
    lastReason = "Resumed by user."
    notifyStatus(currentStatus, "Active · ${currentSettings.selectedThreads} thread(s)")
  }

  private fun stopWithReason(reason: String) {
    val wasRunning = currentStatus != MiningStatus.STOPPED
    val finalStatus =
      if (reason.startsWith("Error") || reason.startsWith("Refused")) MiningStatus.ERROR
      else MiningStatus.STOPPED
    currentStatus = finalStatus
    lastReason = reason

    stratumClient?.disconnect()
    stratumClient = null
    stratumJob?.cancel()
    stratumJob = null
    NativeMinerBridge.stopMining()
    sessionJob?.cancel()
    sessionJob = null

    val elapsed =
      if (sessionStartedAtMillis > 0L) ((System.currentTimeMillis() - sessionStartedAtMillis) / 1000L).coerceAtLeast(0L)
      else 0L
    releaseWakeLock()
    val repo = (application as MyMinerApplication).repository
    repo.updateLiveTelemetry(finalStatus, currentSettings.selectedThreads, currentSettings.lowPerformanceMode, reason, elapsed)
    if (wasRunning || activeSessionId != null) {
      serviceScope.launch { finalizeSessionRecord(finalStatus.label, reason, elapsed) }
    }
    stopForegroundCompat()
    stopSelf()
  }

  private suspend fun finalizeSessionRecord(exitStatus: String, notes: String, durationSeconds: Long) {
    val id = activeSessionId ?: return
    val repo = (application as MyMinerApplication).repository
    val snap = NativeMinerBridge.getSnapshot()
    repo.updateSession(
      MiningSessionEntity(
        id = id,
        startedAtMillis = sessionStartedAtMillis,
        endedAtMillis = System.currentTimeMillis(),
        durationSeconds = durationSeconds,
        mode = "Pool Mining (RandomX rx/0 Light)",
        threads = currentSettings.selectedThreads,
        lowPerformanceMode = currentSettings.lowPerformanceMode,
        poolHostname = currentSettings.poolConfig.hostname.ifBlank { "Unconfigured" },
        avgHashrateHps = snap.hashrateAvg.takeIf { it > 0.0 },
        peakHashrateHps = snap.hashratePeak.takeIf { it > 0.0 },
        acceptedShares = snap.acceptedShares,
        rejectedShares = snap.rejectedShares,
        exitStatus = exitStatus,
        notes = notes,
      )
    )
    activeSessionId = null
  }

  private fun registerThermalAndBatteryMonitors() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      val listener =
        PowerManager.OnThermalStatusChangedListener { status ->
          val level = DeviceTelemetryMonitor.mapThermalStatus(status)
          handleThermalChange(level)
        }
      thermalListener = listener
      runCatching { powerManager?.addThermalStatusListener(listener) }
    }

    runCatching {
      ContextCompat.registerReceiver(
        this,
        batteryReceiver,
        IntentFilter(Intent.ACTION_BATTERY_CHANGED),
        ContextCompat.RECEIVER_NOT_EXPORTED,
      )
      batteryReceiverRegistered = true
    }
  }

  private fun handleThermalChange(level: ThermalLevel) {
    if (currentStatus != MiningStatus.MINING && currentStatus != MiningStatus.PAUSED) return
    when {
      level.isSevere -> stopWithReason("Stopped: Severe thermal status (${level.label}).")
      currentSettings.thermalPauseEnabled && level.isElevated && currentStatus == MiningStatus.MINING ->
        pauseWithReason("Paused: Elevated thermal status (${level.label}).")
    }
  }

  private fun acquireWakeLock() {
    if (wakeLock?.isHeld == true) return
    wakeLock =
      powerManager
        ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "MyMiner::ActiveMiningSession")
        ?.apply {
          setReferenceCounted(false)
          acquire(60 * 60 * 1000L)
        }
  }

  private fun releaseWakeLock() {
    runCatching {
      if (wakeLock?.isHeld == true) wakeLock?.release()
    }
  }

  private fun createNotificationChannel() {
    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    val channel =
      NotificationChannel(
        CHANNEL_ID,
        getString(R.string.notif_channel_mining_name),
        NotificationManager.IMPORTANCE_LOW,
      ).apply {
        description = getString(R.string.notif_channel_mining_desc)
        setShowBadge(false)
      }
    nm.createNotificationChannel(channel)
  }

  private fun buildNotification(status: MiningStatus, contentText: String): Notification {
    val openIntent =
      PendingIntent.getActivity(
        this,
        0,
        Intent(this, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
      )

    val stopIntent =
      PendingIntent.getService(
        this,
        1,
        Intent(this, MiningForegroundService::class.java).apply { action = ACTION_STOP },
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
      )

    val builder =
      NotificationCompat.Builder(this, CHANNEL_ID)
        .setSmallIcon(R.mipmap.ic_launcher)
        .setContentTitle("MyMiner · ${status.label}")
        .setContentText(contentText)
        .setContentIntent(openIntent)
        .setOngoing(
          status == MiningStatus.MINING ||
            status == MiningStatus.INITIALIZING ||
            status == MiningStatus.CONNECTING ||
            status == MiningStatus.PAUSED
        )
        .setPriority(NotificationCompat.PRIORITY_LOW)
        .setCategory(NotificationCompat.CATEGORY_SERVICE)
        .addAction(0, getString(R.string.notif_action_stop), stopIntent)

    if (status == MiningStatus.MINING) {
      val pauseIntent =
        PendingIntent.getService(
          this,
          2,
          Intent(this, MiningForegroundService::class.java).apply { action = ACTION_PAUSE },
          PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
      builder.addAction(0, getString(R.string.notif_action_pause), pauseIntent)
    } else if (status == MiningStatus.PAUSED) {
      val resumeIntent =
        PendingIntent.getService(
          this,
          3,
          Intent(this, MiningForegroundService::class.java).apply { action = ACTION_RESUME },
          PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
      builder.addAction(0, getString(R.string.notif_action_resume), resumeIntent)
    }

    return builder.build()
  }

  private fun promoteToForeground(notification: Notification) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
      startForeground(
        NOTIFICATION_ID,
        notification,
        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
      )
    } else {
      startForeground(NOTIFICATION_ID, notification)
    }
  }

  private fun notifyStatus(status: MiningStatus, text: String) {
    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    nm.notify(NOTIFICATION_ID, buildNotification(status, text))
  }

  private fun stopForegroundCompat() {
    stopForeground(STOP_FOREGROUND_REMOVE)
  }

  override fun onDestroy() {
    stratumClient?.disconnect()
    NativeMinerBridge.stopMining()
    releaseWakeLock()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      (thermalListener as? PowerManager.OnThermalStatusChangedListener)?.let { listener ->
        runCatching { powerManager?.removeThermalStatusListener(listener) }
      }
    }
    if (batteryReceiverRegistered) {
      runCatching { unregisterReceiver(batteryReceiver) }
      batteryReceiverRegistered = false
    }
    serviceScope.cancel()
    super.onDestroy()
  }

  companion object {
    const val CHANNEL_ID = "myminer_active_session"
    const val NOTIFICATION_ID = 1001

    const val ACTION_START_MINING = "com.example.action.START_MINING"
    const val ACTION_PAUSE = "com.example.action.PAUSE_MINING"
    const val ACTION_RESUME = "com.example.action.RESUME_MINING"
    const val ACTION_STOP = "com.example.action.STOP_MINING"

    fun startMining(context: Context) {
      val intent = Intent(context, MiningForegroundService::class.java).apply { action = ACTION_START_MINING }
      ContextCompat.startForegroundService(context, intent)
    }

    fun sendAction(context: Context, action: String) {
      val intent = Intent(context, MiningForegroundService::class.java).apply { this.action = action }
      context.startService(intent)
    }
  }
}
