package com.chaer.rumeng.content

import android.animation.ValueAnimator
import android.os.SystemClock
import androidx.compose.runtime.*
import com.chaer.rumeng.domain.CardPosition
import com.pico.spatial.core.ecs.*
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.foundation.content.SpatialView
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.*

internal data class PodLink(val source: String,val target: String,val a: CardPosition,val b: CardPosition)

private class FlowPath(link: PodLink, halfWidth: Float, halfHeight: Float) {
    val a = link.a
    val b = link.b
    val horizontal = abs(b.x-a.x)/halfWidth > abs(b.y-a.y)/halfHeight
    val sign = if ((if(horizontal) b.x-a.x else b.y-a.y) >= 0) 1f else -1f
    val x = if(horizontal) sign*halfWidth else 0f
    val y = if(horizontal) 0f else sign*halfHeight
    val bend = minOf(.14f,maxOf(.026f,(abs(b.x-a.x)+abs(b.y-a.y))*.21f))
    fun point(t: Float): Vector3 {
        val u=1-t
        val startX=a.x+x;val endX=b.x-x
        val startY=a.y+y;val endY=b.y-y
        val mix=t*t*(3-2*t)
        val arc=3*u*t*(1-2*t)*bend
        return Vector3(startX+(endX-startX)*mix+(if(horizontal) sign*arc else 0f),
            startY+(endY-startY)*mix+(if(horizontal) 0f else sign*arc),
            a.z+(b.z-a.z)*t-.015f-.085f*(4*t*u))
    }
}

@Composable internal fun HoloConnections(links: List<PodLink>, halfWidth: Float,halfHeight: Float) {
    if(links.isEmpty())return
    val paths = remember(links,halfWidth,halfHeight){links.map { FlowPath(it,halfWidth,halfHeight) }}
    val animation = ValueAnimator.areAnimatorsEnabled()
    key(links.map { it.source to it.target }){
        var particles by remember { mutableStateOf(emptyList<List<TransformComponent>>()) }
        SpatialView(initial={scene,_ ->
            val root=Entity()
            scene.addEntity(root)
            val bead=MeshResource.createSphere(.0042f)
            val trail=luminous(iceLight,.66f)
            val head=luminous(orchidLight,.95f)
            particles=links.map {
                (0 until 12).map { i ->
                    val bright=i%6==0
                    val e=root.meshChild(bead,if(bright)head else trail)
                    e.components[TransformComponent::class.java]!!.also { tr ->
                        val size=if(bright)1.55f else .46f+(i%6)*.105f
                        tr.setScaleVector(Vector3(size,size,size))
                    }
                }
            }
        })
        LaunchedEffect(particles,paths,animation) {
            if(particles.size!=paths.size)return@LaunchedEffect
            do {
                val phase=if(animation) (SystemClock.uptimeMillis()%3800L)/3800f else 0f
                for((j,group) in particles.withIndex()) for((i,particle) in group.withIndex()) {
                    val t=(phase + i.toFloat()/group.size + (j%7)*.071f)%1f
                    particle.setPosition(paths[j].point(t))
                }
                if(animation)delay(42)
            } while(animation && isActive)
        }
    }
}
