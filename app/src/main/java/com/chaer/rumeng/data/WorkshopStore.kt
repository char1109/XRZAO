package com.chaer.rumeng.data

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class CreationDraft(val id:String=UUID.randomUUID().toString(),val idea:String="",val title:String="",val outline:String="",val projection:String="180-eq",val duration:String="",val reference:String="")

class WorkshopStore(private val prefs:SharedPreferences){
 fun list():List<CreationDraft>{
  val rows=JSONArray(prefs.getString("drafts","[]"))
  return (0 until rows.length()).map{rows.getJSONObject(it).let{r->CreationDraft(r.getString("id"),r.optString("idea"),r.optString("title"),r.optString("outline"),r.optString("projection","180-eq"),r.optString("duration"),r.optString("reference"))}}
 }
 fun save(draft:CreationDraft){
  write(listOf(draft)+list().filter{it.id!=draft.id})
 }
 fun delete(id:String){write(list().filter{it.id!=id})}
 private fun write(drafts:List<CreationDraft>){
  val rows=JSONArray()
  drafts.forEach{d->rows.put(JSONObject().put("id",d.id).put("idea",d.idea).put("title",d.title).put("outline",d.outline).put("projection",d.projection).put("duration",d.duration).put("reference",d.reference))}
  check(prefs.edit().putString("drafts",rows.toString()).commit()){"本地存储失败，请重试"}
 }
}

fun draftImagePrompt(d:CreationDraft):String {
 val projection="前方180°×180°半球全景，单眼等距柱状投影，严格1:1比例。左右边缘代表不同方向，不强行首尾拼接。非圆形鱼眼，不添加黑角；输出模型支持的最高分辨率。"
 return "生成真正用于全景播放器的图像。\n技术要求：$projection\n整张图来自同一个固定观察点，视线离地约1.6米。地平线水平且位于垂直中部附近。顶部为连续天空或合理顶面，底部为连续地面，人物面部远离边缘和极点。第一人称仅表示观看位置，不出现观看者身体。\n场景内容：${d.idea}\n创作备注：${d.outline}\n保持自然尺度、统一光源和真实支撑关系。四周空间完整连贯。不要出现文字、水印、边框、相机、三脚架、拼贴分割线、重复人物。不要输出小行星图、立方体展开图或普通超广角照片。最终仅输出一张全景图。\n说明：这是项目规则草稿，仍需按具体场景和生成模型调整；比例不能保证投影或无缝正确。"
}
