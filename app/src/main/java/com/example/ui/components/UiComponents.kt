package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.CheckState
import com.example.model.MiningStatus
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberOnContainer
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.CharcoalElevated
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.CrimsonOnContainer
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldOnContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SlateInfo
import com.example.ui.theme.SlateInfoContainer
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun MinerCard(
  modifier: Modifier = Modifier,
  borderColor: Color = CharcoalBorder,
  containerColor: Color = CharcoalSurface,
  content: @Composable ColumnScope.() -> Unit,
) {
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(16.dp),
    color = containerColor,
    border = BorderStroke(1.dp, borderColor),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
      content = content,
    )
  }
}

@Composable
fun StatusPill(status: MiningStatus, modifier: Modifier = Modifier) {
  val (dotColor, bgColor, textColor) =
    when (status) {
      MiningStatus.MINING -> Triple(EmeraldBright, EmeraldContainer, EmeraldOnContainer)
      MiningStatus.BENCHMARKING,
      MiningStatus.INITIALIZING,
      MiningStatus.CONNECTING -> Triple(SlateInfo, SlateInfoContainer, SlateInfo)
      MiningStatus.PAUSED -> Triple(AmberWarning, AmberContainer, AmberOnContainer)
      MiningStatus.ERROR -> Triple(CrimsonError, CrimsonContainer, CrimsonOnContainer)
      MiningStatus.STOPPED -> Triple(TextMuted, CharcoalElevated, TextSecondary)
    }

  val animBg by animateColorAsState(targetValue = bgColor, animationSpec = tween(220), label = "pill_bg")
  val animDot by animateColorAsState(targetValue = dotColor, animationSpec = tween(220), label = "pill_dot")

  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(50),
    color = animBg,
    border = BorderStroke(1.dp, animDot.copy(alpha = 0.45f)),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Box(
        modifier = Modifier.size(8.dp).clip(CircleShape).background(animDot)
      )
      Text(
        text = status.label.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = textColor,
        fontWeight = FontWeight.SemiBold,
      )
    }
  }
}

@Composable
fun NoticeBanner(
  title: String,
  body: String,
  tone: NoticeTone,
  modifier: Modifier = Modifier,
) {
  val (bg, border, icon, accent, text) =
    when (tone) {
      NoticeTone.ERROR ->
        NoticeStyle(CrimsonContainer, CrimsonError.copy(alpha = 0.5f), Icons.Rounded.ErrorOutline, CrimsonError, CrimsonOnContainer)
      NoticeTone.WARN ->
        NoticeStyle(AmberContainer, AmberWarning.copy(alpha = 0.5f), Icons.Rounded.WarningAmber, AmberWarning, AmberOnContainer)
      NoticeTone.OK ->
        NoticeStyle(EmeraldContainer, EmeraldPrimary.copy(alpha = 0.5f), Icons.Rounded.CheckCircle, EmeraldBright, EmeraldOnContainer)
      NoticeTone.INFO ->
        NoticeStyle(SlateInfoContainer, SlateInfo.copy(alpha = 0.45f), Icons.Rounded.Info, SlateInfo, TextPrimary)
    }

  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(14.dp),
    color = bg,
    border = BorderStroke(1.dp, border),
  ) {
    Row(
      modifier = Modifier.padding(14.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.Top,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = title,
        tint = accent,
        modifier = Modifier.size(20.dp).padding(top = 1.dp),
      )
      Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleSmall,
          color = accent,
        )
        Text(
          text = body,
          style = MaterialTheme.typography.bodySmall,
          color = text,
        )
      }
    }
  }
}

enum class NoticeTone { ERROR, WARN, OK, INFO }

private data class NoticeStyle(
  val bg: Color,
  val border: Color,
  val icon: ImageVector,
  val accent: Color,
  val text: Color,
)

@Composable
fun MetricTile(
  label: String,
  value: String,
  sublabel: String? = null,
  icon: ImageVector? = null,
  valueColor: Color = TextPrimary,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(14.dp),
    color = CharcoalElevated,
    border = BorderStroke(1.dp, CharcoalBorder),
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        if (icon != null) {
          Icon(
            imageVector = icon,
            contentDescription = null,
            tint = TextSecondary,
            modifier = Modifier.size(15.dp),
          )
        }
        Text(
          text = label.uppercase(),
          style = MaterialTheme.typography.labelSmall,
          color = TextSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Text(
        text = value,
        style =
          MaterialTheme.typography.titleMedium.copy(
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.SemiBold,
          ),
        color = valueColor,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      if (!sublabel.isNullOrBlank()) {
        Text(
          text = sublabel,
          style = MaterialTheme.typography.bodySmall,
          color = TextMuted,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Composable
fun CheckBadge(state: CheckState) {
  val (label, bg, fg) =
    when (state) {
      CheckState.PASS -> Triple("PASS", EmeraldContainer, EmeraldBright)
      CheckState.WARN -> Triple("WARN", AmberContainer, AmberWarning)
      CheckState.FAIL -> Triple("FAIL", CrimsonContainer, CrimsonError)
      CheckState.UNKNOWN -> Triple("N/A", CharcoalElevated, TextSecondary)
    }
  Surface(
    shape = RoundedCornerShape(6.dp),
    color = bg,
    border = BorderStroke(1.dp, fg.copy(alpha = 0.45f)),
  ) {
    Text(
      text = label,
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
      style = MaterialTheme.typography.labelSmall,
      color = fg,
      fontWeight = FontWeight.SemiBold,
    )
  }
}

@Composable
fun SectionHeader(title: String, trailing: String? = null) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 2.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = title,
      style = MaterialTheme.typography.titleMedium,
      color = TextPrimary,
    )
    if (!trailing.isNullOrBlank()) {
      Spacer(Modifier.width(8.dp))
      Text(
        text = trailing,
        style = MaterialTheme.typography.labelMedium,
        color = EmeraldBright,
      )
    }
  }
}

fun formatDuration(seconds: Long): String {
  val h = seconds / 3600
  val m = (seconds % 3600) / 60
  val s = seconds % 60
  return if (h > 0) String.format("%02d:%02d:%02d", h, m, s) else String.format("%02d:%02d", m, s)
}

fun formatHashrate(hps: Double?): String {
  return if (hps == null || hps <= 0.0) "N/A" else String.format("%.1f H/s", hps)
}
