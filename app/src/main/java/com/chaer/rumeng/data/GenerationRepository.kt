package com.chaer.rumeng.data

import java.net.HttpURLConnection
import java.net.URI
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal class GenerationRequestError(val code: Int, message: String) : java.io.IOException(message)

class GenerationRepository(server:String){
 private val endpoint=URI(server.trimEnd('/')+"/").resolve("xrzao-generation.php").toString()
 fun asset(id:String)="$endpoint?action=asset&id=$id"
 suspend fun request(action:String,body:JSONObject?=null):JSONObject=withContext(Dispatchers.IO){
  val c=URI("$endpoint?action=$action").toURL().openConnection() as HttpURLConnection
  try{c.connectTimeout=12000;c.readTimeout=210000;c.setRequestProperty("Accept","application/json")
   if(body!=null){c.requestMethod="POST";c.doOutput=true;c.setRequestProperty("Content-Type","application/json");c.setRequestProperty("X-XRZAO-Client","1");c.outputStream.use{it.write(body.toString().toByteArray(Charsets.UTF_8))}}
   val code=c.responseCode;val stream=if(code in 200..299)c.inputStream else c.errorStream
   val raw=stream?.bufferedReader()?.use{it.readText()}.orEmpty()
   val value=runCatching{JSONObject(raw)}.getOrElse{error("生成服务暂不可用（HTTP $code）")}
   if(code !in 200..299 || value.has("error")) throw GenerationRequestError(code, value.optString("error","生成请求失败"))
   value
  }finally{c.disconnect()}
 }
}
