package com.chaer.rumeng.content

import androidx.compose.runtime.Composable
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.LoadType
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.MeshModel
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.TextureResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Vector2
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.foundation.content.SpatialView
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Temporary spatial placement study for the two sides of the imperial story. */
@Composable
internal fun ImperialFrameStudy() {
 SpatialView(initial = { content, _ ->
  val wood = UnlitMaterial.create(BlendingMode.OPAQUE).apply {
   setCullingMode(MaterialCullingMode.NONE)
   setBaseColor(Color4(.28f, .065f, .047f, 1f))
  }
  val gold = UnlitMaterial.create(BlendingMode.OPAQUE).apply {
   setCullingMode(MaterialCullingMode.NONE)
   setBaseColor(Color4(.67f, .42f, .16f, 1f))
  }
  val curtain = UnlitMaterial.create(BlendingMode.TRANSPARENT).apply {
   setCullingMode(MaterialCullingMode.NONE)
   setDepthWrite(false)
   setApplyToneMapping(false)
   setBaseColorTexture(TextureResource.load("imperial_curtain_preview.png", LoadType.FROM_ASSETS))
  }
  for (side in listOf(-1f, 1f)) {
   val radius = 6f
   val angle = 89f * PI / 180
   val x = (side * radius * sin(angle)).toFloat()
   val z = (-radius * cos(angle)).toFloat()
   fun box(size: Vector3, position: Vector3, material: UnlitMaterial) {
    content.addEntity(Entity().apply {
     components.set(ModelComponent(MeshResource.createBox(size, .015f), material))
     components[TransformComponent::class.java]?.setPosition(position)
    })
   }
   box(Vector3(.42f, 13f, .42f), Vector3(x, 1.6f, z), wood)
   for (height in listOf(.1f, .18f, 3.05f, 3.13f)) {
    box(Vector3(.49f, .07f, .49f), Vector3(x, height, z), gold)
   }
   val points = ArrayList<Vector3>()
   val uv = ArrayList<Vector2>()
   val indices = ArrayList<Int>()
   val columns = 24
   for (i in 0..columns) {
    val u = i.toFloat() / columns
    val theta = (71f + 37f * u) * PI / 180
    val px = (side * radius * sin(theta)).toFloat()
    val pz = (-radius * cos(theta)).toFloat()
    points.add(Vector3(px, -5f, pz))
    points.add(Vector3(px, 8f, pz))
    uv.add(Vector2(u, 0f))
    uv.add(Vector2(u, 1f))
    if (i < columns) {
     val k = i * 2
     indices.addAll(listOf(k, k + 1, k + 2, k + 1, k + 3, k + 2))
    }
   }
   val mesh = MeshResource.createSphere(.01f).also {
    check(it.replaceWithMeshModel(MeshModel(points, indices, uv0 = uv)))
   }
   content.addEntity(Entity().apply { components.set(ModelComponent(mesh, curtain)) })
  }
 })
}

