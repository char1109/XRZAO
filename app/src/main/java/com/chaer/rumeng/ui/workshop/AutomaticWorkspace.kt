package com.chaer.rumeng.ui.workshop

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chaer.rumeng.content.*
import com.chaer.rumeng.data.OneLineStoryRepository
import com.chaer.rumeng.data.StoryAuthorizationRequired
import com.chaer.rumeng.domain.*
import com.chaer.rumeng.ui.XrButtonTone
import com.chaer.rumeng.ui.library.components.StoryArtwork
import com.pico.spatial.ui.design.Text
import kotlinx.coroutines.*
import org.json.JSONObject

internal class AutomaticWorkspace(val repo: OneLineStoryRepository,val initial: SpaceProject,
    private val scope: CoroutineScope,private val save: (SpaceProject)->Unit) {
    private val job=initial.plan().getString("job")
    private var currentProject=initial
    fun observe(project: SpaceProject) { currentProject=project }
    var busy by mutableStateOf(false); private set
    var message by mutableStateOf(initial.plan().optString("workMessage")); private set
    var problem by mutableStateOf(message.startsWith("本次生成暂停")); private set
    var progress by mutableStateOf<Int?>(null); private set
    var login by mutableStateOf(false); private set
    fun configureModel(project: SpaceProject, assetKey: String, update: JSONObject) {
        if (busy) return
        val plan = project.plan()
        val model = plan.rows("models3d").firstOrNull { it.optString("assetKey") == assetKey } ?: return
        for (field in listOf("interaction","targetSceneId","position","anchor")) {
            if (update.has(field)) model.put(field, update.get(field))
        }
        save(project.copy(creation = plan.toString()))
    }

    fun generateModel(project: SpaceProject, assetKey: String) {
        if (busy || project.id != initial.id) return
        busy = true
        problem = false
        progress = null
        message = "正在查询 Tripo 原任务…"
        scope.launch {
            try {
                withTimeout(30 * 60 * 1000L) {
                    val live = repo.review(job)
                    check(live.optBoolean("modelConfigured")) { "后台尚未配置 Tripo API 密钥" }
                    if (!live.optBoolean("guest")) {
                        val connection = repo.modelCheck()
                        check(connection.optBoolean("reachable")) { connection.optString("message","Tripo连接检测失败") }
                    }
                    var task = repo.submitModel(job, assetKey, live.getString("planSignature"))
                    while (task.optString("state") == "pending") {
                        message = "Tripo 正在生成 3D 模型…"
                        progress = task.optInt("progress").takeIf { it in 1..99 }
                        delay(5000)
                        task = repo.modelStatus(job, task.getString("id"))
                    }
                    check(task.optString("state") == "ready") {
                        task.optString("message").ifBlank { "模型生成结果待核对，请查看后台任务提示" }
                    }
                    message = "正在装配生成结果…"
                    repo.automaticCommand(job, "model", assetKey)
                    var status = repo.status(job)
                    while (status.state !in listOf("review","ready","failed")) {
                        delay(3000)
                        status = repo.status(job)
                    }
                    val result = repo.review(job).rows("models3d").first { it.optString("assetKey") == assetKey }
                    val asset = result.optString("modelAsset")
                    check(asset.isNotBlank() && asset != "null") { "模型已生成，后台装配待完成，可再次查询原任务" }
                    val file = repo.automaticModel(job, asset)
                    val current = currentProject
                    val plan = current.plan()
                    val model = plan.rows("models3d").first { it.optString("assetKey") == assetKey }
                    model.put("modelAsset",asset).put("model",file).put("state","ready")
                    save(current.copy(creation=plan.toString()))
                    message = "3D 模型已装配，可预览道具玩法"
                    progress = 100
                }
            } catch (e: TimeoutCancellationException) {
                problem = true
                message = "生成等待超时，可再次查询原任务"
            } catch (e: CancellationException) {
                throw e
            } catch (e: StoryAuthorizationRequired) {
                login = true
                problem = true
                message = e.message.orEmpty()
            } catch (e: Exception) {
                problem = true
                message = e.message ?: "3D 任务查询失败"
            } finally {
                busy = false
            }
        }
    }
    fun previewCandidate(asset: String, onReady: (String) -> Unit) {
        if (busy) return
        busy = true
        problem = false
        progress = null
        message = "正在下载候选视频…"
        scope.launch {
            try {
                val file = repo.automaticVideoCandidate(job, asset)
                message = ""
                onReady(file)
            } catch (e: CancellationException) {
                throw e
            } catch (e: StoryAuthorizationRequired) {
                login = true
                problem = true
                message = e.message.orEmpty()
            } catch (e: Exception) {
                problem = true
                message = e.message ?: "候选视频下载失败"
            } finally {
                busy = false
            }
        }
    }
    fun start(operation: String="", node: String="", password: String="", details: JSONObject?=null, onSaved: (() -> Unit)?=null) {
        if (initial.plan().optBoolean("offline")) {
            message = if(operation.isBlank()) "内置工程已就绪，可离线查看和预览" else "内置工程用于离线编排和预览，生成新素材请创建在线项目"
            problem = operation.isNotBlank()
            return
        }
        if(busy)return
        busy=true
        problem=false
        progress=null
        message=when {
            operation.isBlank() -> "正在同步作品…"
            details != null -> "正在保存…"
            else -> "正在提交生成任务…"
        }
        scope.launch {
            try {
                if(password.isNotBlank())repo.authorize(password)
                login=false
                if(operation.isNotBlank())repo.automaticCommand(job,operation,node,details)
                while(true){
                    val status=repo.status(job)
                    progress=status.progress.takeIf { status.state !in listOf("review","ready","failed") && it in 1..100 }
                    message=status.message
                    problem=status.state=="failed" || status.message.startsWith("本次生成暂停") || status.message.startsWith("后台启动失败")
                    if(status.state=="failed")break
                    if(status.state=="review" || status.state=="ready"){
                        val finalMessage=message
                        message="正在同步作品素材…"
                        progress=null
                        val review=repo.automaticReview(job)
                        save(workspaceFromReview(initial.id,initial.idea,review))
                        message=finalMessage
                        if(details != null && status.message in listOf("变体已添加", "分镜引用已更新")) onSaved?.invoke()
                        break
                    }
                    delay(3500)
                }
            }catch(e: CancellationException){throw e}
            catch(e: StoryAuthorizationRequired){login=true;problem=true;message=e.message.orEmpty()}
            catch(e: Exception){problem=true;message=e.message ?: "同步中断，可重新同步"}
            finally{busy=false}
        }
    }
}

@Composable internal fun rememberAutomaticWorkspace(server:String, project:SpaceProject?, save:(SpaceProject)->Unit):AutomaticWorkspace? {
    if(project==null || !remember(project.creation){project.plan().optBoolean("automatic")})return null
    val context=LocalContext.current.applicationContext
    val latest by rememberUpdatedState(save)
    return key(server,project.id) {
        val scope=rememberCoroutineScope()
        val state=remember { AutomaticWorkspace(OneLineStoryRepository(context,server),project,scope){latest(it)} }
        SideEffect { state.observe(project) }
        LaunchedEffect(state){state.start()}
        state
    }
}

@Composable internal fun AutomaticVideo(project:SpaceProject,node:SpaceCard?,state:AutomaticWorkspace,preview:(String)->Unit){
    if(state.busy) com.chaer.rumeng.ui.XrLoading(state.message.ifBlank { "正在准备演出" },state.progress?.div(100f))
    if(node==null){AgentHint("选择剧情节点查看演出。");return}
    val plan=remember(project.creation){project.plan()}
    val shot=plan.rows("shots").find{it.optString("id")==node.id} ?: return
    WorkbenchHeading(node.title)
    Text("180° · 单眼 · 等距柱状", color=WorkbenchColors.Accent, fontSize=15.sp)
    node.image?.let{StoryArtwork(it,Modifier.fillMaxWidth().height(135.dp))}
    Text(shot.optString("videoIntent"), color=WorkbenchColors.Muted, fontSize=16.sp,
        maxLines=2, overflow=TextOverflow.Ellipsis)
    val recorded=shot.optString("recordedVideoPrompt180")
    val next=shot.optString("nextVideoPrompt180")
    PlanPrompt("视频提示词", recorded.ifBlank { next.ifBlank { shot.optString("videoPrompt180") } })
    if(recorded.isNotBlank() && next.isNotBlank() && next!=recorded) PlanPrompt("下一次生成的提示词",next)
    val candidate = shot.optString("candidateVideoId")
    val video = node.video
    if(video==null && candidate.isNotBlank()){
        AgentHint("候选视频已生成，等待 180° 校验。")
        WorkbenchButton("预览候选视频",{state.previewCandidate(candidate, preview)},enabled=!state.busy,tone=XrButtonTone.Primary)
    }else if(video==null){
        if(node.image==null)AgentHint("左窗的分镜首帧就绪后即可生成演出。")
        WorkbenchButton("生成 180° 视频",{state.start("videos",node.id)},enabled=!state.busy&&node.image!=null,tone=XrButtonTone.Primary)
    }else {
        WorkbenchButton("预览本节演出",{preview(video)},tone=XrButtonTone.Primary)
        WorkbenchButton("重做本节演出",{state.start("retake",node.id)},enabled=!state.busy,tone=XrButtonTone.Quiet)
    }
    for(edge in project.edges.filter{it.source==node.id}) {
        val target=project.cards.firstOrNull{it.id==edge.target}
        if(target!=null) AgentHint(edge.label+" → "+target.title)
    }
    val count=project.cards.count{it.kind==CardKind.SCENE}
    val ready=project.cards.count{it.kind==CardKind.SCENE&&it.video!=null}
    val candidates=plan.rows("shots").count{it.optString("candidateVideoId").isNotBlank()}
    WorkbenchHeading("整部作品")
    AgentHint((if(plan.optBoolean("offline")) "视频已内置" else "已通过 180° 校验") + " · $ready / $count 节")
    if(candidates>0)AgentHint("候选视频 · $candidates 节")
    val complete=ready==count && plan.rows("models3d").all{!it.isNull("model")}
    if(!complete) {
        if(!state.busy) WorkbenchButton("继续自动生成",{state.start("all")},enabled=!state.login,tone=XrButtonTone.Primary)
    } else if (!plan.optBoolean("offline")) {
        val label = when {
            plan.optBoolean("published") -> "已发布到游玩大厅"
            plan.optBoolean("reviewPending") -> "已提交，等待审核"
            plan.optBoolean("guest") -> "提交大厅审核"
            else -> "发布到游玩大厅"
        }
        WorkbenchButton(label, { state.start("publish") },
            enabled = !state.busy && !plan.optBoolean("published") && !plan.optBoolean("reviewPending"),
            tone = XrButtonTone.Primary)
    }
    if(state.problem && !state.login) {
        var showProblem by remember(state.message){mutableStateOf(state.message.contains("额度"))}
        WorkbenchButton(if(showProblem)"收起任务提示" else "查看任务提示",{showProblem=!showProblem},tone=XrButtonTone.Quiet)
        if(showProblem)AgentHint(state.message)
    }else if((state.busy || state.login) && state.message.isNotBlank())AgentHint(state.message)
    if(state.login){
        var password by remember{mutableStateOf("")}
        com.pico.spatial.ui.design.TextField(value=password,onValueChange={password=it},
            visualTransformation=androidx.compose.ui.text.input.PasswordVisualTransformation())
        WorkbenchButton("创作者登录",{val p=password;password="";state.start(password=p)},enabled=!state.busy&&password.isNotBlank())
    }else if(!state.busy)WorkbenchButton("同步进度",{state.start()},tone=XrButtonTone.Quiet)
}
