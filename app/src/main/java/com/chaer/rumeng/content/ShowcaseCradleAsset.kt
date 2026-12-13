package com.chaer.rumeng.content

import android.util.Log
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.Vector3
import kotlinx.coroutines.CancellationException

private const val COMMAND_PLINTH_ASSET = "asset://models/command-plinth.glb"
private const val COMMAND_PLINTH_WIDTH_METERS = .22f
private const val COMMAND_PLINTH_HEIGHT_METERS = .068f
private const val COMMAND_PLINTH_SOURCE_WIDTH = .99951172f
private const val COMMAND_PLINTH_SOURCE_HEIGHT = .58447266f
private const val COMMAND_PLINTH_SOURCE_SEAT_Y = .17358398f
private const val COMMAND_PLINTH_SEAT_Y = -.037f

internal suspend fun loadShowcaseCradlePair(): Pair<Entity, Entity>? {
    var firstRoot: Entity? = null
    return try {
        val first = loadFittedCradle().also { firstRoot = it }
        val second = first.clone(Entity.CloneOptions(recursive = true, shouldShareMaterialInstance = true))
            ?: loadFittedCradle()
        firstRoot = null
        Log.i("XRZAOShowcase", "Loaded Tripo command plinth GLB pair at 22 cm wide and 6.8 cm tall")
        first to second
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (failure: Exception) {
        Log.w("XRZAOShowcase", "Unable to load Tripo command plinths; using built-in cradles", failure)
        null
    } finally {
        runCatching { firstRoot?.destroy(true) }
    }
}

internal suspend fun loadShowcaseCradleAsset(): Entity = loadFittedCradle(alignSeat = false)

private suspend fun loadFittedCradle(alignSeat: Boolean = true): Entity {
    var unattachedModel: Entity? = null
    var root: Entity? = null
    try {
        val model = Entity.loadSuspend(COMMAND_PLINTH_ASSET).also { unattachedModel = it }
        val first = Entity().also { root = it }
        val fitted = Entity()
        if (!first.addChild(fitted)) {
            fitted.destroy(true)
            error("Could not attach the plinth scale transform")
        }

        val horizontalScale = COMMAND_PLINTH_WIDTH_METERS / COMMAND_PLINTH_SOURCE_WIDTH
        val verticalScale = COMMAND_PLINTH_HEIGHT_METERS / COMMAND_PLINTH_SOURCE_HEIGHT
        checkNotNull(fitted.components[TransformComponent::class.java]).apply {
            setScaleVector(Vector3(horizontalScale, verticalScale, horizontalScale))
            if (alignSeat) {
                setPosition(Vector3(0f, COMMAND_PLINTH_SEAT_Y - COMMAND_PLINTH_SOURCE_SEAT_Y * verticalScale, 0f))
            }
        }
        check(fitted.addChild(model)) { "Could not attach the plinth model" }
        unattachedModel = null

        root = null
        return first
    } finally {
        runCatching { unattachedModel?.destroy(true) }
        runCatching { root?.destroy(true) }
    }
}
