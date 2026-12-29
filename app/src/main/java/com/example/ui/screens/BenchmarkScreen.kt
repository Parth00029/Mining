package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.BenchmarkResultEntity
import com.example.model.CompatibilityCheckItem
import com.example.model.MinerSettings
import com.example.ui.components.CheckBadge
import com.example.ui.components.MinerCard
import com.example.ui.components.NoticeBanner
import com.example.ui.components.NoticeTone
import com.example.ui.components.SectionHeader
import com.example.ui.components.formatHashrate
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.CharcoalElevated
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldContainer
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
fun BenchmarkScreen(
  checks: List<CompatibilityCheckItem>,
  settings: MinerSettings,
  isRunning: Boolean,
  statusMessage: String?,
  history: List<BenchmarkResultEntity>,
  onSelectDuration: (Int) -> Unit,
  onRunBenchmark: () -> Unit,
  onDeleteResult: (Long) -> Unit,
  onClearHistory: () -> Unit,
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
            text = "RandomX Benchmark",
            style = MaterialTheme.typography.headlineMedium,
            color = TextPrimary,
          )
          Text(
            text = "Real native initialization check · Never starts pool mining automatically",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
          )
        }
      }

      item {
        NoticeBanner(
          title = "Strict Benchmark Honesty",
          body =
            "A local benchmark does NOT prove pool mining or profitability works. " +
              "If libmyminer_native.so or upstream XMRig/RandomX is unlinked, this test reports failure " +
              "instead of running a fake hash loop.",
          tone = NoticeTone.INFO,
        )
      }

      item { SectionHeader(title = "Pre-Flight Compatibility Checks") }

      item {
        MinerCard {
          checks.forEachIndexed { index, item ->
            Row(
              modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.Top,
            ) {
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                  )
                  CheckBadge(item.state)
                }
                Text(
                  text = item.value,
                  style = MaterialTheme.typography.labelMedium,
                  color = EmeraldBright,
                )
                Text(
                  text = item.detail,
                  style = MaterialTheme.typography.bodySmall,
                  color = TextSecondary,
                )
              }
            }
            if (index < checks.lastIndex) {
              HorizontalDivider(color = CharcoalBorder)
            }
          }
        }
      }

      item { SectionHeader(title = "Run Bounded Benchmark") }

      item {
        MinerCard {
          Text(
            text = "Strict Time Limit",
            style = MaterialTheme.typography.titleSmall,
            color = TextPrimary,
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            listOf(15, 30, 60).forEach { seconds ->
              val selected = settings.benchmarkDurationSeconds == seconds
              Surface(
                onClick = { onSelectDuration(seconds) },
                modifier = Modifier.weight(1f).height(48.dp).testTag("bench_duration_$seconds"),
                shape = RoundedCornerShape(10.dp),
                color = if (selected) EmeraldContainer else CharcoalElevated,
                border = BorderStroke(1.dp, if (selected) EmeraldPrimary else CharcoalBorder),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Text(
                    text = "${seconds}s",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selected) EmeraldBright else TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                  )
                }
              }
            }
          }

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(Icons.Rounded.Memory, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(16.dp))
            Text(
              text = "Threads: ${settings.selectedThreads} · Algorithm: rx/0 (Light 256 MiB)",
              style = MaterialTheme.typography.bodySmall,
              color = TextSecondary,
            )
          }

          Button(
            onClick = onRunBenchmark,
            enabled = !isRunning,
            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("run_benchmark_button"),
            shape = RoundedCornerShape(12.dp),
            colors =
              ButtonDefaults.buttonColors(
                containerColor = EmeraldPrimary,
                contentColor = GraphiteBlack,
              ),
          ) {
            if (isRunning) {
              CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = GraphiteBlack,
              )
              Spacer(Modifier.width(8.dp))
              Text("Running Check…")
            } else {
              Icon(Icons.Rounded.PlayArrow, contentDescription = null)
              Spacer(Modifier.width(6.dp))
              Text("Run RandomX Benchmark", style = MaterialTheme.typography.labelLarge)
            }
          }

          if (!statusMessage.isNullOrBlank()) {
            Surface(
              modifier = Modifier.fillMaxWidth().testTag("benchmark_result_message"),
              shape = RoundedCornerShape(10.dp),
              color = CharcoalElevated,
              border = BorderStroke(1.dp, CharcoalBorder),
            ) {
              Text(
                text = statusMessage,
                modifier = Modifier.padding(12.dp),
                style = MaterialTheme.typography.bodySmall,
                color = AmberWarning,
              )
            }
          }
        }
      }

      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          SectionHeader(title = "Saved Benchmark History")
          if (history.isNotEmpty()) {
            TextButton(
              onClick = onClearHistory,
              modifier = Modifier.testTag("clear_benchmarks_button"),
            ) {
              Text("Clear", color = CrimsonError)
            }
          }
        }
      }

      if (history.isEmpty()) {
        item {
          MinerCard {
            Column(
              modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                Icons.Rounded.Speed,
                contentDescription = null,
                tint = TextMuted,
                modifier = Modifier.size(32.dp),
              )
              Text(
                text = "No benchmark runs recorded yet.",
                style = MaterialTheme.typography.titleSmall,
                color = TextSecondary,
              )
              Text(
                text = "Results (including initialization failures) are stored locally in Room.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
              )
            }
          }
        }
      } else {
        items(history, key = { it.id }) { item ->
          BenchmarkHistoryRow(item = item, onDelete = { onDeleteResult(item.id) })
        }
      }

      item { Spacer(Modifier.height(12.dp)) }
    }
  }
}

@Composable
private fun BenchmarkHistoryRow(item: BenchmarkResultEntity, onDelete: () -> Unit) {
  val dateStr =
    SimpleDateFormat("MMM dd, HH:mm:ss", Locale.getDefault()).format(Date(item.timestampMillis))
  MinerCard(
    borderColor = if (item.succeeded) EmeraldPrimary.copy(alpha = 0.45f) else CharcoalBorder
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
          text =
            if (item.succeeded) formatHashrate(item.measuredHashrateHps)
            else "Failed (Not Run / Unavailable)",
          style =
            MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
          color = if (item.succeeded) EmeraldBright else CrimsonError,
        )
        Text(
          text = "$dateStr · ${item.threads}T · ${item.durationLimitSeconds}s · ${item.hardwareAbi} · ${item.availableRamMb} MiB free",
          style = MaterialTheme.typography.labelSmall,
          color = TextMuted,
        )
        if (!item.errorMessage.isNullOrBlank()) {
          Text(
            text = item.errorMessage,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
          )
        }
      }
      IconButton(
        onClick = onDelete,
        modifier = Modifier.testTag("delete_benchmark_${item.id}"),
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
