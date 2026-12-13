package com.chaer.rumeng.content

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chaer.rumeng.data.StoryCard
import com.chaer.rumeng.ui.library.components.StoryArtwork
import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.HoverEffectComponent
import com.pico.spatial.core.ecs.InteractableComponent
import com.pico.spatial.core.ecs.LoadType
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.MeshModel
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicsMaterialResource
import com.pico.spatial.core.ecs.resource.ShapeResource
import com.pico.spatial.core.ecs.resource.TextureResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Vector2
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.foundation.material.backgroundMaterial
import com.pico.spatial.ui.platform.Material
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.foundation.gesture.TargetEntity
import com.pico.spatial.ui.foundation.gesture.detectSpatialTapGesture
import com.pico.spatial.ui.foundation.hover.spatialHoverEffect
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.abs
import kotlin.math.sign
import kotlin.math.pow
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

private const val EMPEROR_STORY = "1c1406a720fd6a693df07501"

private data class LobbyStory(
    val id: String,
    val title: String,
    val description: String,
    val coverAsset: String,
    val createEntrance: ((MeshResource) -> LobbyPortalModel?)? = null,
)

private val featuredLobbyStories = listOf(
    LobbyStory("463c3e93a4c7e4c31e8489ff", "今天，公司由你做主",
        "坐上总裁的位置，从第一人称听完一场办公室汇报。", "lobby_office.jpg", ::createOfficePortal),
    LobbyStory(EMPEROR_STORY, "皇帝的一天",
        "拿起玉玺，决定是上朝听政，还是移驾赏舞。", "lobby_emperor.jpg", ::createPalacePortal),
    LobbyStory("6d2225e597417c3e058065d4", "垓下风声",
        "化身西楚霸王，在垓下军营里做出你的选择。", "lobby_warlord.jpg", ::createCampPortal),
)

private val portalLabel = Color(0xFFF9F4FF)
private val labelShadow = Shadow(Color(0xFF1C1531), Offset(0f, 2f), 10f)
private val lobbyPrimary = Color(0xFFEAD9FF)
private val lobbyOnPrimary = Color(0xFF2C2140)
private const val LOBBY_CONTROLS_ID = "lobby-story-controls"
private const val LOBBY_MODES_ID = "lobby-modes"

internal data class LobbyPortalSlot(val position: Vector3, val focus: Float) {
    val width get() = .61f + .21f * focus
    val height get() = .72f + .18f * focus
    val labelPosition get() = Vector3(position.x, position.y - height / 2f - .065f, position.z + .015f)

    fun approach(other: LobbyPortalSlot, t: Float): LobbyPortalSlot {
        fun mix(a: Float, b: Float) = a + (b - a) * t
        val crossesBehind = abs(position.x - other.position.x) > 1.6f
        val arc = if (crossesBehind) sin(t * PI).toFloat() else 0f
        return LobbyPortalSlot(Vector3(mix(position.x, other.position.x), mix(position.y, other.position.y) - arc * .07f,
            mix(position.z, other.position.z) - arc * .42f), mix(focus, other.focus))
    }
}

internal class LobbyPortalModel(
    val artwork: Entity,
    private val widthScale: Float = 1f,
    private val heightScale: Float = 1f,
    val onFocus: (suspend () -> Unit)? = null,
    private val update: (LobbyPortalSlot) -> Unit,
) {
    fun place(slot: LobbyPortalSlot) {
        artwork.components[TransformComponent::class.java]?.apply {
            setPosition(slot.position)
            setScaleVector(Vector3(slot.width * widthScale, slot.height * heightScale, 1f))
        }
        update(slot)
    }
}

@Composable
internal fun FloatingStoryLobby(
    cards: List<StoryCard>,
    selectedId: String?,
    busy: Boolean,
    error: String,
    onSelect: (String) -> Unit,
    onStart: (String) -> Unit,
    onRefresh: () -> Unit,
) {
    val localById = remember { featuredLobbyStories.associateBy { it.id } }
    val context = LocalContext.current
    val select by rememberUpdatedState(onSelect)
    val canSelect by rememberUpdatedState(!busy)
    val visibleCards = remember(cards) {
        (featuredLobbyStories.mapNotNull { story -> cards.firstOrNull { it.id == story.id } } + cards)
            .distinctBy { it.id }.take(3)
    }
    val selected = visibleCards.firstOrNull { it.id == selectedId }
        ?: visibleCards.firstOrNull { it.id == EMPEROR_STORY }
        ?: visibleCards.firstOrNull()
    val selectedIndex = visibleCards.indexOf(selected)
    FrontStarfield(creation = false)
    LobbyWorld()

    val portalIds = visibleCards.map { it.id }
    val slots = portalIds.mapIndexed { index, id ->
        val focused = index == selectedIndex
        val position = when {
            focused -> Vector3(0f, 1.87f, -2.10f)
            visibleCards.size == 3 && index == (selectedIndex + 2) % 3 -> Vector3(-1.12f, 1.82f, -2.42f)
            else -> Vector3(1.12f, 1.82f, -2.42f)
        }
        id to LobbyPortalSlot(position, if (focused) 1f else 0f)
    }.toMap()

    key(portalIds) {
        var models by remember { mutableStateOf<Map<String, LobbyPortalModel>>(emptyMap()) }
        var labels by remember { mutableStateOf<Map<String, Entity>>(emptyMap()) }
        val drawnSlots = remember { mutableMapOf<String, LobbyPortalSlot>() }
        LaunchedEffect(models, selected?.id) {
            val entrance = models[selected?.id] ?: return@LaunchedEffect
            if (android.animation.ValueAnimator.areAnimatorsEnabled()) entrance.onFocus?.invoke()
        }
        LaunchedEffect(models, labels, slots) {
            val start = drawnSlots.toMap()
            fun draw(progress: Float) {
                slots.forEach { (id, target) ->
                    val slot = if (progress == 1f) target else start[id]?.approach(target, progress) ?: target
                    models[id]?.place(slot)
                    labels[id]?.moveTo(if (id in models) slot.labelPosition else slot.position)
                    drawnSlots[id] = slot
                }
            }
            if (start.isEmpty() || start == slots || !android.animation.ValueAnimator.areAnimatorsEnabled()) draw(1f)
            else {
                animate(0f, 1f, animationSpec = tween(durationMillis = 440, easing = FastOutSlowInEasing)) { t, _ -> draw(t) }
            }
        }
        SpatialView(
            modifier = Modifier.fillMaxSize().pointerInput(context) {
                detectSpatialTapGesture(context, targetedToEntity = TargetEntity.any { entity ->
                    canSelect && models.values.any { it.artwork.id == entity.id }
                }) { tap ->
                    models.entries.firstOrNull { it.value.artwork.id == tap.targetEntity?.id }
                        ?.takeIf { canSelect }?.let { select(it.key) }
                }
            },
            initial = { content, attachments ->
                fun attach(id: String, position: Vector3, scale: Float) {
                    attachments.entity(id)?.let {
                        it.moveTo(position)
                        it.components[TransformComponent::class.java]?.setScaleVector(Vector3(scale, scale, 1f))
                        content.addEntity(it)
                    }
                }
                attach(LOBBY_CONTROLS_ID, Vector3(0f, 1.08f, -2.01f), 1.60f)
                val mesh = if (portalIds.any { it in localById }) lobbyPortalMesh() else null
                val quad = if (mesh != null) lobbyQuad() else null
                val halo = if (mesh != null) TextureResource.load("lobby_halo.png", LoadType.FROM_ASSETS) else null
                val createdModels = if (mesh == null) emptyMap() else portalIds.mapNotNull { id ->
                    val art = localById[id] ?: return@mapNotNull null
                    val portal = art.createEntrance?.invoke(checkNotNull(quad))
                        ?: createLobbyPortal(mesh, checkNotNull(quad), checkNotNull(halo), art.coverAsset)
                    portal?.let { model ->
                        model.place(slots.getValue(id))
                        content.addEntity(model.artwork)
                        id to model
                    }
                }.toMap()
                models = createdModels
                labels = slots.mapNotNull { (id, slot) ->
                    attachments.entity("lobby-portal-$id")?.let {
                        it.moveTo(if (id in createdModels) slot.labelPosition else slot.position)
                        content.addEntity(it)
                        id to it
                    }
                }.toMap()
            },
            attachments = {
                visibleCards.forEach { card ->
                    val artwork = localById[card.id]
                    val focused = card.id == selected?.id
                    AttachmentPanel("lobby-portal-${card.id}") {
                        if (card.id in models) {
                            if (focused) Spacer(Modifier.size(1.dp))
                            else LobbyPortalLabel(artwork?.title ?: card.title, !busy) { onSelect(card.id) }
                        } else {
                            StoryPortalFallback(card, artwork?.title ?: card.title, focused, !busy) {
                                onSelect(card.id)
                            }
                        }
                    }
                }
                AttachmentPanel(LOBBY_CONTROLS_ID) {
                    LobbyStoryControls(selected, localById[selected?.id], busy, error, onStart, onRefresh)
                }
            },
        )
    }
}

@Composable
private fun LobbyStoryControls(
    selected: StoryCard?,
    artwork: LobbyStory?,
    busy: Boolean,
    error: String,
    onStart: (String) -> Unit,
    onRefresh: () -> Unit,
) {
        Row(
            Modifier.width(1400.dp).heightIn(min = 240.dp)
                .padding(horizontal = 48.dp, vertical = 28.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (selected != null) {
                    val format = "180° 互动故事"
                    Text(format, color = Color(0xFFE1D8F5), style = TextStyle(shadow = labelShadow), fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
                }
                Text(artwork?.title ?: selected?.title ?: if (busy) "正在加载作品" else "作品库",
                    color = portalLabel, style = TextStyle(shadow = labelShadow), fontSize = 61.sp, fontWeight = FontWeight.Bold, lineHeight = 68.sp,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() })
                val summary = error.takeIf { it.isNotBlank() } ?: artwork?.description
                    ?: selected?.description?.lineSequence()?.firstOrNull()
                    ?: if (!busy) "去创作模式发布第一部 180° 作品" else ""
                if (summary.isNotBlank()) {
                    Text(summary, color = Color(0xFFF0EAF9), style = TextStyle(shadow = labelShadow), fontSize = 31.sp, lineHeight = 39.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            if (selected != null) {
                LobbyAction(if (busy) "正在打开…" else "开始游玩", enabled = !busy, fill = lobbyPrimary, ink = lobbyOnPrimary) {
                    onStart(selected.id)
                }
            } else if (!busy) {
                LobbyAction("刷新作品库", fill = lobbyPrimary, ink = lobbyOnPrimary, onClick = onRefresh)
            }
        }
}

private fun Modifier.lobbyGlass(radius: Int, top: Color, bottom: Color): Modifier {
    val shape = RoundedCornerShape(radius.dp)
    return clip(shape).backgroundMaterial(style = Material.Thin)
        .background(Brush.verticalGradient(listOf(top, bottom)))
        .border(2.dp, Color(0x536E6492), shape)
}

@Composable
private fun LobbyPortalLabel(title: String, enabled: Boolean, onClick: () -> Unit) {
    Text(title, Modifier
        .spatialHoverEffect().clickable(enabled = enabled, role = Role.Button, onClickLabel = "选择作品", onClick = onClick)
        .padding(horizontal = 5.dp, vertical = 4.dp), color = portalLabel, style = TextStyle(shadow = labelShadow),
        fontSize = 61.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun StoryPortalFallback(
    card: StoryCard,
    title: String,
    focused: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val width = if (focused) 745.dp else 510.dp
    val height = if (focused) 690.dp else 508.dp
    val shape = RoundedCornerShape(14.dp)
    Box(Modifier.size(width, height).clip(shape).background(Color(0xFF27233F))
        .border(if (focused) 5.dp else 2.dp, if (focused) lobbyPrimary else Color(0xFF98A8CE), shape)
        .semantics { contentDescription = title; selected = focused }
        .spatialHoverEffect().clickable(enabled = enabled, role = Role.Button, onClickLabel = "选择作品", onClick = onClick),
        contentAlignment = Alignment.BottomCenter) {
        StoryArtwork(card.cover, Modifier.matchParentSize())
        if (!focused) Text(title, Modifier.fillMaxWidth().background(Color(0xD327233F))
            .padding(horizontal = 16.dp, vertical = 12.dp), color = portalLabel, maxLines = 1,
            overflow = TextOverflow.Ellipsis, fontSize = 29.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun LobbyAction(
    label: String,
    enabled: Boolean = true,
    fill: Color = Color.Transparent,
    ink: Color = portalLabel,
    selected: Boolean = false,
    onClick: () -> Unit,
) {
    Box(Modifier.clip(RoundedCornerShape(50)).background(fill)
        .spatialHoverEffect().clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .then(if (selected) Modifier.semantics { this.selected = true } else Modifier)
        .heightIn(min = 86.dp).padding(horizontal = 37.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center) {
        Text(label, color = ink.copy(alpha = if (enabled) 1f else .55f),
            fontSize = 34.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

private fun Entity.moveTo(position: Vector3) {
    components[TransformComponent::class.java]?.setPosition(position)
}

private fun createLobbyPortal(mesh: MeshResource, quad: MeshResource, halo: TextureResource, asset: String): LobbyPortalModel? = runCatching {
    val cover = UnlitMaterial.create(BlendingMode.OPAQUE).apply {
        setCullingMode(MaterialCullingMode.NONE)
        setApplyToneMapping(false)
        setBaseColorTexture(TextureResource.load(asset, LoadType.FROM_ASSETS))
    }
    val rim = UnlitMaterial.create(BlendingMode.OPAQUE).apply { setCullingMode(MaterialCullingMode.NONE) }
    val outline = Entity().apply {
        components.set(ModelComponent(mesh, rim))
        components[TransformComponent::class.java]?.apply {
            setPosition(Vector3(0f, 0f, -.004f))
            setScaleVector(Vector3(1.010f, 1.010f, 1f))
        }
    }
    val glow = lobbyTextureMaterial(halo, BlendingMode.TRANSPARENT)
    val aura = Entity().apply {
        components.set(ModelComponent(quad, glow))
        components[TransformComponent::class.java]?.apply {
            setPosition(Vector3(0f, 0f, -.012f))
            setScaleVector(Vector3(1.33f, 1.33f, 1f))
        }
    }
    val artwork = Entity().apply {
        components.set(ModelComponent(mesh, cover))
        enablePortalSelection()
        addChild(outline)
        addChild(aura)
    }
    var hoverEnabled = false
    LobbyPortalModel(artwork) { slot ->
        val f = slot.focus
        val brightness = .76f + .24f * f
        cover.setBaseColor(Color4(brightness, brightness, brightness, 1f))
        rim.setBaseColor(Color4(.59f + .41f*f, .63f + .23f*f, .85f + .15f*f, 1f))
        glow.setOpacity(.10f + .33f * f)
        val shouldHover = f < .5f
        if (hoverEnabled != shouldHover) {
            if (shouldHover) artwork.components.set(HoverEffectComponent())
            else artwork.components.remove(HoverEffectComponent::class.java)
            hoverEnabled = shouldHover
        }
    }
}.onFailure { android.util.Log.w("XRZAOLobby", "Unable to load portal $asset", it) }.getOrNull()

internal fun Entity.enablePortalSelection() {
    components.set(CollisionComponent(listOf(ShapeResource.createBox(Vector3(.93f, .93f, .03f))),
        PhysicsMaterialResource()))
    components.set(InteractableComponent())
}

private fun createPalacePortal(quad: MeshResource): LobbyPortalModel? = runCatching {
    fun texture(asset: String) = lobbyTextureMaterial(TextureResource.load(asset, LoadType.FROM_ASSETS),
        BlendingMode.TRANSPARENT)
    val interior = texture("palace_interior.png")
    val gateway = texture("palace_gate.png")
    val banquet = texture("palace_banquet.png")
    val room = Entity().apply {
        components.set(ModelComponent(quad, interior))
        enablePortalSelection()
    }
    fun layer(material: UnlitMaterial) = Entity().also {
        it.components.set(ModelComponent(quad, material))
        room.addChild(it)
    }
    val door = layer(gateway)
    val table = layer(banquet)
    val lanternMaterial = texture("palace_lantern.png")
    // Anchors use the same 472 × 467 crop as the gate artwork.
    fun hangLantern(anchorX: Float): TransformComponent {
        val hinge = Entity()
        door.addChild(hinge)
        val pivot = checkNotNull(hinge.components[TransformComponent::class.java])
        pivot.setPosition(Vector3(anchorX / 472f - .5f, .5f - 29f / 467f, .002f))
        val lamp = Entity().apply {
            components.set(ModelComponent(quad, lanternMaterial))
            components[TransformComponent::class.java]?.apply {
                setScaleVector(Vector3(34f / 472f, 84f / 467f, 1f))
                setPosition(Vector3(0f, -42f / 467f, 0f))
            }
        }
        hinge.addChild(lamp)
        return pivot
    }
    val left = hangLantern(30f)
    val right = hangLantern(442f)
    suspend fun sway() {
        try {
            // Let the entrance arrive before the small swing draws attention.
            delay(360)
            val cycle = infiniteRepeatable<Float>(animation = tween(4000, easing = LinearEasing))
            animate(0f, 1f, animationSpec = cycle) { t, _ ->
                val angle = 5f * sin(2.0 * PI * t).toFloat()
                left.setEulerAngles(EulerAngles(0f, 0f, angle))
                right.setEulerAngles(EulerAngles(0f, 0f, angle * .82f))
            }
        } finally {
            left.setEulerAngles(EulerAngles(0f, 0f, 0f))
            right.setEulerAngles(EulerAngles(0f, 0f, 0f))
        }
    }
    val widthScale = 1.23f
    val heightScale = 1.11f
    LobbyPortalModel(room, widthScale, heightScale, onFocus = ::sway) { slot ->
        // Register the cutouts from the default viewing position, including during a slot swap.
        // Their physical separation gives binocular and head-motion parallax.
        fun align(entity: Entity, depth: Float) {
            val ratio = depth / -slot.position.z
            entity.components[TransformComponent::class.java]?.apply {
                setPosition(Vector3(-slot.position.x * ratio / (slot.width * widthScale),
                    (1.6f - slot.position.y) * ratio / (slot.height * heightScale), depth))
                setScaleVector(Vector3(1f - ratio, 1f - ratio, 1f))
            }
        }
        align(door, .045f)
        align(table, .095f)
        val light = .80f + .20f * slot.focus
        interior.setBaseColor(Color4(light, light, light, 1f))
        gateway.setBaseColor(Color4(light, light, light, 1f))
        lanternMaterial.setBaseColor(Color4(light, light, light, 1f))
        banquet.setBaseColor(Color4(light, light, light, 1f))
    }
}.onFailure { android.util.Log.w("XRZAOLobby", "Unable to load the banquet miniature", it) }.getOrNull()

private fun lobbyPortalMesh(): MeshResource {
    val segments = 64
    val vertices = ArrayList<Vector3>(segments + 1).apply { add(Vector3(0f, 0f, 0f)) }
    val uv = ArrayList<Vector2>(segments + 1).apply { add(Vector2(.5f, .5f)) }
    val indices = ArrayList<Int>(segments * 3)
    for (i in 0 until segments) {
        val angle = i * 2.0 * PI / segments
        val cx = cos(angle)
        val sy = sin(angle)
        val x = (sign(cx) * abs(cx).pow(.85) * .5).toFloat()
        val y = (sign(sy) * abs(sy).pow(.85) * .5).toFloat()
        vertices.add(Vector3(x, y, 0f))
        uv.add(Vector2(x + .5f, y + .5f))
        indices.addAll(listOf(0, i + 1, (i + 1) % segments + 1))
    }
    return MeshResource.createSphere(.01f).also {
        check(it.replaceWithMeshModel(MeshModel(vertices, indices, uv0 = uv)))
    }
}

internal fun lobbyTextureMaterial(texture: TextureResource, blend: BlendingMode): UnlitMaterial =
    UnlitMaterial.create(blend).apply {
        setCullingMode(MaterialCullingMode.NONE)
        setDepthWrite(blend == BlendingMode.OPAQUE)
        setApplyToneMapping(false)
        setBaseColor(Color4(1f, 1f, 1f, 1f))
        setBaseColorTexture(texture)
    }

private fun lobbyQuad(): MeshResource {
    val vertices = listOf(Vector3(-.5f,-.5f,0f),Vector3(.5f,-.5f,0f),Vector3(.5f,.5f,0f),Vector3(-.5f,.5f,0f))
    val uv = listOf(Vector2(0f,0f),Vector2(1f,0f),Vector2(1f,1f),Vector2(0f,1f))
    return MeshResource.createSphere(.01f).also {
        check(it.replaceWithMeshModel(MeshModel(vertices, listOf(0,1,2,0,2,3), uv0 = uv)))
    }
}

@Composable
private fun LobbyWorld() {
    var fireflies by remember { mutableStateOf<Entity?>(null) }
    SpatialView(initial = { content, _ ->
        val quad = lobbyQuad()
        fun picture(asset: String, size: Vector3, position: Vector3): Entity {
            val material = lobbyTextureMaterial(TextureResource.load(asset, LoadType.FROM_ASSETS), BlendingMode.TRANSPARENT)
            return Entity().apply {
                components.set(ModelComponent(quad, material))
                components[TransformComponent::class.java]?.apply { setScaleVector(size); setPosition(position) }
                content.addEntity(this)
            }
        }
        picture("lobby_heading.png", Vector3(.48f,.116f,1f), Vector3(0f,2.68f,-2.32f))
        picture("lobby_wordmark.png", Vector3(.96f,.16f,1f), Vector3(-1.52f,2.83f,-2.37f))
        fireflies = picture("lobby_fireflies.png", Vector3(4.8f,1.66f,1f), Vector3(0f,1.34f,-3.40f))
    })
    LaunchedEffect(fireflies) {
        val lights = fireflies ?: return@LaunchedEffect
        if (!android.animation.ValueAnimator.areAnimatorsEnabled()) return@LaunchedEffect
        val start = android.os.SystemClock.elapsedRealtime()
        while (isActive) {
            val t = (android.os.SystemClock.elapsedRealtime() - start) / 1000.0
            lights.moveTo(Vector3((.036*sin(t*.22)).toFloat(), 1.34f + (.022*sin(t*.31)).toFloat(), -3.40f))
            delay(65)
        }
    }
}

/** A single forward-facing plane leaves the sides, ceiling and rear open to passthrough. */
@Composable
internal fun FrontStarfield(creation: Boolean) {
    key(creation) {
        SpatialView(initial = { content, _ ->
            val asset = if (creation) "workshop_front.png" else "lobby_twilight.png"
            val material = lobbyTextureMaterial(TextureResource.load(asset, LoadType.FROM_ASSETS), BlendingMode.TRANSPARENT)
            val backdrop = Entity().apply {
                components.set(ModelComponent(lobbyQuad(), material))
                components[TransformComponent::class.java]?.apply {
                    setScaleVector(Vector3(13.2f, 7.15f, 1f))
                    setPosition(Vector3(0f, 1.75f, -5.2f))
                }
            }
            content.addEntity(backdrop)
        })
    }
}

@Composable
internal fun ModeNavigation(creation: Boolean, enabled: Boolean, onSwitch: () -> Unit) {
    SpatialView(initial = { content, attachments ->
        attachments.entity(LOBBY_MODES_ID)?.let { bar ->
            bar.moveTo(Vector3(0f, .70f, -2.04f))
            bar.components[TransformComponent::class.java]?.setScaleVector(Vector3(1.65f, 1.65f, 1f))
            content.addEntity(bar)
        }
    }, attachments = {
        AttachmentPanel(LOBBY_MODES_ID) {
            val surface = if (creation) Modifier.workbenchGlass(80.dp)
                else Modifier.lobbyGlass(80, Color(0xF2DFD4EF), Color(0xE8C6B7DC))
            Row(surface.padding(9.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("娱乐游玩", "创作模式").forEachIndexed { index, label ->
                    val active = (index == 1) == creation
                    LobbyAction(label, selected = active, enabled = active || enabled,
                        fill = if (active && creation) WorkbenchColors.Selected else if (active) Color(0xFF282434) else Color.Transparent,
                        ink = if (creation) WorkbenchColors.Ink else if (active) Color.White else lobbyOnPrimary,
                        onClick = { if (!active && enabled) onSwitch() })
                }
            }
        }
    })
}
