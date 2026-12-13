package com.chaer.rumeng.ui.workshop

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chaer.rumeng.content.WorkbenchButton
import com.chaer.rumeng.content.WorkbenchColors
import com.chaer.rumeng.content.WorkbenchField
import com.chaer.rumeng.content.WorkbenchHeading
import com.chaer.rumeng.ui.XrButtonTone
import com.pico.spatial.ui.design.Text
import com.chaer.rumeng.ui.library.components.StoryArtwork
import org.json.JSONObject

@Composable
internal fun OneLineReviewPanel(creation: OneLineCreation) {
    var draft by remember(creation.reviewDraft) { mutableStateOf(creation.reviewDraft.orEmpty()) }
    val value = remember(draft) { runCatching { JSONObject(draft) }.getOrNull() }
    if (value == null) {
        Text("剧本尚未完整读取", color = WorkbenchColors.Muted)
        return
    }
    if (value.optString("stage") == "assets") {
        OneLineAssetReviewPanel(value, creation)
        return
    }
    fun update(key: String, text: String) {
        draft = JSONObject(draft).put(key, text).toString()
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(if (value.has("planSignature") && !value.isNull("planSignature")) "创作方案" else "审核剧本",
            color = WorkbenchColors.Ink, fontSize = 24.sp)
        Column(Modifier.fillMaxWidth().height(270.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            WorkbenchHeading("项目名称")
            WorkbenchField(value.optString("title"), { update("title", it) })
            WorkbenchHeading("故事梗概")
            WorkbenchField(value.optString("outline"), { update("outline", it) })
            val shots = value.getJSONArray("shots")
            for (index in 0 until shots.length()) {
                val shot = shots.getJSONObject(index)
                WorkbenchHeading("节点 ${index + 1} · ${shot.optInt("duration")}秒")
                fun edit(key: String, text: String) {
                    val next = JSONObject(draft)
                    next.getJSONArray("shots").getJSONObject(index).put(key, text)
                    draft = next.toString()
                }
                WorkbenchField(shot.optString("title"), { edit("title", it) })
                Text("画面与剧情", color = WorkbenchColors.Muted, fontSize = 16.sp)
                WorkbenchField(shot.optString("description"), { edit("description", it) })
                Text("动作与对白", color = WorkbenchColors.Muted, fontSize = 16.sp)
                WorkbenchField(shot.optString("script"), { edit("script", it) })
                val choices = shot.optJSONArray("choices")
                if (choices != null) for (choice in 0 until choices.length()) {
                    val row = choices.getJSONObject(choice)
                    val target = (0 until shots.length()).map { shots.getJSONObject(it) }
                        .firstOrNull { it.optString("id") == row.optString("target") }
                    Text(row.optString("label") + " → " + target?.optString("title").orEmpty(),
                        color = WorkbenchColors.Accent, fontSize = 16.sp)
                }
            }
            CreationPlanDetails(value, creation, draft == creation.reviewDraft)
        }
        WorkbenchButton("确认剧本，进入空间创作台", { creation.approve(JSONObject(draft).put("operation","workspace").toString()) }, enabled = !creation.modelBusy, tone = XrButtonTone.Primary)
    }
}

@Composable
private fun OneLineAssetReviewPanel(value: JSONObject, creation: OneLineCreation) {
    val assets = value.getJSONArray("assets")
    var selected by remember(value.toString()) { mutableStateOf(0) }
    var enlarged by remember(selected) { mutableStateOf(false) }
    val asset = if (assets.length() > 0) assets.getJSONObject(selected) else null
    var name by remember(asset?.toString()) { mutableStateOf(asset?.optString("name").orEmpty()) }
    var description by remember(asset?.toString()) { mutableStateOf(asset?.optString("description").orEmpty()) }
    var prompt by remember(asset?.toString()) { mutableStateOf(asset?.optString("prompt").orEmpty()) }
    val dirty = asset != null && (name != asset.optString("name") ||
        description != asset.optString("description") || prompt != asset.optString("prompt"))
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("审核参考资产", color = WorkbenchColors.Ink, fontSize = 24.sp)
        Text("确认外观后再生成分镜与视频。重生成只处理当前资产，会使用生成额度。",
            color = WorkbenchColors.Muted, fontSize = 16.sp)
        Column(Modifier.fillMaxWidth().height(270.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (asset == null) Text("没有需要审核的参考资产", color = WorkbenchColors.Muted)
            else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WorkbenchButton("上一项", { selected-- }, enabled = selected > 0 && !dirty)
                    Text("${selected + 1} / ${assets.length()}", color = WorkbenchColors.Ink)
                    WorkbenchButton("下一项", { selected++ }, enabled = selected < assets.length() - 1 && !dirty)
                }
                val kind = when (asset.optString("kind")) {
                    "characters" -> "角色"; "scenes" -> "场景"; else -> "道具"
                }
                WorkbenchHeading("$kind · ${asset.optString("name")} · v${asset.optInt("version", 1)}")
                StoryArtwork(asset.optString("image"), Modifier.fillMaxWidth().height(if (enlarged) 380.dp else 160.dp))
                WorkbenchButton(if (enlarged) "缩小参考图" else "放大参考图", { enlarged = !enlarged })
                Text("名称", color = WorkbenchColors.Muted)
                WorkbenchField(name, { name = it })
                Text("外观设定（后续分镜沿用）", color = WorkbenchColors.Muted)
                WorkbenchField(description, { description = it })
                Text("参考图提示词（用于重生成）", color = WorkbenchColors.Muted)
                WorkbenchField(prompt, { prompt = it })
                if (dirty) Text("修改尚未应用，请重生成查看新外观，或撤销修改。", color = WorkbenchColors.Accent)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WorkbenchButton("重生成当前参考图", {
                        val edit = JSONObject().put("id", asset.getString("id"))
                            .put("name", name).put("description", description).put("prompt", prompt)
                        creation.approve(JSONObject().put("stage", "assets").put("revision", value.getInt("revision"))
                            .put("operation", "regenerate").put("asset", edit).toString())
                    }, enabled = name.isNotBlank() && description.isNotBlank() && prompt.isNotBlank())
                    if (dirty) WorkbenchButton("撤销修改", {
                        name = asset.optString("name"); description = asset.optString("description"); prompt = asset.optString("prompt")
                    })
                }
            }
            CreationPlanDetails(value, creation, !dirty)
        }
        WorkbenchButton("进入空间创作台", creation::openLegacyAssetPlan, enabled = !dirty && asset != null && !creation.modelBusy, tone = XrButtonTone.Primary)
    }
}
