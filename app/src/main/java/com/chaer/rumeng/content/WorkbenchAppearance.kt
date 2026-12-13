package com.chaer.rumeng.content

import android.graphics.RuntimeShader
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.chaer.rumeng.ui.XrButtonTone
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.ButtonDefaults
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.foundation.material.backgroundMaterial
import com.pico.spatial.ui.platform.Material

internal object WorkbenchColors {
    val Ink = Color(0xFFECF5FA)
    val Violet = Color(0xFFCAA7FF)
    val Muted = Color(0xFFA7BAC8)
    val Line = Color(0x385F93A3)
    val Panel = Color(0x106E9EAB)
    val Raised = Color(0x246DA9B7)
    val Selected = Color(0x42407888)
    val Accent = Color(0xFF91E3E9)
    val OnAccent = Color(0xFF102C36)
    val Success = Color(0xFFA9E6C8)
    val Danger = Color(0xFFFFB8AF)
    val PropTop = Color(0x6F534665)
    val PropBottom = Color(0x87332B43)
    val CanvasCaption = Color(0xE32B2536)
    val CanvasSelected = Color(0xEB40324E)
    val CanvasInk = Ink
    val CanvasMuted = Muted
}

@Composable
internal fun WorkbenchButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tone: XrButtonTone = XrButtonTone.Secondary,
    maxLines: Int = 1,
    selected: Boolean = false,
) {
    val (container, content) = if (enabled && selected) {
        WorkbenchColors.Selected to WorkbenchColors.Ink
    } else when (tone) {
        XrButtonTone.Primary -> WorkbenchColors.Accent to WorkbenchColors.OnAccent
        XrButtonTone.Secondary -> WorkbenchColors.Raised to WorkbenchColors.Ink
        XrButtonTone.Quiet -> Color.Transparent to WorkbenchColors.Ink
        XrButtonTone.Danger -> WorkbenchColors.Raised to WorkbenchColors.Danger
    }
    val primary = tone == XrButtonTone.Primary
    Button(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        size = if (primary) ButtonDefaults.Regular else ButtonDefaults.Small,
        shape = RoundedCornerShape(if (primary) 12.dp else 10.dp),
        colors = ButtonDefaults.buttonColors(containerColor = container, contentColor = content),
    ) {
        Text(label, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
    }
}

internal fun Modifier.workbenchSurface(raised: Boolean = false, radius: Dp = 16.dp): Modifier =
    clip(RoundedCornerShape(radius)).background(if (raised) WorkbenchColors.Raised else WorkbenchColors.Panel)

internal val workbenchTitle = TextStyle(
    fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold,
    fontSize = 30.sp, lineHeight = 39.sp, letterSpacing = .4.sp,
    shadow = Shadow(WorkbenchColors.Accent.copy(alpha = .43f), blurRadius = 7f),
)

// The compositor supplies the environment blur. This shader shades only the glass overlay.
private const val glassShader = """
    uniform float2 extent;
    uniform float corner;
    uniform float stroke;
    half4 main(float2 xy) {
        float2 uv = xy / extent;
        float2 q = abs(xy - extent * 0.5) - (extent * 0.5 - corner);
        float inside = -(length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - corner);
        float d = max(inside, 0.0) / stroke;
        float rim = exp(-d * 1.45);
        float halo = exp(-d * 0.27);
        float diagonal = clamp(uv.x * 0.74 + uv.y * 0.26, 0.0, 1.0);
        half3 edge = mix(half3(0.30,0.90,0.95),half3(0.73,0.53,0.98),diagonal);
        float grain = fract(52.9829189 * fract(dot(xy, float2(0.06711,0.00584)))) - 0.5;
        half3 body = mix(half3(0.12,0.17,0.20),half3(0.045,0.058,0.078),uv.y);
        half3 color = mix(body + grain * 0.014, edge, rim * 0.94 + halo * 0.06);
        float alpha = (0.37 + rim * 0.59) * smoothstep(-stroke,0.0,inside);
        return half4(color * alpha, alpha);
    }
"""

internal fun Modifier.workbenchGlass(radius: Dp = 26.dp): Modifier {
    val shape = RoundedCornerShape(radius)
    val edge = Brush.linearGradient(listOf(Color(0xD07DE3EE), Color(0x55588B9F), Color(0xBFB19AE1)))
    return clip(shape).border(1.5.dp, edge, shape).backgroundMaterial(style = Material.Thin).drawWithCache {
        val shader = RuntimeShader(glassShader).apply {
            setFloatUniform("extent", size.width.coerceAtLeast(1f), size.height.coerceAtLeast(1f))
            setFloatUniform("corner", minOf(radius.toPx(), size.minDimension / 2))
            setFloatUniform("stroke", 1.5.dp.toPx())
        }
        val glass = ShaderBrush(shader)
        onDrawBehind {
            drawIntoCanvas { canvas ->
                if (canvas.nativeCanvas.isHardwareAccelerated) drawRect(glass)
                else {
                    drawRect(Brush.linearGradient(listOf(Color(0x70263B47), Color(0x58101921), Color(0x66262137))))
                    drawRoundRect(WorkbenchColors.Accent.copy(alpha=.55f),
                        cornerRadius=androidx.compose.ui.geometry.CornerRadius(radius.toPx()),
                        style=androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
                }
            }
        }
    }
}
