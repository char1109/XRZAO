package com.chaer.rumeng.content

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.LoadType
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.TextureResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Vector3
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.delay

private class PhotoLayer(parent: Entity?, quad: MeshResource, asset: String) {
    val material: UnlitMaterial = lobbyTextureMaterial(
        TextureResource.load(asset, LoadType.FROM_ASSETS), BlendingMode.TRANSPARENT)
    val entity = Entity().also {
        it.components.set(ModelComponent(quad, material))
        parent?.addChild(it)
    }
    val transform = checkNotNull(entity.components[TransformComponent::class.java])

    fun place(x: Float, y: Float, width: Float, height: Float, depth: Float) {
        transform.setPosition(Vector3(x, y, depth))
        transform.setScaleVector(Vector3(width, height, 1f))
    }
}

private fun wave(turns: Float) = sin(2 * PI * turns).toFloat()

internal fun createOfficePortal(quad: MeshResource) =
    photoDiorama(quad, "office_windows.png", "office_desk.png", 5200) { effects ->
        val wisps = List(2) { PhotoLayer(effects, quad, "office_steam.png") }
        fun steam(t: Float) {
            wisps.forEachIndexed { i, wisp ->
                val age = (t + i * .5f) % 1f
                val drift = .013f * age * wave(age + .27f * i)
                val height = .070f + .064f * age
                wisp.place(.361f + drift, -.078f + height / 2 + age * .016f,
                    .042f + .032f * age, height, .004f + i * .001f)
                wisp.material.setOpacity(.76f * sin(age * PI).toFloat())
            }
        }
        ::steam
    }

internal fun createCampPortal(quad: MeshResource) =
    photoDiorama(quad, "camp_moon.png", "camp_brazier.png", 3700) { effects ->
        val flame = PhotoLayer(effects, quad, "camp_flame.png")
        val sparks = PhotoLayer(effects, quad, "camp_embers.png")
        fun fire(t: Float) {
            val flutter = .58f * wave(t * 3) + .28f * wave(t * 5 + .18f) + .14f * wave(t * 8)
            val height = .119f + .032f * flutter
            flame.place(-.334f + .006f * wave(t * 2), -.325f + height / 2,
                .116f - .012f * flutter, height, .004f)
            flame.material.setOpacity(.82f + .17f * flutter)
            sparks.place(-.336f + .037f * t, -.22f + .112f * t,
                .092f + .032f * t, .109f, .005f)
            sparks.material.setOpacity(.96f * sin(t * PI).toFloat())
        }
        ::fire
    }

private fun photoDiorama(
    quad: MeshResource,
    backdrop: String,
    foreground: String,
    cycleMillis: Int,
    buildMotion: (Entity) -> (Float) -> Unit,
): LobbyPortalModel? = runCatching {
    val background = PhotoLayer(null, quad, backdrop)
    val room = background.entity
    room.enablePortalSelection()
    val front = PhotoLayer(room, quad, foreground)
    val effects = Entity().apply { enabled = false }
    front.entity.addChild(effects)
    val draw = buildMotion(effects)
    suspend fun play() {
        try {
            delay(360)
            draw(0f)
            effects.enabled = true
            animate(0f, 1f, animationSpec = infiniteRepeatable<Float>(
                animation = tween(cycleMillis, easing = LinearEasing))) { t, _ -> draw(t) }
        } finally {
            effects.enabled = false
        }
    }
    val widthScale = 1.36f
    LobbyPortalModel(room, widthScale = widthScale, onFocus = ::play) { slot ->
        // Register the near layer with the back plate when viewed from the lobby's eye position.
        val depth = .052f
        val ratio = depth / -slot.position.z
        front.place(-slot.position.x * ratio / (slot.width * widthScale),
            (1.6f - slot.position.y) * ratio / slot.height, 1f - ratio, 1f - ratio, depth)
        val light = .84f + .16f * slot.focus
        val tint = Color4(light, light, light, 1f)
        background.material.setBaseColor(tint)
        front.material.setBaseColor(tint)
    }
}.onFailure { android.util.Log.w("XRZAOLobby", "Unable to load $backdrop entrance", it) }.getOrNull()
