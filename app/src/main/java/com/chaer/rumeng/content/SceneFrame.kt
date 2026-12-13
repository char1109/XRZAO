package com.chaer.rumeng.content

import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import androidx.compose.runtime.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.pico.spatial.ui.design.Text
import com.chaer.rumeng.ui.XrColors
import com.chaer.rumeng.data.downloadPlaybackFile
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.security.MessageDigest

private val frameLock=Mutex()
private val frameMemory = object : android.util.LruCache<String, android.graphics.Bitmap>(12 * 1024 * 1024) {
 override fun sizeOf(key:String, value:android.graphics.Bitmap):Int = value.allocationByteCount
}
@Composable fun SceneFrame(url:String?,modifier:Modifier=Modifier, labelColor:Color=XrColors.Muted){
 val context=LocalContext.current.applicationContext
 var frame by remember(url){mutableStateOf(url?.let { frameMemory.get(it) })}
 var failed by remember(url){mutableStateOf(false)}
 LaunchedEffect(url){if(url.isNullOrBlank()){failed=true;return@LaunchedEffect}
  try{frame=withContext(Dispatchers.IO){frameLock.withLock{
   frameMemory.get(url)?.let { return@withLock it }
   val key=MessageDigest.getInstance("SHA-256").digest(url.toByteArray()).joinToString(""){"%02x".format(it)}
   val cache=File(context.cacheDir,"scene-frame-v3-$key.jpg")
   BitmapFactory.decodeFile(cache.path)?:run{
    val remote=if(url.startsWith("http")&&url.contains("experience.php?"))runCatching{
     val connection=java.net.URI(url+"&thumbnail=1").toURL().openConnection() as java.net.HttpURLConnection
     try{connection.connectTimeout=8000;connection.readTimeout=10000;check(connection.responseCode==200);connection.inputStream.use{BitmapFactory.decodeStream(it)}}finally{connection.disconnect()}
    }.getOrNull()else null
    if(remote!=null){cache.outputStream().use{remote.compress(android.graphics.Bitmap.CompressFormat.JPEG,85,it)};return@withLock remote}
    val video=downloadPlaybackFile(context,url)
    val decoder=MediaMetadataRetriever()
    try{decoder.setDataSource(video.path)
     val duration=(decoder.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?:4000L)*1000L
     var selected:android.graphics.Bitmap?=null
     for(time in listOf(0L,duration/10,duration/3,duration/2)){
      val candidate=decoder.getScaledFrameAtTime(time,MediaMetadataRetriever.OPTION_CLOSEST,640,360)?:continue
      var visible=0
      for(y in 0 until candidate.height step 12)for(x in 0 until candidate.width step 12){val pixel=candidate.getPixel(x,y);if(android.graphics.Color.red(pixel)+android.graphics.Color.green(pixel)+android.graphics.Color.blue(pixel)>45)visible++}
      if(visible>20){selected=candidate;break}else candidate.recycle()
     }
     val bitmap=checkNotNull(selected){"视频解码未获得有效画面"}
     cache.outputStream().use{bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG,85,it)}
     bitmap
    }finally{decoder.release();video.delete()}
   }
  }.also { frameMemory.put(url,it) }}}catch(e:CancellationException){throw e}catch(_:Exception){failed=true}
 }
 Box(modifier,contentAlignment=Alignment.Center){
  frame?.let{Image(it.asImageBitmap(),"视频首帧",Modifier.matchParentSize(),contentScale=ContentScale.Crop)}
   ?:Text(if(url.isNullOrBlank())"待添加视频" else if(failed)"首帧暂不可用" else "正在读取首帧…",color=labelColor)
 }
}
