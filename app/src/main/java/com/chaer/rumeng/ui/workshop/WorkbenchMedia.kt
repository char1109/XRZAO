package com.chaer.rumeng.ui.workshop

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.chaer.rumeng.data.GenerationRepository
import com.chaer.rumeng.data.GenerationRequestError
import com.chaer.rumeng.domain.*
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URI
import java.security.MessageDigest
import java.util.UUID

internal data class MediaSpec(val role: String, val target: String, val title: String, val prompt: String,
    val inputs: List<SpaceCard>, val duration: Int = 8) {
    val video get() = role == "video"
    val slot get() = "$role:$target"
    val signature: String get() {
        val data = JSONArray(listOf(role, target, prompt, duration, JSONArray(inputs.map { it.id + "|" + it.image }))).toString()
        return MessageDigest.getInstance("SHA-256").digest(data.toByteArray()).joinToString("") { "%02x".format(it) }
    }
}

internal fun SpaceProject.mediaSpec(role: String, target: String): MediaSpec? {
    val plan = plan()
    val assets = plan.rows("assets")
    val shot = plan.rows("shots").find { it.optString("id") == target }
    val style = plan.optJSONObject("requirements")?.optString("style").orEmpty()
    val rules = plan.optJSONObject("brief")?.optString("visualRules").orEmpty()
    val outline = plan.optJSONObject("script")?.optString("outline").orEmpty()
    val context = listOf(style, rules, outline.take(1800)).filter(String::isNotBlank).joinToString("\n")
    if (role !in listOf("storyboard","video")) {
        val asset = assets.find { it.optString("kind") == role && it.optString("id") == target } ?: return null
        val prompt = listOf(context, asset.getString("name"), asset.getString("description"), asset.getString("prompt")).joinToString("\n")
        return MediaSpec(role,target,asset.getString("name"),prompt,emptyList())
    }
    val node = cards.firstOrNull { it.kind == CardKind.SCENE && it.id == target } ?: return null
    if (shot == null) return null
    val bound = shot.refIds().map { ref -> assets.find { it.optString("id") == ref } ?: return null }
    val continuity = listOf(context, shot.optString("continuity")) + bound.map { it.optString("name") + " · " + it.optString("description") }
    if (role == "storyboard") {
        val refs = bound.map { asset ->
            if (!referenceReady(asset)) return null
            assetCard(asset) ?: return null
        }
        if (refs.isEmpty()) return null
        return MediaSpec(role,target,node.title,(continuity + shot.optString("imagePrompt180",shot.optString("imagePrompt"))).joinToString("\n"),refs)
    }
    val frame = cards.find { it.id == node.sourceCard && it.image != null } ?: return null
    if (shot.has("frameSignature") && mediaSpec("storyboard",target)?.signature != shot.optString("frameSignature")) return null
    val scriptShot = plan.optJSONObject("script")?.rows("shots")?.find { it.optString("id") == target }
    val duration = (scriptShot?.optInt("duration",8) ?: 8).coerceIn(4,15)
    val prompt = (continuity + shot.optString("videoPrompt180",shot.optString("videoIntent")) + scriptShot?.optString("script").orEmpty()).joinToString("\n")
    return MediaSpec(role,target,node.title,prompt,listOf(frame),duration)
}

internal fun SpaceProject.referenceReady(asset: JSONObject): Boolean {
    if (assetCard(asset) == null) return false
    return !asset.has("imageSignature") ||
        mediaSpec(asset.getString("kind"),asset.getString("id"))?.signature == asset.optString("imageSignature")
}

private val bridgeId = Regex("[a-f0-9]{32}")
private fun imageInput(context: Context, repo: GenerationRepository, card: SpaceCard): String {
    if (bridgeId.matches(card.id) && card.image == repo.asset(card.id)) return card.id
    val uri = URI(requireNotNull(card.image))
    require(uri.scheme == "file") { "请用左窗为此节点生成分镜首帧" }
    val file = File(uri).canonicalFile
    require(file.toPath().startsWith(File(context.filesDir,"one-line-media").canonicalFile.toPath())) { "项目参考图位置无效" }
    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path,opts)
    require(opts.outWidth > 0 && opts.outHeight > 0) { "项目参考图无法读取" }
    var sample = 1
    while (maxOf(opts.outWidth,opts.outHeight) / sample > 1536) sample *= 2
    val bitmap = requireNotNull(BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample }))
    val bytes = ByteArrayOutputStream()
    try { check(bitmap.compress(Bitmap.CompressFormat.JPEG,85,bytes)) } finally { bitmap.recycle() }
    require(bytes.size() <= 1800000) { "参考图过大" }
    return "data:image/jpeg;base64," + Base64.encodeToString(bytes.toByteArray(),Base64.NO_WRAP)
}

internal class WorkbenchMedia(private val context: Context, server: String, val projectId: String,
    private val scope: CoroutineScope, private val update: ((SpaceProject) -> SpaceProject) -> Unit) {
    private val repo = GenerationRepository(server)
    private val prefs = context.getSharedPreferences("xrzao-node-media",0)
    private val prefix = "$server:$projectId:"
    val messages = mutableStateMapOf<String,String>()
    private val running = mutableStateMapOf<String,Boolean>()
    fun busy(slot: String) = running[slot] == true || prefs.contains(prefix + slot)
    fun retry(slot: String) { prefs.getString(prefix + slot,null)?.let { follow(JSONObject(it)) } }
    fun restore() {
        prefs.all.filterKeys { it.startsWith(prefix) }.values.filterIsInstance<String>().forEach { follow(JSONObject(it)) }
    }
    fun submit(spec: MediaSpec) {
        if (busy(spec.slot)) return
        val task = JSONObject().put("id",UUID.randomUUID().toString().replace("-","")).put("slot",spec.slot)
            .put("target",spec.target).put("role",spec.role).put("signature",spec.signature)
        follow(task,spec)
    }
    private fun follow(task: JSONObject, spec: MediaSpec? = null) {
        val slot = task.getString("slot")
        if (running[slot] == true) return
        val id = task.getString("id")
        running[slot] = true
        scope.launch {
            try {
                var job: JSONObject
                if (spec != null) {
                    val inputs = withContext(Dispatchers.IO) { spec.inputs.map { imageInput(context,repo,it) } }
                    val body = JSONObject().put("id",id).put("kind",if (spec.video) "video" else "image")
                        .put("agentRole",if (spec.video) "storyboard" else spec.role).put("prompt",spec.prompt)
                        .put("duration",spec.duration).put("projection","180-eq")
                    if (spec.video) body.put("source",spec.inputs.single().id).put("frameInput",inputs.single())
                    else if (spec.role == "storyboard") body.put("references",JSONArray(inputs))
                    check(prefs.edit().putString(prefix + slot,task.toString()).commit())
                    messages[slot] = "正在提交"
                    job = repo.request("submit",body)
                } else job = repo.request("poll",JSONObject().put("id",id))
                while (true) {
                    val state = job.optString("state")
                    messages[slot] = job.optString("status")
                    if (state == "ready") {
                        var attached = false
                        update { project ->
                            val current = project.mediaSpec(task.getString("role"),task.getString("target"))
                            if (project.id != projectId || current == null || current.signature != task.getString("signature")) project
                            else { attached = true; attach(project,current,id) }
                        }
                        messages[slot] = if (attached) "已写入当前项目" else "设定已更新，请按新设定重新生成"
                    }
                    if (state == "ready" || state == "failed") {
                        check(prefs.edit().remove(prefix + slot).commit()); break
                    }
                    if (state in listOf("unknown","submitting","preparing")) break
                    delay(5000)
                    job = repo.request("poll",JSONObject().put("id",id))
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                if (e is GenerationRequestError && (e.code == 404 || (spec != null && e.code == 400)))
                    prefs.edit().remove(prefix + slot).commit()
                messages[slot] = e.message ?: "生成进度待查询"
            } finally { running.remove(slot) }
        }
    }

    private fun attach(project: SpaceProject,spec: MediaSpec,id: String): SpaceProject {
        val plan = project.plan()
        if (spec.video) return project.copy(cards = project.cards.map {
            if (it.id == spec.target) it.copy(video = repo.asset(id)) else it
        })
        val frame = spec.role == "storyboard"
        val record = plan.rows(if (frame) "shots" else "assets").first { it.getString("id") == spec.target }
        if (!frame) {
            // Older imported first frames have no signature. Capture their old inputs before replacing a reference.
            plan.rows("shots").filter { spec.target in it.refIds() && !it.has("frameSignature") }.forEach { shot ->
                val nodeId = shot.getString("id")
                if (project.cards.any { it.id == nodeId && it.sourceCard != null })
                    project.mediaSpec("storyboard",nodeId)?.let { shot.put("frameSignature",it.signature) }
            }
            record.put("imageSignature",spec.signature)
        }
        val card = SpaceCard(id,CardKind.REFERENCE,spec.title + if (frame) " · 首帧" else " · 设定图",
            image = repo.asset(id),agentRole = spec.role)
        val cards = project.cards.map { if (frame && it.id == spec.target) it.copy(sourceCard = id) else it }
        if (frame) record.put("frameSignature",spec.signature) else record.put("workbenchCardId",id)
        return project.copy(creation = plan.toString(), cards = if (cards.any { it.id == id }) cards else cards + card)
    }
}

@Composable internal fun rememberWorkbenchMedia(server: String, project: SpaceProject?,
    update: ((SpaceProject) -> SpaceProject) -> Unit): WorkbenchMedia {
    val context = LocalContext.current.applicationContext
    val apply by rememberUpdatedState(update)
    return key(server, project?.id) {
        val scope = rememberCoroutineScope()
        val media = remember { WorkbenchMedia(context,server,project?.id.orEmpty(),scope) { apply(it) } }
        LaunchedEffect(media) { if (project != null) media.restore() }
        media
    }
}
