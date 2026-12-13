package com.chaer.rumeng.data

import android.content.Context
import com.chaer.rumeng.domain.Story
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.security.MessageDigest

data class StoryTransfer(val label: String, val complete: Int = 0, val count: Int = 0,
                         val received: Long = 0, val length: Long = -1) {
    val fraction: Float? get() = if (count == 0 || (complete < count && length < 1)) null
        else ((complete + (if (complete < count) received.toDouble() / length else 0.0)) / count).toFloat().coerceIn(0f, 1f)
}

/** Published media URLs include the immutable asset id and, for newer publications, the release id. */
class PublishedDownloads(private val context: Context) {
    fun bundledCards() = OfflineContent.gallery(context)
    fun bundledStory(id: String) = OfflineContent.story(context, id)
    private val directory = File(context.filesDir, "published-playback")
    private val prefs = context.getSharedPreferences("published-playback", Context.MODE_PRIVATE)
    companion object { private val writer = Mutex() }

    suspend fun prepare(story: Story, report: suspend (StoryTransfer) -> Unit): Story = withContext(Dispatchers.IO) {
        if (story.nodes.all { it.video.startsWith("file:") && it.objects.all { obj -> obj.model.startsWith("file:") } }) {
            report(StoryTransfer("内置作品已就绪",1,1))
            return@withContext story
        }
        writer.withLock {
            check(directory.isDirectory || directory.mkdirs()) { "无法创建作品下载目录" }
            val assets = linkedMapOf<String, Pair<String,String>>()
            for (node in story.nodes) {
                assets[node.video] = node.title to "mp4"
                for (obj in node.objects) assets[obj.model] = obj.name to "glb"
            }
            val paths = mutableMapOf<String,String>()
            for ((index, entry) in assets.entries.withIndex()) {
                val (url, info) = entry
                val (label, extension) = info
                val key = MessageDigest.getInstance("SHA-256").digest(url.toByteArray()).joinToString("") { "%02x".format(it) }
                val file = File(directory, "$key.$extension")
                if (!file.isFile || file.length() <= 0 || file.length() != prefs.getLong(key, -1L)) {
                    val base = StoryTransfer(label, index, assets.size)
                    report(base)
                    val con = URI(url).toURL().openConnection() as HttpURLConnection
                    val partial = File(directory, "$key.part")
                    try {
                        con.instanceFollowRedirects = false
                        con.connectTimeout = 12000
                        con.readTimeout = 30000
                        con.setRequestProperty("Accept-Encoding", "identity")
                        check(con.responseCode == 200) { "下载失败 · HTTP ${con.responseCode}" }
                        val type = con.contentType.orEmpty().substringBefore(';')
                        check(if (extension == "glb") type == "model/gltf-binary" else type.startsWith("video/")) { "资源格式不正确" }
                        val expected = con.contentLengthLong
                        val limit = (if (extension == "glb") 256L else 512L) * 1024 * 1024
                        check(expected <= limit) { "资源超过下载上限" }
                        if (expected > 0) check(directory.usableSpace > expected) { "本地储存空间不足" }
                        var total = 0L
                        var lastUpdate = 0L
                        con.inputStream.use { input -> partial.outputStream().buffered().use { output ->
                            val buffer = ByteArray(65536)
                            while (true) {
                                ensureActive()
                                val n = input.read(buffer)
                                if (n < 0) break
                                total += n
                                check(total <= limit) { "资源超过下载上限" }
                                output.write(buffer, 0, n)
                                val now = android.os.SystemClock.elapsedRealtime()
                                if (now - lastUpdate >= 160) {
                                    report(base.copy(received = total, length = expected))
                                    lastUpdate = now
                                }
                            }
                        } }
                        ensureActive()
                        check(total > 0 && (expected < 0 || total == expected)) { "下载中断，请重试" }
                        check(partial.renameTo(file)) { "保存资源失败，请检查储存空间" }
                        check(prefs.edit().putLong(key, total).commit()) { "无法记录下载状态" }
                    } finally { con.disconnect(); partial.delete() }
                }
                paths[url] = file.toURI().toString()
                report(StoryTransfer(label, index + 1, assets.size, length = 1))
            }
            story.copy(nodes = story.nodes.map { node ->
                node.copy(video = paths.getValue(node.video), objects = node.objects.map { it.copy(model = paths.getValue(it.model)) })
            })
        }
    }
}
