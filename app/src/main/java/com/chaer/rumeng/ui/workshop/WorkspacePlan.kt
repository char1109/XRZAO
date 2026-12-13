package com.chaer.rumeng.ui.workshop

import com.chaer.rumeng.domain.*
import org.json.JSONArray
import org.json.JSONObject

internal fun JSONObject.rows(key: String): List<JSONObject> {
    val array = optJSONArray(key) ?: return emptyList()
    return (0 until array.length()).mapNotNull { array.optJSONObject(it) }
}

internal fun JSONObject.refIds(): List<String> {
    val refs = optJSONArray("references") ?: return emptyList()
    return (0 until refs.length()).map { refs.getString(it) }
}

internal fun SpaceProject.plan() = creation?.let { runCatching { JSONObject(it) }.getOrNull() } ?: JSONObject()
internal fun SpaceProject.assetCard(asset: JSONObject): SpaceCard? =
    cards.firstOrNull { it.id == asset.optString("workbenchCardId", "reference-" + asset.optString("id")) && it.image != null }

internal fun workspaceFromReview(id: String, idea: String, review: JSONObject): SpaceProject {
    val shots = review.rows("shots")
    require(shots.isNotEmpty()) { "缺少剧本节点" }
    val plan = JSONObject().put("script", JSONObject().put("outline", review.optString("outline")).put("shots", JSONArray(shots)))
        .put("assets", review.optJSONArray("assets") ?: review.getJSONArray("assetPlans"))
        .put("shots", review.getJSONArray("storyboardPlans")).put("models3d", review.optJSONArray("models3d"))
        .put("modelConfigured",review.optBoolean("modelConfigured"))
        .put("automatic",review.optBoolean("automatic")).put("job",review.optString("job")).put("published",review.optBoolean("published"))
        .put("guest", review.optBoolean("guest"))
        .put("reviewPending", review.optBoolean("reviewPending"))
        .put("workMessage", review.optString("workMessage"))
        .put("offline",review.optBoolean("offline"))
        .put("bundledVersion",review.optString("bundledVersion"))
        .put("brief", review.optJSONObject("brief")).put("requirements", review.optJSONObject("requirements"))
    val cards = shots.mapIndexed { i, shot ->
        SpaceCard(shot.getString("id"), CardKind.SCENE, shot.getString("title"), nodePosition(if (review.optBoolean("automatic")) i % 5 else i),
            image=shot.optString("imageFile").takeIf(String::isNotBlank),video=shot.optString("videoFile").takeIf(String::isNotBlank))
    } + plan.rows("assets").filter { !it.isNull("image") }.map {
        SpaceCard("reference-" + it.getString("id"), CardKind.REFERENCE, it.getString("name"),
            image = it.getString("image"), agentRole = it.getString("kind"))
    }
    val edges = shots.flatMap { shot -> shot.rows("choices").map { StoryEdge(shot.getString("id"), it.getString("target"), it.getString("label")) } }
    return SpaceProject(id, review.getString("title"), entry = cards.first().id, cards = cards, edges = edges, idea = idea, creation = plan.toString())
}

internal fun nodePosition(i: Int) = if (i == 0) CardPosition(0f, 1.94f, -2.3f)
    else CardPosition(((i - 1) % 3 - 1) * .72f, 1.53f - ((i - 1) / 3) * .43f, -2.3f)

internal fun SpaceProject.placedObjects(node:String):List<SceneObject> = plan().rows("models3d")
    .filter { it.optString("sceneId")==node && !it.isNull("model") }
    .map { com.chaer.rumeng.data.readSceneObject(it,it.getString("model")) }
