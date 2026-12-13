package com.chaer.rumeng.data

import android.content.Context
import com.chaer.rumeng.domain.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Bundled review materials are copied locally so media players can use file URIs. */
internal object OfflineContent {
    private fun text(context: Context, name: String) =
        context.assets.open("offline/$name.json").bufferedReader().use { it.readText() }

    private fun media(context: Context, name: String): String {
        require(name.matches(Regex("[a-f0-9]{64}\\.(png|jpg|webp|mp4|glb)")))
        val directory = File(context.filesDir, "bundled-media")
        check(directory.isDirectory || directory.mkdirs())
        val file = File(directory, name)
        val expected = JSONObject(text(context,"files")).getJSONObject(name).getLong("size")
        if (!file.isFile || file.length() != expected) {
            val partial = File.createTempFile("bundled-", ".part", directory)
            try {
                context.assets.open("offline/media/$name").use { input ->
                    partial.outputStream().use { output -> input.copyTo(output) }
                }
                check(partial.length() == expected) { "内置素材未完整解包" }
                check(partial.renameTo(file)) { "无法准备内置素材" }
            } finally { partial.delete() }
        }
        return file.toURI().toString()
    }

    fun review(context: Context): JSONObject {
        val review = JSONObject(text(context, "review"))
        for ((key, field) in listOf("assetPlans" to "image", "shots" to "imageFile",
            "shots" to "videoFile", "models3d" to "model")) {
            val rows = review.optJSONArray(key) ?: continue
            for (i in 0 until rows.length()) {
                val row = rows.getJSONObject(i)
                if (!row.isNull(field) && row.optString(field).isNotBlank())
                    row.put(field, media(context, row.getString(field)))
            }
        }
        return review
    }

    fun gallery(context: Context): List<StoryCard> {
        val rows = JSONArray(text(context, "gallery"))
        return (0 until rows.length()).map { index ->
            val row = rows.getJSONObject(index)
            StoryCard(row.getString("id"), row.getString("title"), row.optString("description"),
                row.optString("cover").takeIf { !row.isNull("cover") && it.isNotBlank() }?.let { media(context,it) },
                row.getString("projection"))
        }
    }

    fun story(context: Context, id: String): Story? {
        val stories = JSONArray(text(context, "stories"))
        val root = (0 until stories.length()).map { stories.getJSONObject(it) }
            .firstOrNull { it.getString("id") == id } ?: return null
        val rows = root.getJSONArray("nodes")
        val nodes = (0 until rows.length()).map { index ->
            val row = rows.getJSONObject(index)
            val choices = row.optJSONArray("choices") ?: JSONArray()
            val system = row.optJSONObject("system") ?: JSONObject()
            val objects = row.optJSONArray("objects") ?: JSONArray()
            Node(row.getString("id"),row.getString("title"),media(context,row.getString("video")),
                SystemInfo(system.optString("role"),system.optString("npc"),system.optString("task")),
                (0 until choices.length()).map { i -> choices.getJSONObject(i).let {
                    Choice(it.getString("label"),it.getString("target"),it.optInt("affinityDelta"))
                } },
                (0 until objects.length()).map { i -> objects.getJSONObject(i).let {
                    readSceneObject(it,media(context,it.getString("model")))
                } })
        }
        return Story(id,root.getString("title"),root.getString("entry"),nodes,
            root.optBoolean("testMode"),root.optString("projection","180-eq"),root.optString("eyes","mono"))
    }
}
