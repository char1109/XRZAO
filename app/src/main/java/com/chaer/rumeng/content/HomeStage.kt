package com.chaer.rumeng.content
import androidx.compose.runtime.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chaer.rumeng.domain.Phase
import com.chaer.rumeng.domain.StorySession
import com.chaer.rumeng.ui.Appearance
import com.chaer.rumeng.ui.StoryViewModel
import com.chaer.rumeng.ui.XrButton
import com.chaer.rumeng.ui.XrButtonTone
import com.chaer.rumeng.ui.XrColors
import com.chaer.rumeng.ui.xrSurface
import com.pico.spatial.core.ecs.*
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.design.*
import com.pico.spatial.ui.foundation.content.SpatialView
import com.chaer.rumeng.ui.workshop.WorkshopPanel

@Composable fun HomeStage(){
 val context=androidx.compose.ui.platform.LocalContext.current.applicationContext
 val vm=remember{StoryViewModel(context.getSharedPreferences("rumeng-settings",android.content.Context.MODE_PRIVATE),com.chaer.rumeng.data.PublishedDownloads(context))}
 var entrance by remember { mutableStateOf(true) }
 LaunchedEffect(Unit){Appearance.load(context);vm.refresh()}
 var selectedId by remember{mutableStateOf<String?>(null)}
 val workshopSaving=remember{mutableStateOf(false)}
 val resumeEditor=remember{com.chaer.rumeng.platform.LaunchNavigation.restoreEditor}
 var workshop by remember{mutableStateOf(resumeEditor)}
 var editorEntry by remember{mutableStateOf<WorkbenchEntry?>(if(resumeEditor) WorkbenchEntry.RestoreImport else null)}
 val launchRevision=com.chaer.rumeng.platform.LaunchNavigation.revision
 LaunchedEffect(launchRevision){
  if(com.chaer.rumeng.platform.LaunchNavigation.restoreEditor){
   workshop=true;editorEntry=WorkbenchEntry.RestoreImport
  }else{editorEntry=null;workshop=false;vm.exit()}
 }
 LaunchedEffect(Unit){context.getSharedPreferences("spacechar-media",0).edit().remove("resumeEditor").apply()}
 fun openLobby(){editorEntry=null;workshop=false;vm.refresh()}
 if(entrance){
  HomeControlSurface(native=false,elevated=true){
   Box(Modifier.size(800.dp,400.dp)){
    com.chaer.rumeng.ui.XrStartup { entrance=false }
   }
  }
  return
 }
 editorEntry?.let{entry->
  key(entry,if(entry==WorkbenchEntry.RestoreImport) launchRevision else 0){
   SpaceCardWorkbench(vm.server,entry,onPlay=::openLobby,onExit={editorEntry=null})
  }
  return
 }
 vm.transfer?.let { state ->
  HomeControlSurface(native=false,elevated=true) {
   Column(Modifier.width(360.dp).padding(24.dp), verticalArrangement=Arrangement.spacedBy(12.dp),
    horizontalAlignment=Alignment.CenterHorizontally) {
    if(vm.transferError.isNotEmpty())Text(vm.transferError,color=XrColors.Ink,fontSize=17.sp)
    if(vm.transferError.isEmpty()) com.chaer.rumeng.ui.XrLoading(state.label,state.fraction)
    if(state.count>0) Text("${state.complete} / ${state.count} 项资源", color=XrColors.Muted,fontSize=14.sp)
    Row(horizontalArrangement=Arrangement.spacedBy(12.dp)) {
     if(vm.transferError.isNotEmpty()) XrButton("继续下载",vm::retryDownload)
     XrButton("返回",vm::cancelDownload,tone=XrButtonTone.Quiet)
    }
   }
  }
  return
 }
 if(workshop || (vm.session==null)){
  ModeNavigation(creation=workshop,enabled=if(workshop) !workshopSaving.value else !vm.busy,
   onSwitch={if(workshop) openLobby() else workshop=true})
 }
 if(workshop){
  WorkshopStarfield()
  NativePanel("XRZAOWorkshop", onClosed=::openLobby) {
   SpatialEntrance(durationMs=250) {
    WorkshopPanel(server=vm.server,onOpenSpaceCards={editorEntry=it},savingState=workshopSaving)
   }
  }
  return
 }
 val s=vm.session
 if (s == null) {
  if(vm.busy){
   HomeControlSurface(native=false,elevated=true){
    Column(Modifier.width(360.dp).padding(30.dp)){
     com.chaer.rumeng.ui.XrLoading("正在准备作品")
    }
   }
   return
  }
  FloatingStoryLobby(
   vm.cards, selectedId, vm.busy, vm.error,
   onSelect = { selectedId = it },
   onStart = { selectedId = it; vm.select(it, start = true) },
   onRefresh = { vm.refresh() },
  )
  return
 }
 val revision=vm.revision;val video=vm.mediaUrl()
 val exitStoryLabel="返回游玩大厅"
 val showcase=s?.let(::lobbyShowcase)
 var assistedSide by remember(s,revision){mutableStateOf<ShowcaseSide?>(null)}
 var showcaseStatus by remember(s,revision){mutableStateOf("")}
 var showcaseResult by remember(s,revision){mutableStateOf<ShowcaseOption?>(null)}
 fun requestAssistedPlacement(side:ShowcaseSide){
  if(vm.session===s&&vm.revision==revision&&assistedSide==null) assistedSide=side
 }
 if(video!=null){
  val projection=s?.story?.projection?:"180-eq"
  if((s?.story?.eyes !in setOf("mono","stereo")||projection!="180-eq")){LaunchedEffect(video){vm.mediaError("仅支持单眼或左右双眼180°等距柱状作品")}}
  else key(s,vm.replayEpoch){StoryVideo(video,projection,vm::ended,vm::mediaError,eyes=s?.story?.eyes?:"mono")}
 }
 if(s?.current!=null && s.phase in setOf(Phase.PLAYING,Phase.CHOOSING,Phase.ENDING))key(s,s.current?.id){
  GeneratedObjects(s.current!!.objects,s.phase==Phase.CHOOSING){target->val index=s.current?.choices.orEmpty().indexOfFirst{it.target==target};if(index>=0 && s.phase==Phase.CHOOSING)vm.choose(index)}
 }
 if(video!=null && s?.story?.id=="1c1406a720fd6a693df07501") ImperialFrameStudy()
 if(s!=null&&showcase!=null) key(s,revision) {
  val floatingLabels=if(showcase.placement.followsHand) {
   showcase.left.title to showcase.right.title
  } else null
  ShowcasePlacement(
   showcase.model, showcase.placement, assistedSide, floatingLabels,
   onAssist=::requestAssistedPlacement, onStatus={showcaseStatus=it},
   guide=if(showcase.placement.followsHand && showcaseResult==null) ({ ShowcaseGuide(showcase,showcaseStatus,vm::exit,exitStoryLabel) }) else null,
  ) { side ->
   if(vm.session===s&&vm.revision==revision&&showcaseResult==null) {
    val selected=showcase.option(side)
    val index=s.current?.choices.orEmpty().indexOfFirst{it.target==selected.target}
    if(index>=0) vm.choose(index)
    else if(selected.receipt!=null) showcaseResult=selected
   }
  }
 }
 if (showcase?.placement?.followsHand == true && showcaseResult == null) return
 val showDecisionAtEyeLevel = s?.phase in setOf(Phase.CHOOSING, Phase.ENDING, Phase.ERROR)
 HomeControlSurface(native=s.phase==Phase.CONFIRM, elevated=showDecisionAtEyeLevel) {
  LaunchedEffect(revision){android.util.Log.i("RuMengUI","phase=${s?.phase}, choices=${s?.current?.choices?.size}")}
  SpatialEntrance {
   run {
    when(s.phase) {
     Phase.PLAYING -> PlaybackTransport( exitLabel=exitStoryLabel, onExit=vm::exit)
     Phase.CHOOSING, Phase.ENDING -> Box(Modifier.width(660.dp)) {
      if(showcase!=null) {
       ShowcasePanel(showcase, showcaseStatus, assistedSide, showcaseResult,
        onAssist=::requestAssistedPlacement,
        onReplay=vm::replay, onExit=vm::exit, exitLabel=exitStoryLabel)
      } else {
       StoryDecisionPanel(
        ending=s.phase==Phase.ENDING,
        choices=s.current?.choices.orEmpty(),
        onChoose=vm::choose, onReplay=vm::replay, onExit=vm::exit, exitLabel=exitStoryLabel,
       )
      }
     }
     Phase.ERROR -> StoryPlaybackIssue(s, vm.error, vm.systemOpen, vm::toggleSystem, vm::exit, exitStoryLabel)
     Phase.CLOSED -> XrButton(exitStoryLabel, vm::exit)
     Phase.CONFIRM -> LaunchedEffect(s) { vm.confirm() }
    }
   }
  }
 }
}

@Composable
private fun PlaybackTransport( exitLabel:String, onExit:()->Unit) {
 Row(
  modifier=Modifier.xrSurface(radius=18.dp).padding(horizontal=12.dp, vertical=8.dp),
  horizontalArrangement=Arrangement.spacedBy(18.dp),
  verticalAlignment=Alignment.CenterVertically,
 ) {
  XrButton(exitLabel, onExit, tone=XrButtonTone.Quiet)
 }
}

@Composable
private fun StoryPlaybackIssue(
 session:StorySession,
 error:String,
 systemOpen:Boolean,
 onToggleSystem:()->Unit,
 onExit:()->Unit,
 exitLabel:String,
) {
 Column(
  modifier=Modifier.width(600.dp).heightIn(max=480.dp).xrSurface().verticalScroll(rememberScrollState()).padding(26.dp),
  verticalArrangement=Arrangement.spacedBy(16.dp),
 ) {
  Text(session.story.title, color=XrColors.Muted, fontSize=17.sp)
  Text(
   "播放遇到问题", Modifier.semantics { heading() },
   color=XrColors.Ink, fontSize=27.sp, fontWeight=FontWeight.SemiBold,
  )
  Text(error.ifBlank { "无法打开这段影像" }, color=XrColors.Danger, fontSize=18.sp, lineHeight=26.sp)
  if(systemOpen) {
   val info=session.current?.system
   val role=info?.role?.ifBlank { "故事主角" } ?: "故事主角"
   val task=info?.task?.ifBlank { session.current?.title ?: "等待进入" } ?: "等待进入"
   val npc=info?.npc
   Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
    Text("身份  ·  $role", color=XrColors.Ink, fontSize=17.sp)
    Text("任务  ·  $task", color=XrColors.Ink, fontSize=17.sp)
    Text(
     if(npc.isNullOrBlank()) "尚未建立人物关系" else "$npc · 好感度 ${session.affinity[npc] ?: 50} / 100",
     color=XrColors.Muted, fontSize=17.sp,
    )
   }
  }
  Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.spacedBy(12.dp)) {
   XrButton(if(systemOpen) "收起随身系统" else "随身系统", onToggleSystem, Modifier.weight(1f))
   XrButton(exitLabel, onExit, Modifier.weight(1f), tone=XrButtonTone.Primary)
  }
 }
}

@Composable internal fun HomeControlSurface(native:Boolean,elevated:Boolean,surfaceId:String="story-controls",body:@Composable ()->Unit){
 if(native){key(com.chaer.rumeng.platform.LaunchNavigation.revision){NativePanel("XRZAOHome"){body()}};return}
 key(elevated) {
  SpatialView(initial={content,attachments->attachments.entity(surfaceId)?.let{panel->
   val height = if (elevated) 1.82f else 1.35f
   panel.components[TransformComponent::class.java]?.setPosition(Vector3(0f,height,-1.8f));content.addEntity(panel)
  }},attachments={AttachmentPanel(surfaceId){body()}})
 }
}
