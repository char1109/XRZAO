package com.chaer.rumeng.content

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.foundation.hover.spatialHoverEffect

internal val editorRailWidth = 640.dp
internal val editorRailHeight = 80.dp

internal enum class RailAction(val label: String) {
    Add("添加场景"), Save("保存到本机"), Play("预览故事"), Tools("工作台设置")
}

@Composable
internal fun RailButton(
    action: RailAction,
    enabled: Boolean = true,
    showLabel: Boolean = false,
    dirty: Boolean = false,
    description: String = action.label,
    onClick: () -> Unit,
) {
    val primary = action == RailAction.Play
    val color = when {
        !enabled -> WorkbenchColors.Muted.copy(alpha = .5f)
        primary -> WorkbenchColors.OnAccent
        else -> WorkbenchColors.Ink
    }
    val fill = if (primary) WorkbenchColors.Accent else WorkbenchColors.Panel
    Row(
        Modifier.height(54.dp).widthIn(min = 54.dp).clip(CircleShape).background(fill)
            .semantics { contentDescription = description }.spatialHoverEffect()
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = if (showLabel) 16.dp else 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            Canvas(Modifier.size(23.dp)) {
                val u = size.minDimension / 24f
                fun point(x: Int, y: Int) = Offset(x * u, y * u)
                fun line(x: Int, y: Int, endX: Int, endY: Int) =
                    drawLine(color, point(x,y), point(endX,endY), 1.8f*u, StrokeCap.Round)
                when (action) {
                    RailAction.Add -> { line(5,12,19,12); line(12,5,12,19) }
                    RailAction.Save -> {
                        line(12,3,12,15); line(7,10,12,15); line(12,15,17,10)
                        line(4,16,4,20); line(4,20,20,20); line(20,20,20,16)
                    }
                    RailAction.Play -> drawPath(Path().apply {
                        moveTo(7*u,4*u); lineTo(20*u,12*u); lineTo(7*u,20*u); close()
                    }, color)
                    RailAction.Tools -> {
                        line(3,7,8,7); line(13,7,21,7); line(3,17,13,17); line(18,17,21,17)
                        drawCircle(color, 2.5f*u, point(10,7), style=Stroke(1.7f*u))
                        drawCircle(color, 2.5f*u, point(16,17), style=Stroke(1.7f*u))
                    }
                }
            }
            if (dirty) Spacer(Modifier.align(Alignment.TopEnd).size(6.dp).background(WorkbenchColors.Accent, CircleShape))
        }
        if (showLabel) Text(if (primary) "预览" else "保存", color=color, fontSize=18.sp)
    }
}

@Composable
internal fun EditorRail(
    saving: Boolean, dirty: Boolean, onAdd: () -> Unit, onSave: () -> Unit,
    onPreview: () -> Unit, onTools: () -> Unit,
    assetsVisible: Boolean, inspectorVisible: Boolean,
    onAssets: () -> Unit, onInspector: () -> Unit,
) {
    Row(
        Modifier.fillMaxSize().padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        WorkbenchButton("团队", onAssets, selected = assetsVisible)
        RailButton(RailAction.Add, !saving, onClick = onAdd)
        RailButton(RailAction.Save, !saving, showLabel = true, dirty = dirty, onClick = onSave)
        RailButton(RailAction.Play, !saving, showLabel = true, onClick = onPreview)
        RailButton(RailAction.Tools, onClick = onTools)
        WorkbenchButton("视频", onInspector, selected = inspectorVisible)
    }
}
