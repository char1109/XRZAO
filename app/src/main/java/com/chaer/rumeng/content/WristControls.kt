package com.chaer.rumeng.content

import android.os.SystemClock
import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.tracking.hand.HandJoint
import com.pico.spatial.tracking.hand.HandTrackingProvider
import com.pico.spatial.ui.foundation.content.SpatialView
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** The canvas rail stays reachable when the device has no tracked left hand. */
@Composable
internal fun WristControls(saving: Boolean, dirty: Boolean, onSave: () -> Unit, onPreview: () -> Unit) {
    var anchor by remember { mutableStateOf<Entity?>(null) }
    var expanded by remember { mutableStateOf(false) }
    var tracked by remember { mutableStateOf(false) }
    val id = "workbench-left-wrist"
    SpatialView(initial = { content, attachments ->
        attachments.entity(id)?.let { entity ->
            entity.enabled = false
            entity.components[TransformComponent::class.java]?.setScaleVector(Vector3(.72f,.72f,1f))
            content.addEntity(entity)
            anchor = entity
        }
    }, attachments = {
        AttachmentPanel(id) {
            if (tracked) Row(Modifier.workbenchGlass(36.dp).padding(6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                RailButton(RailAction.Tools, description = if (expanded) "收起腕部菜单" else "展开腕部菜单",
                    onClick = { expanded = !expanded })
                if (expanded) {
                    RailButton(RailAction.Save, !saving, dirty = dirty, onClick = { expanded = false; onSave() })
                    RailButton(RailAction.Play, !saving, onClick = { expanded = false; onPreview() })
                }
            }
        }
    })
    LaunchedEffect(anchor) {
        val entity = anchor ?: return@LaunchedEffect
        val transform = entity.components[TransformComponent::class.java] ?: return@LaunchedEffect
        val provider = HandTrackingProvider()
        var lastSeen = 0L
        var position: Vector3? = null
        val timeout = launch {
            while (isActive) {
                delay(200)
                if (position != null && SystemClock.elapsedRealtime() - lastSeen > 450) {
                    entity.enabled = false
                    expanded = false
                    tracked = false
                    position = null
                }
            }
        }
        try {
            provider.start()
            provider.dataFlow.collect { frame ->
                val wrist = frame.left?.joint(HandJoint.Index.WRIST)?.position ?: return@collect
                if (!wrist.x.isFinite() || !wrist.y.isFinite() || !wrist.z.isFinite() ||
                    (wrist.x == 0f && wrist.y == 0f && wrist.z == 0f)) return@collect
                lastSeen = SystemClock.elapsedRealtime()
                val next = Vector3(wrist.x, wrist.y + .06f, wrist.z)
                val previous = position
                val smoothed = if (previous == null) next else Vector3(
                    previous.x + (next.x - previous.x) * .35f,
                    previous.y + (next.y - previous.y) * .35f,
                    previous.z + (next.z - previous.z) * .35f,
                )
                position = smoothed
                transform.setPosition(smoothed)
                if (!tracked) { tracked = true; entity.enabled = true }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.w("XRZAOWrist", "Left wrist tracking unavailable", error)
        } finally {
            timeout.cancel()
            tracked = false
            entity.enabled = false
            runCatching { provider.stop() }
        }
    }
}
