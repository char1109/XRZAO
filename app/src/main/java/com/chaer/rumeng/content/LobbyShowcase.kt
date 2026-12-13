package com.chaer.rumeng.content

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chaer.rumeng.domain.Phase
import com.chaer.rumeng.domain.Story
import com.chaer.rumeng.domain.StorySession
import com.chaer.rumeng.ui.XrButton
import com.chaer.rumeng.ui.XrButtonTone
import com.chaer.rumeng.ui.XrColors
import com.chaer.rumeng.ui.xrSurface
import com.pico.spatial.ui.design.Text

internal data class ShowcaseOption(val title: String, val target: String? = null, val receipt: String? = null)

internal data class LobbyShowcase(
    val title: String,
    val openingNodeId: String,
    val preview: String,
    val instruction: String,
    val model: ShowcaseModel,
    val left: ShowcaseOption,
    val right: ShowcaseOption,
    val placement: ShowcasePlacementConfig = ShowcasePlacementConfig(),
) {
    fun option(side: ShowcaseSide) = if (side == ShowcaseSide.Left) left else right
}

private val emperor = LobbyShowcase(
    title = "今日御旨",
    openingNodeId = "af53ab939d912930898a9f36",
    preview = "手持玉玺盖印，定下今日行程",
    instruction = "伸手带动玉玺，对准请帖或奏疏，抬一下再按下盖印。",
    model = ShowcaseModel.ImperialSeal,
    left = ShowcaseOption("移驾赏舞", target = "99f80ee4fca100bf46676d50"),
    right = ShowcaseOption("上朝听政", target = "feea1bf3a7e5f28c201f864c"),
    placement = ShowcasePlacementConfig(mode = ShowcasePlacementMode.HandPress, confirmRadiusMeters = .072f),
)

private val executive = LobbyShowcase(
    title = "总裁签批",
    openingNodeId = "df19de2c43ddf0bd702a832e",
    preview = "翻开签批夹，审阅预算后决定签发或退回复核",
    instruction = "翻开签批夹，先看看这份预算。",
    model = ShowcaseModel.Portfolio,
    left = ShowcaseOption("签发", receipt = "已签发。助理将安排开工，并在例会上汇报进度。"),
    right = ShowcaseOption("退回复核", receipt = "已退回复核。助理将补充增项明细和风险评估，再呈交签批。"),
    placement = ShowcasePlacementConfig(mode = ShowcasePlacementMode.HandFollow, dwellMillis = 850L, confirmRadiusMeters = .077f),
)

private val commander = LobbyShowcase(
    title = "帐前军令",
    openingNodeId = "c36d6a1953129891a270f8e1",
    preview = "虎符随手移动，停在令台上下达军令",
    instruction = "伸手带动虎符，对准令台内圈，停一拍后下令。",
    model = ShowcaseModel.TigerTally,
    left = ShowcaseOption("带残部突围", target = "ef7f232e9a51e1eb55e25396"),
    right = ShowcaseOption("留下稳住阵线", target = "8bd0b60f5cee9f4758efea6b"),
    placement = ShowcasePlacementConfig(mode = ShowcasePlacementMode.HandFollow, dwellMillis = 900L),
)

internal fun lobbyShowcase(session: StorySession): LobbyShowcase? {
    val current = session.current ?: return null
    if (current.id != session.story.entry) return null
    val showcase = lobbyShowcase(session.story) ?: return null
    val requiredPhase = if (showcase.left.target == null) Phase.ENDING else Phase.CHOOSING
    return showcase.takeIf { session.phase == requiredPhase }
}

internal fun lobbyShowcase(story: Story): LobbyShowcase? {
    val entry = story.nodes.firstOrNull { it.id == story.entry } ?: return null
    val showcase = when (story.id) {
        "1c1406a720fd6a693df07501" -> emperor
        "6d2225e597417c3e058065d4" -> commander
        "463c3e93a4c7e4c31e8489ff" -> {
            return executive.takeIf { story.nodes.size == 1 && entry.choices.isEmpty() }
        }
        else -> return null
    }
    val expectedTargets = setOf(showcase.left.target, showcase.right.target)
    return showcase.takeIf {
        entry.choices.size == 2 && entry.choices.map { choice -> choice.target }.toSet() == expectedTargets
    }
}

internal fun workbenchShowcase(session: StorySession, hasAuthoredProp: Boolean): LobbyShowcase? {
    if (hasAuthoredProp || session.phase != Phase.CHOOSING) return null
    val showcase = lobbyShowcase(session) ?: return null
    val opening = session.current?.takeIf { it.id == showcase.openingNodeId } ?: return null
    val left = opening.choices.firstOrNull { it.target == showcase.left.target } ?: return null
    val right = opening.choices.firstOrNull { it.target == showcase.right.target } ?: return null
    return showcase.copy(
        left = showcase.left.copy(title = left.label),
        right = showcase.right.copy(title = right.label),
    )
}

@Composable
internal fun ShowcaseGuide(
    showcase: LobbyShowcase,
    status: String,
    onExit: () -> Unit,
    exitLabel: String = "返回作品库",
) {
    Column(
        Modifier.widthIn(max = 500.dp).fillMaxWidth().xrSurface(radius = 18.dp)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                showcase.title, Modifier.semantics { heading() }, color = XrColors.Ink,
                fontSize = 22.sp, fontWeight = FontWeight.SemiBold,
            )
            XrButton(exitLabel, onExit, tone = XrButtonTone.Quiet)
        }
        Text(status.ifBlank { showcase.instruction }, color = XrColors.Muted, fontSize = 17.sp, lineHeight = 25.sp)
    }
}

@Composable
internal fun ShowcasePanel(
    showcase: LobbyShowcase,
    status: String,
    assistedSide: ShowcaseSide?,
    result: ShowcaseOption?,
    onAssist: (ShowcaseSide) -> Unit,
    onReplay: () -> Unit,
    onExit: () -> Unit,
    exitLabel: String,
) {
    if (showcase.placement.followsHand && result == null) {
        ShowcaseGuide(showcase, status, onExit, exitLabel)
        return
    }

    Column(
        Modifier.fillMaxWidth().xrSurface(radius = 24.dp).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            result?.title ?: showcase.title,
            Modifier.semantics { heading() },
            color = XrColors.Ink,
            fontSize = 28.sp,
            fontWeight = FontWeight.SemiBold,
        )
        if (result != null) {
            Text(result.receipt.orEmpty(), color = XrColors.Accent, fontSize = 19.sp, lineHeight = 29.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                XrButton(exitLabel, onExit, Modifier.weight(1f))
                XrButton("重新播放", onReplay, Modifier.weight(1f), tone = XrButtonTone.Primary)
            }
        } else {
            Text(status.ifBlank { showcase.instruction }, color = XrColors.Muted, fontSize = 18.sp, lineHeight = 26.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                XrButton(
                    "左侧 · ${showcase.left.title}", { onAssist(ShowcaseSide.Left) },
                    Modifier.weight(1f).heightIn(min = 60.dp),
                    enabled = assistedSide == null, maxLines = 2,
                )
                XrButton(
                    "右侧 · ${showcase.right.title}", { onAssist(ShowcaseSide.Right) },
                    Modifier.weight(1f).heightIn(min = 60.dp),
                    enabled = assistedSide == null, maxLines = 2,
                )
            }
            XrButton(exitLabel, onExit, tone = XrButtonTone.Quiet)
        }
    }
}

@Composable
internal fun ShowcaseFloatingChoice(title: String, active: Boolean, enabled: Boolean, onClick: () -> Unit) {
    XrButton(
        title, onClick,
        Modifier.width(220.dp).heightIn(min = 48.dp, max = 52.dp)
            .semantics { if (active) stateDescription = "确认中" },
        enabled = enabled,
        tone = if (active) XrButtonTone.Primary else XrButtonTone.Secondary,
    )
}
