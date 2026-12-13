package com.chaer.rumeng.ui.library.components

import android.graphics.BitmapFactory
import androidx.compose.runtime.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.chaer.rumeng.ui.XrColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URI

private const val maxArtworkBytes = 12 * 1024 * 1024

@Composable fun StoryArtwork(url:String?, modifier:Modifier=Modifier, contentScale:ContentScale=ContentScale.Crop){
 val context=androidx.compose.ui.platform.LocalContext.current
 val bitmap by produceState<ImageBitmap?>(null,url){
  value=null
  if(url!=null)try{value=withContext(Dispatchers.IO){
   if(url.startsWith("file:")) {
    val file=File(URI(url)).canonicalFile
    require(file.toPath().startsWith(context.filesDir.canonicalFile.toPath()))
    require(file.isFile && file.length() in 1L..maxArtworkBytes.toLong())
    decodeArtwork(file.inputStream().use { it.readNBytes(maxArtworkBytes+1) })
   }else if(url.startsWith("android.resource://")||url.startsWith("content://")){
    context.contentResolver.openInputStream(android.net.Uri.parse(url))?.use{BitmapFactory.decodeStream(it)?.asImageBitmap()}
   }else{
   val c=URI(url).toURL().openConnection() as HttpURLConnection
   try{c.connectTimeout=8000;c.readTimeout=10000
    check(c.responseCode==200)
    decodeArtwork(c.inputStream.use { it.readNBytes(maxArtworkBytes+1) })
   }finally{c.disconnect()}}
  }}catch(e:CancellationException){throw e}catch(_:Exception){value=null}
 }
 Box(modifier.background(Brush.linearGradient(listOf(XrColors.Raised, XrColors.Panel, XrColors.SoftAccent)))){
  bitmap?.let{Image(it,contentDescription=null,modifier=Modifier.matchParentSize(),contentScale=contentScale)}
 }
}

private fun decodeArtwork(bytes: ByteArray): ImageBitmap? {
    check(bytes.size <= maxArtworkBytes)
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    var sample = 1
    while (bounds.outWidth / sample > 1600 || bounds.outHeight / sample > 1600) sample *= 2
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size,
        BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
}
