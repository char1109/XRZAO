package com.chaer.rumeng.content

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chaer.rumeng.domain.Choice
import com.chaer.rumeng.ui.XrButton
import com.chaer.rumeng.ui.XrButtonTone
import com.chaer.rumeng.ui.XrColors
import com.chaer.rumeng.ui.xrSurface
import com.pico.spatial.ui.design.Text

@Composable
fun StoryDecisionPanel(
    ending: Boolean,
    choices: List<Choice>,
    onChoose: (Int) -> Unit,
    onReplay: () -> Unit,
    onExit: () -> Unit,
    exitLabel: String = "返回作品库",
    propAction: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier = Modifier.fillMaxWidth().xrSurface(radius = 24.dp).padding(28.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Text(
            text = when {
                ending -> "故事结束"
                choices.size == 1 && propAction == null -> "下一幕"
                else -> "选择下一步"
            },
            modifier = Modifier.semantics { heading() },
            color = XrColors.Ink,
            fontSize = 28.sp,
            fontWeight = FontWeight.SemiBold,
        )
        if (ending) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                XrButton(exitLabel, onExit, modifier = Modifier.weight(1f).heightIn(min = 64.dp))
                XrButton(
                    "重新播放", onReplay,
                    modifier = Modifier.weight(1f).heightIn(min = 64.dp),
                    tone = XrButtonTone.Primary,
                )
            }
        } else {
            propAction?.invoke()
            choices.forEachIndexed { index, choice ->
                XrButton(
                    choice.label, { onChoose(index) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
                    tone = if (choices.size == 1 && propAction == null) XrButtonTone.Primary else XrButtonTone.Secondary,
                    maxLines = 2,
                )
            }
        }
    }
}
