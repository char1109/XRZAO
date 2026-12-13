package com.chaer.rumeng.content

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chaer.rumeng.domain.CardPosition
import com.chaer.rumeng.domain.SpaceCard
import com.chaer.rumeng.ui.library.components.StoryArtwork
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.foundation.hover.spatialHoverEffect
import com.pico.spatial.ui.platform.LengthUnit
import com.pico.spatial.ui.platform.LocalPhysicalLengthConverter

// App-owned graph card: the existing attachment, selection and drag contract is preserved.
@Composable
internal fun StoryNodeCard(card:SpaceCard,at:CardPosition,selected:Boolean,state:String,detail:String,
    canLink:Boolean,source:Boolean,canPlay:Boolean,onSelect:()->Unit,onPlay:()->Unit,
    onLink:(()->Unit)?,onMove:((Float,Float)->Unit)?,hasCandidateVideo:Boolean) {
    var entity by remember { mutableStateOf<Entity?>(null) }
    val position by rememberUpdatedState(at)
    val move by rememberUpdatedState(onMove)
    val metre=LocalPhysicalLengthConverter.current.dpToLength(1.dp,LengthUnit.Meters)
    val id="pod-"+card.id
    val tint=if(source||canLink)WorkbenchColors.Violet else WorkbenchColors.Accent
    SpatialView(initial={scene,attachments->
        attachments.entity(id)?.let { panel->
            entity=panel
            panel.components[TransformComponent::class.java]?.setPosition(Vector3(position.x,position.y,position.z))
            scene.addEntity(panel)
        }
    },attachments={
        AttachmentPanel(id) {
            val shape=RoundedCornerShape(18.dp)
            val drag=if(onMove==null)Modifier else Modifier.pointerInput(card.id,metre) {
                detectDragGestures { event,delta->
                    event.consume()
                    move?.invoke(delta.x.toDp().value*metre,-delta.y.toDp().value*metre)
                }
            }
            Column(Modifier.size(400.dp,235.dp).clip(shape)
                .background(if(selected||source||canLink)WorkbenchColors.CanvasSelected else WorkbenchColors.CanvasCaption)
                .spatialHoverEffect { scale(if(it.isActive)1.025f else 1f) }
                .semantics { contentDescription=card.title;stateDescription=state;this.selected=selected }
                .clickable(role=Role.Button,onClick=onSelect)) {
                Row(Modifier.fillMaxWidth().height(51.dp).then(drag).padding(horizontal=16.dp),
                    verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    Text(card.title,Modifier.weight(1f),color=WorkbenchColors.Ink,fontSize=31.sp,
                        fontWeight=FontWeight.SemiBold,maxLines=1,overflow=TextOverflow.Ellipsis)
                    Text(when {source->"起点";canLink->"连接";selected->"已选";else->"剧情"},color=tint,fontSize=18.sp)
                }
                Box(Modifier.fillMaxWidth().height(112.dp).padding(horizontal=12.dp)
                    .clip(RoundedCornerShape(10.dp)).background(WorkbenchColors.Raised),contentAlignment=Alignment.Center) {
                    when {
                        !card.image.isNullOrBlank()->StoryArtwork(card.image,Modifier.fillMaxSize())
                        !card.video.isNullOrBlank()->SceneFrame(card.video,Modifier.fillMaxSize(),WorkbenchColors.Muted)
                        else->Column(horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(6.dp)) {
                            Text("场景预览",color=WorkbenchColors.Ink,fontSize=20.sp)
                            Text("生成视频后显示画面",color=WorkbenchColors.Muted,fontSize=19.sp)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().weight(1f).padding(horizontal=14.dp),
                    verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(when {
                            !card.video.isNullOrBlank() -> "视频已就绪"
                            hasCandidateVideo -> "候选视频已生成"
                            else -> "待生成"
                        },color=tint,fontSize=18.sp)
                        Text(detail,color=WorkbenchColors.Muted,fontSize=19.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                    }
                    if(canPlay)WorkbenchButton("预览",onPlay)
                    if(onLink!=null)WorkbenchButton("连出",onLink)
                }
            }
        }
    })
    LaunchedEffect(entity,at) {
        entity?.components?.get(TransformComponent::class.java)?.setPosition(Vector3(at.x,at.y,at.z))
    }
}
