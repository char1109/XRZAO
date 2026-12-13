package com.chaer.rumeng.content

import android.util.Log
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.tracking.hmd.HMDPose
import com.pico.spatial.tracking.hmd.HMDTrackingProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.atan2
import kotlin.math.hypot

/** Capture the viewer once. The table stays level and fixed while the player reaches for it. */
internal class InteractionFrame(val origin: Vector3, val yaw: Float) {
    val rotation = EulerAngles(0f, yaw, 0f).toQuat()
    private val inverse = rotation.conjugate()

    fun toLocal(point: Vector3): Vector3 =
        inverse.rotateVector(Vector3(point.x-origin.x, point.y-origin.y, point.z-origin.z))

    fun toWorld(point: Vector3): Vector3 {
        val offset = rotation.rotateVector(point)
        return Vector3(origin.x+offset.x, origin.y+offset.y, origin.z+offset.z)
    }
}

internal suspend fun interactionFrame(distance: Float): InteractionFrame {
    fun fromHead(pose: HMDPose?): InteractionFrame? {
        pose ?: return null
        val eye = pose.position
        if (!eye.x.isFinite() || !eye.y.isFinite() || !eye.z.isFinite() || !pose.rotation.isFinite() ||
            pose.rotation.length() < .5f || (eye.x == 0f && eye.y == 0f && eye.z == 0f)) return null
        val gaze = pose.rotation.normalize().rotateVector(Vector3(0f, 0f, -1f))
        val horizontal = hypot(gaze.x, gaze.z)
        if (horizontal < .05f) return null
        val yaw = Math.toDegrees(atan2(-gaze.x, -gaze.z).toDouble()).toFloat()
        val rise = (distance * gaze.y / horizontal).coerceIn(-.24f, .20f)
        return InteractionFrame(Vector3(eye.x, eye.y + rise - .035f, eye.z), yaw)
    }
    val tracking = HMDTrackingProvider()
    try {
        tracking.start()
        val frame = fromHead(tracking.latestData?.hmdPose) ?: withTimeoutOrNull(500L) {
            tracking.dataFlow.mapNotNull { fromHead(it.hmdPose) }.first()
        }
        if (frame != null) return frame
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (failure: Exception) {
        Log.w("XRZAOPlacement", "Head pose unavailable", failure)
    } finally {
        runCatching { tracking.stop() }
    }
    return InteractionFrame(Vector3(0f, 1.60f, 0f), 0f)
}
