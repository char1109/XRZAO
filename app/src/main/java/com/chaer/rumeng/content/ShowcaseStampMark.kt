package com.chaer.rumeng.content

import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.MeshModel
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Vector3
import kotlin.math.hypot

internal fun createShowcaseStampMark(): Entity {
    val positions = mutableListOf<Vector3>()
    val indices = mutableListOf<Int>()

    fun stroke(width: Float, vararg points: Pair<Float, Float>) {
        for ((start, end) in points.asList().zipWithNext()) {
            val (x, z) = start
            val (endX, endZ) = end
            val dx = endX - x
            val dz = endZ - z
            val length = hypot(dx, dz)
            val halfWidth = width * .5f
            val sideX = -dz / length * halfWidth
            val sideZ = dx / length * halfWidth
            val capX = dx / length * halfWidth
            val capZ = dz / length * halfWidth
            val first = positions.size
            // The pattern coordinates are in millimetres. Extend the caps to join angular strokes.
            positions.add(Vector3((x - capX + sideX) / 1000f, 0f, (z - capZ + sideZ) / 1000f))
            positions.add(Vector3((x - capX - sideX) / 1000f, 0f, (z - capZ - sideZ) / 1000f))
            positions.add(Vector3((endX + capX + sideX) / 1000f, 0f, (endZ + capZ + sideZ) / 1000f))
            positions.add(Vector3((endX + capX - sideX) / 1000f, 0f, (endZ + capZ - sideZ) / 1000f))
            indices.addAll(listOf(first, first + 2, first + 1, first + 1, first + 2, first + 3))
        }
    }

    // Small gaps and uneven edges suggest ink left by a carved square seal.
    stroke(3.0f, -41f to 6f, -41.4f to -30f, -38f to -32.5f, 19f to -32.8f)
    stroke(2.8f, 24f to -32.5f, 40.6f to -32f, 42f to -29f, 41.6f to 9f)
    stroke(3.1f, 41.4f to 14f, 41f to 30.2f, 38f to 32.2f, -9f to 32.5f)
    stroke(2.7f, -14f to 32.4f, -39f to 31.8f, -41.3f to 28f, -41.5f to 11f)
    stroke(1.4f, -36f to 24f, -36.4f to -26.6f, 36f to -27f, 36.5f to -10f)
    stroke(1.5f, 36.4f to -5f, 36f to 26.6f, -35f to 26.8f)

    // Two angular figures echo the thick, interlocking strokes of seal script.
    stroke(3.8f, -29f to -10f, -19f to -19f, -8f to -10f)
    stroke(3.4f, -29f to -3f, -9f to -3f, -9f to 6f, -28f to 6f, -28f to 15f, -10f to 15f)
    stroke(3.4f, -19f to -11f, -19f to 20f)
    stroke(3.5f, 7f to -18f, 28f to -18f, 28f to -9f, 8f to -9f, 8f to -1f, 20f to -1f)
    stroke(3.6f, 22f to -6f, 29f to -6f, 29f to 18f, 23f to 18f)
    stroke(3.5f, 8f to 18f, 8f to 6f, 20f to 6f, 20f to 14f, 13f to 14f)

    val mesh = MeshResource.createSphere(.01f).also {
        check(it.replaceWithMeshModel(MeshModel(positions, indices)))
    }
    val ink = UnlitMaterial.create(BlendingMode.OPAQUE).apply {
        setCullingMode(MaterialCullingMode.NONE)
        setBaseColor(Color4(.56f, .085f, .057f, 1f))
    }
    return Entity().apply { components.set(ModelComponent(mesh, ink)) }
}
