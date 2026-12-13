package com.chaer.rumeng.ui
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import com.pico.spatial.ui.design.Text
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import kotlin.math.sin
import kotlin.math.cos
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow


@Composable internal fun XrStartup(onComplete: () -> Unit) {
    val complete by rememberUpdatedState(onComplete)
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        reveal.animateTo(1f, tween(3200, easing=LinearEasing))
        complete()
    }
    Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val t=reveal.value
            val gather=(t/.38f).coerceIn(0f,1f)
            val disperse=((t-.74f)/.26f).coerceIn(0f,1f)
            val visibility=(t/.12f).coerceIn(0f,1f)*(1f-disperse)
            val cyan=Color(0xFF91F5EF)
            for(i in 0 until 76){
                val angle=i*2.39996f
                val distance=1f-gather+disperse
                val x=center.x+cos(angle)*size.width*(.20f+distance*.25f)
                val y=center.y+sin(angle)*size.height*(.08f+distance*.33f)
                val point=Offset(x,y)
                val tint=if(i%3==0)Color(0xFFB99DFF) else cyan
                val radius=(1f+i%3*.5f).dp.toPx()
                drawCircle(tint.copy(alpha=visibility*.12f),radius*4,point)
                drawCircle(tint.copy(alpha=visibility*.9f),radius,point)
            }
            val sweep=((t-.18f)/.55f).coerceIn(0f,1f)
            if(t in .18f.. .78f){
                val x=size.width*(.16f+.68f*sweep)
                val alpha=sin(sweep*3.14159f).coerceIn(0f,1f)
                drawLine(cyan.copy(alpha=alpha*.13f),Offset(x,center.y-65.dp.toPx()),
                    Offset(x,center.y+65.dp.toPx()),18.dp.toPx())
                drawLine(Color.White.copy(alpha=alpha*.8f),Offset(x,center.y-55.dp.toPx()),
                    Offset(x,center.y+55.dp.toPx()),1.dp.toPx())
            }
        }
        Text("XRZAO",Modifier.graphicsLayer {
            val t=reveal.value
            alpha=(t/.3f).coerceIn(0f,1f)*(1f-((t-.84f)/.16f).coerceIn(0f,1f))
            scaleX=.92f+.08f*(t/.55f).coerceIn(0f,1f)
            scaleY=scaleX
        },color=Color(0xFFE9F6FF),fontSize=116.sp,fontWeight=FontWeight.Bold,
            letterSpacing=18.sp,style=TextStyle(shadow=Shadow(Color(0xAA71DFEE),Offset.Zero,24f)))
    }
}

@Composable internal fun TransferBar(fraction: Float?) {
    val progress = fraction?.takeIf { it.isFinite() }?.coerceIn(0f, 1f)
    val smooth by animateFloatAsState(progress ?: 0f, tween(300), label = "进度")
    val motion by rememberInfiniteTransition(label = "光线").animateFloat(
        0f, 1f, infiniteRepeatable(tween(1250, easing = LinearEasing)), label = "扫光")
    Canvas(Modifier.fillMaxWidth().height(16.dp).semantics {
        progressBarRangeInfo = progress?.let { ProgressBarRangeInfo(it, 0f..1f) } ?: ProgressBarRangeInfo.Indeterminate
    }) {
        val radius = CornerRadius(3.dp.toPx())
        val y = size.height / 2 - 2.dp.toPx()
        val thickness = 4.dp.toPx()
        drawRoundRect(Color(0x553D506C), Offset(0f,y), Size(size.width,thickness), radius)
        val width = size.width * if (progress == null) .26f else smooth
        val left = if (progress == null) (size.width-width)*motion else 0f
        if (width > 0f) {
            drawRoundRect(Color(0x335FE9EF),Offset(left,y-3.dp.toPx()),Size(width,thickness+6.dp.toPx()),radius)
            drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFF8D79F5),Color(0xFF91F5EF),Color.White),
                startX=left,endX=left+width),Offset(left,y),Size(width,thickness),radius)
            drawCircle(Color(0x4491F5EF),6.dp.toPx(),Offset(left+width,size.height/2))
            drawCircle(Color.White,2.dp.toPx(),Offset(left+width,size.height/2))
        }
    }
}

@Composable internal fun XrLoading(label: String, fraction: Float? = null) {
    val progress=fraction?.takeIf { it.isFinite() }?.coerceIn(0f,1f)
    val smooth by animateFloatAsState(progress ?: 0f,tween(350),label="环形进度")
    val rotation by rememberInfiniteTransition(label="光轨").animateFloat(
        0f,360f,infiniteRepeatable(tween(1800,easing=LinearEasing)),label="旋转")
    Column(Modifier.fillMaxWidth().padding(vertical=14.dp),
        horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(14.dp)) {
        Box(Modifier.size(88.dp),contentAlignment=Alignment.Center){
            Canvas(Modifier.fillMaxSize().semantics {
                progressBarRangeInfo=progress?.let{ProgressBarRangeInfo(it,0f..1f)} ?: ProgressBarRangeInfo.Indeterminate
            }){
                val inset=8.dp.toPx()
                val origin=Offset(inset,inset)
                val extent=Size(size.width-inset*2,size.height-inset*2)
                val start=if(progress==null)rotation-90f else -90f
                val sweep=if(progress==null)100f else smooth*360f
                drawArc(Color(0x207E9BAF),0f,360f,false,origin,extent,style=Stroke(1.dp.toPx()))
                drawArc(Color(0x2291F5EF),start,sweep,false,origin,extent,style=Stroke(9.dp.toPx(),cap=StrokeCap.Round))
                drawArc(Color(0xFF91F5EF),start,sweep,false,origin,extent,style=Stroke(2.dp.toPx(),cap=StrokeCap.Round))
                if(progress==null)drawArc(Color(0xAAB39AFF),-rotation+40f,65f,false,
                    Offset(inset+7.dp.toPx(),inset+7.dp.toPx()),
                    Size(extent.width-14.dp.toPx(),extent.height-14.dp.toPx()),
                    style=Stroke(1.dp.toPx(),cap=StrokeCap.Round))
            }
            Text(progress?.let{"${(it*100).toInt()}%"} ?: "X",
                color=Color(0xFFE5F7FF),fontSize=if(progress==null)30.sp else 19.sp,fontWeight=FontWeight.Medium)
        }
        Text(label,color=Color(0xFFBBC6E2),fontSize=15.sp,maxLines=2,
            overflow=TextOverflow.Ellipsis,textAlign=TextAlign.Center)
    }
}
