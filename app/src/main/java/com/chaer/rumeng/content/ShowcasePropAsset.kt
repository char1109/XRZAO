package com.chaer.rumeng.content

import android.util.Log
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import kotlinx.coroutines.CancellationException

private const val TIGER_TALLY_LENGTH_METERS = .18f
private const val TIGER_TALLY_SOURCE_LENGTH = .9995117f
private val tigerScale = TIGER_TALLY_LENGTH_METERS / TIGER_TALLY_SOURCE_LENGTH

private data class PropFit(
    val filename: String,
    val dimensions: String,
    val scale: Vector3,
    val sourceBottomY: Float,
    val bottomY: Float,
    val yaw: Float = 0f,
)

private val tigerFit = PropFit(
    "tiger-tally.glb", "18 cm", Vector3(tigerScale, tigerScale, tigerScale),
    -.2341309f, -.037f, yaw = -90f,
)

// The seal's carved face points along source +X. The portfolio GLB already lies flat.
private val sealFit = PropFit(
    "imperial-seal.glb", "14 x 11 x 13 cm", Vector3(.11f / .57861328f, .13f / .99951172f, .14f / .72216797f),
    -.49975586f, -.0585f, yaw = -90f,
)
private val portfolioFit = PropFit(
    "executive-portfolio.glb", "18 x 12 x 2.2 cm", Vector3(.18f / .99951172f, .022f / .13916016f, .12f / .79638672f),
    -.06958008f, -.015f,
)

internal suspend fun loadShowcaseProp(model: ShowcaseModel, followsHand: Boolean = false): Entity {
    if (model == ShowcaseModel.Portfolio && !followsHand) return builtInShowcaseProp(model, followsHand)
    val fit = propFit(model)
    return try {
        loadFittedProp(fit)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (failure: Exception) {
        Log.w("XRZAOShowcase", "Unable to load Tripo prop ${fit.filename}; using built-in model", failure)
        builtInShowcaseProp(model, followsHand)
    }
}

internal suspend fun loadShowcasePropAsset(model: ShowcaseModel): Entity = loadFittedProp(propFit(model), alignBase = false)

private fun propFit(model: ShowcaseModel): PropFit = when (model) {
    ShowcaseModel.TigerTally -> tigerFit
    ShowcaseModel.ImperialSeal -> sealFit
    ShowcaseModel.Portfolio -> portfolioFit
}

private suspend fun loadFittedProp(fit: PropFit, alignBase: Boolean = true): Entity {
    var unattachedModel: Entity? = null
    var unfinishedRoot: Entity? = null
    try {
        val native = Entity.loadSuspend("asset://models/${fit.filename}").also { unattachedModel = it }
        val root = Entity().also { unfinishedRoot = it }
        val fitted = Entity()
        if (!root.addChild(fitted)) {
            fitted.destroy(true)
            error("Could not attach the prop fit transform")
        }
        checkNotNull(fitted.components[TransformComponent::class.java]).apply {
            if (alignBase) {
                setPosition(Vector3(0f, fit.bottomY - fit.sourceBottomY * fit.scale.y, 0f))
            }
            setEulerAngles(EulerAngles(0f, fit.yaw, 0f))
            setScaleVector(fit.scale)
        }
        check(fitted.addChild(native)) { "Could not attach the fitted prop" }
        unattachedModel = null
        unfinishedRoot = null

        Log.i("XRZAOShowcase", "Loaded Tripo ${fit.filename.removeSuffix(".glb").replace('-', ' ')} GLB at ${fit.dimensions}")
        return root
    } finally {
        runCatching { unattachedModel?.destroy(true) }
        runCatching { unfinishedRoot?.destroy(true) }
    }
}

private fun builtInShowcaseProp(model: ShowcaseModel, followsHand: Boolean): Entity {
    val builtIn = createShowcaseModel(model)
    if (model != ShowcaseModel.Portfolio || !followsHand) return builtIn
    builtIn.components[TransformComponent::class.java]?.setEulerAngles(EulerAngles(-90f, 0f, 0f))
    return Entity().apply { addChild(builtIn) }
}
