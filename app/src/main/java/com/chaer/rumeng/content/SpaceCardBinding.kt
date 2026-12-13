package com.chaer.rumeng.content

import com.chaer.rumeng.domain.CardPosition
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.Vector3

/** Bind an AttachmentPanel entity to project layout; do not anchor to camera. */
class SpaceCardBinding(private val entity:Entity){
 fun place(position:CardPosition){
  entity.components[TransformComponent::class.java]?.setPosition(Vector3(position.x,position.y,position.z))
 }
}
