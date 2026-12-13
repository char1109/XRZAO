package com.chaer.rumeng.ui.workshop

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chaer.rumeng.content.*
import com.chaer.rumeng.data.GenerationRepository
import com.chaer.rumeng.domain.*
import com.chaer.rumeng.ui.XrButtonTone
import com.chaer.rumeng.ui.library.components.StoryArtwork
import com.pico.spatial.ui.design.Text
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private val sections = listOf("script" to "剧本", "characters" to "角色", "scenes" to "场景",
    "props" to "道具", "storyboard" to "分镜", "models3d" to "3D 展示")

@Composable internal fun AgentWorkbenchPanel(server: String, project: SpaceProject, section: String,
    onSection: (String) -> Unit, selected: String?, onNode: (String) -> Unit,
    onPlan: (SpaceProject) -> Unit, media: WorkbenchMedia, onProp: (WorkbenchPropAsset) -> Unit) {
    val plan = remember(project.creation) { project.plan() }
    val assets = plan.rows("assets")
    val shots = plan.rows("shots")
    val selection = remember(project.id) { mutableStateMapOf<String,String>() }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (group in sections.chunked(3)) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for ((id,label) in group) WorkbenchButton(label, { onSection(id) }, Modifier.weight(1f),selected = id == section)
        }
    }
    key(project.id,section) {
        when (section) {
            "script" -> ScriptDesk(server,project,plan,onPlan,onSection)
            "models3d" -> {
                ModelAgentDetails(plan)
                var presets by remember { mutableStateOf(false) }
                WorkbenchButton(if (presets) "收起预设" else "添加预设交互物体", { presets = !presets })
                if (presets) WorkbenchPropLibrary(onProp)
            }
            "storyboard" -> {
                val nodes = project.cards.filter { it.kind == CardKind.SCENE }
                if (nodes.isEmpty()) AgentHint("先在剧本里整理剧情节点。")
                for (node in nodes) WorkbenchButton(node.title, { onNode(node.id) }, selected = selected == node.id)
                val node = nodes.find { it.id == selected } ?: nodes.firstOrNull()
                val shot = shots.find { it.optString("id") == node?.id }
                if (shot != null && node != null) key(node.id) {
                    WorkbenchHeading(node.title)
                    Text(shot.optString("description"),color=WorkbenchColors.Ink,fontSize=17.sp)
                    AgentHint("此节点引用")
                    for (ref in shot.refIds()) {
                        val asset = assets.find { it.optString("id") == ref } ?: continue
                        val ready = project.referenceReady(asset)
                        WorkbenchButton(asset.optString("name") + if (ready) " · 已有图" else " · 待出图",
                            { selection[asset.getString("kind")] = ref; onSection(asset.getString("kind")) },tone=XrButtonTone.Quiet)
                    }
                    val frame = project.cards.find { it.id == node.sourceCard }
                    frame?.image?.let { StoryArtwork(it,Modifier.fillMaxWidth().height(128.dp)) }
                    val spec = project.mediaSpec("storyboard",node.id)
                    if (spec == null) AgentHint("先完成上面引用的设定图，即可制作分镜首帧。")
                    MediaAction(media,"storyboard:" + node.id,spec,if (frame == null) "生成分镜首帧" else "重新生成首帧")
                    if (frame != null) WorkbenchButton("在右窗制作视频", { onNode(node.id) })
                } else if (node != null) {
                    AgentHint("此节点还没有分镜设定。")
                    WorkbenchButton("整理剧本设定", { onSection("script") })
                }
            }
            else -> {
                val entries = assets.filter { it.optString("kind") == section }
                val label = sections.first { it.first == section }.second
                WorkbenchHeading("${label}设定")
                if (entries.isEmpty()) {
                    AgentHint(if (shots.isEmpty()) "剧本拆解后，这里会列出相关设定和使用它们的节点。" else "这份剧本没有安排$label。")
                    WorkbenchButton("查看剧本", { onSection("script") })
                } else {
                    val asset = entries.find { it.optString("id") == selection[section] } ?: entries.first()
                    if (entries.size > 1) for (item in entries) WorkbenchButton(item.getString("name"),
                        { selection[section] = item.getString("id") },selected=asset == item)
                    key(asset.getString("id")) {
                        val id = asset.getString("id")
                        Column(Modifier.fillMaxWidth().workbenchSurface(raised=true,radius=16.dp).padding(14.dp),
                            verticalArrangement=Arrangement.spacedBy(9.dp)) {
                            WorkbenchHeading(asset.getString("name"))
                            Text(asset.getString("description"),color=WorkbenchColors.Ink,fontSize=17.sp)
                            val used = shots.filter { id in it.refIds() }.mapNotNull { shot ->
                                project.cards.find { it.id == shot.optString("id") }?.title
                            }
                            AgentHint(if (used.isEmpty()) "尚未绑定节点" else "用于 · " + used.joinToString("、"))
                            val existing = project.assetCard(asset)
                            existing?.image?.let { StoryArtwork(it,Modifier.fillMaxWidth().height(140.dp)) }
                            var expanded by remember { mutableStateOf(false) }
                            WorkbenchButton(if (expanded) "收起出图设置" else "查看出图设置", { expanded = !expanded },tone=XrButtonTone.Quiet)
                            if (expanded) {
                                var prompt by remember(asset.optString("prompt")) { mutableStateOf(asset.optString("prompt")) }
                                WorkbenchField(prompt,{ prompt = it },"设定参考图提示词")
                                if (prompt != asset.optString("prompt")) {
                                    WorkbenchButton("保存提示词", {
                                        val next = project.plan()
                                        val edited = next.rows("assets").first { it.getString("id") == id }
                                        if (existing != null && !edited.has("imageSignature"))
                                            project.mediaSpec(section,id)?.let { edited.put("imageSignature",it.signature) }
                                        next.rows("shots").filter { id in it.refIds() && !it.has("frameSignature") }.forEach { shot ->
                                            project.mediaSpec("storyboard",shot.getString("id"))?.let { shot.put("frameSignature",it.signature) }
                                        }
                                        edited.put("prompt",prompt.trim())
                                        onPlan(project.copy(creation=next.toString()))
                                    },enabled=prompt.isNotBlank())
                                } else MediaAction(media,"$section:$id",project.mediaSpec(section,id),
                                    if (existing == null) "确认生成参考图" else "重新生成参考图")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable internal fun AgentHint(text: String) = Text(text,color=WorkbenchColors.Muted,fontSize=17.sp,lineHeight=25.sp)

@Composable private fun ScriptDesk(server: String, project: SpaceProject, plan: JSONObject,
    onPlan: (SpaceProject) -> Unit, onSection: (String) -> Unit) {
    val preferences = LocalContext.current.getSharedPreferences("xrzao-agent-scripts",0)
    val storage = "$server:" + project.id
    val outline = plan.optJSONObject("script")?.optString("outline").orEmpty()
    var draft by remember(storage,outline) { mutableStateOf(preferences.getString(storage,outline.ifBlank { project.idea.ifBlank { project.cards.filter { it.kind == CardKind.SCENE }.joinToString("\n") { it.title } } }).orEmpty()) }
    var editing by remember { mutableStateOf(outline.isBlank()) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val latest by rememberUpdatedState(project)
    val apply by rememberUpdatedState(onPlan)
    WorkbenchHeading(project.title)
    if (!editing) {
        Text(outline,color=WorkbenchColors.Ink,fontSize=17.sp)
        AgentHint(listOf("characters" to "角色","scenes" to "场景","props" to "道具").joinToString("   ") { (role,name) ->
            name + " " + plan.rows("assets").count { it.optString("kind") == role }
        } + "   分镜 " + plan.rows("shots").size)
        WorkbenchButton("查看场景设定", { onSection("scenes") },tone=XrButtonTone.Primary)
        WorkbenchButton("编辑剧本", { editing = true },tone=XrButtonTone.Quiet)
    } else {
        AgentHint("故事梗概")
        WorkbenchField(draft,{ if (!busy) { draft = it; preferences.edit().putString(storage,it).apply() } },"写下人物、地点，以及玩家要做的选择")
        WorkbenchButton(if (busy) "正在拆解剧本…" else "拆解剧本与节点", {
            busy = true; notice = ""
            scope.launch {
                try {
                    val existing = project.cards.filter { it.kind == CardKind.SCENE }
                    val nodes = existing.ifEmpty { (1..3).map { i ->
                        SpaceCard(UUID.randomUUID().toString(),CardKind.SCENE,"节点 $i",nodePosition(i-1))
                    } }
                    val edges = if (existing.isEmpty()) nodes.drop(1).mapIndexed { i,node ->
                        StoryEdge(nodes.first().id,node.id,"选择 " + (i + 1))
                    } else project.edges
                    val rows = JSONArray(nodes.map { node -> JSONObject().put("id",node.id).put("title",node.title)
                        .put("choices",JSONArray(edges.filter { it.source == node.id }.map { JSONObject().put("target",it.target).put("label",it.label) })) })
                    val body = JSONObject().put("id",UUID.randomUUID().toString().replace("-","")).put("prompt",draft)
                        .put("nodes",rows).put("projectTitle",project.title).put("style",plan.optJSONObject("requirements")?.optString("style"))
                    val next = GenerationRepository(server).request("workbenchPlan",body).getJSONObject("plan")
                    val current = latest
                    check(current.creation == project.creation && current.cards.filter { it.kind == CardKind.SCENE } == existing && current.edges == project.edges) {
                        "编排已变化，请按当前节点重新拆解"
                    }
                    next.put("requirements",plan.optJSONObject("requirements"))
                    val titles = next.rows("shots").associate { it.getString("id") to it.optString("title") }
                    val added = if (existing.isEmpty()) nodes.map { it.copy(title=titles[it.id]?.ifBlank { it.title } ?: it.title) } else emptyList()
                    // Keep old media in the project. A newly planned shot needs an explicitly confirmed first frame.
                    next.rows("assets").filter { current.assetCard(it) != null }.forEach { it.put("imageSignature","unconfirmed") }
                    val revisedCards = current.cards.map { if (it.kind == CardKind.SCENE) it.copy(sourceCard=null) else it }
                    apply(current.copy(creation=next.toString(),cards=revisedCards + added,edges=edges,entry=current.entry ?: nodes.first().id))
                    editing = false
                } catch (e: CancellationException) { throw e }
                catch (e: Exception) { notice = e.message.orEmpty() }
                finally { busy = false }
            }
        },enabled=draft.isNotBlank() && !busy,tone=XrButtonTone.Primary)
        if (busy) com.chaer.rumeng.ui.TransferBar(null)
        if (outline.isNotBlank()) WorkbenchButton("返回现有方案", { editing = false },enabled=!busy,tone=XrButtonTone.Quiet)
    }
    if (notice.isNotBlank()) AgentHint(notice)
}

@Composable internal fun MediaAction(media: WorkbenchMedia, slot: String, spec: MediaSpec?, label: String) {
    val busy = media.busy(slot)
    WorkbenchButton(if (busy) "查询生成进度" else label, {
        if (busy) media.retry(slot) else spec?.let(media::submit)
    }, enabled=busy || spec != null,tone=XrButtonTone.Primary)
    media.messages[slot]?.let { AgentHint(it) }
}

@Composable internal fun NodeVideoPanel(project: SpaceProject, node: SpaceCard?, media: WorkbenchMedia,
    onStoryboard: () -> Unit, onPrompt: (String) -> Unit, onPreview: (SpaceCard) -> Unit) {
    if (node?.kind != CardKind.SCENE) {
        AgentHint("选中画布中的剧情节点，即可查看首帧、动作与视频。")
        return
    }
    val plan = remember(project.creation) { project.plan() }
    val shot = plan.rows("shots").find { it.optString("id") == node.id }
    val frame = project.cards.find { it.id == node.sourceCard }
    if (frame?.image != null) StoryArtwork(frame.image,Modifier.fillMaxWidth().height(134.dp))
    if (shot != null) {
        WorkbenchHeading("动作与对白")
        Text(shot.optString("videoIntent"),color=WorkbenchColors.Ink,fontSize=17.sp)
        val spec = project.mediaSpec("video",node.id)
        if (spec == null) AgentHint(if (frame == null) "等待左窗完成此节点的分镜首帧。" else "引用设定已更新，请在左窗更新分镜首帧。")
        else AgentHint("沿用左窗首帧 · 第一人称 180° · " + spec.duration + " 秒")
        var edit by remember(node.id) { mutableStateOf(false) }
        WorkbenchButton(if (edit) "收起提示词" else "查看视频提示词", { edit = !edit },tone=XrButtonTone.Quiet)
        val savedPrompt = shot.optString("videoPrompt180",shot.optString("videoIntent"))
        var prompt by remember(node.id,savedPrompt) { mutableStateOf(savedPrompt) }
        if (edit) {
            WorkbenchField(prompt, { prompt = it },"此节点的动作、对白与空间调度")
            if (prompt != savedPrompt) WorkbenchButton("保存视频提示词", { onPrompt(prompt.trim()) },enabled=prompt.isNotBlank())
        }
        MediaAction(media,"video:" + node.id,spec?.takeIf { !edit || prompt == savedPrompt },if (node.video == null) "生成节点视频" else "重新生成节点视频")
    } else AgentHint("此节点还没有分镜设定。")
    WorkbenchButton("查看左窗分镜",onStoryboard,tone=XrButtonTone.Quiet)
    if (node.video != null) WorkbenchButton("预览本段", { onPreview(node) })
}

@Composable
private fun ModelAgentDetails(pipeline: JSONObject?) {
    Text("模型提示词、空间摆放和交互用途在这里统一查看。", color = WorkbenchColors.Muted, fontSize = 16.sp)
    val rows = pipeline?.optJSONArray("models3d")
    if (rows == null || rows.length() == 0) {
        Text("当前项目尚无3D展示方案。新的一句话创作会由道具Agent准备模型提示词和摆放参数。",
            color = WorkbenchColors.Ink, fontSize = 16.sp)
        return
    }
    for (i in 0 until rows.length()) {
        val row = rows.getJSONObject(i)
        WorkbenchHeading(row.optString("name"))
        Text(row.optString("displayIntent"), color = WorkbenchColors.Ink, fontSize = 16.sp)
        Text("位置：${row.optJSONArray("position")} · ${row.optDouble("sizeMeters")}米 · ${row.optString("interaction")}",
            color = WorkbenchColors.Muted, fontSize = 15.sp)
        Text(row.optString("modelPrompt"), color = WorkbenchColors.Muted, fontSize = 15.sp)
    }
}
