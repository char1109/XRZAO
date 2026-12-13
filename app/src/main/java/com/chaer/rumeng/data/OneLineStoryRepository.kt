package com.chaer.rumeng.data

import android.content.Context
import android.util.AtomicFile
import com.chaer.rumeng.domain.CardKind
import com.chaer.rumeng.domain.CardPosition
import com.chaer.rumeng.domain.SpaceCard
import com.chaer.rumeng.domain.SpaceGraph
import com.chaer.rumeng.domain.SpaceProject
import com.chaer.rumeng.domain.StoryEdge
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class CreationAgentStatus(val id: String, val title: String, val state: String)
data class StoryJobStatus(val id: String, val state: String, val message: String, val progress: Int,
    val agents: List<CreationAgentStatus> = emptyList())

class StoryAuthorizationRequired(message: String = "请先登录创作者后台") : IOException(message)

/** Authenticated jobs are imported as private local media so preview works after the session expires. */
class OneLineStoryRepository(context: Context, server: String) {
    private val appContext = context.applicationContext
    private val base by lazy { trustedOrigin(server) }
    private val serverKey by lazy {
        MessageDigest.getInstance("SHA-256").digest(base.toString().toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }
    private val session by lazy { AtomicFile(File(appContext.noBackupFilesDir, "one-line-$serverKey.session")) }
    private val requests by lazy { requestLocks.computeIfAbsent(serverKey) { Mutex() } }

    // All requests for this origin share the same mutex. Keep the key across app updates only.
    private val installationKey by lazy {
        val file = AtomicFile(File(appContext.noBackupFilesDir, "xrzao-$serverKey.install"))
        val key = try {
            file.readFully()
        } catch (_: java.io.FileNotFoundException) {
            val bytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
            val output = file.startWrite()
            try {
                output.write(bytes)
                file.finishWrite(output)
            } catch (error: IOException) {
                file.failWrite(output)
                throw error
            }
            bytes
        }
        check(key.size == 32) { "无法读取本机创作身份" }
        key.joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }

    private fun creationState(): JSONObject {
        val state = requestJson("experience.php?action=state")
        if (state.optBoolean("admin") || state.optBoolean("canCreate")) return state
        if (state.has("canCreate")) throw IOException("免密创作已暂停，请稍后再试")
        throw StoryAuthorizationRequired()
    }

    suspend fun authorize(password: String) = withContext(Dispatchers.IO) {
        requests.withLock {
            require(password.isNotBlank()) { "请输入创作者后台密码" }
            val state = requestJson("api.php?action=state")
            check(state.optBoolean("installed")) { "请先设置创作者后台密码" }
            if (!state.optBoolean("authenticated")) {
                val result = requestJson(
                    "api.php?action=login", JSONObject().put("password", password), csrf(state),
                )
                check(result.optBoolean("ok")) { "创作者登录未完成" }
            }
        }
    }

    suspend fun submit(idea: String, nonce: String, requirements: JSONObject = JSONObject()): StoryJobStatus = withContext(Dispatchers.IO) {
        require(idea.isNotBlank() && idea.codePointCount(0, idea.length) <= 1000) { "请用 1～1000 字描述你的想法" }
        require(recordId.matches(nonce)) { "创作请求编号无效" }
        requests.withLock {
            val state = creationState()
            val body = JSONObject().put("idea", idea).put("nonce", nonce)
                .put("testMode", false).put("workbench", true)
                .put("pipeline", "2026-12-07-v1").put("requirements", requirements)
            jobStatus(requestJson("experience.php?action=create", body, csrf(state)))
        }
    }

    suspend fun status(id: String): StoryJobStatus = withContext(Dispatchers.IO) {
        require(recordId.matches(id)) { "生成任务编号无效" }
        requests.withLock {
            jobStatus(requestJson("experience.php?action=progress&job=$id")).also {
                check(it.id == id) { "后台返回了其他生成任务" }
            }
        }
    }

    suspend fun review(id: String): JSONObject = withContext(Dispatchers.IO) {
        require(recordId.matches(id))
        requests.withLock {
            val draft = requestJson("experience.php?action=review&job=$id")
            if (draft.optString("stage") == "assets") {
                val directory = File(appContext.filesDir, "one-line-media/$serverKey/review-$id")
                check(directory.isDirectory || directory.mkdirs()) { "无法保存参考图" }
                val assets = draft.getJSONArray("assets")
                for (index in 0 until assets.length()) {
                    val asset = assets.getJSONObject(index)
                    val assetId = asset.getString("assetId")
                    require(recordId.matches(assetId)) { "参考图编号无效" }
                    asset.put("image", downloadAsset(directory, id, assetId, video = false, referenceReview = true))
                }
            }
            draft
        }
    }

    suspend fun approve(id: String, draft: JSONObject): StoryJobStatus = withContext(Dispatchers.IO) {
        require(recordId.matches(id))
        requests.withLock {
            val state = creationState()
            jobStatus(requestJson("experience.php?action=approve",
                JSONObject().put("job", id).put("draft", draft), csrf(state)))
        }
    }

    suspend fun automaticCommand(job: String, operation: String, node: String = "", details: JSONObject? = null) = withContext(Dispatchers.IO) {
        require(recordId.matches(job))
        requests.withLock {
            val state = creationState()
            val pending=appContext.getSharedPreferences("one-line-commands",Context.MODE_PRIVATE)
            val key="$serverKey/$job/$operation/$node" + (details?.let {
                "/" + MessageDigest.getInstance("SHA-256").digest(it.toString().toByteArray()).joinToString("") { byte -> "%02x".format(byte) }
            } ?: "")
            val nonce=pending.getString(key,null) ?: java.util.UUID.randomUUID().toString().replace("-","").take(24).also {
                check(pending.edit().putString(key,it).commit()) { "无法保存生成请求" }
            }
            val payload=details?.let { JSONObject(it.toString()) } ?: JSONObject()
            val result=requestJson("experience.php?action=automaticCommand",payload.put("job",job)
                .put("operation",operation).put("node",node).put("requestId",nonce),csrf(state))
            pending.edit().remove(key).commit()
            result
        }
    }

    suspend fun automaticReview(id: String): JSONObject = withContext(Dispatchers.IO) {
        require(recordId.matches(id))
        requests.withLock {
            val draft=requestJson("experience.php?action=review&job=$id")
            check(draft.optBoolean("automatic") && draft.getString("job")==id)
            val directory=File(appContext.filesDir,"one-line-media/$serverKey/plan-$id")
            check(directory.isDirectory || directory.mkdirs())
            suspend fun fetch(row: JSONObject, field: String, output: String, kind: String) {
                if (row.isNull(field) || row.optString(field).isBlank()) return
                val aid=row.getString(field)
                require(recordId.matches(aid))
                row.put(output, downloadAsset(directory,id,aid,video=kind=="video",automaticKind=kind))
            }
            for ((key,field,output,kind) in listOf(listOf("assetPlans","assetId","image","image"),
                listOf("shots","imageId","imageFile","image"),listOf("shots","videoId","videoFile","video"),
                listOf("models3d","modelAsset","model","model"))) {
                val rows=draft.optJSONArray(key) ?: continue
                for (i in 0 until rows.length()) fetch(rows.getJSONObject(i),field,output,kind)
            }
            draft
        }
    }

    suspend fun automaticVideoCandidate(job: String, asset: String): String = withContext(Dispatchers.IO) {
        require(recordId.matches(job) && recordId.matches(asset))
        requests.withLock {
            val directory = File(appContext.filesDir, "one-line-media/$serverKey/plan-$job")
            check(directory.isDirectory || directory.mkdirs()) { "无法创建本机素材目录" }
            downloadAsset(directory, job, asset, video = true, automaticKind = "video")
        }
    }

    suspend fun automaticModel(job: String, asset: String): String = withContext(Dispatchers.IO) {
        require(recordId.matches(job) && recordId.matches(asset))
        requests.withLock {
            val directory = File(appContext.filesDir, "one-line-media/$serverKey/plan-$job")
            check(directory.isDirectory || directory.mkdirs()) { "无法创建模型目录" }
            downloadAsset(directory, job, asset, video = false, automaticKind = "model")
        }
    }

    suspend fun submitModel(job: String, assetKey: String, planSignature: String): JSONObject = withContext(Dispatchers.IO) {
        require(recordId.matches(job) && planSignature.matches(Regex("[a-f0-9]{64}")))
        requests.withLock {
            val state = creationState()
            requestJson("experience.php?action=generateModel", JSONObject().put("job", job)
                .put("assetKey", assetKey).put("planSignature", planSignature).put("retryRejected",true), csrf(state))
        }
    }

    suspend fun modelCheck(): JSONObject = withContext(Dispatchers.IO) {
        requests.withLock { requestJson("experience.php?action=modelCheck") }
    }

    suspend fun modelStatus(job: String, task: String): JSONObject = withContext(Dispatchers.IO) {
        require(recordId.matches(job) && recordId.matches(task))
        requests.withLock { requestJson("experience.php?action=modelProgress&job=$job&task=$task") }
    }

    suspend fun importDraft(jobId: String, idea: String): SpaceProject = withContext(Dispatchers.IO) {
        require(recordId.matches(jobId)) { "生成任务编号无效" }
        requests.withLock {
            val manifest = requestJson("experience.php?action=manifest&job=$jobId&edit=1")
            val story = readDraft(manifest, jobId)
            val projectId = "one-line-$jobId"
            val directory = File(appContext.filesDir, "one-line-media/$serverKey/$projectId")
            check(directory.isDirectory || directory.mkdirs()) { "无法创建本机素材目录" }
            val cards = mutableListOf<SpaceCard>()
            story.scenes.forEachIndexed { index, scene ->
                val video = downloadAsset(directory, jobId, scene.video, video = true)
                val still = downloadAsset(directory, jobId, scene.image, video = false)
                val referenceId = "still-${scene.id}"
                val position = if (index == 0) CardPosition(0f, 1.94f, -2.3f)
                    else CardPosition(((index - 1) % 3 - 1) * .72f, 1.53f - ((index - 1) / 3) * .43f, -2.3f)
                cards += SpaceCard(scene.id, CardKind.SCENE, scene.title, position, video = video, sourceCard = referenceId)
                cards += SpaceCard(referenceId, CardKind.REFERENCE, "${scene.title} · 首帧",
                    CardPosition((index - 1) * .62f, 1.12f, -2.3f), image = still)
            }
            val creation = manifest.optJSONObject("creation")
            creation?.optJSONArray("assets")?.let { references ->
                for (index in 0 until references.length()) {
                    val reference = references.getJSONObject(index)
                    val image = downloadAsset(directory, jobId, assetId(reference.getString("image"), jobId), video = false)
                    reference.put("image", image)
                    cards += SpaceCard("reference-" + reference.getString("id"), CardKind.REFERENCE,
                        reference.getString("name"), image = image)
                }
            }
            val project = SpaceProject(projectId, story.title, entry = story.entry, cards = cards,
                edges = story.edges, idea = idea, creation = creation?.toString())
            check(SpaceGraph.preview(project).nodes.size == story.scenes.size) { "部分生成场景无法从开场到达" }
            project
        }
    }

    private fun readDraft(manifest: JSONObject, job: String): Draft {
        check(manifest.optString("projection") == "180-eq" && manifest.optString("eyes") == "mono"
            && !manifest.optBoolean("testMode")) { "此草稿需要单眼 180° 分支视频" }
        val nodes = manifest.getJSONArray("nodes")
        val entry = manifest.getString("entry")
        check(nodes.length() in 3..20) { "草稿需要3～20个场景" }
        val scenes = (0 until nodes.length()).map { index ->
            val row = nodes.getJSONObject(index)
            val id = row.getString("id")
            check(recordId.matches(id)) { "生成场景编号无效" }
            val choices = row.getJSONArray("choices")
            val edges = (0 until choices.length()).map { choiceIndex ->
                val choice = choices.getJSONObject(choiceIndex)
                StoryEdge(id, choice.getString("target"), choice.getString("label").trim())
            }
            DraftScene(id, row.getString("title").trim().ifBlank { "场景 ${index + 1}" },
                assetId(row.getString("video"), job), assetId(row.getString("image"), job), edges)
        }.sortedBy { if (it.id == entry) 0 else 1 }
        val sceneIds = scenes.map { it.id }.toSet()
        val edges = scenes.flatMap { it.edges }
        check(sceneIds.size == scenes.size && entry in sceneIds && edges.isNotEmpty() &&
            edges.all { it.source in sceneIds && it.target in sceneIds && it.source != it.target && it.label.isNotBlank() } &&
            edges.distinctBy { it.source to it.target }.size == edges.size &&
            scenes.all { it.edges.size in 0..3 }) { "草稿的分支或节点编号无效" }
        val visiting = mutableSetOf<String>()
        val visited = mutableSetOf<String>()
        fun visit(id: String) {
            check(id !in visiting) { "草稿存在循环剧情" }
            if (id in visited) return
            visiting.add(id)
            scenes.first { it.id == id }.edges.forEach { visit(it.target) }
            visiting.remove(id)
            visited.add(id)
        }
        visit(entry)
        check(visited == sceneIds) { "部分节点无法从开场到达" }
        return Draft(manifest.getString("title").trim().ifBlank { "一句话故事" }, entry, scenes, edges)
    }

    private fun assetId(value: String, jobId: String): String {
        val asset = base.resolve(value)
        val endpoint = base.resolve("experience.php")
        check(asset.scheme == endpoint.scheme && asset.rawAuthority == endpoint.rawAuthority &&
            asset.rawPath == endpoint.rawPath && asset.rawFragment == null) { "素材地址不属于当前服务器" }
        val parts = asset.rawQuery.orEmpty().split('&')
        val parameters = parts.associate { it.substringBefore('=') to it.substringAfter('=', "") }
        val id = parameters["asset"].orEmpty()
        check(parts.size == 4 && parameters.size == 4 && parameters["action"] == "media" &&
            parameters["job"] == jobId && parameters["edit"] == "1" && recordId.matches(id)) { "素材不属于此生成任务" }
        return id
    }

    private suspend fun downloadAsset(directory: File, job: String, asset: String, video: Boolean,
        referenceReview: Boolean = false, automaticKind: String? = null): String {
        val limit = if (automaticKind=="model") 256L * 1024 * 1024 else if (video) 512L * 1024 * 1024 else 12L * 1024 * 1024
        val target = File(directory, "$asset.${if (video) "mp4" else if (automaticKind=="model") "glb" else "image"}")
        if (target.isFile && target.length() in 1L..limit) return target.toURI().toString()
        val playback = if (video) "&playback=spatial" else ""
        val path = if (automaticKind!=null) "experience.php?action=automaticMedia&job=$job&asset=$asset" else if (referenceReview) "experience.php?action=referenceMedia&job=$job&asset=$asset"
            else "experience.php?action=media&job=$job&edit=1&asset=$asset$playback"
        val connection = open(path)
        try {
            connection.readTimeout = 60_000
            val status = connection.responseCode
            updateSession(connection)
            if (status == 401 || status == 403) throw StoryAuthorizationRequired("创作授权已失效，请重新登录")
            check(status == 200) { "素材下载失败（HTTP $status）" }
            val contentType = connection.contentType.orEmpty().substringBefore(';').trim().lowercase(Locale.ROOT)
            check(if (automaticKind=="model") contentType=="model/gltf-binary" else if (video) contentType == "video/mp4" else contentType in listOf("image/png", "image/jpeg", "image/webp")) {
                "后台返回的素材格式不受支持"
            }
            val expected = connection.contentLengthLong
            check(expected != 0L && expected <= limit) { "素材大小超出可导入范围" }
            val partial = File.createTempFile("asset-", ".part", directory)
            try {
                var total = 0L
                connection.inputStream.use { input ->
                    partial.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            coroutineContext.ensureActive()
                            val count = input.read(buffer)
                            if (count < 0) break
                            total += count
                            check(total <= limit) { "素材大小超出可导入范围" }
                            output.write(buffer, 0, count)
                        }
                    }
                }
                check(total > 0 && (expected < 0 || total == expected)) { "素材未完整下载，请重试导入" }
                check(partial.renameTo(target)) { "无法保存本机素材" }
                return target.toURI().toString()
            } finally {
                partial.delete()
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun open(path: String): HttpURLConnection {
        return (base.resolve(path).toURL().openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = false
            connectTimeout = 12_000
            readTimeout = 25_000
            setRequestProperty("Accept-Encoding", "identity")
            val deviceToken=runCatching { java.io.File(appContext.filesDir,"creator-device.token").readText().trim() }.getOrDefault("")
            if (deviceToken.matches(Regex("[a-f0-9]{64}"))) {
                setRequestProperty("X-XRZAO-Creator-Device", deviceToken)
            } else if (path.startsWith("experience.php?")) {
                setRequestProperty("X-XRZAO-Installation", installationKey)
            }
            val stored = runCatching { session.readFully().toString(Charsets.US_ASCII) }.getOrNull()
            if (stored != null && sessionId.matches(stored)) setRequestProperty("Cookie", "PHPSESSID=$stored")
        }
    }

    private fun updateSession(connection: HttpURLConnection) {
        val headers = connection.headerFields.filterKeys { it?.equals("Set-Cookie", ignoreCase = true) == true }.values.flatten()
        val value = headers.firstNotNullOfOrNull { cookie ->
            val token = cookie.substringBefore(';').trim()
            token.takeIf { it.startsWith("PHPSESSID=") }?.substringAfter('=')
        } ?: return
        if (!sessionId.matches(value)) return
        val output = session.startWrite()
        try {
            output.write(value.toByteArray(Charsets.US_ASCII))
            session.finishWrite(output)
        } catch (error: IOException) {
            session.failWrite(output)
            throw error
        }
    }

    private fun requestJson(path: String, body: JSONObject? = null, csrf: String? = null): JSONObject {
        val connection = open(path)
        try {
            connection.setRequestProperty("Accept", "application/json")
            if (body != null) {
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.setRequestProperty("X-CSRF-Token", csrf.orEmpty())
                val bytes = body.toString().toByteArray(Charsets.UTF_8)
                connection.setFixedLengthStreamingMode(bytes.size)
                connection.outputStream.use { it.write(bytes) }
            }
            val status = connection.responseCode
            updateSession(connection)
            if (status in 300..399) throw IOException("创作服务重定向，请检查后台地址")
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val bytes = stream?.use { it.readNBytes(1_048_577) } ?: byteArrayOf()
            check(bytes.size <= 1_048_576) { "创作服务返回的数据量过大" }
            val data = runCatching { JSONObject(bytes.toString(Charsets.UTF_8)) }.getOrNull()
            val error = data?.takeUnless { it.isNull("error") }?.optString("error")?.trim()?.take(200).orEmpty()
            if (status == 401 || status == 403 && path.startsWith("api.php?")) throw StoryAuthorizationRequired(error.ifBlank { "创作授权已失效，请重新登录" })
            if (status !in 200..299 || error.isNotBlank()) throw IOException(error.ifBlank { "创作服务返回 HTTP $status" })
            return data ?: throw IOException("创作服务返回的数据无法读取")
        } finally {
            connection.disconnect()
        }
    }

    private fun csrf(state: JSONObject): String = state.getString("csrf").also {
        check(it.matches(Regex("[a-f0-9]{48}"))) { "后台授权信息无效" }
    }

    private fun jobStatus(result: JSONObject): StoryJobStatus {
        val id = result.getString("id")
        val state = result.getString("state")
        check(recordId.matches(id) && state in jobStates) { "创作服务返回了无效任务" }
        val rows = result.optJSONArray("agents")
        val agents = if (rows == null) emptyList() else (0 until rows.length()).map { index ->
            val row = rows.getJSONObject(index)
            CreationAgentStatus(row.getString("id"), row.getString("title"), row.getString("state"))
        }
        return StoryJobStatus(id, state, result.optString("message"), result.optInt("progress").coerceIn(0, 100), agents)
    }

    private companion object {
        val recordId = Regex("[a-f0-9]{24}")
        val sessionId = Regex("[-,A-Za-z0-9]{16,128}")
        val jobStates = setOf("queued", "planning", "review", "images", "videos", "validating", "ready", "failed")
        val requestLocks = ConcurrentHashMap<String, Mutex>()

        fun trustedOrigin(server: String): URI {
            val parsed = runCatching { URI(server.trim()) }.getOrElse { throw IllegalArgumentException("请输入有效的后台地址") }
            val host = parsed.host?.lowercase(Locale.ROOT) ?: throw IllegalArgumentException("请输入有效的后台地址")
            val scheme = parsed.scheme?.lowercase(Locale.ROOT)
            require(parsed.rawUserInfo == null && parsed.rawQuery == null && parsed.rawFragment == null &&
                (scheme == "https" || scheme == "http" && host in listOf("localhost", "127.0.0.1", "::1", "[::1]"))) {
                "创作者后台请使用 HTTPS，本机调试可使用回环地址"
            }
            return URI(scheme, null, host, parsed.port, parsed.path.orEmpty().trimEnd('/') + '/', null, null).normalize()
        }
    }

    private data class Draft(val title: String, val entry: String, val scenes: List<DraftScene>, val edges: List<StoryEdge>)
    private data class DraftScene(val id: String, val title: String, val video: String, val image: String, val edges: List<StoryEdge>)
}
