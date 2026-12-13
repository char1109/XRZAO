package com.chaer.rumeng.ui.workshop

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.chaer.rumeng.data.OneLineStoryRepository
import com.chaer.rumeng.data.SpaceProjectStore
import com.chaer.rumeng.data.StoryAuthorizationRequired
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.UUID

internal enum class OneLinePhase { Connecting, Authorize, Generating, Review, Importing, Retry, Failed, Ready }

internal class OneLineCreation(
    context: Context,
    server: String,
    private val projects: SpaceProjectStore,
    private val scope: CoroutineScope,
) {
    private data class Task(
        val nonce: String,
        val idea: String,
        val requirements: String = "{}",
        val jobId: String? = null,
        val projectId: String? = null,
        val projectTitle: String? = null,
    )

    private val repository by lazy { OneLineStoryRepository(context.applicationContext, server) }
    private val preferences = context.getSharedPreferences("one-line-story-${server.hashCode()}", Context.MODE_PRIVATE)
    private var task by mutableStateOf(readTask())
    private var work: Job? = null

    val hasTask get() = task != null
    val projectId get() = task?.projectId
    val isAutomatic get() = task?.requirements?.let { JSONObject(it).optBoolean("automatic") } == true
    val isWorkspacePlan get() = task?.projectId?.startsWith("plan-") == true
    val canReturnToInput get() = task?.jobId == null
    var phase by mutableStateOf(if (projectId == null) OneLinePhase.Connecting else OneLinePhase.Ready)
        private set
    var progress by mutableStateOf(0)
        private set
    var agents by mutableStateOf(emptyList<com.chaer.rumeng.data.CreationAgentStatus>())
        private set
    var reviewDraft by mutableStateOf<String?>(null)
        private set
    var modelBusy by mutableStateOf(false)
        private set
    var modelMessages by mutableStateOf(emptyMap<String, String>())
        private set
    var message by mutableStateOf(task?.projectTitle.orEmpty())
        private set

    fun start(idea: String, requirements: JSONObject = JSONObject()) {
        if (hasTask) return
        val nonce = UUID.randomUUID().toString().replace("-", "").take(24)
        persist(Task(nonce, idea, requirements.toString()))
        resume()
    }

    fun resume() {
        val current = task ?: return
        if (current.projectId != null || work?.isActive == true) return
        phase = OneLinePhase.Connecting
        message = if (current.jobId == null) "正在提交你的想法…" else "正在恢复创作进度…"
        work = scope.launch { follow(current) }
    }

    fun authorize(password: String) {
        val current = task ?: return
        if (phase != OneLinePhase.Authorize || work?.isActive == true) return
        phase = OneLinePhase.Connecting
        message = "正在确认创作者身份…"
        work = scope.launch {
            try {
                repository.authorize(password)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                phase = OneLinePhase.Authorize
                message = error.message ?: "登录暂未完成，请重试"
                return@launch
            }
            follow(current)
        }
    }

    fun returnToInput() {
        if (work?.isActive == true || (phase == OneLinePhase.Authorize && !canReturnToInput)) return
        if (!preferences.edit().remove("task").commit()) {
            message = "未能更新本机创作记录，请重试"
            return
        }
        task = null
        progress = 0
        message = ""
    }

    private suspend fun saveWorkspace(current: Task, draft: JSONObject) {
        val id = "plan-" + requireNotNull(current.jobId)
        val saved = withContext(Dispatchers.IO) {
            projects.load(id) ?: workspaceFromReview(id, current.idea, draft).also(projects::save)
        }
        persist(current.copy(projectId = id, projectTitle = saved.title))
        message = saved.title
        phase = OneLinePhase.Ready
    }

    fun openLegacyAssetPlan() {
        val current = task ?: return
        val draft = reviewDraft ?: return
        if (modelBusy || work?.isActive == true) return
        work = scope.launch {
            try { saveWorkspace(current, JSONObject(draft)) }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { message = e.message.orEmpty(); phase = OneLinePhase.Retry }
        }
    }

    fun approve(draft: String) {
        val current = task ?: return
        val id = current.jobId ?: return
        if (phase != OneLinePhase.Review || work?.isActive == true || modelBusy) return
        phase = OneLinePhase.Connecting
        message = "正在提交审核结果…"
        work = scope.launch {
            try {
                repository.approve(id, JSONObject(draft))
                follow(current)
            } catch (error: CancellationException) {
                throw error
            } catch (error: StoryAuthorizationRequired) {
                phase = OneLinePhase.Authorize
                message = error.message.orEmpty()
            } catch (error: Exception) {
                phase = OneLinePhase.Retry
                message = error.message ?: "审核提交结果待查询，请继续查询原任务"
            }
        }
    }

    fun generateModel(assetKey: String, signature: String) {
        val id = task?.jobId ?: return
        if (phase != OneLinePhase.Review || modelBusy || work?.isActive == true) return
        modelBusy = true
        fun report(text: String) { modelMessages = modelMessages + (assetKey to text) }
        report("正在查询或提交此方案的3D任务…")
        scope.launch {
            try {
                var result = repository.submitModel(id, assetKey, signature)
                val modelTask = result.getString("id")
                for (attempt in 0 until 150) {
                    report(result.optString("message") + if (result.optString("state") == "pending") " · ${result.optInt("progress")}%" else "")
                    if (result.optString("state") !in listOf("pending", "submitting")) break
                    delay(6_000)
                    result = repository.modelStatus(id, modelTask)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                report(error.message ?: "模型任务待查询，原请求已保留")
            } finally { modelBusy = false }
        }
    }

    private suspend fun follow(initial: Task) {
        try {
            var status = initial.jobId?.let { repository.status(it) }
                ?: repository.submit(initial.idea, initial.nonce, JSONObject(initial.requirements))
            val jobId = initial.jobId ?: status.id
            check(status.id == jobId) { "生成服务返回了不一致的任务编号" }
            val tracked = initial.copy(jobId = jobId)
            if (task != tracked) persist(tracked)

            while (true) {
                progress = status.progress.coerceIn(0, 100)
                agents = status.agents
                message = status.message
                when (status.state) {
                    "review" -> {
                        val draft = repository.review(jobId)
                        if (draft.optString("stage") == "workspace") {
                            saveWorkspace(tracked, draft)
                            return
                        }
                        reviewDraft = draft.toString()
                        phase = OneLinePhase.Review
                        return
                    }
                    "ready" -> {
                        phase = OneLinePhase.Importing
                        message = "正在保存 180° 视频和剧情卡牌…"
                        val id = "one-line-$jobId"
                        val existing = withContext(Dispatchers.IO) { projects.load(id) }
                        val saved = existing ?: repository.importDraft(jobId, tracked.idea).let { imported ->
                            check(imported.id == id) { "草案编号与任务不匹配" }
                            withContext(Dispatchers.IO) {
                                projects.load(id) ?: imported.also(projects::save)
                            }
                        }
                        persist(tracked.copy(projectId = saved.id, projectTitle = saved.title))
                        message = saved.title
                        phase = OneLinePhase.Ready
                        return
                    }
                    "failed", "cancelled" -> {
                        phase = OneLinePhase.Failed
                        return
                    }
                    "queued", "planning", "images", "videos", "validating" -> phase = OneLinePhase.Generating
                    else -> error("创作服务暂未确认任务状态，请继续查询")
                }
                delay(6_000)
                status = repository.status(jobId)
                check(status.id == jobId) { "生成服务返回了不一致的任务编号" }
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: StoryAuthorizationRequired) {
            phase = OneLinePhase.Authorize
            message = error.message ?: "请登录创作者账号"
        } catch (error: Exception) {
            phase = OneLinePhase.Retry
            message = error.message ?: "创作服务暂未响应，请继续查询"
        }
    }

    private fun persist(value: Task) {
        val json = JSONObject().put("nonce", value.nonce).put("idea", value.idea)
            .put("requirements", value.requirements)
            .put("jobId", value.jobId).put("projectId", value.projectId).put("title", value.projectTitle)
        check(preferences.edit().putString("task", json.toString()).commit()) { "无法保存本机创作进度" }
        task = value
    }

    private fun readTask(): Task? = preferences.getString("task", null)?.let { saved ->
        runCatching {
            val value = JSONObject(saved)
            Task(
                nonce = value.getString("nonce"),
                idea = value.getString("idea"),
                requirements = value.optString("requirements", "{}"),
                jobId = value.optString("jobId").takeIf(String::isNotBlank),
                projectId = value.optString("projectId").takeIf(String::isNotBlank),
                projectTitle = value.optString("title").takeIf(String::isNotBlank),
            )
        }.getOrNull()
    }
}

