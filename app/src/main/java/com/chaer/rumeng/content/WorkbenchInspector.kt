package com.chaer.rumeng.content

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chaer.rumeng.domain.*
import com.chaer.rumeng.ui.XrButtonTone
import com.chaer.rumeng.ui.library.components.StoryArtwork
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.foundation.hover.spatialHoverEffect

internal enum class InspectorPage { Video, Properties, Interaction, Project }

@Composable
internal fun InspectorHeader(project: SpaceProject, card: SpaceCard?, page: InspectorPage, onTab: (InspectorPage) -> Unit) {
    val projectTab = page == InspectorPage.Project
    val subtitle = when {
        projectTab -> "工作台"
        card == null -> "空间编排"
        card.kind == CardKind.PROP -> "剧情道具"
        card.kind == CardKind.SCENE -> if (project.entry == card.id) "开场场景" else "视频场景"
        else -> "参考素材"
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment=Alignment.CenterVertically) {
        if (!projectTab && card != null) {
            val thumbnail = Modifier.size(70.dp).clip(RoundedCornerShape(14.dp)).background(WorkbenchColors.Panel)
            when {
                card.kind == CardKind.PROP -> WorkbenchPropArtwork(WorkbenchPropAsset.fromId(card.propAssetId), thumbnail)
                card.image != null -> StoryArtwork(card.image, thumbnail)
                card.video != null -> SceneFrame(card.video, thumbnail, WorkbenchColors.Muted)
            }
        }
        Column(Modifier.weight(1f)) {
            Text(subtitle, color=WorkbenchColors.Accent, fontSize=15.sp)
            Text(if (projectTab) project.title else card?.title?.ifBlank { "未命名节点" } ?: if (page == InspectorPage.Video) "选择剧情节点" else "节点属性",
                modifier=Modifier.semantics { heading() }, color=WorkbenchColors.Ink, fontSize=25.sp,
                fontWeight=FontWeight.SemiBold, maxLines=1, overflow=TextOverflow.Ellipsis)
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        InspectorPage.entries.forEach { tab ->
            val active = page == tab
            val enabled = tab != InspectorPage.Interaction || card?.kind in setOf(CardKind.SCENE, CardKind.PROP)
            val label = when (tab) {
                InspectorPage.Video -> "视频"
                InspectorPage.Properties -> "属性"
                InspectorPage.Interaction -> if (card?.kind == CardKind.PROP) "触发" else "分支"
                InspectorPage.Project -> "工作台"
            }
            Column(Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).semantics { selected = active }
                .spatialHoverEffect().clickable(enabled=enabled,role=Role.Tab) { onTab(tab) },
                horizontalAlignment=Alignment.CenterHorizontally) {
                Text(label, Modifier.padding(vertical=12.dp), color=when {
                    active -> WorkbenchColors.Accent
                    enabled -> WorkbenchColors.Muted
                    else -> WorkbenchColors.Muted.copy(alpha=.46f)
                }, fontSize=18.sp, fontWeight=if(active) FontWeight.SemiBold else FontWeight.Normal)
                Spacer(Modifier.fillMaxWidth().height(2.dp).background(if(active) WorkbenchColors.Accent else WorkbenchColors.Line))
            }
        }
    }
}

@Composable
internal fun PropTriggers(project: SpaceProject, prop: SpaceCard, onConnect: (StoryEdge) -> Unit) {
    val scenes = project.cards.filter { it.kind == CardKind.SCENE }
    WorkbenchHeading("出现在哪个场景")
    if (scenes.isEmpty()) Text("先添加一个场景。", color=WorkbenchColors.Muted)
    scenes.forEach { scene ->
        val active = prop.attachedTo == scene.id
        WorkbenchButton(scene.title, { onConnect(StoryEdge(scene.id, prop.id, "出现")) }, Modifier.fillMaxWidth(),
            enabled = !active && scene.id != prop.sourceCard && project.cards.none {
                it.kind == CardKind.PROP && it.id != prop.id && it.attachedTo == scene.id
            }, selected=active)
    }
    WorkbenchHeading("拿起后前往")
    scenes.filter { it.id != prop.attachedTo }.forEach { scene ->
        val active = prop.sourceCard == scene.id
        WorkbenchButton(scene.title, { onConnect(StoryEdge(prop.id, scene.id, "拿起")) }, Modifier.fillMaxWidth(),
            enabled=prop.attachedTo!=null && !active, selected=active)
    }
}
