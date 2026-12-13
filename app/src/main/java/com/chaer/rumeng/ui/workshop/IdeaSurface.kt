package com.chaer.rumeng.ui.workshop

import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.design.TextField
import com.pico.spatial.ui.design.TextFieldDefaults

@Composable
internal fun IdeaSurface(
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    TextField(
        value = value,
        onValueChange = onChange,
        modifier = modifier.heightIn(min = 64.dp).semantics { contentDescription = "创作想法" },
        placeholder = {
            Text("说一句，或写下你的想法…", fontSize = 22.sp)
        },
        enabled = enabled,
        singleLine = true,
        textStyle = PicoTheme.typography.bodyMedium.copy(fontSize = 23.sp),
        colors = TextFieldDefaults.textFieldColors(
            textColor = Color(0xFFF4F7FF),
            backgroundColor = Color.Transparent,
            focusedColor = Color.Transparent,
            placeholderColor = Color(0xFFB4BED8),
            errorColor = Color(0xFFFFB9AD),
        ),
    )
}
