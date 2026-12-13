package com.chaer.rumeng.content

import androidx.compose.runtime.Composable
import com.pico.spatial.core.ecs.*
import com.pico.spatial.core.ecs.resource.*
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.foundation.content.SpatialView

/** Visual story prop. Input is handled by a native confirmation button, not joint polling. */
@Composable internal fun StoryPropDisplay(){
 SpatialView(initial={content,_->
  val material=UnlitMaterial.create(BlendingMode.OPAQUE)
  material.setBaseColor(Color4(.2f,.65f,1f,1f))
  val sphere=Entity()
  sphere.components.set(ModelComponent(MeshResource.createSphere(.09f),material))
  sphere.components[TransformComponent::class.java]?.setPosition(Vector3(0f,1.48f,-1.8f))
  content.addEntity(sphere)
 })
}
