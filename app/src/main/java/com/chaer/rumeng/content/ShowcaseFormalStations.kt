package com.chaer.rumeng.content

import android.util.Log
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import kotlinx.coroutines.CancellationException

private const val STATION_SEAT_Y = -.037f

private data class FormalStation(
    val asset: String,
    val sourceSize: Vector3,
    val size: Vector3,
    val sourceSeatY: Float,
    val depthOffset: Float = 0f,
)

// Source dimensions are measured after rotating the native Z width into the X axis.
private val documentStand = FormalStation(
    asset = "asset://models/lacquer-document-stand.glb",
    sourceSize = Vector3(.99951172f, .17529297f, .7084961f),
    size = Vector3(.230f, .034f, .165f),
    sourceSeatY = .03355217f,
)

private val inboxTray = FormalStation(
    asset = "asset://models/executive-inbox-tray.glb",
    sourceSize = Vector3(.99951172f, .50341797f, .87158203f),
    size = Vector3(.240f, .038f, .180f),
    sourceSeatY = -.20678711f,
    // Center the usable floor between the tall back and the low front lip.
    depthOffset = -.0125f,
)

internal suspend fun loadShowcaseThemedStationPair(model: ShowcaseModel): Pair<Entity, Entity>? {
    val station = formalStation(model) ?: return null
    var unattachedFirst: Entity? = null
    return try {
        val first = loadFormalStation(station).also { unattachedFirst = it }
        val second = first.clone(Entity.CloneOptions(recursive = true, shouldShareMaterialInstance = true))
            ?: loadFormalStation(station)
        unattachedFirst = null
        Log.i("XRZAOShowcase", "Loaded Tripo station GLB pair for $model")
        first to second
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (failure: Exception) {
        Log.w("XRZAOShowcase", "Unable to load Tripo stations for $model; using built-in stations", failure)
        null
    } finally {
        runCatching { unattachedFirst?.destroy(true) }
    }
}

internal suspend fun loadShowcaseStationAsset(model: ShowcaseModel): Entity? =
    formalStation(model)?.let { loadFormalStation(it, alignSeat = false) }

private fun formalStation(model: ShowcaseModel): FormalStation? = when (model) {
    ShowcaseModel.ImperialSeal -> documentStand
    ShowcaseModel.Portfolio -> inboxTray
    ShowcaseModel.TigerTally -> null
}

private suspend fun loadFormalStation(station: FormalStation, alignSeat: Boolean = true): Entity {
    var unattachedModel: Entity? = null
    var incompleteRoot: Entity? = null
    try {
        val model = Entity.loadSuspend(station.asset).also { unattachedModel = it }
        val root = Entity().also { incompleteRoot = it }
        val fitted = root.newStationChild()
        val oriented = fitted.newStationChild()
        val yScale = station.size.y / station.sourceSize.y
        checkNotNull(fitted.components[TransformComponent::class.java]).apply {
            setScaleVector(Vector3(station.size.x / station.sourceSize.x, yScale, station.size.z / station.sourceSize.z))
            if (alignSeat) {
                setPosition(Vector3(0f, STATION_SEAT_Y - station.sourceSeatY * yScale, station.depthOffset))
            }
        }
        checkNotNull(oriented.components[TransformComponent::class.java]).setEulerAngles(EulerAngles(0f, -90f, 0f))
        check(oriented.addChild(model)) { "Could not attach the station model" }
        unattachedModel = null
        incompleteRoot = null
        return root
    } finally {
        runCatching { unattachedModel?.destroy(true) }
        runCatching { incompleteRoot?.destroy(true) }
    }
}

private fun Entity.newStationChild(): Entity = Entity().also {
    if (!addChild(it)) {
        it.destroy(true)
        error("Could not attach the station transform")
    }
}
