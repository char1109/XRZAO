package com.chaer.rumeng.content

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.MeshModel
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.foundation.content.SpatialView
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

private const val METEOR_SLOPE = .56f

@Composable
internal fun WorkshopStarfield() {
    FrontStarfield(creation = true)
    if (!android.animation.ValueAnimator.areAnimatorsEnabled()) return
    var meteors by remember { mutableStateOf(emptyList<WorkshopMeteor>()) }

    SpatialView(initial = { content, _ ->
        val glowMesh = meteorTrail(length = 1.65f, halfWidth = .052f)
        val coreMesh = meteorTrail(length = 1.16f, halfWidth = .012f)
        meteors = meteorRoutes.map { route ->
            val glow = meteorMaterial(Color4(.34f, .63f, 1f, 1f))
            val core = meteorMaterial(Color4(.78f, .91f, 1f, 1f))
            val glowEntity = spatialModel(glowMesh, glow)
            val coreEntity = spatialModel(coreMesh, core)
            glowEntity.addChild(coreEntity)
            glowEntity.enabled = false
            content.addEntity(glowEntity)
            WorkshopMeteor(route, glowEntity, glow, core)
        }
    })

    LaunchedEffect(meteors) {
        if (meteors.isEmpty()) return@LaunchedEffect
        val startedAt = SystemClock.elapsedRealtime()
        while (isActive) {
            val elapsed = (SystemClock.elapsedRealtime() - startedAt) / 1000f
            meteors.forEach { it.update(elapsed) }
            delay(32)
        }
    }
}

private fun spatialModel(mesh: MeshResource, material: UnlitMaterial) = Entity().apply {
    components.set(ModelComponent(mesh, material))
}

private fun meteorMaterial(color: Color4) = UnlitMaterial.create(BlendingMode.ADD).apply {
    setCullingMode(MaterialCullingMode.NONE)
    setDepthWrite(false)
    setBaseColor(color)
    setOpacity(0f)
}

private fun meteorTrail(length: Float, halfWidth: Float): MeshResource {
    val vertices = listOf(
        Vector3(-.026f, -.026f * METEOR_SLOPE, 0f),
        Vector3(.14f, .14f * METEOR_SLOPE - halfWidth, 0f),
        Vector3(.14f, .14f * METEOR_SLOPE + halfWidth, 0f),
        Vector3(length, length * METEOR_SLOPE, 0f),
    )
    return MeshResource.createSphere(.01f).also {
        check(it.replaceWithMeshModel(MeshModel(vertices, listOf(0, 1, 2, 1, 3, 2))))
    }
}

private data class MeteorRoute(
    val origin: Vector3,
    val distance: Float,
    val visibleFor: Float,
    val loop: Float,
    val offset: Float,
)

private val meteorRoutes = listOf(
    MeteorRoute(Vector3(4.8f, 6.0f, -10.6f), 4.5f, 1.38f, 4.7f, .35f),
    MeteorRoute(Vector3(-.8f, 5.7f, -11.1f), 4.2f, 1.50f, 6.5f, 2.30f),
    MeteorRoute(Vector3(6.7f, 4.9f, -12.5f), 4.4f, 1.25f, 5.7f, 4.40f),
    MeteorRoute(Vector3(1.4f, 6.7f, -11.0f), 4.1f, 1.62f, 7.9f, 6.10f),
    MeteorRoute(Vector3(9.2f, 5.2f, -8.8f), 4.5f, 1.41f, 8.3f, 7.50f),
    MeteorRoute(Vector3(-4.6f, 5.6f, -11.0f), 3.8f, 1.52f, 6.2f, 3.90f),
)

private class WorkshopMeteor(
    private val route: MeteorRoute,
    private val entity: Entity,
    private val glow: UnlitMaterial,
    private val core: UnlitMaterial,
) {
    private val transform = entity.components[TransformComponent::class.java]
    private var visible = false

    fun update(elapsed: Float) {
        val progress = (elapsed + route.offset) % route.loop / route.visibleFor
        if (progress >= 1f) {
            if (visible) {
                entity.enabled = false
                visible = false
            }
            return
        }
        val travel = route.distance * progress
        transform?.apply {
            // Project the original trajectory onto a layer just in front of the sky.
            val scale = -4.95f / route.origin.z
            setScaleVector(Vector3(scale, scale, scale))
            setPosition(Vector3((route.origin.x - travel) * scale,
                1.6f + (route.origin.y - 1.6f - travel * METEOR_SLOPE) * scale, -4.95f))
        }
        val intensity = (progress / .16f).coerceAtMost(1f) * ((1f - progress) / .4f).coerceAtMost(1f)
        glow.setOpacity(intensity * .39f)
        core.setOpacity(intensity * .95f)
        if (!visible) {
            entity.enabled = true
            visible = true
        }
    }
}
