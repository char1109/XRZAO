package com.chaer.rumeng.ui.workshop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chaer.rumeng.content.WorkbenchButton
import com.chaer.rumeng.content.WorkbenchColors
import com.chaer.rumeng.content.WorkbenchHeading
import com.chaer.rumeng.ui.XrButtonTone
import com.pico.spatial.ui.design.Text
import org.json.JSONObject

@Composable
internal fun CreationPlanDetails(value: JSONObject, creation: OneLineCreation, unchanged: Boolean) {
    if (value.isNull("planSignature") || !value.has("planSignature")) return
    var section by remember { mutableStateOf("参考资产") }
    WorkbenchHeading("Agent协作方案")
    Text("以下是已规划的提示词与展示方式，尚未生成媒体。", color = WorkbenchColors.Muted, fontSize = 16.sp)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (label in listOf("参考资产", "节点分镜", "3D展示"))
            WorkbenchButton(label, { section = label }, selected = section == label)
    }
    val assets = value.getJSONArray("assetPlans")
    val shots = value.getJSONArray("shots")
    fun nodeName(id: String) = (0 until shots.length()).map { shots.getJSONObject(it) }
        .firstOrNull { it.optString("id") == id }?.optString("title") ?: id
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        when (section) {
            "参考资产" -> for (i in 0 until assets.length()) {
                val asset = assets.getJSONObject(i)
                val kind = when (asset.optString("kind")) { "characters" -> "角色"; "scenes" -> "场景"; else -> "道具" }
                WorkbenchHeading("$kind · ${asset.optString("name")}")
                Text(asset.optString("description"), color = WorkbenchColors.Ink, fontSize = 16.sp)
                PlanPrompt("参考图提示词", asset.optString("prompt"))
            }
            "节点分镜" -> {
                val rows = value.getJSONArray("storyboardPlans")
                for (i in 0 until rows.length()) {
                    val row = rows.getJSONObject(i)
                    WorkbenchHeading(nodeName(row.getString("id")))
                    Text(row.optString("description"), color = WorkbenchColors.Ink, fontSize = 16.sp)
                    val refs = row.getJSONArray("references")
                    val names = (0 until refs.length()).map { index ->
                        val id = refs.getString(index)
                        (0 until assets.length()).map { assets.getJSONObject(it) }
                            .firstOrNull { it.optString("id") == id }?.optString("name") ?: id
                    }
                    Text("引用：" + names.joinToString("、"), color = WorkbenchColors.Accent, fontSize = 16.sp)
                    Text("连续性：" + row.optString("continuity"), color = WorkbenchColors.Muted, fontSize = 16.sp)
                    PlanPrompt("180°分镜提示词", row.optString("imagePrompt180"))
                    PlanPrompt("180°视频提示词", row.optString("videoPrompt180"))
                }
            }
            else -> {
                val models = value.getJSONArray("models3d")
                if (models.length() == 0) Text("本故事暂不需要3D道具。", color = WorkbenchColors.Muted)
                for (i in 0 until models.length()) {
                    val model = models.getJSONObject(i)
                    val key = model.getString("assetKey")
                    WorkbenchHeading(model.optString("name"))
                    Text(model.optString("displayIntent"), color = WorkbenchColors.Ink, fontSize = 16.sp)
                    Text("所属节点：${nodeName(model.getString("sceneId"))}\n" +
                        "位置（米）：${model.getJSONArray("position")} · 尺寸：${model.optDouble("sizeMeters")}米\n" +
                        "朝向：${model.optDouble("yawDegrees")}° · 交互：${model.optString("interaction")}",
                        color = WorkbenchColors.Muted, fontSize = 16.sp)
                    if (!model.isNull("targetSceneId")) Text("触发后：${nodeName(model.getString("targetSceneId"))}",
                        color = WorkbenchColors.Accent, fontSize = 16.sp)
                    PlanPrompt("3D模型生成提示词", model.optString("modelPrompt"))
                    val configured = value.optBoolean("modelConfigured")
                    if (!configured) Text("后台尚未配置Tripo，方案已保留。", color = WorkbenchColors.Muted, fontSize = 16.sp)
                    if (!unchanged) Text("剧本已修改，请先确认方案，重新同步Agent设定。", color = WorkbenchColors.Muted, fontSize = 16.sp)
                    WorkbenchButton("确认生成3D（使用额度）", {
                        creation.generateModel(key, value.getString("planSignature"))
                    }, enabled = configured && unchanged && !creation.modelBusy)
                    creation.modelMessages[key]?.let { Text(it, color = WorkbenchColors.Accent, fontSize = 16.sp) }
                }
            }
        }
    }
}

@Composable
internal fun PlanPrompt(title: String, prompt: String) {
    if (prompt.isBlank()) return
    var expanded by remember(title, prompt) { mutableStateOf(false) }
    WorkbenchButton(if (expanded) "收起$title" else "查看$title", { expanded = !expanded }, tone = XrButtonTone.Quiet)
    if (expanded) Text(prompt, color = WorkbenchColors.Ink, fontSize = 16.sp, lineHeight = 24.sp)
}
