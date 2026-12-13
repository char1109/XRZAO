package com.chaer.rumeng.ui.workshop

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyRow
import com.chaer.rumeng.data.OneLineStoryRepository
import com.chaer.rumeng.domain.CardKind
import com.chaer.rumeng.ui.library.components.StoryArtwork
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chaer.rumeng.content.WorkbenchEntry
import com.chaer.rumeng.data.CreationDraft
import com.chaer.rumeng.data.SpaceProjectStore
import com.chaer.rumeng.data.OfflineContent
import com.chaer.rumeng.data.WorkshopStore
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.ButtonDefaults
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.design.TextField
import com.pico.spatial.ui.design.TextFieldDefaults
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val NightInk = Color(0xFFF2F5FF)
private val NightMuted = Color(0xFFBBC6E2)
private val NightAccent = Color(0xFFEAD9FF)
private val NightSurface = Color(0xD6312945)
private val NightError = Color(0xFFFFC2B6)
private val CommandShape = RoundedCornerShape(22.dp)
private val WorkshopShelf = NightSurface.copy(alpha = .72f)
private const val ShowcaseJob = "370df533970c2356278692f1"
private data class RecentProject(val id: String, val title: String, val nodes: Int, val cover: String?)
private val WorkshopEntryFill = NightAccent.copy(alpha = .13f)

@Composable
internal fun WorkshopPanel(
    server: String,
    onOpenSpaceCards: (WorkbenchEntry) -> Unit,
    savingState: androidx.compose.runtime.MutableState<Boolean>,
) {
    val context = LocalContext.current
    val store = remember {
        WorkshopStore(context.getSharedPreferences("rumeng-workshop", Context.MODE_PRIVATE))
    }
    val projects = remember(server) { SpaceProjectStore.forServer(context, server) }
    val inputPrefs = remember { context.getSharedPreferences("spacechar-input", Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()
    val creation = remember(server, projects, scope) { OneLineCreation(context, server, projects, scope) }
    var recent by remember(server) { mutableStateOf<List<RecentProject>>(emptyList()) }
    var draft by remember {
        mutableStateOf(
            CreationDraft(
                id = inputPrefs.getString("id", null) ?: UUID.randomUUID().toString(),
                idea = inputPrefs.getString("idea", "").orEmpty(),
            )
        )
    }
    var saving by savingState
    var notice by remember { mutableStateOf("") }
    var nodeCount by remember { mutableStateOf(inputPrefs.getInt("nodes", 8).coerceIn(5, 20)) }

    LaunchedEffect(projects) {
        try {
        recent = withContext(Dispatchers.IO) {
            val offlineId = "offline-$ShowcaseJob"
            val existing = projects.load(offlineId)
            if (existing == null) {
                projects.save(workspaceFromReview(offlineId, "", OfflineContent.review(context)))
            } else if(existing.plan().optString("bundledVersion")!="props-2") {
                val plan=existing.plan()
                val defaults=OfflineContent.review(context).rows("models3d").associateBy{it.optString("assetKey")}
                for(model in plan.rows("models3d")){
                    val preset=defaults[model.optString("assetKey")] ?: continue
                    if(model.isNull("model")&&!preset.isNull("model")){
                        model.put("model",preset.getString("model")).put("modelAsset",preset.getString("modelAsset"))
                    }
                    val target=preset.optString("targetSceneId")
                    if(model.optString("interaction")=="展示"&&model.isNull("targetSceneId")&&
                        existing.edges.any{it.source==model.optString("sceneId")&&it.target==target}){
                        model.put("interaction",preset.getString("interaction")).put("targetSceneId",target)
                    }
                }
                plan.put("bundledVersion","props-2")
                projects.save(existing.copy(creation=plan.toString()))
            }
            val saved = projects.recentList().mapNotNull { (id, title) ->
                val project = runCatching { projects.load(id) }.getOrNull() ?: return@mapNotNull null
                val scenes = project.cards.filter { it.kind == CardKind.SCENE }
                RecentProject(id, title, scenes.size, scenes.firstNotNullOfOrNull { it.image })
            }
            val showcase = saved.first { it.id == offlineId }
            listOf(showcase) + saved.filterNot { it.id == offlineId }
        }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            notice = "内置工程准备失败 · " + e.message.orEmpty()
        }
    }
    LaunchedEffect(creation) { creation.resume() }
    LaunchedEffect(creation.phase, creation.projectId) {
        val id=creation.projectId
        if (creation.phase==OneLinePhase.Ready && id!=null && creation.isAutomatic) {
            creation.returnToInput()
            onOpenSpaceCards(WorkbenchEntry.Saved(id))
        }
    }
    SideEffect {
        inputPrefs.edit().putString("id", draft.id).putString("idea", draft.idea).apply()
    }

    fun createFromIdea() {
        val idea = draft.idea.trim()
        if (idea.isBlank() || saving || creation.hasTask) return
        if (idea.codePointCount(0, idea.length) > 1_000) {
            notice = "请把这个想法缩短到 1000 字以内。"
            return
        }
        val value = draft.copy(idea = idea)
        saving = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) { store.save(value) }
                inputPrefs.edit().putInt("nodes", nodeCount).apply()
                creation.start(idea, org.json.JSONObject().put("automatic", true)
                    .put("nodes", nodeCount).put("autoPlan", true).put("fullAutomation", true))

                notice = ""
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                notice = "保存失败 · ${error.message.orEmpty()}"
            } finally {
                saving = false
            }
        }
    }

    Column(
        Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                "创作工坊",
                Modifier.semantics { heading() },
                color = NightInk,
                fontSize = 39.sp,
                lineHeight = 50.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }

        if (creation.hasTask) {
            OneLineProgressPanel(creation) { id, preview ->
                creation.returnToInput()
                onOpenSpaceCards(WorkbenchEntry.Saved(id, previewOnOpen = preview))
            }
        } else {
            val readyToCreate = !saving
            Row(
                Modifier.fillMaxWidth().heightIn(min = 84.dp)
                    .background(
                        Brush.horizontalGradient(listOf(Color(0xB82B2643), Color(0xB31A1B30), Color(0xB82C2846))),
                        CommandShape,
                    )
                    .border(1.dp, Color(0x779C91B6), CommandShape)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IdeaSurface(draft.idea, {
                    draft = draft.copy(idea = it)
                    notice = ""
                }, Modifier.weight(1f), enabled = !saving)

                WorkshopButton(
                    if (saving) "准备中…" else "开始自动创作",
                    onClick = ::createFromIdea,
                    modifier = Modifier.heightIn(min = 56.dp).widthIn(min = 134.dp),
                    enabled = readyToCreate && draft.idea.isNotBlank(),
                    primary = true,
                )
            }

            Row(Modifier.fillMaxWidth(), verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                Text("剧情节点",color=NightMuted,fontSize=18.sp)
                WorkshopButton("−", { nodeCount-- }, enabled=nodeCount>5 && readyToCreate)
                Text("${nodeCount} 个",color=NightInk,fontSize=21.sp)
                WorkshopButton("＋", { nodeCount++ }, enabled=nodeCount<20 && readyToCreate)
            }
            Text("自动生成分镜和成片，使用已配置的生成额度。", color = NightMuted, fontSize = 16.sp)
            Text("最近项目", color = NightInk, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
            if(recent.isEmpty() && notice.isBlank()) com.chaer.rumeng.ui.XrLoading("正在准备内置工程")
            LazyRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                items(recent, key = { it.id }) { item ->
                    Row(
                        Modifier.size(428.dp, 118.dp).background(WorkshopShelf, CommandShape)
                            .border(1.dp, WorkshopEntryFill, CommandShape)
                            .clickable(enabled = !saving) {
                                saving = true
                                notice = "正在打开工程…"
                                scope.launch {
                                    try {
                                        if (item.id == "plan-$ShowcaseJob" && withContext(Dispatchers.IO) { projects.load(item.id) } == null) {
                                            val review = OneLineStoryRepository(context, server).review(ShowcaseJob)
                                            check(review.optBoolean("automatic") && review.optString("job") == ShowcaseJob) { "示例工程暂不可用" }
                                            val project = workspaceFromReview(item.id, "", review)
                                            withContext(Dispatchers.IO) { projects.save(project) }
                                        }
                                        notice = ""
                                        onOpenSpaceCards(WorkbenchEntry.Saved(item.id))
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        notice = "工程打开失败 · " + e.message.orEmpty()
                                    } finally {
                                        saving = false
                                    }
                                }
                            }.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        if (item.cover != null) StoryArtwork(item.cover, Modifier.size(90.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(item.title, color = NightInk, fontSize = 22.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text((if(item.id.startsWith("offline-")) "离线示例 · " else "") + "${item.nodes} 个剧情节点", color = NightMuted, fontSize = 16.sp)
                            Text("打开编排工程 →", color = NightAccent, fontSize = 18.sp)
                        }
                    }
                }
            }
        }

        val feedback = notice
        if (feedback.isNotBlank()) {
            Text(
                feedback, Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                color = if (notice.isNotBlank()) NightError else NightMuted,
                fontSize = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun OneLineProgressPanel(creation: OneLineCreation, onOpen: (String, Boolean) -> Unit) {
    if (creation.phase == OneLinePhase.Review) {
        OneLineReviewPanel(creation)
        return
    }
    var password by remember { mutableStateOf("") }
    val phase = creation.phase
    val title = when (phase) {
        OneLinePhase.Connecting -> "连接创作服务"
        OneLinePhase.Authorize -> "创作者登录"
        OneLinePhase.Generating -> "正在创作你的故事"
        OneLinePhase.Review -> "审核剧本"
        OneLinePhase.Importing -> "正在整理编排草案"
        OneLinePhase.Retry -> "创作进度待同步"
        OneLinePhase.Failed -> "这次创作未完成"
        OneLinePhase.Ready -> if (creation.isWorkspacePlan) "正在打开创作台" else "故事已完成"
    }
    Column(
        Modifier.fillMaxWidth().background(NightSurface, CommandShape).padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), color = NightInk, fontSize = 23.sp, fontWeight = FontWeight.SemiBold)
            if (phase == OneLinePhase.Generating && creation.progress in 1..100) {
                Text("${creation.progress}%", color = NightAccent, fontSize = 17.sp)
            }
        }
        if (creation.message.isNotBlank()) {
            Text(creation.message, Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                color = NightMuted, fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (!creation.isAutomatic && creation.agents.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                creation.agents.forEach { agent ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(agent.title, color = NightInk, fontSize = 16.sp)
                        Text(when (agent.state) {
                            "ready" -> "已完成"
                            "planned" -> "方案已就绪"
                            "running" -> "进行中"
                            "failed" -> "待处理"
                            else -> "等待"
                        }, color = if (agent.state == "running") NightAccent else NightMuted, fontSize = 15.sp)
                    }
                }
            }
        }
        when (phase) {
            OneLinePhase.Authorize -> Row(
                Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextField(
                    value = password,
                    onValueChange = { password = it },
                    modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                    placeholder = { Text("后台创作者密码") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    colors = TextFieldDefaults.textFieldColors(
                        textColor = NightInk, backgroundColor = Color(0xFF10192B),
                        focusedColor = Color(0xFF10192B), placeholderColor = NightMuted, errorColor = NightError,
                    ),
                )
                WorkshopButton("登录并继续", {
                    val entered = password
                    password = ""
                    creation.authorize(entered)
                }, enabled = password.isNotBlank(), primary = true)
                if (creation.canReturnToInput) WorkshopButton("返回输入", creation::returnToInput)
            }
            OneLinePhase.Generating -> {
                com.chaer.rumeng.ui.XrLoading("正在生成作品",creation.progress.takeIf { it in 1..100 }?.div(100f))
                Text("生成期间可以切换到娱乐游玩。", color = NightMuted, fontSize = 15.sp)
            }
            OneLinePhase.Ready -> creation.projectId?.let { id ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (!creation.isWorkspacePlan) WorkshopButton("立即试玩", { onOpen(id, true) }, primary = true)
                    WorkshopButton("打开空间创作台", { onOpen(id, false) }, primary = creation.isWorkspacePlan)
                }
            }
            OneLinePhase.Retry -> WorkshopButton("继续查询", creation::resume)
            OneLinePhase.Failed -> WorkshopButton("回到创作", creation::returnToInput)
            OneLinePhase.Connecting, OneLinePhase.Importing -> com.chaer.rumeng.ui.XrLoading("正在整理工程")
            OneLinePhase.Review -> Unit
        }
    }
}


@Composable
private fun WorkshopButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    primary: Boolean = false,
) {
    val ink = if (primary) Color(0xFF121C32) else NightInk
    Button(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        size = if (primary) ButtonDefaults.Max else ButtonDefaults.Regular,
        contentPadding = PaddingValues(horizontal = if (primary) 18.dp else 15.dp),
        shape = RoundedCornerShape(15.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (primary) NightAccent else NightSurface,
            contentColor = ink,
        ),
    ) {
        Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
