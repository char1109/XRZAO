package com.chaer.rumeng.content

import android.animation.ValueAnimator
import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chaer.rumeng.domain.*
import com.chaer.rumeng.ui.library.components.StoryArtwork
import com.pico.spatial.core.ecs.*
import com.pico.spatial.core.ecs.resource.*
import com.pico.spatial.core.math.*
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.foundation.layout.offset as depthOffset
import com.pico.spatial.ui.foundation.hover.spatialHoverEffect
import com.pico.spatial.ui.platform.LengthUnit
import com.pico.spatial.ui.platform.LocalPhysicalLengthConverter
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.*

internal fun podMesh(vertices: List<Vector3>, indices: List<Int>, uv: List<Vector2>? = null): MeshResource =
    MeshResource.createSphere(.01f).also {
        val mesh = if (uv == null) MeshModel(vertices, indices) else MeshModel(vertices, indices, uv0 = uv)
        check(it.replaceWithMeshModel(mesh))
    }

internal fun luminous(color: Color4, opacity: Float) = UnlitMaterial.create(BlendingMode.ADD).apply {
    setBaseColor(color)
    setOpacity(opacity)
    setDepthWrite(false)
    setCullingMode(MaterialCullingMode.NONE)
}

internal val iceLight = Color4(.32f,.88f,.99f,1f)
internal val orchidLight = Color4(.77f,.53f,1f,1f)

internal fun Entity.meshChild(mesh: MeshResource, material: UnlitMaterial) = Entity().also {
    it.components.set(ModelComponent(mesh, material))
    check(addChild(it))
}

// The stand is an annulus in the XZ plane, with a slight presentation tilt.
internal fun ringMesh(radius: Float, width: Float, fraction: Float = 1f): MeshResource {
    val points = ArrayList<Vector3>()
    val indices = ArrayList<Int>()
    for (i in 0..64) {
        val angle = i / 64.0 * 2 * PI * fraction
        for (r in listOf(radius - width, radius)) {
            points += Vector3(r * cos(angle).toFloat(), 0f, r * sin(angle).toFloat())
        }
        val j = i * 2
        if (i < 64) indices.addAll(listOf(j,j+1,j+2,j+2,j+1,j+3))
    }
    return podMesh(points, indices)
}

// Curved optical surface. The texture samples the forward portion of a mono 180° shot.
internal fun lensMesh(rx: Float, ry: Float, rimOnly: Boolean = false): MeshResource {
    val vertices = ArrayList<Vector3>()
    val coords = ArrayList<Vector2>()
    val indices = ArrayList<Int>()
    val bands = if (rimOnly) 1 else 9
    for (j in 0..bands) {
        val radius = if (rimOnly) .985f + j * .015f else j.toFloat()/bands
        for (i in 0..64) {
            val a = i * PI / 32
            val x = radius * cos(a).toFloat()
            val y = radius * sin(a).toFloat()
            vertices += Vector3(rx*x, ry*y, rx*.15f*(1-radius*radius))
            coords += Vector2(.5f + .38f*x, .5f + .38f*ry/rx*y)
            if (j < bands && i < 64) {
                val k = j * 65 + i
                indices.addAll(listOf(k,k+65,k+1,k+1,k+65,k+66))
            }
        }
    }
    return podMesh(vertices, indices, coords)
}

@Composable
internal fun HoloPod(card: SpaceCard, at: CardPosition, selected: Boolean, state: String, detail: String,
                     canLink: Boolean, source: Boolean, playing: Boolean, canPlay: Boolean, pointed: Boolean,
                     onSelect: () -> Unit, onPlay: () -> Unit, onLink: (() -> Unit)?,
                     onMove: ((Float,Float) -> Unit)?, generated: SceneObject? = null, hasCandidateVideo: Boolean = false) {
    if (card.kind == CardKind.SCENE) {
        StoryNodeCard(card,at,selected,state,detail,canLink,source,canPlay,onSelect,onPlay,onLink,onMove,hasCandidateVideo)
        return
    }
    val context = androidx.compose.ui.platform.LocalContext.current
    val prop = card.kind == CardKind.PROP
    val interactions = remember { MutableInteractionSource() }
    val hovered by interactions.collectIsHoveredAsState()
    var focused by remember { mutableStateOf(false) }
    val active = pointed || hovered || focused
    val converter = LocalPhysicalLengthConverter.current
    val metre = converter.dpToLength(1.dp, LengthUnit.Meters)
    val rx = 180f * metre
    val ry = 77f * metre
    val move by rememberUpdatedState(onMove)
    val id = "pod-" + card.id
    var anchor by remember { mutableStateOf<Entity?>(null) }
    var rotor by remember { mutableStateOf<Entity?>(null) }
    var rim by remember { mutableStateOf<UnlitMaterial?>(null) }
    var failed by remember { mutableStateOf(false) }
    val origin by rememberUpdatedState(at)
    val tint = if (prop) WorkbenchColors.Violet else WorkbenchColors.Accent
    val label = when { source -> "连线起点"; canLink -> "可连接"; prop -> card.interaction; else -> "180°" }

    SpatialView(initial = { scene, attachments ->
        val root = Entity()
        root.components[TransformComponent::class.java]?.setPosition(Vector3(origin.x,origin.y,origin.z))
        scene.addEntity(root)
        anchor = root
        val material = luminous(if(prop) orchidLight else iceLight, .52f)
        rim = material
        val r = if(prop) rx*.65f else rx*.79f
        val pedestal = Entity()
        root.addChild(pedestal)
        pedestal.components[TransformComponent::class.java]?.apply {
            setPosition(Vector3(0f, -ry*1.23f, 0f))
            setEulerAngles(EulerAngles(12f,0f,0f))
        }
        pedestal.meshChild(ringMesh(r,.028f*r),material)
        pedestal.meshChild(ringMesh(r*.88f,.019f*r,.70f), luminous(orchidLight,.38f))
        if(!prop) {
            root.meshChild(lensMesh(rx,ry),luminous(iceLight,.057f))
            root.meshChild(lensMesh(rx,ry,true),material)
        }
        attachments.entity(id)?.let { panel ->
            panel.components[TransformComponent::class.java]?.setPosition(Vector3(0f,0f,rx*.21f))
            root.addChild(panel)
        }
        if(prop) {
            val pivot = Entity()
            root.addChild(pivot)
            val asset = WorkbenchPropAsset.fromId(card.propAssetId)
            val model = if(generated != null) {
                try {
                    Entity.loadSuspend(localModel(context,generated.model)).also { loaded ->
                        pivot.addChild(loaded)
                        val bounds=loaded.getVisualBounds(pivot,true,false)
                        loaded.components[TransformComponent::class.java]?.let { transform ->
                            val center = Vector3((bounds.min.x+bounds.max.x)/2,(bounds.min.y+bounds.max.y)/2,(bounds.min.z+bounds.max.z)/2)
                            val offset=transform.position
                            transform.setPosition(Vector3(offset.x-center.x,offset.y-center.y,offset.z-center.z))
                        }
                    }
                } catch(e:kotlinx.coroutines.CancellationException){ throw e }
                  catch(e:Exception){ android.util.Log.w("XRZAOPod","Cannot load model for node",e);null }
            } else if(asset == WorkbenchPropAsset.EnergyBall)
                pivot.meshChild(MeshResource.createSphere(.048f),luminous(iceLight,.8f))
            else loadWorkbenchProp(asset)?.also { pivot.addChild(it) }
            failed = model == null
            if(model != null) {
                val b = model.getVisualBounds(pivot,true,false)
                val size = maxOf(b.max.x-b.min.x,b.max.y-b.min.y,b.max.z-b.min.z)
                if(size.isFinite() && size>.0001f) {
                    val scale = (if(generated!=null) .48f else minOf(1.55f*rx,1.65f*ry))/size
                    pivot.components[TransformComponent::class.java]?.setScaleVector(Vector3(scale,scale,scale))
                }
                rotor = pivot
            }
        }
    },attachments = {
        AttachmentPanel(id) {
            val drag = if(onMove == null) Modifier else Modifier.pointerInput(card.id,metre) {
                detectDragGestures { event, delta ->
                    event.consume()
                    move?.invoke(delta.x.toDp().value * metre, -delta.y.toDp().value * metre)
                }
            }
            Box(Modifier.size(400.dp,235.dp)
                .spatialHoverEffect { scale(if(it.isActive) 1.012f else 1f) }
                .hoverable(interactions).onFocusChanged { focused = it.hasFocus }
                .semantics { contentDescription=card.title;stateDescription=state;this.selected=selected }
                .clickable(interactionSource=interactions,indication=null,role=Role.Button,onClick=onSelect)
                .then(drag)) {
                if(!prop && !playing) Box(Modifier.align(Alignment.Center).size(355.dp,151.dp).lensFade(),contentAlignment=Alignment.Center) {
                    when {
                        !card.image.isNullOrBlank() -> StoryArtwork(card.image,Modifier.matchParentSize())
                        !card.video.isNullOrBlank() -> SceneFrame(card.video,Modifier.matchParentSize(),WorkbenchColors.Muted)
                        else -> EmptyLens(tint)
                    }
                }
                Column(Modifier.align(Alignment.TopCenter).depthOffset(z=12.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                    Text(card.title, color=WorkbenchColors.Ink, fontSize=31.sp,lineHeight=37.sp,fontWeight=FontWeight.Bold,
                        maxLines=1,overflow=TextOverflow.Ellipsis,style=TextStyle(shadow=Shadow(tint.copy(alpha=.85f),blurRadius=6f)))
                }
                if(active || failed) Row(Modifier.align(Alignment.BottomCenter).depthOffset(z=18.dp).workbenchGlass(15.dp)
                    .padding(horizontal=12.dp,vertical=4.dp),verticalAlignment=Alignment.CenterVertically,
                    horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f,false)) {
                        Text(label,color=tint,fontSize=13.sp,lineHeight=17.sp,fontWeight=FontWeight.Bold)
                        Text(if(failed) "道具未能加载" else detail,color=WorkbenchColors.Ink,fontSize=15.sp,lineHeight=20.sp,
                            maxLines=2,overflow=TextOverflow.Ellipsis)
                    }
                    if(canPlay) WorkbenchButton(if(playing) "停止" else "播放",onPlay)
                    if(onLink!=null) WorkbenchButton("连出",onLink)
                }
            }
        }
    })
    LaunchedEffect(anchor,at) {
        anchor?.components?.get(TransformComponent::class.java)?.setPosition(Vector3(at.x,at.y,at.z))
    }
    LaunchedEffect(rim,selected,active,canLink,source) {
        rim?.setOpacity(if(active||selected||canLink||source) .95f else .58f)
    }
    LaunchedEffect(rotor) {
        val transform = rotor?.components?.get(TransformComponent::class.java) ?: return@LaunchedEffect
        if(!ValueAnimator.areAnimatorsEnabled()) return@LaunchedEffect
        while(isActive) {
            val t = (SystemClock.uptimeMillis()%36000L)/36000f
            transform.setEulerAngles(EulerAngles(0f,360f*t,0f))
            transform.setPosition(Vector3(0f,ry*.06f*sin(t*PI*10).toFloat(),0f))
            delay(40)
        }
    }
}

private fun Modifier.lensFade() = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithCache {
        val mask = Brush.radialGradient(.0f to Color.White,.83f to Color.White,1f to Color.Transparent,
            center=Offset.Zero,radius=1f)
        onDrawWithContent {
            drawContent()
            val cx=size.width/2
            val cy=size.height/2
            withTransform({ translate(cx,cy);scale(cx,cy,Offset.Zero) }) {
                drawRect(mask,topLeft=Offset(-1f,-1f),size=androidx.compose.ui.geometry.Size(2f,2f),blendMode=BlendMode.DstIn)
            }
        }
    }

@Composable private fun EmptyLens(tint: Color) {
    Canvas(Modifier.fillMaxSize()) {
        val w=size.width
        val h=size.height
        drawRect(Brush.verticalGradient(listOf(tint.copy(alpha=.13f),tint.copy(alpha=.025f))))
        for(i in 0..3) drawOval(tint.copy(alpha=.30f),Offset(w*.5f-w*(.14f+.10f*abs(i)),h*.10f),
            androidx.compose.ui.geometry.Size(w*(.28f+.20f*abs(i)),h*.80f),style=Stroke(1.dp.toPx()))
        drawOval(tint.copy(alpha=.48f),Offset(.08f*w,.41f*h),androidx.compose.ui.geometry.Size(.84f*w,.18f*h),style=Stroke(1.dp.toPx()))
    }
}
