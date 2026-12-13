package com.chaer.rumeng.data

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext

/** Download completely before passing to the native decoder; never play partial bytes. */
suspend fun downloadPlaybackFile(context: Context, url: String): File = withContext(Dispatchers.IO) {
    val uri=URI(url)
    if(uri.scheme=="file"){
        val source=File(uri).canonicalFile
        require(source.toPath().startsWith(context.filesDir.canonicalFile.toPath()) || source.toPath().startsWith(context.cacheDir.canonicalFile.toPath())){"本地素材不在应用目录中，请重新打开项目"}
        check(source.isFile && source.length()>0){"本地视频不存在或为空"}
        check(source.length()<=512L*1024*1024){"视频超过512MB"}
        val local=File.createTempFile("spacechar-local-",".mp4",context.cacheDir)
        try{source.copyTo(local,overwrite=true);return@withContext local}catch(e:Exception){local.delete();throw e}
    }
    if(uri.scheme=="content"){
        val local=File.createTempFile("spacechar-local-",".mp4",context.cacheDir)
        try{context.contentResolver.openInputStream(android.net.Uri.parse(url))!!.use{input->local.outputStream().use{output->val buffer=ByteArray(65536);var total=0L;while(true){coroutineContext.ensureActive();val n=input.read(buffer);if(n<0)break;total+=n;check(total<=512L*1024*1024){"视频超过512MB"};output.write(buffer,0,n)}}};return@withContext local}catch(e:Exception){local.delete();throw e}
    }
    require(uri.scheme == "http" || uri.scheme == "https")
    val file=File.createTempFile("rumeng-play-", ".mp4", context.cacheDir)
    val connection=uri.toURL().openConnection() as HttpURLConnection
    try {
        connection.connectTimeout=12000; connection.readTimeout=30000
        connection.setRequestProperty("Accept-Encoding","identity")
        check(connection.responseCode==200){"视频下载失败：HTTP ${connection.responseCode}"}
        val expected=connection.contentLengthLong
        check(expected<=512L*1024*1024){"视频超过本地播放下载上限"}
        var total=0L
        connection.inputStream.use { input -> file.outputStream().use { output ->
            val buffer=ByteArray(65536)
            while(true){
                coroutineContext.ensureActive()
                val n=input.read(buffer); if(n<0)break
                total+=n; check(total<=512L*1024*1024){"视频过大"}
                output.write(buffer,0,n)
            }
        }}
        check(total>0 && (expected<0 || expected==total)){"视频下载不完整，请重试"}
        android.util.Log.i("RuMengVideo","Local file ready: bytes=$total file=${file.name}")
        file
    } catch(e:Exception){file.delete();throw e} finally {connection.disconnect()}
}
