package com.example.ui.screens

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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.data.local.MiningSessionEntity
import com.example.model.HardwareReport
import com.example.model.MinerSettings
import com.example.model.NativeEngineInfo
import com.example.ui.components.MinerCard
import com.example.ui.components.NoticeBanner
import com.example.ui.components.NoticeTone
import com.example.ui.components.SectionHeader
import com.example.ui.components.formatDuration
import com.example.ui.components.formatHashrate
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GraphiteBlack
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SystemNoticesScreen(
  hardware: HardwareReport,
  engineInfo: NativeEngineInfo,
  settings: MinerSettings,
  sessions: List<MiningSessionEntity>,
  onTogglePauseCharging: (Boolean) -> Unit,
  onToggleThermalPause: (Boolean) -> Unit,
  onBatteryCutoffChange: (Int) -> Unit,
  onDeleteSession: (Long) -> Unit,
  onClearSessions: () -> Unit,
) {
  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.fillMaxSize().widthIn(max = 720.dp),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      item {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = "System & Notices",
            style = MaterialTheme.typography.headlineMedium,
            color = TextPrimary,
          )
          Text(
            text = "Safety controls, session logs, compatibility, and GPL-3.0 notices",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
          )
        }
      }

      item {
        NoticeBanner(
          title = "Lava Yuva 2 / 3 GB RAM Feasibility Advisory",
          body =
            "A 3 GB physical RAM phone (such as UNISOC T606 with 3 GB virtual swap) cannot safely run " +
              "RandomX Fast Mode (2080 MiB dataset). Light Mode (256 MiB cache) is slower and still heavily " +
              "constrained by Android LMK, thermals, and battery wear. Mobile CPU mining is not profitable.",
          tone = NoticeTone.WARN,
        )
      }

      item { SectionHeader(title = "Thermal & Battery Safety") }

      item {
        MinerCard {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Pause While Charging",
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary,
              )
              Text(
                text = "Reduces combined battery charging + CPU heat stress.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
              )
            }
            Spacer(Modifier.width(12.dp))
            Switch(
              checked = settings.pauseWhileCharging,
              onCheckedChange = onTogglePauseCharging,
              modifier = Modifier.testTag("pause_while_charging_switch"),
              colors = SwitchDefaults.colors(checkedThumbColor = GraphiteBlack, checkedTrackColor = EmeraldPrimary),
            )
          }

          HorizontalDivider(color = com.example.ui.theme.CharcoalBorder)

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Thermal Protection Pause",
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary,
              )
              Text(
                text = "Pauses on Moderate thermal status and always stops on Severe/Critical.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
              )
            }
            Spacer(Modifier.width(12.dp))
            Switch(
              checked = settings.thermalPauseEnabled,
              onCheckedChange = onToggleThermalPause,
              modifier = Modifier.testTag("thermal_pause_switch"),
              colors = SwitchDefaults.colors(checkedThumbColor = GraphiteBlack, checkedTrackColor = EmeraldPrimary),
            )
          }

          HorizontalDivider(color = com.example.ui.theme.CharcoalBorder)

          Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = "Critical Battery Stop Threshold",
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary,
              )
              Text(
                text = "${settings.criticalBatteryCutoffPercent}%",
                style = MaterialTheme.typography.labelMedium,
                color = EmeraldBright,
              )
            }
            Slider(
              value = settings.criticalBatteryCutoffPercent.toFloat(),
              onValueChange = { onBatteryCutoffChange(it.toInt()) },
              valueRange = 10f..40f,
              steps = 5,
              colors = SliderDefaults.colors(thumbColor = EmeraldBright, activeTrackColor = EmeraldPrimary),
              modifier = Modifier.testTag("battery_cutoff_slider"),
            )
          }
        }
      }

      item { SectionHeader(title = "Device & Build Audit") }

      item {
        MinerCard {
          AuditRow("Device Model", hardware.deviceModel)
          AuditRow("SoC / Hardware", hardware.socModel)
          AuditRow("Android / API", "${hardware.androidRelease} (API ${hardware.apiLevel})")
          AuditRow("Supported ABIs", hardware.supportedAbis.joinToString(", "))
          AuditRow("CPU Cores", hardware.cpuCores.toString())
          AuditRow("Hardware AES / SHA2 / NEON", "${boolLabel(hardware.hasHardwareAes)} / ${boolLabel(hardware.hasSha2)} / ${boolLabel(hardware.hasNeon)}")
          AuditRow("NDK/CMake Build Flag", if (BuildConfig.NATIVE_BUILD_CONFIGURED) "Enabled" else "Unavailable in container")
          AuditRow("XMRig Source Vendored", if (BuildConfig.XMRIG_SOURCE_VENDORED) "Present" else "Not vendored")
          AuditRow("Native Library Loaded", if (engineInfo.libraryLoaded) "Yes" else "No")
        }
      }

      item { SectionHeader(title = "Network Transparency & Licensing") }

      item {
        MinerCard {
          Text(
            text = "Network Destinations",
            style = MaterialTheme.typography.titleSmall,
            color = TextPrimary,
          )
          Text(
            text =
              "MyMiner performs ZERO hidden telemetry, analytics, or background downloads. " +
                "Outbound traffic only goes to the exact Stratum pool hostname and port you explicitly configure " +
                "when you tap Test Handshake or Start Mining.",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
          )
          HorizontalDivider(color = com.example.ui.theme.CharcoalBorder)
          Text(
            text = "GPL-3.0 Attribution (Upstream XMRig)",
            style = MaterialTheme.typography.titleSmall,
            color = TextPrimary,
          )
          Text(
            text =
              "The native integration layer targets upstream XMRig (https://github.com/xmrig/xmrig), " +
                "licensed under GNU General Public License v3.0 (GPL-3.0). See LICENSE and THIRD_PARTY_NOTICES.md " +
                "in the repository root. Any distributed APK containing linked XMRig binaries must preserve " +
                "GPL-3.0 notices and complete corresponding source availability.",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
          )
        }
      }

      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          SectionHeader(title = "Session History")
          if (sessions.isNotEmpty()) {
            TextButton(
              onClick = onClearSessions,
              modifier = Modifier.testTag("clear_sessions_button"),
            ) {
              Text("Clear", color = CrimsonError)
            }
          }
        }
      }

      if (sessions.isEmpty()) {
        item {
          MinerCard {
            Column(
              modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(Icons.Rounded.History, contentDescription = null, tint = TextMuted, modifier = Modifier.size(32.dp))
              Text("No mining sessions logged yet.", style = MaterialTheme.typography.titleSmall, color = TextSecondary)
              Text(
                "Session attempts, errors, and thermal stops are stored locally in Room.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
              )
            }
          }
        }
      } else {
        items(sessions, key = { it.id }) { session ->
          SessionRow(session = session, onDelete = { onDeleteSession(session.id) })
        }
      }

      item { Spacer(Modifier.height(12.dp)) }
    }
  }
}

@Composable
private fun AuditRow(label: String, value: String) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.Top,
  ) {
    Text(text = label, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
    Spacer(Modifier.width(12.dp))
    Text(
      text = value,
      style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
      color = TextPrimary,
    )
  }
}

@Composable
private fun SessionRow(session: MiningSessionEntity, onDelete: () -> Unit) {
  val dateStr =
    SimpleDateFormat("MMM dd, HH:mm:ss", Locale.getDefault()).format(Date(session.startedAtMillis))
  MinerCard {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
          text = "${session.exitStatus} · ${formatHashrate(session.avgHashrateHps)}",
          style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
          color = TextPrimary,
        )
        Text(
          text = "$dateStr · ${session.threads}T · ${formatDuration(session.durationSeconds)} · ${session.poolHostname}",
          style = MaterialTheme.typography.labelSmall,
          color = TextMuted,
        )
        Text(text = session.notes, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
      }
      IconButton(
        onClick = onDelete,
        modifier = Modifier.testTag("delete_session_${session.id}"),
      ) {
        Icon(
          Icons.Rounded.DeleteOutline,
          contentDescription = stringResource(R.string.cd_delete_record),
          tint = TextSecondary,
        )
      }
    }
  }
}

private fun boolLabel(value: Boolean?): String =
  when (value) {
    true -> "Yes"
    false -> "No"
    null -> "N/A"
  }
