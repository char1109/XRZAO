package com.chaer.rumeng.data

import com.chaer.rumeng.domain.*
import java.net.HttpURLConnection
import java.net.URI
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class StoryCard(val id: String, val title: String, val description: String, val cover: String? = null,
    val projection: String? = null)

internal fun readSceneObject(json:JSONObject,model:String):SceneObject {
    val pos=json.getJSONArray("position")
    return SceneObject(json.getString("assetKey"),json.getString("name"),model,
        CardPosition(pos.getDouble(0).toFloat(),pos.getDouble(1).toFloat(),pos.getDouble(2).toFloat()),
        json.getString("anchor"),json.getDouble("sizeMeters").toFloat(),json.getDouble("yawDegrees").toFloat(),
        json.getString("interaction"),if(json.isNull("targetSceneId"))null else json.getString("targetSceneId"))
}

class StoryRepository(val base: String, private val metadata: android.content.SharedPreferences? = null) {
    init { require(URI(base).scheme in listOf("http", "https") && URI(base).host != null) }
    fun media(path: String): String {
        val origin = URI(base.trimEnd('/') + "/")
        val result = origin.resolve(path)
        require(result.scheme == origin.scheme && result.authority == origin.authority) { "媒体地址不属于当前服务器" }
        val resolved = result.toString()
        return if (result.path.endsWith("/experience.php") &&
            result.query?.startsWith("action=media&") == true)
            resolved + "&playback=spatial" else resolved
    }
    private suspend fun get(query: String): String = withContext(Dispatchers.IO) {
        val connection = URI(media("experience.php?$query")).toURL().openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 12000
            connection.readTimeout = 20000
            check(connection.responseCode == 200) { "服务器返回 ${connection.responseCode}" }
            connection.inputStream.bufferedReader().use { it.readText() }.also {
                metadata?.edit()?.putString("$base|$query", it)?.apply()
            }
        } catch (error: java.io.IOException) {
            metadata?.getString("$base|$query", null) ?: throw error
        } finally { connection.disconnect() }
    }
    suspend fun gallery(): List<StoryCard> {
        val rows = JSONArray(get("action=gallery"))
        return (0 until rows.length()).map { i -> rows.getJSONObject(i).let { row ->
            val cover = if(row.isNull("cover")) null else row.optString("cover").takeIf{it.isNotBlank()}?.let{media(it)}
            StoryCard(row.getString("id"),row.getString("title"),row.optString("description"),cover,row.optString("projection"))
        } }.filter { it.projection == "180-eq" }
    }
    suspend fun story(id: String): Story {
        require(id.matches(Regex("[a-f0-9]{24}")))
        val root = JSONObject(get("action=manifest&story=$id"))
        val rows = root.getJSONArray("nodes")
        val nodes = (0 until rows.length()).map { i ->
            val row = rows.getJSONObject(i)
            val system = row.optJSONObject("system") ?: JSONObject()
            val options = row.optJSONArray("choices") ?: JSONArray()
            Node(row.getString("id"),row.getString("title"),media(row.getString("video")),
                SystemInfo(system.optString("role"),system.optString("npc"),system.optString("task")),
                (0 until options.length()).map { j -> options.getJSONObject(j).let { Choice(it.getString("label"),it.getString("target"),it.optInt("affinityDelta")) } },
                row.optJSONArray("objects")?.let { objects -> (0 until objects.length()).map { index ->
                    val obj=objects.getJSONObject(index);readSceneObject(obj,media(obj.getString("model")))
                } }.orEmpty())
        }
        val projection = root.optString("projection", "180-eq")
        val eyes = root.optString("eyes", "mono")
        require(projection == "180-eq" && eyes in setOf("mono","stereo")) { "此作品不是支持的单眼或左右双眼180°等距柱状格式。" }
        return Story(root.getString("id"),root.getString("title"),root.getString("entry"),nodes,root.optBoolean("testMode"),projection,eyes)
    }
}
