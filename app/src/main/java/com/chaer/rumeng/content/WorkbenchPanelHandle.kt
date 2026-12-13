package com.chaer.rumeng.content

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.LaunchedEffect
import android.animation.ValueAnimator
import android.os.SystemClock
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.platform.LengthUnit
import com.pico.spatial.ui.platform.LocalPhysicalLengthConverter
import kotlin.math.cos
import kotlin.math.sin

internal enum class WorkbenchPanel(val label: String, val x: Float, val y: Float, val z: Float, val yaw: Float,
                                   val width: Dp, val height: Dp) {
    Assets("创作团队窗", -.86f, 1.65f, -1.88f, 18f, 460.dp, 625.dp),
    Inspector("视频与属性窗", .86f, 1.65f, -1.88f, -18f, 460.dp, 550.dp),
    Controls("控制条", 0f, .91f, -2.04f, 0f, editorRailWidth, editorRailHeight),
}

internal class WorkbenchPanelLayout(private val prefs: android.content.SharedPreferences) {
    private val offsets = mutableStateMapOf<WorkbenchPanel, Offset>()
    private val folds = mutableStateMapOf<WorkbenchPanel, Float>()

    init {
        WorkbenchPanel.entries.forEach { panel ->
            val x = prefs.getFloat("window-${panel.name}-x", 0f)
            val y = prefs.getFloat("window-${panel.name}-y", 0f)
            if (x.isFinite() && y.isFinite()) offsets[panel] = Offset(x, y)
            val fold = prefs.getFloat("window-${panel.name}-fold", 0f)
            if (fold.isFinite()) folds[panel] = fold.coerceIn(-70f, 70f)
        }
    }

    fun save(panel: WorkbenchPanel) {
        val at = offset(panel)
        prefs.edit().putFloat("window-${panel.name}-x", at.x)
            .putFloat("window-${panel.name}-y", at.y)
            .putFloat("window-${panel.name}-fold", folds[panel] ?: 0f).apply()
    }

    fun yaw(panel: WorkbenchPanel, at: Offset = offset(panel)): Float {
        if (panel == WorkbenchPanel.Controls) return 0f
        val facing = Math.toDegrees(kotlin.math.atan2(
            -(panel.x + at.x).toDouble(), -panel.z.toDouble())).toFloat()
        return (facing + (folds[panel] ?: 0f)).coerceIn(-85f, 85f)
    }

    fun fold(panel: WorkbenchPanel, inward: Boolean) {
        val direction = if (panel.x + offset(panel).x <= 0f) 1f else -1f
        folds[panel] = ((folds[panel] ?: 0f) + direction * if(inward) 10f else -10f).coerceIn(-70f,70f)
        save(panel)
    }

    fun placeAside(panel: WorkbenchPanel) {
        val x = if (panel == WorkbenchPanel.Assets) -1.55f else 1.55f
        offsets[panel] = Offset(x - panel.x, 0f)
        folds.remove(panel)
        save(panel)
    }

    fun offset(panel: WorkbenchPanel) = offsets[panel] ?: Offset.Zero

    fun move(panel: WorkbenchPanel, dx: Float, dy: Float) {
        val last = offset(panel)
        offsets[panel] = Offset(
            (last.x + dx).coerceIn(-3.5f - panel.x, 3.5f - panel.x),
            (last.y + dy).coerceIn(.48f - panel.y, 2.45f - panel.y),
        )
    }

    fun reset(panel: WorkbenchPanel) { offsets.remove(panel); folds.remove(panel); save(panel) }
}

private val gripHitSize = 66.dp
private const val panelScale = 1.65f

@Composable
internal fun MovableWorkbenchPanel(
    panel: WorkbenchPanel,
    layout: WorkbenchPanelLayout,
    content: @Composable () -> Unit,
) {
    val converter = LocalPhysicalLengthConverter.current
    val metresPerDp = converter.dpToLength(1.dp, LengthUnit.Meters) * panelScale
    val bodyShift = gripHitSize.value * metresPerDp / 2f
    val gripBelow = (panel.height.value + gripHitSize.value) * metresPerDp / 2f
    val id = "workbench-" + panel.name
    val gripId = id + "-grip"
    val offset = layout.offset(panel)
    val latestOffset = androidx.compose.runtime.rememberUpdatedState(offset)
    var captureOrigin by remember { mutableStateOf<Offset?>(null) }
    var body by remember { mutableStateOf<Entity?>(null) }
    var grip by remember { mutableStateOf<Entity?>(null) }

    fun place(entity: Entity?, at: Offset, below: Float, forward: Float = 0f) {
        val yaw = layout.yaw(panel, at)
        val angle = Math.toRadians(yaw.toDouble())
        entity?.components?.get(TransformComponent::class.java)?.apply {
          setEulerAngles(EulerAngles(0f, yaw, 0f))
          setPosition(Vector3(
            panel.x + at.x + sin(angle).toFloat() * forward,
            panel.y + at.y - below,
            panel.z + cos(angle).toFloat() * forward,
        ))
        }
    }

    // Keep the input plane still until release so a moving panel cannot feed motion back into the drag.
    val latestCapture = androidx.compose.runtime.rememberUpdatedState(captureOrigin)
    val floats = panel != WorkbenchPanel.Controls && ValueAnimator.areAnimatorsEnabled()
    SideEffect {
        if (!floats) {
            place(body,offset,bodyShift)
            place(grip,captureOrigin ?: offset,gripBelow,.004f)
        }
    }
    LaunchedEffect(body, grip, floats, metresPerDp) {
        if (!floats) return@LaunchedEffect
        if (body == null || grip == null) return@LaunchedEffect
        while (isActive) {
            val dragOrigin = latestCapture.value
            val lift = if (dragOrigin == null)
                .004f * sin((SystemClock.uptimeMillis() % 8000L) / 8000.0 * 2 * Math.PI).toFloat() else 0f
            place(body, latestOffset.value, bodyShift - lift)
            place(grip, dragOrigin ?: latestOffset.value, gripBelow - lift, .004f)
            delay(42)
        }
    }
    SpatialView(initial = { scene, attachments ->
        fun attach(key: String, below: Float, forward: Float = 0f): Entity? =
            attachments.entity(key)?.also { entity ->
                entity.components[TransformComponent::class.java]?.apply {
                    setScaleVector(Vector3(panelScale, panelScale, 1f))
                }
                place(entity, layout.offset(panel), below, forward)
                scene.addEntity(entity)
            }
        body = attach(id, bodyShift)
        grip = attach(gripId, gripBelow, .004f)
    }, attachments = {
        AttachmentPanel(id) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(panel.width, panel.height)) { content() }
                Box(Modifier.size(gripHitSize), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(30.dp).background(WorkbenchColors.CanvasCaption, CircleShape),
                        contentAlignment = Alignment.Center) {
                        Box(Modifier.size(if (captureOrigin == null) 10.dp else 15.dp)
                            .background(Color.White, CircleShape))
                    }
                }
            }
        }
        AttachmentPanel(gripId) {
            Box(Modifier.size(gripHitSize).semantics {
                contentDescription = "拖动" + panel.label
                customActions = listOf(
                    CustomAccessibilityAction("左移") { layout.move(panel, -.08f, 0f); layout.save(panel); true },
                    CustomAccessibilityAction("右移") { layout.move(panel, .08f, 0f); layout.save(panel); true },
                    CustomAccessibilityAction("上移") { layout.move(panel, 0f, .08f); layout.save(panel); true },
                    CustomAccessibilityAction("下移") { layout.move(panel, 0f, -.08f); layout.save(panel); true },
                    CustomAccessibilityAction("位置复位") { layout.reset(panel); true },
                )
            }.pointerInput(panel, layout, metresPerDp) {
                detectDragGestures(
                    onDragStart = { captureOrigin = layout.offset(panel) },
                    onDragEnd = { captureOrigin = null; layout.save(panel) },
                    onDragCancel = { captureOrigin?.let { start ->
                        val end = layout.offset(panel)
                        layout.move(panel, start.x-end.x, start.y-end.y)
                    }; captureOrigin = null },
                ) { pointer, delta ->
                    pointer.consume()
                    layout.move(panel, delta.x.toDp().value * metresPerDp, -delta.y.toDp().value * metresPerDp)
                }
            })
        }
    })
}
