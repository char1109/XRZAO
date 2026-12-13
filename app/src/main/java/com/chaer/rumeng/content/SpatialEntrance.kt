package com.chaer.rumeng.content

import androidx.compose.runtime.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.design.Text
import kotlinx.coroutines.delay

/** A finite entrance: never changes the viewer pose or persists animated positions. */
@Composable private fun entranceState(delayMs:Long, durationMs:Long):State<Float> {
    val progress = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(delayMs, durationMs) {
        delay(delayMs)
        val start=withFrameNanos { it }
        do {
            val elapsed=withFrameNanos { it }-start
            val t=(elapsed/(durationMs*1_000_000f)).coerceIn(0f,1f)
            progress.floatValue=1f-(1f-t)*(1f-t)*(1f-t)
        } while(t<1f)
    }
    return progress
}

@Composable internal fun entranceProgress(delayMs:Long=0, durationMs:Long=260):Float =
    entranceState(delayMs,durationMs).value

@Composable internal fun SpatialEntrance(delayMs:Long=0, durationMs:Long=260, content:@Composable ()->Unit) {
    val progress=entranceState(delayMs,durationMs)
    val visible by remember(progress) { derivedStateOf { progress.value > 0f } }
    // Do not mount invisible input targets while waiting for their entrance.
    if(visible) Box(Modifier.graphicsLayer {
        val p=progress.value
        alpha=p
        scaleX=.97f+.03f*p
        scaleY=.97f+.03f*p
        translationY=18f*(1f-p)
    }) { content() }
}

@Composable internal fun StartupSignature() {
    val p=entranceProgress(durationMs=1000)
    Box(Modifier.width(560.dp).height(230.dp).graphicsLayer{alpha=p},contentAlignment=Alignment.Center) {
        Column(Modifier.fillMaxWidth().border(1.dp,Brush.horizontalGradient(listOf(Color.Transparent,Color(0x668ED9EC),Color.Transparent)),RoundedCornerShape(28.dp))
            .background(Brush.verticalGradient(listOf(Color(0xD01B2837),Color(0xC00B121C))),RoundedCornerShape(28.dp)).padding(38.dp),
            horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(16.dp)) {
            Text("X R Z A O",fontSize=36.sp,color=Color(0xFFF1F5FA))
            Text("在空间里，展开你的想象",fontSize=14.sp,color=Color(0xFF9EAFBF))
            Box(Modifier.width((160*p).dp).height(1.dp).background(Brush.horizontalGradient(listOf(Color.Transparent,Color(0xFFA4E5F1),Color.Transparent))))
        }
    }
}
