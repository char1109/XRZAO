package com.chaer.rumeng.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.ButtonDefaults
import com.pico.spatial.ui.design.Text

internal object XrColors {
    val Base get() = themed(0xFF17191E, 0xFFF5F1EA)
    val Panel get() = themed(0xFF21242B, 0xFFECE7E0)
    val Raised get() = themed(0xFF2C3038, 0xFFFFFCF7)
    val Line get() = themed(0xFF3A3E48, 0xFFD9D0C4)
    val Ink get() = themed(0xFFF7F3EB, 0xFF232021)
    val Muted get() = themed(0xFFBFC1C9, 0xFF5D5651)
    val Accent get() = themed(0xFFFFCD85, 0xFF96510C)
    val OnAccent get() = themed(0xFF281909, 0xFFFFF8EE)
    val SoftAccent get() = themed(0xFF372B20, 0xFFFFE9CF)
    val Success get() = themed(0xFF8FE5BE, 0xFF15674D)
    val Selected get() = themed(0xFF24473D, 0xFFD8F1E6)
    val Danger get() = themed(0xFFFFAEA2, 0xFF9D3027)

    private fun themed(dark: Long, light: Long): Color = Color(if (Appearance.dark) dark else light)
}

internal enum class XrButtonTone { Primary, Secondary, Quiet, Danger }

@Composable
internal fun XrButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tone: XrButtonTone = XrButtonTone.Secondary,
    maxLines: Int = 1,
) {
    val (container, content) = when (tone) {
        XrButtonTone.Primary -> XrColors.Accent to XrColors.OnAccent
        XrButtonTone.Secondary -> XrColors.Raised to XrColors.Ink
        XrButtonTone.Quiet -> Color.Transparent to XrColors.Ink
        XrButtonTone.Danger -> XrColors.Raised to XrColors.Danger
    }
    Button(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        size = if (tone == XrButtonTone.Primary) ButtonDefaults.Max else ButtonDefaults.Regular,
        shape = RoundedCornerShape(15.dp),
        colors = ButtonDefaults.buttonColors(containerColor = container, contentColor = content),
    ) {
        Text(label, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
    }
}

internal fun Modifier.xrSurface(raised: Boolean = false, radius: Dp = 20.dp): Modifier =
    clip(RoundedCornerShape(radius)).background(if (raised) XrColors.Raised else XrColors.Panel)

internal fun Modifier.xrWindow(radius: Dp = 30.dp): Modifier =
    clip(RoundedCornerShape(radius))
        .background(XrColors.Base.copy(alpha = 1f - Appearance.windowTransparency))
