package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeviceThermostat
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.HardwareReport
import com.example.model.LiveTelemetry
import com.example.model.MinerSettings
import com.example.model.MiningStatus
import com.example.model.NativeEngineInfo
import com.example.ui.components.MetricTile
import com.example.ui.components.MinerCard
import com.example.ui.components.NoticeBanner
import com.example.ui.components.NoticeTone
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.formatDuration
import com.example.ui.components.formatHashrate
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.CharcoalElevated
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GraphiteBlack
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun DashboardScreen(
  engineInfo: NativeEngineInfo,
  hardware: HardwareReport,
  telemetry: LiveTelemetry,
  settings: MinerSettings,
  onStartMining: () -> Unit,
  onStopMining: () -> Unit,
  onPauseMining: () -> Unit,
  onResumeMining: () -> Unit,
  onSelectThreads: (Int) -> Unit,
  onToggleLowPerf: (Boolean) -> Unit,
  onRefresh: () -> Unit,
) {
  val isRunning =
    telemetry.miningStatus == MiningStatus.MINING ||
      telemetry.miningStatus == MiningStatus.INITIALIZING ||
      telemetry.miningStatus == MiningStatus.CONNECTING
  val isPaused = telemetry.miningStatus == MiningStatus.PAUSED

  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.fillMaxSize().widthIn(max = 720.dp),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      // Top header
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = "MyMiner",
              style = MaterialTheme.typography.headlineMedium,
              color = TextPrimary,
            )
            Text(
              text = "Monero (XMR) · RandomX CPU · ${hardware.primaryAbi}",
              style = MaterialTheme.typography.labelMedium,
              color = TextSecondary,
            )
          }
          IconButton(
            onClick = onRefresh,
            modifier = Modifier.testTag("dashboard_refresh_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Refresh,
              contentDescription = stringResource(R.string.cd_refresh_telemetry),
              tint = EmeraldBright,
            )
          }
        }
      }

      // Honest native engine banner
      if (!engineInfo.libraryLoaded || !engineInfo.xmrigIntegrated) {
        item {
          NoticeBanner(
            title =
              if (!engineInfo.libraryLoaded) "Native Engine: NOT LOADED"
              else "XMRig Core: NOT INTEGRATED",
            body = engineInfo.statusDetail,
            tone = NoticeTone.WARN,
            modifier = Modifier.testTag("engine_status_banner"),
          )
        }
      }

      // Hero Hashrate & Status Card
      item {
        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(20.dp),
          color = CharcoalSurface,
          border =
            BorderStroke(
              1.dp,
              when (telemetry.miningStatus) {
                MiningStatus.MINING -> EmeraldPrimary.copy(alpha = 0.65f)
                MiningStatus.ERROR -> CrimsonError.copy(alpha = 0.55f)
                MiningStatus.PAUSED -> AmberWarning.copy(alpha = 0.55f)
                else -> CharcoalBorder
              },
            ),
        ) {
          Box(
            modifier =
              Modifier.fillMaxWidth()
                .background(
                  Brush.verticalGradient(
                    colors = listOf(EmeraldContainer.copy(alpha = 0.48f), CharcoalSurface)
                  )
                )
                .padding(18.dp)
          ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column {
                  Text(
                    text = "LIVE HASHRATE",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                  )
                  Spacer(Modifier.height(2.dp))
                  Text(
                    text = formatHashrate(telemetry.hashrateHps),
                    style =
                      MaterialTheme.typography.displaySmall.copy(
                        fontFamily = JetBrainsMonoFontFamily
                      ),
                    color = if (telemetry.hashrateHps != null) EmeraldBright else TextPrimary,
                    modifier = Modifier.testTag("live_hashrate_text"),
                  )
                }
                StatusPill(
                  status = telemetry.miningStatus,
                  modifier = Modifier.testTag("mining_status_pill"),
                )
              }

              // Status explanation line
              if (!telemetry.lastStatusMessage.isNullOrBlank()) {
                Text(
                  text = telemetry.lastStatusMessage,
                  style = MaterialTheme.typography.bodySmall,
                  color =
                    when (telemetry.miningStatus) {
                      MiningStatus.ERROR -> CrimsonError
                      MiningStatus.PAUSED -> AmberWarning
                      else -> TextSecondary
                    },
                )
              }

              // Action Controls
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                if (!isRunning && !isPaused) {
                  Button(
                    onClick = onStartMining,
                    modifier = Modifier.weight(1f).height(50.dp).testTag("start_mining_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors =
                      ButtonDefaults.buttonColors(
                        containerColor = EmeraldPrimary,
                        contentColor = GraphiteBlack,
                      ),
                  ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Start Mining", style = MaterialTheme.typography.labelLarge)
                  }
                } else {
                  FilledTonalButton(
                    onClick = if (isPaused) onResumeMining else onPauseMining,
                    modifier =
                      Modifier.weight(1f).height(50.dp).testTag(if (isPaused) "resume_mining_button" else "pause_mining_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors =
                      ButtonDefaults.filledTonalButtonColors(
                        containerColor = CharcoalElevated,
                        contentColor = EmeraldBright,
                      ),
                  ) {
                    Icon(
                      if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                      contentDescription = null,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (isPaused) "Resume" else "Pause")
                  }
                  OutlinedButton(
                    onClick = onStopMining,
                    modifier = Modifier.weight(1f).height(50.dp).testTag("stop_mining_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, CrimsonError.copy(alpha = 0.7f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonError),
                  ) {
                    Icon(Icons.Rounded.Stop, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Stop")
                  }
                }
              }

              // Quick stop affordance when idle is unnecessary; show safety chip strip
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                SafetyMiniChip(
                  icon = Icons.Rounded.DeviceThermostat,
                  label = "Thermal: ${telemetry.thermal.level.label}",
                  highlightColor =
                    when {
                      telemetry.thermal.level.isSevere -> CrimsonError
                      telemetry.thermal.level.isElevated -> AmberWarning
                      else -> EmeraldBright
                    },
                  modifier = Modifier.weight(1f),
                )
                SafetyMiniChip(
                  icon =
                    if (telemetry.battery.isCharging) Icons.Rounded.BatteryChargingFull
                    else Icons.Rounded.BatteryStd,
                  label =
                    "Battery: ${telemetry.battery.levelPercent?.let { "$it%" } ?: "N/A"}" +
                      if (telemetry.battery.isCharging) " (Chg)" else "",
                  highlightColor =
                    when {
                      (telemetry.battery.levelPercent ?: 100) <= settings.criticalBatteryCutoffPercent -> CrimsonError
                      telemetry.battery.isCharging && settings.pauseWhileCharging -> AmberWarning
                      else -> TextSecondary
                    },
                  modifier = Modifier.weight(1f),
                )
              }
            }
          }
        }
      }

      // Live Statistics Grid
      item { SectionHeader(title = "Live Statistics", trailing = "REAL SENSORS ONLY") }

      item {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricTile(
              label = "Avg Hashrate",
              value = formatHashrate(telemetry.avgHashrateHps),
              icon = Icons.Rounded.Speed,
              modifier = Modifier.weight(1f),
            )
            MetricTile(
              label = "Peak Hashrate",
              value = formatHashrate(telemetry.peakHashrateHps),
              icon = Icons.Rounded.TrendingUp,
              modifier = Modifier.weight(1f),
            )
          }
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricTile(
              label = "Accepted Shares",
              value = telemetry.acceptedShares.toString(),
              sublabel = "Pool-confirmed",
              icon = Icons.Rounded.CheckCircle,
              valueColor = if (telemetry.acceptedShares > 0) EmeraldBright else TextPrimary,
              modifier = Modifier.weight(1f),
            )
            MetricTile(
              label = "Rejected Shares",
              value = telemetry.rejectedShares.toString(),
              sublabel = "Pool-rejected",
              icon = Icons.Rounded.WarningAmber,
              valueColor = if (telemetry.rejectedShares > 0) AmberWarning else TextPrimary,
              modifier = Modifier.weight(1f),
            )
          }
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricTile(
              label = "Mining Duration",
              value = formatDuration(telemetry.durationSeconds),
              icon = Icons.Rounded.Schedule,
              modifier = Modifier.weight(1f),
            )
            MetricTile(
              label = "CPU Usage",
              value = telemetry.cpuUsagePercent?.let { String.format("%.1f%%", it) } ?: "N/A",
              sublabel = if (telemetry.cpuUsagePercent == null) "Restricted by OS" else "From /proc/stat",
              icon = Icons.Rounded.Speed,
              modifier = Modifier.weight(1f),
            )
          }
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricTile(
              label = "CPU Temp",
              value = telemetry.cpuTempCelsius?.let { String.format("%.1f °C", it) } ?: "N/A",
              sublabel =
                if (telemetry.cpuTempCelsius == null) {
                  telemetry.battery.temperatureCelsius?.let { String.format("Battery: %.1f °C", it) }
                    ?: "Sensor unavailable"
                } else {
                  "SoC thermal zone"
                },
              icon = Icons.Rounded.DeviceThermostat,
              modifier = Modifier.weight(1f),
            )
            MetricTile(
              label = "RAM Usage",
              value =
                if (telemetry.memoryUsedMb != null && telemetry.memoryTotalMb != null) {
                  "${telemetry.memoryUsedMb}/${telemetry.memoryTotalMb} MB"
                } else "N/A",
              sublabel = telemetry.memoryAvailableMb?.let { "$it MB available" },
              icon = Icons.Rounded.Memory,
              modifier = Modifier.weight(1f),
            )
          }
        }
      }

      // RAM bar for RandomX Light mode awareness
      item {
        val total = hardware.totalRamMb.coerceAtLeast(1L).toFloat()
        val usedFraction = (hardware.usedRamMb.toFloat() / total).coerceIn(0f, 1f)
        MinerCard {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Memory vs RandomX Budget",
              style = MaterialTheme.typography.titleSmall,
              color = TextPrimary,
            )
            Text(
              text = if (hardware.fitsRandomXFast) "Fast OK" else if (hardware.fitsRandomXLight) "Light Only" else "Low RAM",
              style = MaterialTheme.typography.labelMedium,
              color = if (hardware.fitsRandomXLight) EmeraldBright else AmberWarning,
            )
          }
          LinearProgressIndicator(
            progress = { usedFraction },
            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
            color = if (hardware.fitsRandomXLight) EmeraldPrimary else AmberWarning,
            trackColor = CharcoalElevated,
          )
          Text(
            text = "Physical RAM: ${hardware.totalRamMb} MiB (${hardware.availableRamMb} MiB free). " +
              "RandomX Light needs ~256 MiB + 2 MiB/thread; Fast mode needs ~2080 MiB. " +
              "Virtual RAM/swap does not substitute for physical RAM.",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
          )
        }
      }

      // Conservative Performance Controls
      item { SectionHeader(title = "Performance Profile", trailing = "SAFE DEFAULT") }

      item {
        MinerCard {
          Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "Low Performance Mode",
                  style = MaterialTheme.typography.titleSmall,
                  color = TextPrimary,
                )
                Text(
                  text = "Targets ~20–25% CPU workload where enforceable to protect thermals and battery.",
                  style = MaterialTheme.typography.bodySmall,
                  color = TextSecondary,
                )
              }
              Spacer(Modifier.width(12.dp))
              Switch(
                checked = settings.lowPerformanceMode,
                onCheckedChange = onToggleLowPerf,
                modifier = Modifier.testTag("low_perf_mode_switch"),
                colors =
                  SwitchDefaults.colors(
                    checkedThumbColor = GraphiteBlack,
                    checkedTrackColor = EmeraldPrimary,
                  ),
              )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  text = "CPU Threads",
                  style = MaterialTheme.typography.titleSmall,
                  color = TextPrimary,
                )
                Text(
                  text = "Max safe on device: ${hardware.maxSafeThreads}",
                  style = MaterialTheme.typography.labelMedium,
                  color = TextSecondary,
                )
              }
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                listOf(1, 2, 3).forEach { count ->
                  val allowed = count <= hardware.maxSafeThreads
                  val selected = settings.selectedThreads == count
                  Surface(
                    onClick = { onSelectThreads(count) },
                    enabled = allowed,
                    modifier =
                      Modifier.weight(1f).height(48.dp).testTag("thread_selector_$count"),
                    shape = RoundedCornerShape(10.dp),
                    color =
                      when {
                        selected -> EmeraldContainer
                        allowed -> CharcoalElevated
                        else -> CharcoalSurface
                      },
                    border =
                      BorderStroke(
                        1.dp,
                        when {
                          selected -> EmeraldPrimary
                          allowed -> CharcoalBorder
                          else -> CharcoalBorder.copy(alpha = 0.45f)
                        },
                      ),
                  ) {
                    Box(contentAlignment = Alignment.Center) {
                      Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                      ) {
                        if (selected) {
                          Icon(
                            Icons.Rounded.Verified,
                            contentDescription = null,
                            tint = EmeraldBright,
                            modifier = Modifier.size(16.dp),
                          )
                        }
                        Text(
                          text = "$count ${if (count == 1) "Thread" else "Threads"}",
                          style = MaterialTheme.typography.labelMedium,
                          fontWeight = FontWeight.SemiBold,
                          color =
                            when {
                              selected -> EmeraldBright
                              allowed -> TextPrimary
                              else -> TextMuted
                            },
                        )
                      }
                    }
                  }
                }
              }
            }
          }
        }
      }

      item { Spacer(Modifier.height(12.dp)) }
    }
  }
}

@Composable
private fun SafetyMiniChip(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  label: String,
  highlightColor: androidx.compose.ui.graphics.Color,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(10.dp),
    color = CharcoalElevated,
    border = BorderStroke(1.dp, CharcoalBorder),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = highlightColor,
        modifier = Modifier.size(16.dp),
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = TextPrimary,
        maxLines = 1,
      )
    }
  }
}
