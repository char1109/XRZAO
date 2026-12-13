package com.chaer.rumeng.ui.workshop

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chaer.rumeng.content.*
import com.chaer.rumeng.domain.CardKind
import com.chaer.rumeng.domain.SpaceCard
import com.chaer.rumeng.domain.SpaceProject
import com.chaer.rumeng.ui.TransferBar
import com.chaer.rumeng.ui.XrButtonTone
import com.chaer.rumeng.ui.library.components.StoryArtwork
import com.pico.spatial.ui.design.Text
import org.json.JSONObject

private val libraries = listOf("characters" to "角色", "scenes" to "场景", "props" to "道具", "storyboard" to "分镜")
private fun library(section: String) = section.takeIf { id -> libraries.any { it.first == id } } ?: "characters"
private fun JSONObject.id() = getString("id")
private fun JSONObject.image() = optString("image").takeIf { !isNull("image") && it.isNotBlank() }
private fun JSONObject.versionFor(base: String) = optJSONObject("variants")?.optString(base)?.takeIf(String::isNotBlank) ?: base

@Composable internal fun AssetLibraryTabs(section: String, onSection: (String) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        for ((id, label) in libraries) WorkbenchButton(label, { onSection(id) }, Modifier.weight(1f),
            tone = XrButtonTone.Quiet, selected = library(section) == id)
    }
}

@Composable internal fun AutomaticAssets(
    project: SpaceProject, section: String, nodeId: String?, onNode: (String) -> Unit, state: AutomaticWorkspace,
) {
    val current = library(section)
    val plan = remember(project.creation) { project.plan() }
    val shots = remember(plan) { plan.rows("shots") }
    val assets = remember(plan) { plan.rows("assets").associateBy { it.id() } }
    val nodes = remember(project.cards) { project.cards.filter { it.kind == CardKind.SCENE }.associateBy { it.id } }
    val variants = remember(assets) { assets.values.filter { !it.isNull("parentId") }.groupBy { it.optString("parentId") } }
    var itemId by remember(project.id, current) { mutableStateOf<String?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (state.busy) {
            com.chaer.rumeng.ui.XrLoading(state.message.ifBlank { "正在处理…" },state.progress?.div(100f))
        } else if (state.problem && state.message.isNotBlank()) {
            LibraryText(state.message,lines=6)
        }
        if (current == "storyboard") {
            val shot = shots.find { it.id() == itemId }
            val node = shot?.let { nodes[it.id()] }
            if (shot != null && node != null) {
                LibraryRow("‹  分镜列表", "") { itemId = null }
                ShotDetails(shot, node, assets, variants, state)
            } else {
                for (row in shots.mapNotNull { nodes[it.id()] }.chunked(2)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        for (card in row) LibraryAssetCard(card.title, card.image,
                            if (card.image == null) "待生成" else "已就绪", Modifier.weight(1f), card.id == nodeId) {
                            itemId = card.id
                            onNode(card.id)
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
            return@Column
        }
        val base = assets[itemId]
        if (base != null) {
            LibraryRow("‹  ${libraries.first { it.first == current }.second}列表", "") { itemId = null }
            AssetDetails(base, variants[base.id()].orEmpty(), shots, nodes, plan, state,project)
        } else {
            val entries = assets.values.filter { it.optString("kind") == current && it.isNull("parentId") }
            if (entries.isEmpty()) LibraryText("暂无此类设定")
            for (row in entries.chunked(2)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (entry in row) {
                        val count = variants[entry.id()].orEmpty().size
                        val status = if (count > 0) "$count 个变体" else if (entry.image() != null) "已就绪" else "待生成"
                        val model = plan.rows("models3d").find { it.optString("assetKey") == entry.id() }
                        LibraryAssetCard(entry.optString("name"), entry.image(), status, Modifier.weight(1f),
                            generateLabel=if(model!=null && model.isNull("model")) "Tripo 生成3D" else null,
                            generateEnabled=!state.busy,
                            onGenerate={
                                model?.optString("sceneId")?.let(onNode)
                                state.generateModel(project,entry.id())
                            }) {
                            itemId = entry.id()
                            model?.optString("sceneId")?.let(onNode)
                        }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable private fun LibraryAssetCard(
    title: String, image: String?, status: String, modifier: Modifier,
    selected: Boolean = false, generateLabel: String? = null, generateEnabled: Boolean = true,
    onGenerate: () -> Unit = {}, onEnter: () -> Unit,
) {
    var expanded by remember(image) { mutableStateOf(false) }
    Column(modifier.workbenchSurface(raised = selected, radius = 12.dp).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Box(Modifier.fillMaxWidth().height(110.dp).workbenchSurface(raised = true, radius = 8.dp)
            .clickable(enabled = image != null, role = Role.Button) { expanded = true },
            contentAlignment = Alignment.Center) {
            if (image != null) StoryArtwork(image, Modifier.fillMaxSize(),
                contentScale = androidx.compose.ui.layout.ContentScale.Fit)
            else LibraryText("等待生成图片")
        }
        Text(title, color = WorkbenchColors.Ink, fontSize = 17.sp, fontWeight = FontWeight.Medium,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        LibraryText(status, lines = 1)
        WorkbenchButton("进入", onEnter, Modifier.fillMaxWidth(), tone = XrButtonTone.Quiet)
        if(generateLabel!=null)WorkbenchButton(generateLabel,onGenerate,Modifier.fillMaxWidth(),
            enabled=generateEnabled,tone=XrButtonTone.Primary)
    }
    if (expanded && image != null) LibraryImagePreview(image, title) { expanded = false }
}

@Composable private fun AssetDetails(
    base: JSONObject, variants: List<JSONObject>, shots: List<JSONObject>, nodes: Map<String, SpaceCard>,
    plan: JSONObject, state: AutomaticWorkspace, project: SpaceProject,
) {
    val baseId = base.id()
    val canVary = base.optString("kind") in listOf("characters", "scenes")
    var versionId by remember(baseId) { mutableStateOf(baseId) }
    var showReferences by remember(baseId, versionId) { mutableStateOf(false) }
    var adding by remember(baseId) { mutableStateOf(false) }
    val version = variants.firstOrNull { it.id() == versionId } ?: base
    val uses = shots.filter { baseId in it.refIds() && it.versionFor(baseId) == version.id() }.mapNotNull { nodes[it.id()] }
    WorkbenchHeading(base.optString("name"))
    if (canVary) {
        LibraryRow("原体", if (base.image() == null) "待生成" else "已就绪", version.id() == baseId) { versionId = baseId }
        for (entry in variants) LibraryRow(entry.optString("name"), if (entry.image() == null) "待生成" else "已就绪",
            version.id() == entry.id()) { versionId = entry.id() }
    }
    LibraryText(version.optString("description"), lines = 3)
    version.image()?.let { LibraryThumbnail(it, version.optString("name").ifBlank { base.optString("name") }) }
    PlanPrompt("参考图提示词", version.optString("referencePromptPreview")
        .ifBlank { version.optString("agentPrompt").ifBlank { version.optString("prompt") } })
    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        if (version.image() == null) WorkbenchButton(
            if (version.id() != baseId && base.image() == null) "生成原体和变体图" else "生成参考图",
            { state.start("reference", version.id()) }, enabled = !state.busy, tone = XrButtonTone.Primary)
        if (canVary) WorkbenchButton(if (adding) "取消" else "+ 变体", { adding = !adding },
            enabled = !state.busy, tone = XrButtonTone.Quiet)
    }
    if (adding) {
        var name by remember { mutableStateOf("") }
        var change by remember { mutableStateOf("") }
        WorkbenchField(name, { name = it.take(36) }, "变体名称，如夜装")
        WorkbenchField(change, { change = it.take(380) }, "只写需要改变的外观或环境")
        WorkbenchButton("保存变体", {
            state.start("addVariant", baseId, details = JSONObject().put("name", name.trim()).put("change", change.trim()),
                onSaved = { adding = false })
        }, enabled = !state.busy && name.isNotBlank() && change.isNotBlank(), tone = XrButtonTone.Primary)
    }
    LibraryRow("引用 · ${uses.size} 节", if (showReferences) "收起" else "展开") { showReferences = !showReferences }
    if (showReferences) LibraryText(uses.joinToString("、") { it.title }.ifBlank { "暂无分镜引用" }, lines = 6)
    val model = plan.rows("models3d").find { it.optString("assetKey") == baseId }
    if (model != null) {
        PlanPrompt("3D 道具提示词", model.optString("modelPrompt"))
        if (!model.isNull("model")) LibraryText("3D 道具已装配")
        else WorkbenchButton("Tripo 生成3D",
            { state.generateModel(project, baseId) }, enabled = !state.busy,tone=XrButtonTone.Primary)
        ModelGameplay(project,model,state)
    }
}

@Composable private fun ShotDetails(
    shot: JSONObject, node: SpaceCard, assets: Map<String, JSONObject>,
    variants: Map<String, List<JSONObject>>, state: AutomaticWorkspace,
) {
    val refs = shot.refIds()
    var showReferences by remember(node.id) { mutableStateOf(false) }
    var editing by remember(node.id) { mutableStateOf<String?>(null) }
    WorkbenchHeading(node.title)
    node.image?.let { LibraryThumbnail(it, node.title) }
    PlanPrompt("分镜提示词", shot.optString("framePromptPreview").ifBlank { shot.optString("imagePrompt180") })
    LibraryRow("引用 · ${refs.size} 项", if (showReferences) "收起" else "展开") { showReferences = !showReferences }
    if (showReferences) {
        for (id in refs) {
            val base = assets[id] ?: continue
            val options = variants[id].orEmpty()
            val picked = shot.versionFor(id)
            val label = if (picked == id) "原体" else assets[picked]?.optString("name").orEmpty()
            if (options.isEmpty() || node.image != null || node.video != null) LibraryText(base.optString("name") + " · " + label)
            else {
                LibraryRow(base.optString("name"), "$label ›", editing == id) { editing = if (editing == id) null else id }
                if (editing == id) for (entry in listOf(base) + options) {
                    val choice = entry.id()
                    WorkbenchButton(if (choice == id) "原体" else entry.optString("name"), {
                        if (picked != choice) state.start("bindVariant", node.id,
                            details = JSONObject().put("base", id).put("variant", choice), onSaved = { editing = null })
                        else editing = null
                    }, enabled = !state.busy, selected = picked == choice, tone = XrButtonTone.Quiet)
                }
            }
        }
    }
    if (node.image == null) {
        val missing = refs.count { assets[shot.versionFor(it)]?.image() == null }
        if (missing > 0) LibraryText("生成时会补齐 $missing 项参考")
        WorkbenchButton("生成分镜", { state.start("storyboard", node.id) },
            enabled = !state.busy, tone = XrButtonTone.Primary)
    }
}

@Composable private fun ModelGameplay(project: SpaceProject, model: JSONObject, state: AutomaticWorkspace) {
    val key=model.getString("assetKey")
    val scene=model.getString("sceneId")
    val links=project.edges.filter { it.source==scene }
    val action=model.optString("interaction","展示")
    WorkbenchHeading("道具玩法")
    LibraryText("所属分镜 · "+project.cards.firstOrNull{it.id==scene}?.title.orEmpty())
    Row(horizontalArrangement=Arrangement.spacedBy(5.dp)) {
        for(mode in listOf("展示","点击","抓取"))WorkbenchButton(mode,{
            val target=if(mode=="展示") JSONObject.NULL else
                model.optString("targetSceneId").takeIf{value->links.any{it.target==value}} ?: links.first().target
            state.configureModel(project,key,JSONObject().put("interaction",mode).put("targetSceneId",target))
        },Modifier.weight(1f),enabled=!state.busy&&(mode=="展示"||links.isNotEmpty()),
            selected=action==mode,tone=XrButtonTone.Quiet)
    }
    if(action!="展示") {
        LibraryText("片段播放完成后，点击或近距离捏取道具触发所选分支。",lines=3)
        for(edge in links) WorkbenchButton(edge.label+" → "+project.cards.firstOrNull{it.id==edge.target}?.title.orEmpty(),{
            state.configureModel(project,key,JSONObject().put("targetSceneId",edge.target))
        },enabled=!state.busy,selected=model.optString("targetSceneId")==edge.target,tone=XrButtonTone.Quiet)
    }
    WorkbenchHeading("摆放位置")
    val position=model.getJSONArray("position")
    val labels=listOf("左右","高度","前后")
    val limits=listOf(-2.0..2.0,0.65..1.8,-3.0..-0.4)
    for(axis in 0..2) Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
        horizontalArrangement=Arrangement.spacedBy(5.dp)) {
        LibraryText(labels[axis]+" · "+String.format(java.util.Locale.ROOT,"%.2f m",position.getDouble(axis)),Modifier.weight(1f))
        for(step in listOf(-0.1,0.1))WorkbenchButton(if(step<0)"−" else "＋",{
            val next=org.json.JSONArray(position.toString())
            next.put(axis,(position.getDouble(axis)+step).coerceIn(limits[axis].start,limits[axis].endInclusive))
            state.configureModel(project,key,JSONObject().put("position",next))
        },enabled=!state.busy,tone=XrButtonTone.Quiet)
    }
    Row(horizontalArrangement=Arrangement.spacedBy(5.dp)){
        for((anchor,title) in listOf("table" to "桌面","floor" to "地面","floating" to "悬浮"))
            WorkbenchButton(title,{state.configureModel(project,key,JSONObject().put("anchor",anchor))},
                Modifier.weight(1f),enabled=!state.busy,selected=model.optString("anchor")==anchor,tone=XrButtonTone.Quiet)
    }
}

@Composable private fun LibraryRow(label: String, status: String, selected: Boolean = false, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().workbenchSurface(raised = selected, radius = 10.dp)
        .clickable(role = Role.Button, onClick = onClick).heightIn(min = 44.dp).padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), color = WorkbenchColors.Ink, fontSize = 17.sp, fontWeight = FontWeight.Medium,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (status.isNotEmpty()) LibraryText(status, lines = 1)
    }
}

@Composable private fun LibraryText(label: String, modifier: Modifier = Modifier, lines: Int = 2) {
    Text(label, modifier, color = WorkbenchColors.Muted, fontSize = 15.sp, lineHeight = 21.sp,
        maxLines = lines, overflow = TextOverflow.Ellipsis)
}


@Composable private fun LibraryThumbnail(url: String, title: String) {
    var expanded by remember(url) { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().clickable(role=Role.Button){expanded=true}.padding(vertical=4.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
        StoryArtwork(url,Modifier.size(100.dp),contentScale=androidx.compose.ui.layout.ContentScale.Fit)
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(6.dp)) {
            Text(title,color=WorkbenchColors.Ink,maxLines=1,overflow=TextOverflow.Ellipsis)
            Text("点击查看完整大图",color=WorkbenchColors.Muted,fontSize=12.sp)
        }
    }
    if(expanded) LibraryImagePreview(url, title) { expanded = false }
}

@Composable private fun LibraryImagePreview(url: String, title: String, onClose: () -> Unit) {
    NativePanel("XRZAOAssetPreview",onClosed=onClose) {
        Column(Modifier.fillMaxSize().padding(20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Text(title,Modifier.weight(1f),color=WorkbenchColors.Ink,fontSize=22.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                WorkbenchButton("关闭预览",onClose,tone=XrButtonTone.Quiet)
            }
            StoryArtwork(url,Modifier.fillMaxWidth().weight(1f),contentScale=androidx.compose.ui.layout.ContentScale.Fit)
        }
    }
}
