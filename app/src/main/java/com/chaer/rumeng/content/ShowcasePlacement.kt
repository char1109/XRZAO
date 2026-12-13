package com.chaer.rumeng.content

import android.os.SystemClock
import android.util.Log
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.PointLightComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.MeshModel
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.tracking.hand.HandJoint
import com.pico.spatial.tracking.hand.HandTrackingProvider
import com.pico.spatial.ui.foundation.content.SpatialView
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

internal enum class ShowcaseSide { Left, Right }

internal enum class ShowcasePlacementMode { PinchRelease, HandFollow, HandPress }

internal data class ShowcasePlacementConfig(
    val mode: ShowcasePlacementMode = ShowcasePlacementMode.PinchRelease,
    val dwellMillis: Long = 650L,
    val handTravelMeters: Float = .10f,
    val confirmRadiusMeters: Float = .065f,
) {
    val followsHand get() = mode != ShowcasePlacementMode.PinchRelease
}

private const val PICKUP_RADIUS = .105f
private const val PORTFOLIO_PICKUP_RADIUS = .14f
private const val SLOT_RADIUS = .100f
private const val CLOSE_GAP = .025f
private const val OPEN_GAP = .045f
private const val FRAME_MS = 32L
private const val HAND_TIMEOUT_MS = 350L
private const val STAMP_PAPER_Y = -.0315f
private const val STAMP_VIEW_MS = 1_350L
private val standardPickupSpot = Vector3(0f, 0f, -.48f)
private val followPickupSpot = Vector3(0f, 0f, -.59f)
private val followOffset = Vector3(0f, .042f, -.004f)
private val leftCenter = Vector3(-.22f, .0f, -.61f)
private val rightCenter = Vector3(.22f, .0f, -.61f)
private const val LEFT_LABEL = "showcase-left-option"
private const val RIGHT_LABEL = "showcase-right-option"
private const val BUDGET_REVIEW_LABEL = "showcase-budget-review"

@Composable
internal fun ShowcasePlacement(
    model: ShowcaseModel,
    config: ShowcasePlacementConfig,
    assistedSide: ShowcaseSide?,
    floatingLabels: Pair<String, String>?,
    onAssist: (ShowcaseSide) -> Unit,
    onStatus: (String) -> Unit,
    guide: (@Composable () -> Unit)? = null,
    onPlaced: (ShowcaseSide) -> Unit,
) {
    val assist by rememberUpdatedState(assistedSide)
    val statusCallback by rememberUpdatedState(onStatus)
    val placedCallback by rememberUpdatedState(onPlaced)
    val followsHand = config.followsHand
    val pressToConfirm = config.mode == ShowcasePlacementMode.HandPress
    val leavesImprint = pressToConfirm && model == ShowcaseModel.ImperialSeal
    val requiresBudgetReview = followsHand && model == ShowcaseModel.Portfolio
    val context = LocalContext.current.applicationContext
    var stampSound by remember { mutableStateOf<ShowcaseStampSound?>(null) }
    DisposableEffect(leavesImprint, context) {
        val sound = if (leavesImprint) ShowcaseStampSound(context) else null
        stampSound = sound
        onDispose { sound?.close() }
    }
    val pickupSpot = if (followsHand) followPickupSpot else standardPickupSpot
    val palmOffset = when (model) {
        ShowcaseModel.ImperialSeal -> Vector3(0f, .064f, -.004f)
        ShowcaseModel.Portfolio -> Vector3(0f, .023f, -.004f)
        ShowcaseModel.TigerTally -> followOffset
    }
    val guideHalfDepth = when (model) {
        ShowcaseModel.ImperialSeal -> .05f
        ShowcaseModel.Portfolio -> .048f
        ShowcaseModel.TigerTally -> null
    }
    val seatOffsetY = when {
        pressToConfirm -> .022f
        followsHand && model == ShowcaseModel.Portfolio -> -.022f
        else -> 0f
    }
    fun seatedAt(center: Vector3) = Vector3(center.x, center.y + seatOffsetY, center.z)
    val showLabels = floatingLabels != null
    var scene by remember(model) { mutableStateOf<PlacementScene?>(null) }
    var completed by remember(model) { mutableStateOf<ShowcaseSide?>(null) }
    var highlightedSide by remember(model) { mutableStateOf<ShowcaseSide?>(null) }
    var committing by remember(model) { mutableStateOf(false) }
    var budgetReviewRequested by remember(model) { mutableStateOf(false) }
    var budgetReviewed by remember(model) { mutableStateOf(false) }

    val hasGuide = guide != null
    SpatialView(
        initial = remember(model, config, showLabels, hasGuide) {{ content, attachments ->
            val frame = interactionFrame(-pickupSpot.z)
            val table = Entity().apply {
                components[TransformComponent::class.java]?.apply {
                    setPosition(frame.origin)
                    setQuaternion(frame.rotation)
                }
            }
            val prop = loadShowcaseProp(model, followsHand).apply { moveTo(pickupSpot) }
            val budget = if (requiresBudgetReview) {
                runCatching {
                    createShowcaseBudgetDocument().also {
                        if (!prop.addChild(it.entity)) {
                            it.entity.destroy(true)
                            error("Unable to attach budget sheet to the portfolio")
                        }
                    }
                }.onFailure { Log.w("XRZAOShowcase", "Unable to display budget sheet", it) }.getOrNull()
            } else null
            val plinths = when {
                !followsHand -> null
                model == ShowcaseModel.TigerTally -> loadShowcaseCradlePair()
                else -> loadShowcaseThemedStationPair(model)
            }
            val left = if (followsHand) {
                createCradle(
                    Vector3(-.215f, -.018f, -.66f), Color4(.68f, .44f, .23f, 1f),
                    config.confirmRadiusMeters, guideHalfDepth,
                    decorativeBase = plinths?.first ?: createShowcaseThemedStation(model, ShowcaseSide.Left),
                )
            } else createCradle(leftCenter, Color4(.83f, .45f, .19f, 1f))
            val right = if (followsHand) {
                createCradle(
                    Vector3(.215f, -.018f, -.66f), Color4(.22f, .56f, .62f, 1f),
                    config.confirmRadiusMeters, guideHalfDepth,
                    decorativeBase = plinths?.second ?: createShowcaseThemedStation(model, ShowcaseSide.Right),
                )
            } else createCradle(rightCenter, Color4(.28f, .61f, .88f, 1f))
            val light = Entity().apply {
                components.set(PointLightComponent(Color4(1f, .94f, .86f, 1f), 155f, 1.8f))
                moveTo(Vector3(-.14f, .22f, -.28f))
            }
            listOf(prop, left.entity, right.entity, light).forEach { table.addChild(it) }
            if (showLabels) {
                attachments.entity(LEFT_LABEL)?.let {
                    it.moveTo(labelPosition(left.center))
                    table.addChild(it)
                }
                attachments.entity(RIGHT_LABEL)?.let {
                    it.moveTo(labelPosition(right.center))
                    table.addChild(it)
                }
            }
            if (requiresBudgetReview) {
                attachments.entity(BUDGET_REVIEW_LABEL)?.let {
                    it.moveTo(labelPosition(pickupSpot))
                    table.addChild(it)
                }
            }
            if (hasGuide) attachments.entity("showcase-guide")?.let {
                it.moveTo(Vector3(0f, -.215f, -.85f))
                table.addChild(it)
            }
            content.addEntity(table)
            scene = PlacementScene(prop, left, right, table, budget, frame)
        }},
        attachments = {
            if (guide != null) AttachmentPanel("showcase-guide") { guide() }
            if (requiresBudgetReview) {
                AttachmentPanel(BUDGET_REVIEW_LABEL) {
                    if (!budgetReviewRequested) {
                        ShowcaseFloatingChoice("翻开签批夹", active = false, enabled = true) {
                            budgetReviewRequested = true
                        }
                    } else Spacer(Modifier.size(1.dp))
                }
            }
            if (floatingLabels != null) {
                val enabled = assistedSide == null && !committing
                val showOptions = !requiresBudgetReview || (budgetReviewed && completed == null)
                AttachmentPanel(LEFT_LABEL) {
                    if (showOptions) {
                        ShowcaseFloatingChoice(floatingLabels.first, highlightedSide == ShowcaseSide.Left, enabled) {
                            onAssist(ShowcaseSide.Left)
                        }
                    } else Spacer(Modifier.size(1.dp))
                }
                AttachmentPanel(RIGHT_LABEL) {
                    if (showOptions) {
                        ShowcaseFloatingChoice(floatingLabels.second, highlightedSide == ShowcaseSide.Right, enabled) {
                            onAssist(ShowcaseSide.Right)
                        }
                    } else Spacer(Modifier.size(1.dp))
                }
            }
        },
    )

    DisposableEffect(scene) {
        val ownedScene = scene
        onDispose { ownedScene?.destroy() }
    }

    LaunchedEffect(scene, config) {
        val activeScene = scene ?: return@LaunchedEffect
        completed?.let { side ->
            activeScene.prop.moveTo(seatedAt(activeScene.cradle(side).center))
            activeScene.lightCradle(side, placed = true)
            runCatching {
                activeScene.budget?.apply {
                    setOpenFraction(1f)
                    showReceipt(side)
                }
            }.onFailure { Log.w("XRZAOShowcase", "Unable to restore budget receipt", it) }
            return@LaunchedEffect
        }

        var previousStatus: String? = null
        fun status(message: String) {
            if (previousStatus != message) {
                previousStatus = message
                statusCallback(message)
            }
        }

        var visibleBudget = activeScene.budget
        if (requiresBudgetReview) {
            snapshotFlow { budgetReviewRequested }.first { it }
            status("正在翻开签批夹")
            for (frame in 1..12) {
                val document = visibleBudget ?: break
                val fraction = frame / 12f
                visibleBudget = runCatching {
                    document.setOpenFraction(fraction * (2f - fraction))
                    document
                }.onFailure { Log.w("XRZAOShowcase", "Unable to open budget sheet", it) }.getOrNull()
                delay(FRAME_MS)
            }
            budgetReviewed = true
            Log.i("XRZAOShowcase", "Executive budget opened; page attached=${visibleBudget != null}")
        }
        if (!followsHand) status("捏住道具，移到左槽或右槽后松手")
        val tracking = HandTrackingProvider()
        var hands = listOf<ShowcaseHand?>(null, null)
        var lastHandFrame = 0L
        val handInput = launch {
            try {
                val start = tracking.start()
                Log.i("XRZAOShowcase", "Hand tracking start: $start")
                tracking.dataFlow.collect { frame ->
                    hands = listOf(frame.left, frame.right).map { hand ->
                        if (followsHand) {
                            hand?.joint(HandJoint.Index.PALM)?.position?.takeIf(::validPoint)?.let { ShowcaseHand(activeScene.frame.toLocal(it)) }
                        } else {
                            val thumb = hand?.joint(HandJoint.Index.THUMB_TIP)?.position
                            val index = hand?.joint(HandJoint.Index.INDEX_TIP)?.position
                            if (thumb == null || index == null || !validPoint(thumb) || !validPoint(index)) null
                            else ShowcaseHand(activeScene.frame.toLocal(between(thumb, index, .5f)), separation(thumb, index))
                        }
                    }
                    lastHandFrame = SystemClock.elapsedRealtime()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("XRZAOShowcase", "Hand tracking unavailable", error)
            } finally {
                runCatching { tracking.stop() }
                    .onFailure { Log.w("XRZAOShowcase", "Unable to stop hand tracking", it) }
            }
        }

        val closed = booleanArrayOf(true, true)
        val dwell = ShowcaseDwell(config.dwellMillis)
        val handTravel = ShowcaseHandTravel(config.handTravelMeters)
        val stamp = ShowcasePress()
        var heldBy: Int? = null
        var position = pickupSpot
        var offset = Vector3(0f, 0f, 0f)
        var placed: ShowcaseSide? = null
        var assisted = false
        fun canFollow(hand: ShowcaseHand?) = hand != null && (
            !requiresBudgetReview || separation(add(hand.center, palmOffset), position) <= PORTFOLIO_PICKUP_RADIUS
        )
        try {
            while (isActive && placed == null) {
                val requestedSide = assist
                if (requestedSide != null) {
                    assisted = true
                    placed = requestedSide
                    break
                }

                val owner = heldBy
                val trackingFresh = SystemClock.elapsedRealtime() - lastHandFrame <= HAND_TIMEOUT_MS
                if (followsHand) {
                    val handIndex = if (!trackingFresh) null else when {
                        owner != null && hands[owner] != null -> owner
                        canFollow(hands[1]) -> 1
                        canFollow(hands[0]) -> 0
                        else -> null
                    }
                    if (owner != handIndex) {
                        handTravel.reset()
                        dwell.update(null, lastHandFrame)
                        stamp.update(null, 0f, lastHandFrame)
                    }
                    heldBy = handIndex
                    val hand = handIndex?.let(hands::get)
                    val target = hand?.let { add(it.center, palmOffset) }
                    position = between(position, target ?: pickupSpot, .45f)
                    val nearby = target?.takeIf { handTravel.update(it.x, it.z) }?.let {
                        activeScene.nearbyCradle(position, config.confirmRadiusMeters, pressToConfirm)
                            ?.takeIf { side -> activeScene.nearbyCradle(it, config.confirmRadiusMeters, pressToConfirm) == side }
                    }
                    val aimedCenter = nearby?.let { activeScene.cradle(it).center }
                    val drawn = if (pressToConfirm && aimedCenter != null) {
                        Vector3(position.x, maxOf(position.y, seatedAt(aimedCenter).y), position.z)
                    } else position
                    activeScene.prop.moveTo(drawn)
                    highlightedSide = nearby
                    activeScene.lightCradle(nearby)
                    placed = if (pressToConfirm) {
                        stamp.update(nearby, if (target != null && aimedCenter != null) target.y - aimedCenter.y else 0f, lastHandFrame)
                    } else dwell.update(nearby, lastHandFrame)
                    status(when {
                        pressToConfirm && stamp.readySide != null -> "往下盖印确认"
                        pressToConfirm && nearby != null -> "在文书上方抬一下玉玺"
                        model == ShowcaseModel.Portfolio && nearby != null -> "稍停，确认签批"
                        nearby != null -> "保持位置，令台即将确认"
                        pressToConfirm && hand != null -> "把玉玺移到一侧文书的印位"
                        model == ShowcaseModel.Portfolio && hand != null -> "把签批夹送进一侧托盘"
                        hand != null -> "让虎符中心对准一侧令台的内圈"
                        requiresBudgetReview -> "预算超出原案 20%。伸手靠近签批夹，或直接选择托盘。"
                        model == ShowcaseModel.TigerTally -> "伸出手掌，让虎符跟随你的手"
                        else -> "伸出手掌来移动道具"
                    })
                    if (placed == null) delay(FRAME_MS)
                    continue
                }
                if (owner != null) {
                    val hand = hands[owner].takeIf { trackingFresh }
                    if (hand == null) {
                        heldBy = null
                        closed.fill(true)
                        position = pickupSpot
                        activeScene.prop.moveTo(position)
                        activeScene.lightCradle(null)
                        status("道具已归位，重新捏住即可")
                    } else {
                        position = add(hand.center, offset)
                        activeScene.prop.moveTo(position)
                        val nearby = activeScene.nearbyCradle(position)
                        activeScene.lightCradle(nearby)
                        if (hand.gap >= OPEN_GAP) {
                            heldBy = null
                            closed.fill(true)
                            closed[owner] = false
                            placed = nearby
                            if (placed == null) {
                                position = pickupSpot
                                activeScene.prop.moveTo(position)
                                status("道具已归位，移入亮起的槽再松手")
                            }
                        } else {
                            status(nearby?.let { "松手放入${if (it == ShowcaseSide.Left) "左槽" else "右槽"}" }
                                ?: "已抓住，移到左槽或右槽")
                        }
                    }
                } else if (trackingFresh) {
                    for ((index, hand) in hands.withIndex()) {
                        if (hand == null) {
                            closed[index] = true
                            continue
                        }
                        val wasClosed = closed[index]
                        closed[index] = hand.gap < if (wasClosed) OPEN_GAP else CLOSE_GAP
                        if (!wasClosed && closed[index] && separation(hand.center, position) <= PICKUP_RADIUS) {
                            heldBy = index
                            offset = subtract(position, hand.center)
                            status("已抓住，移到左槽或右槽")
                            break
                        }
                    }
                } else {
                    closed.fill(true)
                }

                if (placed == null) delay(FRAME_MS)
            }
        } finally {
            handInput.cancel()
        }

        val side = placed ?: return@LaunchedEffect
        val destination = activeScene.cradle(side)
        val target = seatedAt(destination.center)
        committing = true
        highlightedSide = side
        status(if (leavesImprint) "正在落印" else "已确认选择")
        activeScene.lightCradle(side, placed = !leavesImprint)
        val approach = if (leavesImprint && !assisted) {
            Vector3(position.x, maxOf(position.y, target.y), position.z)
        } else position
        val frames = if (assisted) 15 else 5
        for (frame in 1..frames) {
            val progress = frame.toFloat() / frames
            val eased = progress * (2f - progress)
            val point = between(approach, target, eased)
            val lift = if (assisted) .095f * sin(progress * PI).toFloat() else 0f
            activeScene.prop.moveTo(Vector3(point.x, point.y + lift, point.z))
            delay(FRAME_MS)
        }
        if (leavesImprint) {
            activeScene.prop.moveTo(target)
            val printed = runCatching {
                val mark = createShowcaseStampMark().apply { moveTo(Vector3(0f, STAMP_PAPER_Y, 0f)) }
                destination.entity.addChild(mark).also { if (!it) mark.destroy() }
            }.onFailure { Log.w("XRZAOShowcase", "Unable to display seal imprint", it) }.getOrDefault(false)
            stampSound?.play()
            activeScene.lightCradle(side, placed = true)
            status(if (printed) "朱印已落在文书上" else "御旨已盖印")
            Log.i("XRZAOShowcase", "Seal contact $side; imprint attached=$printed")
            delay(110L)
            val inward = if (side == ShowcaseSide.Left) .12f else -.12f
            val lifted = add(target, Vector3(inward, .085f, 0f))
            for (frame in 1..7) {
                val fraction = frame / 7f
                activeScene.prop.moveTo(between(target, lifted, fraction * (2f - fraction)))
                delay(FRAME_MS)
            }
            delay(STAMP_VIEW_MS)
        } else if (requiresBudgetReview) {
            val receiptShown = runCatching {
                visibleBudget?.showReceipt(side)
                visibleBudget != null
            }.onFailure { Log.w("XRZAOShowcase", "Unable to display budget receipt", it) }.getOrDefault(false)
            Log.i("XRZAOShowcase", "Executive decision $side; receipt attached=$receiptShown")
        } else {
            delay(240L)
        }
        completed = side
        val method = when {
            assisted -> "assisted input"
            pressToConfirm -> "seal press"
            followsHand -> "hand follow dwell"
            else -> "hand input"
        }
        Log.i("XRZAOShowcase", "Placed $side using $method")
        placedCallback(side)
    }
}

private data class ShowcaseHand(val center: Vector3, val gap: Float = 0f)

private fun labelPosition(center: Vector3) = Vector3(center.x, center.y + .115f, center.z - .04f)

private class PlacementScene(
    val prop: Entity,
    val left: Cradle,
    val right: Cradle,
    private val table: Entity,
    val budget: ShowcaseBudgetDocument?,
    val frame: InteractionFrame,
) {
    private var highlighted: ShowcaseSide? = null
    private var confirmed = false

    fun cradle(side: ShowcaseSide) = if (side == ShowcaseSide.Left) left else right

    fun destroy() {
        table.destroy(true)
    }

    fun nearbyCradle(point: Vector3, confirmRadius: Float? = null, ignoreHeight: Boolean = false): ShowcaseSide? {
        fun within(cradle: Cradle): Boolean {
            val center = cradle.center
            if (confirmRadius == null) return separation(point, center) <= SLOT_RADIUS
            if (!ignoreHeight && kotlin.math.abs(point.y - center.y) > .09f) return false
            val halfDepth = cradle.guideHalfDepth
            if (halfDepth != null) {
                return kotlin.math.abs(point.x - center.x) <= confirmRadius &&
                    kotlin.math.abs(point.z - center.z) <= halfDepth
            }
            return separation(Vector3(point.x, center.y, point.z), center) <= confirmRadius
        }
        return when {
            within(left) -> ShowcaseSide.Left
            within(right) -> ShowcaseSide.Right
            else -> null
        }
    }

    fun lightCradle(side: ShowcaseSide?, placed: Boolean = false) {
        if (side == highlighted && placed == confirmed) return
        highlighted = side
        confirmed = placed
        left.updateLight(side == ShowcaseSide.Left, placed)
        right.updateLight(side == ShowcaseSide.Right, placed)
    }
}

private class Cradle(
    val entity: Entity,
    val center: Vector3,
    val rim: UnlitMaterial,
    val idleColor: Color4,
    val guideHalfDepth: Float?,
) {
    fun updateLight(active: Boolean, placed: Boolean) {
        rim.setBaseColor(when {
            !active -> idleColor
            placed -> Color4(.42f, 1f, .68f, 1f)
            else -> Color4(1f, .91f, .54f, 1f)
        })
    }
}

private fun createCradle(
    center: Vector3,
    idleColor: Color4,
    confirmRadius: Float? = null,
    guideHalfDepth: Float? = null,
    decorativeBase: Entity? = null,
): Cradle {
    fun disc(mesh: MeshResource, material: UnlitMaterial, y: Float) = Entity().apply {
        components.set(ModelComponent(mesh, material))
        moveTo(Vector3(0f, y, 0f))
    }

    val rim = UnlitMaterial.create(BlendingMode.OPAQUE).apply {
        setCullingMode(MaterialCullingMode.NONE)
        setBaseColor(idleColor)
    }
    val entity = Entity().apply {
        moveTo(center)
        if (decorativeBase != null) {
            addChild(decorativeBase)
        } else {
            val base = UnlitMaterial.create(BlendingMode.OPAQUE).apply {
                setCullingMode(MaterialCullingMode.NONE)
                setBaseColor(Color4(.050f, .061f, .084f, 1f))
            }
            addChild(disc(cradleMesh(.094f, 0f), base, -.037f))
            addChild(disc(cradleMesh(.105f, .087f), rim, -.033f))
        }
        if (confirmRadius != null) {
            val guide = if (guideHalfDepth == null) cradleMesh(confirmRadius, confirmRadius - .003f)
                else rectangularGuide(confirmRadius, guideHalfDepth)
            val guideHeight = if (decorativeBase != null && guideHalfDepth == null) -.0275f else -.032f
            addChild(disc(guide, rim, guideHeight))
        }
    }
    return Cradle(entity, center, rim, idleColor, guideHalfDepth)
}

private fun rectangularGuide(halfWidth: Float, halfDepth: Float): MeshResource {
    val thickness = .003f
    val corners = listOf(-1f to -1f, 1f to -1f, 1f to 1f, -1f to 1f)
    val points = corners.flatMap { (x, z) ->
        listOf(Vector3(x * halfWidth, 0f, z * halfDepth),
            Vector3(x * (halfWidth - thickness), 0f, z * (halfDepth - thickness)))
    }
    val indices = corners.indices.flatMap { index ->
        val start = index * 2
        val next = (start + 2) % points.size
        listOf(start, start + 1, next, start + 1, next + 1, next)
    }
    return MeshResource.createSphere(.01f).also { check(it.replaceWithMeshModel(MeshModel(points, indices))) }
}

private fun cradleMesh(outerRadius: Float, innerRadius: Float): MeshResource {
    val segments = 32
    val positions = mutableListOf<Vector3>()
    val indices = mutableListOf<Int>()
    for (index in 0..segments) {
        val radians = 2 * PI * index / segments
        val x = cos(radians).toFloat()
        val z = sin(radians).toFloat()
        positions.add(Vector3(x * outerRadius, 0f, z * outerRadius))
        positions.add(Vector3(x * innerRadius, 0f, z * innerRadius))
        if (index < segments) {
            val first = index * 2
            indices.addAll(listOf(first, first + 1, first + 2, first + 1, first + 3, first + 2))
        }
    }
    return MeshResource.createSphere(.01f).also {
        check(it.replaceWithMeshModel(MeshModel(positions, indices)))
    }
}

private fun Entity.moveTo(position: Vector3) {
    components[TransformComponent::class.java]?.setPosition(position)
}

private fun validPoint(point: Vector3): Boolean =
    point.x.isFinite() && point.y.isFinite() && point.z.isFinite() &&
        (point.x * point.x + point.y * point.y + point.z * point.z) > .0001f

private fun separation(a: Vector3, b: Vector3): Float {
    val difference = subtract(a, b)
    return sqrt(difference.x * difference.x + difference.y * difference.y + difference.z * difference.z)
}

private fun add(a: Vector3, b: Vector3) = Vector3(a.x + b.x, a.y + b.y, a.z + b.z)

private fun subtract(a: Vector3, b: Vector3) = Vector3(a.x - b.x, a.y - b.y, a.z - b.z)

private fun between(a: Vector3, b: Vector3, fraction: Float) = Vector3(
    a.x + (b.x - a.x) * fraction,
    a.y + (b.y - a.y) * fraction,
    a.z + (b.z - a.z) * fraction,
)
