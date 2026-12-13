package com.chaer.rumeng.data
import android.content.Context
import android.content.SharedPreferences
import com.chaer.rumeng.domain.*
import org.json.JSONArray
import org.json.JSONObject

/** Complete snapshots preserve new/deleted nodes, not just remote layout overrides. */
class SpaceProjectStore(private val prefs:SharedPreferences){
 companion object {
  fun forServer(context: Context, server: String) =
   SpaceProjectStore(context.getSharedPreferences("spacechar-projects-" + server.hashCode(), Context.MODE_PRIVATE))
 }
 fun delete(id:String){
  val edit = prefs.edit().remove("project:$id").remove("opened:$id")
  if (prefs.getString("recent-project", null) == id) edit.remove("recent-project")
  check(edit.commit()){"项目删除失败"}
 }
 fun recentList(): List<Pair<String,String>> {
  val last = prefs.getString("recent-project", null)
  return list().sortedByDescending { (id, _) ->
   if (id == last) Long.MAX_VALUE else prefs.getLong("opened:$id", 0L)
  }
 }
 fun recent(): Pair<String, String>? {
  val projects = list()
  val id = prefs.getString("recent-project", null)
  return projects.firstOrNull { it.first == id } ?: projects.singleOrNull()
 }
 fun markOpened(id: String) {
  if (prefs.contains("project:$id")) prefs.edit().putString("recent-project", id).putLong("opened:$id", System.currentTimeMillis()).apply()
 }
 fun list():List<Pair<String,String>> = prefs.all.filterKeys{it.startsWith("project:")}.mapNotNull{(key,value)->runCatching{key.removePrefix("project:") to JSONObject(value as String).getString("title")}.getOrNull()}.sortedBy{it.second}
  fun save(p:SpaceProject){
  val cards = JSONArray()
  p.cards.forEach { card ->
   cards.put(JSONObject()
    .put("id", card.id).put("title", card.title).put("kind", card.kind.name)
    .put("video", card.video).put("image", card.image)
    .put("sourceCard", card.sourceCard).put("attachedTo", card.attachedTo)
    .put("interaction", card.interaction).put("propAssetId", card.propAssetId)
    .put("agentRole", card.agentRole)
    .put("x", card.position.x).put("y", card.position.y).put("z", card.position.z))
  }
  val edges=JSONArray();p.edges.forEach{edges.put(JSONObject().put("source",it.source).put("target",it.target).put("label",it.label))}
  val value=JSONObject().put("id",p.id).put("title",p.title).put("revision",p.revision).put("entry",p.entry).put("projection",p.projection.name).put("cards",cards).put("edges",edges).put("idea",p.idea).put("duration",p.duration)
  value.put("creation", p.creation)
  check(prefs.edit().putString("project:${p.id}",value.toString()).putString("recent-project",p.id).putLong("opened:${p.id}",System.currentTimeMillis()).commit()){"项目保存失败"}
 }
 fun load(id:String):SpaceProject?{val raw=prefs.getString("project:$id",null)?:return null;val v=JSONObject(raw);val cards=v.getJSONArray("cards");val edges=v.getJSONArray("edges")
  return SpaceProject(v.getString("id"),v.getString("title"),v.optLong("revision"),if(v.isNull("entry"))null else v.getString("entry"),Projection.valueOf(v.getString("projection")),
   (0 until cards.length()).map { index ->
    val card = cards.getJSONObject(index)
    SpaceCard(
     id = card.getString("id"),
     kind = CardKind.valueOf(card.getString("kind")),
     title = card.getString("title"),
     position = CardPosition(card.getDouble("x").toFloat(), card.getDouble("y").toFloat(), card.getDouble("z").toFloat()),
     video = if (card.isNull("video")) null else card.getString("video"),
     image = if (card.isNull("image")) null else card.getString("image"),
     sourceCard = if (card.isNull("sourceCard")) null else card.getString("sourceCard"),
     attachedTo = if (card.isNull("attachedTo")) null else card.getString("attachedTo"),
     interaction = card.optString("interaction", "抓取"),
     propAssetId = if (card.isNull("propAssetId")) null else card.getString("propAssetId"),
     agentRole = if (card.isNull("agentRole")) null else card.getString("agentRole"),
    )
   },
   (0 until edges.length()).map{edges.getJSONObject(it).let{e->StoryEdge(e.getString("source"),e.getString("target"),e.getString("label"))}},v.optString("idea"),v.optString("duration"),if(v.isNull("creation"))null else v.getString("creation"))
 }
}
