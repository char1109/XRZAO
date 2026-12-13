package com.chaer.rumeng.content
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.*
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pico.spatial.core.ecs.*
import com.pico.spatial.core.ecs.resource.*
import com.pico.spatial.core.ecs.video.*
import com.pico.spatial.core.math.*
import com.pico.spatial.ui.foundation.content.SpatialView
import kotlin.math.*
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CancellationException
import com.chaer.rumeng.data.downloadPlaybackFile

private fun panoramaMesh(radius:Float):MeshResource{
 val points=mutableListOf<Vector3>();val uv=mutableListOf<Vector2>();val indices=mutableListOf<Int>();val columns=96;val rows=48
 for(y in 0..rows)for(x in 0..columns){val u=x.toFloat()/columns;val v=y.toFloat()/rows;val lon=(u-.5f)*PI;val lat=(v-.5f)*PI;points.add(Vector3((radius*cos(lat)*sin(lon)).toFloat(),(radius*sin(lat)).toFloat(),(-radius*cos(lat)*cos(lon)).toFloat()));uv.add(Vector2(u,v))}
 for(y in 0 until rows)for(x in 0 until columns){val a=y*(columns+1)+x;val b=a+columns+1;indices.addAll(listOf(a,b,a+1,a+1,b,b+1))}
 return MeshResource.createSphere(20f).also{check(it.replaceWithMeshModel(MeshModel(points,indices,uv0=uv)))}
}
@Composable fun StoryVideo(url:String,projection:String,onEnd:()->Unit,onError:(String)->Unit,eyes:String="mono",loop:Boolean=false){
 val context=LocalContext.current.applicationContext
 val errorCallback by rememberUpdatedState(onError)
 var waiting by remember(url,eyes){mutableStateOf(true)}
 val layers=remember{mutableStateListOf<PlaybackLayer>()}
 var generation by remember{mutableStateOf(0)}
 val downloaded=remember{mutableListOf<java.io.File>()}
 LaunchedEffect(url,eyes){try{val uri=java.net.URI(url)
  val next=if(uri.scheme=="file") {
   val file=java.io.File(uri).canonicalFile
   check(file.isFile && (file.toPath().startsWith(context.filesDir.canonicalFile.toPath()) || file.toPath().startsWith(context.cacheDir.canonicalFile.toPath()))){"本地视频不存在"}
   file
  }else downloadPlaybackFile(context,url).also{downloaded.add(it)}
  layers.add(PlaybackLayer(next,url,projection,eyes,20f+(generation++ * .2f)))}catch(e:CancellationException){throw e}catch(e:Exception){waiting=false;errorCallback(e.message?:"视频下载失败")}}
 layers.toList().forEach { layer -> key(layer.file.absolutePath){
  LocalStoryVideo(layer.file.absolutePath,layer.projection,layer.radius,
   onReady={if(layer.source==url){waiting=false;layers.removeAll{it!=layer};android.util.Log.i("RuMengVideo","Handoff: ${layer.file.name}")}},
   onEnd={if(layer.source==url)onEnd()},onError={if(layer.source==url){waiting=false;errorCallback(it)}},eyes=layer.eyes,loop=loop)
 }}
 if(waiting) HomeControlSurface(native=false,elevated=true,surfaceId="video-loading"){
  androidx.compose.foundation.layout.Box(Modifier.width(360.dp).padding(28.dp)){
   com.chaer.rumeng.ui.XrLoading("正在点亮场景")
  }
 }
 DisposableEffect(Unit){onDispose{downloaded.forEach{it.delete()}}}
}
private data class PlaybackLayer(val file:java.io.File,val source:String,val projection:String,val eyes:String,val radius:Float)
internal data class PodScreen(val center: com.chaer.rumeng.domain.CardPosition,val rx:Float,val ry:Float)

@Composable internal fun PodFilm(url:String,screen:PodScreen,onEnd:()->Unit,onError:(String)->Unit) {
 val context=LocalContext.current.applicationContext
 val error by rememberUpdatedState(onError)
 var movie by remember(url) { mutableStateOf<java.io.File?>(null) }
 LaunchedEffect(url) {
  try {
   val file=downloadPlaybackFile(context,url)
   try { movie=file;kotlinx.coroutines.awaitCancellation() }
   finally { movie=null;file.delete() }
  }catch(e:CancellationException){throw e}catch(e:Exception){error(e.message?:"视频载入失败")}
 }
 movie?.let { LocalStoryVideo(it.absolutePath,"180-eq",0f,{},onEnd,onError,screen) }
}

@Composable private fun LocalStoryVideo(url:String,projection:String,radius:Float,onReady:()->Unit,onEnd:()->Unit,onError:(String)->Unit,screen:PodScreen?=null,eyes:String="mono",loop:Boolean=false){
 val ready by rememberUpdatedState(onReady)
 val player=remember{CypressMediaPlayer()};val done by rememberUpdatedState(onEnd);val fail by rememberUpdatedState(onError);val handler=remember{Handler(Looper.getMainLooper())}
 DisposableEffect(player,url){var active=true
  var started=false
  var failed=false
  fun reportFailure(message:String){if(active&&!failed){failed=true;android.util.Log.e("RuMengVideo",message);fail(message)}}
  val timeout=Runnable{if(!started)reportFailure("视频准备超时，请检查素材编码后重试")}
  handler.postDelayed(timeout,30000)
  try {
  player.registerCypressMediaPlayerCallback(object:CypressMediaPlayerCallback{
   override fun onPrepared(){handler.post{if(active&&!failed){try{android.util.Log.i("RuMengVideo","Prepared local: $url");player.setLoop(loop);player.play()}catch(e:Exception){reportFailure("视频启动失败：${e.message}")}}}}
   // SDK 6.1.9 exposes no first-rendered-frame callback. Keep the previous
   // sphere in front during startup and a short decoder settling interval.
   override fun onStarted(){handler.post{if(active&&!failed){started=true;handler.removeCallbacks(timeout);handler.postDelayed({if(active&&!failed)ready()},250)}}};override fun onPaused(){};override fun onStopped(){}
   override fun onCompleted(){handler.post{if(active){android.util.Log.i("RuMengVideo","Playback completed: $url");done()}}}
   override fun onSeekToCompleted(){};override fun onVideoSizeChanged(width:Int,height:Int){android.util.Log.i("RuMengVideo","VideoSize: ${width}x${height}; eyes=$eyes") }
   override fun onError(error:CypressMediaPlayerErrorCode){handler.post{reportFailure("视频播放失败：$error")}}
  });player.setDataSource(url);player.prepareAsync()
  }catch(e:Exception){handler.post{reportFailure("视频初始化失败：${e.message}")}}
  onDispose{
   active=false
   handler.removeCallbacksAndMessages(null)
   runCatching{player.unregisterCypressMediaPlayerCallback()}
   runCatching{player.close()}
  }
 }
 var surface by remember { mutableStateOf<Entity?>(null) }
 fun place(entity:Entity, target:PodScreen?) {
  val p=target?.center
  entity.components[TransformComponent::class.java]?.setPosition(
   if(p==null) Vector3(0f,1.6f,0f) else Vector3(p.x,p.y,p.z+.002f))
 }
 SpatialView(initial={content,_->
  val entity=Entity()
  val cull=if(screen==null)MaterialCullingMode.FRONT else MaterialCullingMode.NONE
  android.util.Log.i("RuMengVideo","VideoDimensionMode: ${if(eyes=="stereo") "SIDE_BY_SIDE" else "MONO"}; loop=$loop")
  val material=VideoMaterial(BlendingMode.OPAQUE,(if(eyes=="stereo") VideoDimensionMode.SIDE_BY_SIDE else VideoDimensionMode.MONO),cull,Color4.BLACK)
  val mesh=if(screen==null)panoramaMesh(radius) else lensMesh(screen.rx,screen.ry)
  entity.components.set(VideoPlayerComponent(player,mesh,material))
  place(entity,screen)
  content.addEntity(entity)
  surface=entity
 })
 LaunchedEffect(screen,surface){surface?.let{place(it,screen)}}
}
