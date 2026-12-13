package com.chaer.rumeng.ui
import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chaer.rumeng.data.*
import com.chaer.rumeng.domain.*
import kotlinx.coroutines.launch

class StoryViewModel(private val preferences: android.content.SharedPreferences, private val downloads: PublishedDownloads) : ViewModel() {
 val server = "https://xrzao.hackparty.cn/"
 var cards by mutableStateOf<List<StoryCard>>(emptyList()); private set
 var session by mutableStateOf<StorySession?>(null); private set
 var revision by mutableIntStateOf(0); private set
 var replayEpoch by mutableIntStateOf(0); private set
 var error by mutableStateOf(""); private set
 var busy by mutableStateOf(false); private set
 var systemOpen by mutableStateOf(false); private set
 private var repository=StoryRepository(server, preferences)
 private var galleryRefresh: kotlinx.coroutines.Job? = null
 fun refresh() {
  if (galleryRefresh?.isActive == true || busy) return
  galleryRefresh = viewModelScope.launch {
   busy = true
   error = ""
   try {
    cards = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { downloads.bundledCards() }
   } catch (e: kotlinx.coroutines.CancellationException) {
    throw e
   } catch (e: Exception) {
    error = "内置作品读取失败：${e.message}"
   } finally {
    busy = false
   }
   try {
    val remote = repository.gallery()
    cards = (cards + remote).distinctBy { it.id }
   } catch (e: kotlinx.coroutines.CancellationException) {
    throw e
   } catch (e: Exception) {
    if (cards.isEmpty()) error = "作品库连接失败：${e.message}"
   }
   android.util.Log.i("RuMengLibrary", "Ready: count=${cards.size}, bundled=true")
  }
 }
 var transfer by mutableStateOf<StoryTransfer?>(null); private set
 var transferError by mutableStateOf(""); private set
 private var requestedId: String? = null
 private var downloadJob: kotlinx.coroutines.Job? = null

 fun select(id:String,start:Boolean=false){
  if(busy)return
  if(start){prepare(id);return}
  viewModelScope.launch {
   busy=true;error=""
   try { session=StorySession(repository.story(id));revision++ }
   catch(e:Exception){error=e.message ?: "读取失败"} finally {busy=false}
  }
 }
 fun confirm(){session?.let { prepare(it.story.id, it.story) }}
 fun retryDownload(){requestedId?.let { prepare(it) }}
 private fun prepare(id:String, detail:Story?=null) {
  if(downloadJob?.isActive==true)return
  requestedId=id
  transfer=StoryTransfer("正在读取作品清单")
  transferError="";error="";busy=true
  downloadJob=viewModelScope.launch(start=kotlinx.coroutines.CoroutineStart.LAZY) {
   try {
    val source=detail ?: kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
     downloads.bundledStory(id)
    } ?: repository.story(id)
    val local=downloads.prepare(source){ state ->
     kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate){transfer=state}
    }
    transfer=StoryTransfer("准备就绪",complete=1,count=1)
    kotlinx.coroutines.delay(350)
    session=StorySession(local).apply { confirm() }
    transfer=null;requestedId=null;revision++
   }catch(e:kotlinx.coroutines.CancellationException){throw e}
   catch(e:Exception){transferError=e.message ?: "作品下载失败"}
   finally {if(downloadJob === coroutineContext[kotlinx.coroutines.Job])busy=false}
  }
  downloadJob?.start()
 }
 fun cancelDownload(){
  downloadJob?.cancel();downloadJob=null;requestedId=null;transfer=null;transferError="";busy=false
 }
 fun ended(){val s=session?:return;if(s.phase==Phase.PLAYING)s.videoEnded();revision++}
 fun replay(){val s=session?:return;if(s.phase!=Phase.ENDING&&s.phase!=Phase.CHOOSING)return;s.restart();systemOpen=false;replayEpoch++;revision++}
 // All native input sources share this synchronous gate. A second activation
 // arriving before Compose removes the old buttons cannot advance twice.
 fun choose(index:Int){val s=session?:return;if(s.phase!=Phase.CHOOSING||index !in s.current?.choices.orEmpty().indices)return;s.choose(index);revision++}
 fun exit(){session?.close();session=null;systemOpen=false;error="";revision++}
 fun toggleSystem(){systemOpen=!systemOpen}
 fun mediaError(message:String){
  val current=session?:return
  error=message;current.fail()
  revision++
 }
 fun mediaUrl():String? = session?.displayedVideo()
}
