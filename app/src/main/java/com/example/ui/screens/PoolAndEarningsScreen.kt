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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ConnectionState
import com.example.model.EarningsSnapshot
import com.example.model.PoolConfig
import com.example.model.PoolConnectionResult
import com.example.pool.PoolValidationResult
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
fun PoolAndEarningsScreen(
  savedConfig: PoolConfig,
  validation: PoolValidationResult?,
  connectionResult: PoolConnectionResult,
  earnings: EarningsSnapshot,
  onSavePool: (PoolConfig) -> Unit,
  onTestConnection: (PoolConfig) -> Unit,
) {
  var hostname by remember { mutableStateOf(savedConfig.hostname) }
  var port by remember { mutableStateOf(savedConfig.port) }
  var wallet by remember { mutableStateOf(savedConfig.walletAddress) }
  var worker by remember { mutableStateOf(savedConfig.workerName) }
  var password by remember { mutableStateOf(savedConfig.password) }
  var tlsEnabled by remember { mutableStateOf(savedConfig.tlsEnabled) }
  var showPassword by remember { mutableStateOf(false) }

  LaunchedEffect(savedConfig) {
    if (hostname.isEmpty() && savedConfig.hostname.isNotEmpty()) hostname = savedConfig.hostname
    if (wallet.isEmpty() && savedConfig.walletAddress.isNotEmpty()) wallet = savedConfig.walletAddress
    if (port == "443" && savedConfig.port != "443") port = savedConfig.port
    worker = savedConfig.workerName
    tlsEnabled = savedConfig.tlsEnabled
  }

  val draftConfig =
    PoolConfig(
      hostname = hostname,
      port = port,
      walletAddress = wallet,
      workerName = worker,
      password = password,
      tlsEnabled = tlsEnabled,
    )

  val fieldColors =
    OutlinedTextFieldDefaults.colors(
      focusedBorderColor = EmeraldPrimary,
      unfocusedBorderColor = CharcoalBorder,
      focusedLabelColor = EmeraldBright,
      unfocusedLabelColor = TextSecondary,
      cursorColor = EmeraldBright,
      focusedTextColor = TextPrimary,
      unfocusedTextColor = TextPrimary,
      errorBorderColor = CrimsonError,
      errorLabelColor = CrimsonError,
    )

  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.fillMaxSize().widthIn(max = 720.dp),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      item {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = "Pool & Earnings",
            style = MaterialTheme.typography.headlineMedium,
            color = TextPrimary,
          )
          Text(
            text = "Configure your own verified Stratum pool · No private keys or seeds",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
          )
        }
      }

      item {
        NoticeBanner(
          title = "Wallet Security Notice",
          body =
            "Never enter a wallet seed phrase or spend/view private key. " +
              "No mining pool is hardcoded. TLS certificate and hostname verification are always enforced when TLS is enabled.",
          tone = NoticeTone.INFO,
        )
      }

      item { SectionHeader(title = "Pool Settings") }

      item {
        MinerCard {
          OutlinedTextField(
            value = hostname,
            onValueChange = { hostname = it },
            label = { Text("Pool Hostname") },
            placeholder = { Text("e.g. pool.example.org") },
            leadingIcon = { Icon(Icons.Rounded.Dns, contentDescription = null) },
            isError = validation?.hostnameError != null,
            supportingText = validation?.hostnameError?.let { err -> { Text(err) } },
            singleLine = true,
            colors = fieldColors,
            modifier = Modifier.fillMaxWidth().testTag("pool_hostname_input"),
          )

          Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
              value = port,
              onValueChange = { port = it.filter(Char::isDigit).take(5) },
              label = { Text("Port") },
              placeholder = { Text("443") },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              isError = validation?.portError != null,
              supportingText = validation?.portError?.let { err -> { Text(err) } },
              singleLine = true,
              colors = fieldColors,
              modifier = Modifier.weight(0.4f).testTag("pool_port_input"),
            )
            OutlinedTextField(
              value = worker,
              onValueChange = { worker = it },
              label = { Text("Worker Name") },
              isError = validation?.workerError != null,
              supportingText = validation?.workerError?.let { err -> { Text(err) } },
              singleLine = true,
              colors = fieldColors,
              modifier = Modifier.weight(0.6f).testTag("pool_worker_input"),
            )
          }

          OutlinedTextField(
            value = wallet,
            onValueChange = { wallet = it },
            label = { Text("Public Monero Wallet Address (4… or 8…)") },
            placeholder = { Text("95 or 106 Base58 characters") },
            leadingIcon = { Icon(Icons.Rounded.AccountBalanceWallet, contentDescription = null) },
            isError = validation?.walletError != null,
            supportingText = validation?.walletError?.let { err -> { Text(err) } },
            maxLines = 3,
            colors = fieldColors,
            modifier = Modifier.fillMaxWidth().testTag("pool_wallet_input"),
          )

          OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text("Pool Password (usually 'x')") },
            leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
            trailingIcon = {
              IconButton(
                onClick = { showPassword = !showPassword },
                modifier = Modifier.testTag("toggle_password_visibility"),
              ) {
                Icon(
                  if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                  contentDescription = stringResource(R.string.cd_toggle_password),
                )
              }
            },
            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
            singleLine = true,
            colors = fieldColors,
            modifier = Modifier.fillMaxWidth().testTag("pool_password_input"),
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Icon(
                  Icons.Rounded.Security,
                  contentDescription = null,
                  tint = if (tlsEnabled) EmeraldBright else AmberWarning,
                  modifier = Modifier.size(16.dp),
                )
                Text(
                  text = "TLS Certificate Verification",
                  style = MaterialTheme.typography.titleSmall,
                  color = TextPrimary,
                )
              }
              Text(
                text =
                  if (tlsEnabled) "Encrypted Stratum TLS with strict CA + hostname check."
                  else "Warning: Unencrypted TCP. Certificate validation cannot run.",
                style = MaterialTheme.typography.bodySmall,
                color = if (tlsEnabled) TextSecondary else AmberWarning,
              )
            }
            Spacer(Modifier.width(12.dp))
            Switch(
              checked = tlsEnabled,
              onCheckedChange = { tlsEnabled = it },
              modifier = Modifier.testTag("pool_tls_switch"),
              colors =
                SwitchDefaults.colors(
                  checkedThumbColor = GraphiteBlack,
                  checkedTrackColor = EmeraldPrimary,
                ),
            )
          }

          if (!validation?.securityWarning.isNullOrBlank()) {
            Text(
              text = validation.securityWarning,
              style = MaterialTheme.typography.bodySmall,
              color = AmberWarning,
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            OutlinedButton(
              onClick = { onSavePool(draftConfig) },
              modifier = Modifier.weight(1f).height(48.dp).testTag("save_pool_button"),
              shape = RoundedCornerShape(12.dp),
              border = BorderStroke(1.dp, CharcoalBorder),
            ) {
              Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text("Save")
            }
            Button(
              onClick = { onTestConnection(draftConfig) },
              enabled = connectionResult.connectionState != ConnectionState.TESTING,
              modifier = Modifier.weight(1.3f).height(48.dp).testTag("test_pool_button"),
              shape = RoundedCornerShape(12.dp),
              colors =
                ButtonDefaults.buttonColors(
                  containerColor = EmeraldPrimary,
                  contentColor = GraphiteBlack,
                ),
            ) {
              if (connectionResult.connectionState == ConnectionState.TESTING) {
                CircularProgressIndicator(
                  modifier = Modifier.size(18.dp),
                  strokeWidth = 2.dp,
                  color = GraphiteBlack,
                )
              } else {
                Icon(Icons.Rounded.NetworkCheck, contentDescription = null, modifier = Modifier.size(18.dp))
              }
              Spacer(Modifier.width(6.dp))
              Text("Test Handshake", style = MaterialTheme.typography.labelLarge)
            }
          }
        }
      }

      // Stratum Connection Diagnostics
      item { SectionHeader(title = "Stratum Connection Status") }

      item {
        MinerCard(
          borderColor =
            when (connectionResult.connectionState) {
              ConnectionState.AUTHENTICATED -> EmeraldPrimary.copy(alpha = 0.6f)
              ConnectionState.FAILED -> CrimsonError.copy(alpha = 0.55f)
              ConnectionState.TCP_ONLY_REACHABLE -> AmberWarning.copy(alpha = 0.55f)
              else -> CharcoalBorder
            }
        ) {
          KeyValueRow("Connection", connectionResult.statusMessage)
          KeyValueRow("Authenticated", if (connectionResult.authenticated) "Yes (Stratum login)" else "No")
          KeyValueRow(
            "TLS Verification",
            if (connectionResult.tlsVerified) "Verified (${connectionResult.tlsProtocol ?: "TLS"})" else "Not verified",
          )
          KeyValueRow("Pool Difficulty", connectionResult.poolDifficulty?.toString() ?: "N/A")
          KeyValueRow(
            "Last Accepted Share",
            connectionResult.lastAcceptedShareTimestamp?.let { formatTimestamp(it) } ?: "N/A",
          )
          KeyValueRow("Rejected Shares", connectionResult.rejectedShareCount.toString())
          if (!connectionResult.errorMessage.isNullOrBlank()) {
            HorizontalDivider(color = CharcoalBorder)
            Text(
              text = connectionResult.errorMessage,
              style = MaterialTheme.typography.bodySmall,
              color = CrimsonError,
              modifier = Modifier.testTag("pool_error_message"),
            )
          }
        }
      }

      // Real Earnings Tracking (strictly pool-reported only)
      item { SectionHeader(title = "Real Earnings Tracking", trailing = "POOL DATA ONLY") }

      item {
        MinerCard {
          Text(
            text = "MyMiner never converts local hashrate into estimated income. Values display N/A until reported directly by a pool API.",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
          )
          HorizontalDivider(color = CharcoalBorder)
          KeyValueRow("1. Local Benchmark", formatHashrate(earnings.latestBenchmarkHps))
          KeyValueRow("2. Submitted Shares", earnings.submittedShares.toString())
          KeyValueRow("3. Accepted Shares", earnings.acceptedShares.toString())
          KeyValueRow(
            "4. Estimated Pool Rewards",
            earnings.pendingBalanceXmr?.let { String.format("%.8f XMR", it) } ?: "N/A",
          )
          KeyValueRow(
            "5. Confirmed Balance",
            earnings.confirmedBalanceXmr?.let { String.format("%.8f XMR", it) } ?: "N/A",
          )
          KeyValueRow(
            "Total Earned",
            earnings.totalEarnedXmr?.let { String.format("%.8f XMR", it) } ?: "N/A",
          )
          KeyValueRow(
            "Minimum Payout",
            earnings.minimumPayoutXmr?.let { String.format("%.6f XMR", it) } ?: "N/A",
          )
          KeyValueRow(
            "Last Payout",
            earnings.lastPayoutTimestamp?.let { formatTimestamp(it) } ?: "N/A",
          )
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp),
            color = CharcoalElevated,
          ) {
            Text(
              text = earnings.poolReportedRewardNote,
              modifier = Modifier.padding(10.dp),
              style = MaterialTheme.typography.bodySmall,
              color = TextMuted,
            )
          }
        }
      }

      item { Spacer(Modifier.height(12.dp)) }
    }
  }
}

@Composable
private fun KeyValueRow(label: String, value: String) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(text = label, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
    Spacer(Modifier.width(12.dp))
    Text(
      text = value,
      style =
        MaterialTheme.typography.labelMedium.copy(
          fontFamily = JetBrainsMonoFontFamily,
          fontWeight = FontWeight.Medium,
        ),
      color = TextPrimary,
    )
  }
}

private fun formatTimestamp(ms: Long): String {
  return SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(ms))
}
