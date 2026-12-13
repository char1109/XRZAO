package com.chaer.rumeng.content

import androidx.compose.runtime.*
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import com.chaer.rumeng.domain.*
import com.chaer.rumeng.data.StoryRepository
import com.chaer.rumeng.data.StoryCard
import com.chaer.rumeng.ui.library.components.StoryArtwork
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import com.chaer.rumeng.ui.workshop.*
import com.chaer.rumeng.ui.*
import com.pico.spatial.core.ecs.*
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.ui.design.*
import com.pico.spatial.ui.foundation.content.SpatialView
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.pico.spatial.ui.platform.LocalPhysicalLengthConverter
import com.pico.spatial.ui.platform.LengthUnit
import com.pico.spatial.ui.platform.containers.LocalSpatialNavigator
import com.pico.spatial.core.ecs.resource.*
import com.pico.spatial.core.math.Color4
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.pico.spatial.ui.foundation.hover.spatialHoverEffect

// Reframe when the node set changes. Keep the transform stable throughout a drag.
private class GraphView(points: List<CardPosition>) {
 private val x0=points.minOfOrNull { it.x } ?: 0f
 private val x1=points.maxOfOrNull { it.x } ?: x0
 private val y0=points.minOfOrNull { it.y } ?: 1.55f
 private val y1=points.maxOfOrNull { it.y } ?: y0
 val sx=minOf(1.10f,.94f/(x1-x0).coerceAtLeast(.01f))
 val sy=minOf(.95f,.62f/(y1-y0).coerceAtLeast(.01f))
 fun place(p:CardPosition)=CardPosition((p.x-(x0+x1)/2)*sx,1.72f+(p.y-(y0+y1)/2)*sy,p.z*.90f)
}
private val canvasCardWidth = 400.dp
private val canvasCardHeight = 235.dp
private fun compactCardPosition(index:Int)=CardPosition((index%2-.5f)*.62f,1.88f-(index/2)*.40f,-2.3f)
private fun SpaceCard.isStoryNode() = kind == CardKind.SCENE || kind == CardKind.PROP

private fun SpaceProject.nextStoryPosition(): CardPosition {
 val nodes = cards.filter { it.isStoryNode() }
 return (0..nodes.size * 4).asSequence().map(::compactCardPosition).firstOrNull { slot ->
  nodes.none { node ->
   kotlin.math.abs(node.position.x - slot.x) < .52f &&
    kotlin.math.abs(node.position.y - slot.y) < .25f
  }
 } ?: compactCardPosition(nodes.size)
}

internal sealed interface WorkbenchEntry {
 data object ProjectList : WorkbenchEntry
 data object NewProject : WorkbenchEntry
 data object Idea : WorkbenchEntry
 data object RestoreImport : WorkbenchEntry
 data class Saved(val id: String, val previewOnOpen: Boolean = false) : WorkbenchEntry
}

private data class PreviewWorkspace(val card: String?, val assetsVisible: Boolean)
private data class LinkEdit(val before: SpaceProject, val after: SpaceProject)
private fun projectionLabel(projection: Projection): String =
 if (projection == Projection.EQUIRECT_180) "180°" else "360°"

/** Stage attachments are real separate entities, not simulated windows in a Row. */
@Composable internal fun SpaceCardWorkbench(server:String,entry:WorkbenchEntry,onPlay:()->Unit,onExit:()->Unit){
 val context=LocalContext.current
 val prefs=remember{context.getSharedPreferences("spacechar-layout",0)}
 val store=remember(server){com.chaer.rumeng.data.SpaceProjectStore.forServer(context,server)}
 var localProjects by remember{mutableStateOf(emptyList<Pair<String,String>>())}
 LaunchedEffect(store) { localProjects=withContext(Dispatchers.IO) { store.list() } }
 var publishedTab by remember{mutableStateOf(false)}
 var creating by remember{mutableStateOf(entry==WorkbenchEntry.NewProject)}
 var newTitle by remember{mutableStateOf("")}
 var deletingScene by remember{mutableStateOf<String?>(null)}
 var deletingProject by remember{mutableStateOf<String?>(null)}
 val mediaPrefs=remember{context.getSharedPreferences("spacechar-media",0)}
 val resumeWorkspace=remember{if(entry==WorkbenchEntry.RestoreImport)runCatching{JSONObject(mediaPrefs.getString("importWorkspace","").orEmpty()).takeIf{it.optString("server")==server&&it.optString("project")==mediaPrefs.getString("resumeStory",null)}}.getOrNull()else null}
 LaunchedEffect(entry){if(entry==WorkbenchEntry.RestoreImport)mediaPrefs.edit().remove("importWorkspace").apply()}
 var inspectorPage by remember {
  mutableStateOf(if (resumeWorkspace?.optString("details") == "Project") InspectorPage.Project else InspectorPage.Video)
 }
 val scope=rememberCoroutineScope()
 val converter=LocalPhysicalLengthConverter.current
 val halfWidth = converter.dpToLength(canvasCardWidth / 2, LengthUnit.Meters)
 val halfHeight = converter.dpToLength(canvasCardHeight / 2, LengthUnit.Meters)
 var saving by remember{mutableStateOf(false)}
 var dirty by remember{mutableStateOf(false)}
 var pendingExit by remember { mutableStateOf<(() -> Unit)?>(null) }
 val pendingIdea=remember{if(entry==WorkbenchEntry.Idea)mediaPrefs.getString("pendingIdea",null)?.takeIf{it.isNotBlank()}else null}
 val pendingDraftId=remember{mediaPrefs.getString("pendingDraftId",null)}
 var project by remember{mutableStateOf(pendingIdea?.let{idea->
  val title=idea.lineSequence().firstOrNull().orEmpty().trim().trimEnd('。','，','！','？','.','!','?').take(24).ifBlank{"新想法项目"}
  val id="idea-"+(pendingDraftId?:java.util.UUID.randomUUID().toString())
  store.load(id)?.copy(idea=idea) ?: SpaceProject(id,title,idea=idea,duration=mediaPrefs.getString("pendingDuration","").orEmpty())
 })}
 var gallery by remember{mutableStateOf<List<StoryCard>>(emptyList())}
 var selectedStory by remember{mutableStateOf(when(entry){
  is WorkbenchEntry.Saved->entry.id
  WorkbenchEntry.RestoreImport->mediaPrefs.getString("resumeStory",null)
  else->null
 })}
 var loading by remember{mutableStateOf(false)}
 var retry by remember{mutableIntStateOf(0)}
 var editingEdge by remember{mutableStateOf<StoryEdge?>(null)}
 var edgeText by remember{mutableStateOf("")}
 var selectedCard by remember{mutableStateOf(resumeWorkspace?.optString("selected")?.takeIf{it.isNotBlank()})}
 var showAssets by remember{mutableStateOf(resumeWorkspace?.optBoolean("assetsVisible",true)?:true)}
 var showInspector by remember { mutableStateOf(true) }
 fun inspect(id: String, page: InspectorPage = if (project?.cards?.any { it.id == id && it.kind == CardKind.SCENE } == true) InspectorPage.Video else InspectorPage.Properties) {
  selectedCard = id
  inspectorPage = page
  showInspector = true
  editingEdge = null
  deletingScene = null
 }
 var message by remember{mutableStateOf("正在读取已发布作品作为编排样例…")}
 var source by remember{mutableStateOf<String?>(null)}
 var label by remember{mutableStateOf("继续故事")}
 var linkEdit by remember{mutableStateOf<LinkEdit?>(null)}
 var preview by remember{mutableStateOf<StorySession?>(null)}
 var previewWorkspace by remember{mutableStateOf<PreviewWorkspace?>(null)}
 var tick by remember{mutableIntStateOf(0)}
 var replayEpoch by remember{mutableIntStateOf(0)}
 fun requestExit(destination: () -> Unit) {
  if (saving) return
  if (dirty || (project == null && newTitle.isNotBlank()) || source != null ||
      (editingEdge?.let { edgeText != it.label } == true)) pendingExit = destination
  else destination()
 }
 fun change(p:SpaceProject){project=p;dirty=true}
 fun beginPreview(story:Story){
  val current=project
  val prepared=if(current?.plan()?.optBoolean("automatic")==true) story.copy(nodes=story.nodes.map{it.copy(objects=current.placedObjects(it.id))}) else story
  val session=StorySession(prepared)
  session.confirm()
  previewWorkspace=PreviewWorkspace(selectedCard,showAssets)
  preview=session
 }
 fun finishPreview(){
  previewWorkspace?.let{workspace->
   selectedCard=workspace.card
   showAssets=workspace.assetsVisible
  }
  previewWorkspace=null
  preview=null
 }
 fun linkTo(id:String){
  val original=project?:return
  val from=source?:return
  try{
   val updated=SpaceGraph.connect(original,StoryEdge(from,id,label))
   linkEdit=LinkEdit(original,updated)
   change(updated)
   source=null
   inspect(from, InspectorPage.Interaction)
   message="已连接到「${updated.cards.first{it.id==id}.title}」"
   android.util.Log.i("XRZAOLink","connected $from -> $id")
  }catch(error:IllegalArgumentException){message="连线未完成：${error.message}"}
 }
 fun addScene(video:String?=null,title:String?=null){val p=project?:return;val id=java.util.UUID.randomUUID().toString();val n=p.cards.count { it.kind==CardKind.SCENE };val card=SpaceCard(id,CardKind.SCENE,title?:"场景 ${n+1}",p.nextStoryPosition(),video);change(p.copy(cards=p.cards+card,entry=p.entry?:id));inspect(id)}
 fun saveLayout(){val p=project?:return;if(saving)return;saving=true
  scope.launch{try{
   withContext(Dispatchers.IO){store.save(p)}
   localProjects=store.list()
   val rows=JSONArray();p.cards.forEach{rows.put(JSONObject().put("id",it.id).put("title",it.title).put("video",it.video).put("x",it.position.x).put("y",it.position.y).put("z",it.position.z))}
   val edges=JSONArray();p.edges.forEach{edges.put(JSONObject().put("source",it.source).put("target",it.target).put("label",it.label))}
   val graph=JSONObject().put("entry",p.entry).put("edges",edges)
   check(withContext(Dispatchers.IO){prefs.edit().putString("$server:${p.id}",rows.toString()).putString("$server:${p.id}:graph",graph.toString()).commit()}){"本机保存失败，请重试"}
   if(project==p)dirty=false
   message="卡牌位置与剧情连线已保存为本机副本。"
  }catch(e:Exception){message=e.message?:"保存失败";inspectorPage=InspectorPage.Project;showInspector=true}finally{saving=false}}
 }
 LaunchedEffect(pendingIdea){if(pendingIdea!=null){val initial=project?:return@LaunchedEffect;try{withContext(Dispatchers.IO){store.save(initial)};localProjects=store.list();dirty=false;message="想法已建立为空间项目，可在项目设置中调整标题和期望时长。"}catch(e:Exception){message="项目初始化失败：${e.message}"};mediaPrefs.edit().putString("resumeStory",initial.id).remove("pendingIdea").remove("pendingDraftId").remove("pendingProjection").remove("pendingDuration").apply()}}
 LaunchedEffect(server,retry) {
  loading=true
  try {
   gallery=StoryRepository(server).gallery()
   if (project == null && selectedStory == null) message=if(gallery.isEmpty()) "暂无已发布作品" else "选择作品，或新建项目。"
  } catch (e:Exception) {
   if (e is kotlinx.coroutines.CancellationException) throw e
   if (project == null && selectedStory == null) message=e.message ?: "作品库加载失败"
  } finally { loading=false }
 }
 LaunchedEffect(server,selectedStory){val id=selectedStory?:return@LaunchedEffect;loading=true;try{
  val local=withContext(Dispatchers.IO){store.load(id)}
  if(local!=null){
   store.markOpened(id)
   project=local
   val restoredSelection = resumeWorkspace?.optString("selected")?.takeIf { selected ->
    local.cards.any { it.id == selected }
   }
   selectedCard = restoredSelection ?: local.entry
   dirty=false;message="已打开本机项目"
   if (entry is WorkbenchEntry.Saved && entry.id == id && entry.previewOnOpen) {
    try { beginPreview(SpaceGraph.preview(local)) }
    catch (error: IllegalArgumentException) { message = error.message ?: "无法预览，请检查场景素材" }
   }
   return@LaunchedEffect
  }
  if(entry is WorkbenchEntry.Saved&&entry.id==id){
   message="打开失败：本机项目已不存在"
   selectedStory=null
   return@LaunchedEffect
  }
  val r=StoryRepository(server)
  val story=r.story(id);require(!story.testMode){"顺序测试作品暂不支持分支编排"}
  require(story.eyes=="mono"&&story.projection=="180-eq"){"仅支持单眼180°等距柱状作品"}
  val saved=runCatching{JSONArray(prefs.getString("$server:${story.id}",prefs.getString(story.id,"[]")))}.getOrDefault(JSONArray())
  val graph=prefs.getString("$server:${story.id}:graph",null)?.let{JSONObject(it)}
  val positions=(0 until saved.length()).associate{val v=saved.getJSONObject(it);v.getString("id") to CardPosition(v.getDouble("x").toFloat(),v.getDouble("y").toFloat(),v.getDouble("z").toFloat())}
  val videos=(0 until saved.length()).associate{val v=saved.getJSONObject(it);v.getString("id") to v.optString("video")}
  val titles=(0 until saved.length()).associate{val v=saved.getJSONObject(it);v.getString("id") to v.optString("title")}
  project=SpaceProject(story.id,story.title,entry=graph?.getString("entry")?:story.entry,projection=Projection.EQUIRECT_180,
   cards=story.nodes.mapIndexed{i,n->SpaceCard(n.id,CardKind.SCENE,titles[n.id]?.takeIf{it.isNotBlank()}?:n.title,positions[n.id]?:compactCardPosition(i),videos[n.id]?.takeIf{it.startsWith("content:")}?:n.video)},
   edges=graph?.getJSONArray("edges")?.let{rows->(0 until rows.length()).map{rows.getJSONObject(it).let{e->StoryEdge(e.getString("source"),e.getString("target"),e.getString("label"))}}}?:story.nodes.flatMap{n->n.choices.map{StoryEdge(n.id,it.target,it.label)}})
  message="编排样例副本：先选输出卡，再选目标卡。预览使用现有视频，不调用生成接口。"
  selectedCard=story.entry
 }catch(e:Exception){message=e.message?:"读取失败";selectedStory=null}finally{loading=false}}
 val p=project
 var agentSection by remember(p?.id) { mutableStateOf("script") }
 val media = rememberWorkbenchMedia(server, p) { update ->
  val current = project
  if (current != null) {
   val next = update(current)
   if (next != current) { store.save(next); project = next; dirty = false }
  }
 }
 val auto = rememberAutomaticWorkspace(server,p) { next ->
  if(project?.id==next.id && project!=next) { store.save(next);project=next;dirty=false }
 }
 var chapter by remember(p?.id) { mutableIntStateOf(0) }
 val scenes=p?.cards.orEmpty().filter { it.kind==CardKind.SCENE }
 val visibleIds=if(auto==null)null else scenes.drop(chapter*5).take(5).map{it.id}.toSet()
 val chapterNodes = p?.cards.orEmpty().filter { it.isStoryNode() && (visibleIds == null || it.id in visibleIds) }
 val graph = remember(p?.id, chapter, chapterNodes.map { it.id }) {
  GraphView(chapterNodes.map { it.position })
 }
 val panelLayout = remember(prefs) { WorkbenchPanelLayout(prefs) }
 val linkTargets=remember(p,source){
  if(p==null||source==null) emptySet() else SpaceGraph.linkTargets(p,source!!)
 }
 val session = preview
 if (session != null) {
  val revision = tick
  val node = session.current
  val phase = session.phase
  fun isCurrentRevision() = preview === session && tick == revision && session.current === node
  fun chooseBranch(index: Int) {
   // A hand grab dispatches after a short delay. A button may have already left this decision.
   if (isCurrentRevision() && session.phase == Phase.CHOOSING) {
    session.choose(index)
    tick++
   }
  }
  key(session, replayEpoch) {
   session.displayedVideo()?.let { video ->
    StoryVideo(video, session.story.projection, onEnd = {
     if (isCurrentRevision() && session.phase == Phase.PLAYING) {
      session.videoEnded()
      tick++
     }
    }, onError = {
     if (isCurrentRevision()) {
      message = "预览播放失败：$it"
      finishPreview()
     }
    })
   }
  }
  if(node!=null)key(node.id){GeneratedObjects(node.objects,phase==Phase.CHOOSING){target->val index=node.choices.indexOfFirst{it.target==target};if(index>=0)chooseBranch(index)}}
  val choices = node?.choices.orEmpty()
  val activeProp = if (phase == Phase.CHOOSING && node != null) {
   p?.cards?.firstOrNull { it.kind == CardKind.PROP && it.attachedTo == node.id }
  } else null
  val showcase = workbenchShowcase(session, hasAuthoredProp = activeProp != null)
  val propIndex = activeProp?.sourceCard?.let { target -> choices.indexOfFirst { it.target == target } } ?: -1
  val buttonChoices = choices.withIndex().filterNot { it.index == propIndex }
  val hasMixedChoices = propIndex >= 0 && buttonChoices.isNotEmpty()
  val propAction: (@Composable () -> Unit)? = if (activeProp != null && hasMixedChoices) {
   { PreviewPropOption(activeProp.title, choices[propIndex].label) { chooseBranch(propIndex) } }
  } else null
  if (activeProp != null && propIndex >= 0) {
   key(session, node?.id, activeProp.id, replayEpoch) {
    GrabBallTest(
     storyMode = true,
     propTitle = activeProp.title,
     propAsset = WorkbenchPropAsset.fromId(activeProp.propAssetId),
     onGrab = { chooseBranch(propIndex) },
     showStoryControls = !hasMixedChoices,
     onBack = ::finishPreview,
    )
   }
  }
  if (showcase != null) {
   key(session, node?.id, replayEpoch) {
    WorkbenchShowcasePreview(showcase, onExit = ::finishPreview) { target ->
     val index = choices.indexOfFirst { it.target == target }
     if (index >= 0) chooseBranch(index)
    }
   }
  } else if (propIndex < 0 || hasMixedChoices) {
   val previewControlHeight = if (phase == Phase.CHOOSING || phase == Phase.ENDING) 1.82f else 1.2f
   CardAttachment("preview-controls", CardPosition(0f, previewControlHeight, -1.8f)) {
    Column(
     Modifier.width(840.dp).padding(12.dp),
     horizontalAlignment = Alignment.CenterHorizontally,
     verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
     if (phase == Phase.CHOOSING || phase == Phase.ENDING) {
      StoryDecisionPanel(
       ending = phase == Phase.ENDING,
       choices = buttonChoices.map { it.value },
       onChoose = { index -> chooseBranch(buttonChoices[index].index) },
       onReplay = {
        if (isCurrentRevision() && session.phase in setOf(Phase.CHOOSING, Phase.ENDING)) {
         session.restart()
         replayEpoch++
         tick++
        }
       },
       onExit = ::finishPreview,
       exitLabel = "返回编排",
       propAction = propAction,
      )
     }
     if (phase != Phase.ENDING) {
      Row(
       Modifier.width(520.dp).xrSurface(radius = 22.dp).padding(horizontal = 18.dp, vertical = 12.dp),
       horizontalArrangement = Arrangement.spacedBy(16.dp),
       verticalAlignment = Alignment.CenterVertically,
      ) {
       Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text("编排预览", color = XrColors.Accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Text(session.current?.title ?: session.story.title, color = XrColors.Ink, fontSize = 20.sp,
         maxLines = 1, overflow = TextOverflow.Ellipsis)
       }
       XrButton("返回编排", ::finishPreview, Modifier.heightIn(min = 56.dp).widthIn(min = 128.dp))
      }
     }
    }
   }
  }
 } else {
   WorkshopStarfield()
   var playingPod by remember(p?.id,chapter) { mutableStateOf<String?>(null) }
   var podIssue by remember(p?.id,chapter) { mutableStateOf<Pair<String,String>?>(null) }
   ModeNavigation(creation=true, enabled=!saving, onSwitch={ requestExit(onPlay) })
   if (p != null && showAssets) {
    WorkbenchToolPanel(WorkbenchPanel.Assets, panelLayout, if(auto!=null)"作品资产库" else "创作团队", { showAssets = false },
     scrollKey = agentSection, controls = { if(auto!=null) AssetLibraryTabs(agentSection) { agentSection = it } }) {
     if(auto!=null) AutomaticAssets(p, agentSection, selectedCard, { id ->
      selectedCard = id
      chapter = scenes.indexOfFirst { it.id == id }.coerceAtLeast(0) / 5
     }, auto) else AgentWorkbenchPanel(server, p, agentSection, { agentSection = it }, selectedCard,
      onNode = { inspect(it, InspectorPage.Video) }, onPlan = { next ->
       if (project?.id == p.id) { store.save(next); project = next; dirty = false }
      }, media = media, onProp = { asset ->
       val current = project
       if (current != null) {
        val scene = current.cards.firstOrNull { it.kind == CardKind.SCENE && it.id == selectedCard }
        val card = SpaceCard(java.util.UUID.randomUUID().toString(), CardKind.PROP, asset.title,
         position = current.nextStoryPosition(), propAssetId = asset.id,
         attachedTo = scene?.id?.takeUnless { id -> current.cards.any { it.kind == CardKind.PROP && it.attachedTo == id } })
        change(current.copy(cards = current.cards + card)); inspect(card.id, InspectorPage.Interaction)
       }
      })
    }
   }
   if (p != null) {
    val card = p.cards.firstOrNull { it.id == selectedCard }
    val podPlayback: @Composable () -> Unit = {
     if (card?.kind == CardKind.SCENE && card.video != null) {
      WorkbenchButton(if (playingPod == card.id) "停止舱内播放" else "舱内播放", {
       podIssue = null
       playingPod = if (playingPod == card.id) null else card.id
      })
      podIssue?.takeIf { it.first == card.id }?.let { Text(it.second, color = WorkbenchColors.Danger, fontSize = 16.sp) }
     }
    }
    fun previewStory() {
     try { beginPreview(SpaceGraph.preview(p)) }
     catch (failure: IllegalArgumentException) {
      val id = (failure as? PreviewProblem)?.cardId
      if (id != null) inspect(id) else { inspectorPage = InspectorPage.Project; showInspector = true }
      source = null
      message = "无法预览：${failure.message ?: "请检查场景连线"}"
     }
    }
    fun openTools() { inspectorPage = InspectorPage.Project; showInspector = true }
    fun leaveProjectList() {
      project = null; selectedStory = null; selectedCard = null; source = null
      editingEdge = null; deletingScene = null; pendingExit = null; dirty = false
      inspectorPage = InspectorPage.Properties
      mediaPrefs.edit().remove("resumeStory").apply()
      message = "选择作品或新建项目"
    }
    fun removeNode(id: String) {
     val current = project ?: return
     change(SpaceGraph.remove(current, id))
     selectedCard = null; source = null; editingEdge = null; deletingScene = null
     message = "节点已移除，保存后生效"
    }
    MovableWorkbenchPanel(WorkbenchPanel.Controls, panelLayout) {
     Box(Modifier.size(editorRailWidth, editorRailHeight).workbenchGlass(40.dp)) {
      if(auto!=null){
       Row(Modifier.fillMaxSize(),horizontalArrangement=Arrangement.SpaceEvenly,verticalAlignment=Alignment.CenterVertically){
        WorkbenchButton("资产",{showAssets=!showAssets})
        WorkbenchButton("上一组",{chapter--;inspect(scenes[chapter*5].id)},enabled=chapter>0)
        Text("${chapter+1} / ${(scenes.size+4)/5}",color=WorkbenchColors.Ink)
        WorkbenchButton("下一组",{chapter++;inspect(scenes[chapter*5].id)},enabled=(chapter+1)*5<scenes.size)
        WorkbenchButton("预览",::previewStory,enabled=scenes.all{it.video!=null})
        WorkbenchButton("视频",{showInspector=!showInspector})
       }
      } else if (pendingExit == null) {
       EditorRail(saving, dirty, { addScene() }, ::saveLayout, ::previewStory, ::openTools,
        showAssets, showInspector, { showAssets = !showAssets }, { showInspector = !showInspector })
      } else {
       Row(Modifier.fillMaxSize().padding(horizontal=14.dp), horizontalArrangement=Arrangement.SpaceEvenly,
        verticalAlignment=Alignment.CenterVertically) {
        Text("放弃更改？", color=WorkbenchColors.Ink, fontSize=18.sp)
        WorkbenchButton("继续编辑", { pendingExit=null })
        WorkbenchButton("放弃离开", { val leave = pendingExit; pendingExit=null; leave?.invoke() }, enabled=!saving, tone=XrButtonTone.Danger)
       }
      }
     }
    }
    if (auto==null && pendingExit == null) WristControls(saving, dirty, ::saveLayout, ::previewStory)
    if(showInspector && auto!=null){
     WorkbenchToolPanel(WorkbenchPanel.Inspector,panelLayout,"节点演出",{showInspector=false},scrollKey=card?.id){
      podPlayback()
      AutomaticVideo(p,card,auto) { video -> card?.let { beginPreview(SpaceGraph.previewClip(p,it.id,it.title,video)) } }
     }
    } else if (showInspector) {
     WorkbenchToolPanel(WorkbenchPanel.Inspector, panelLayout, if (inspectorPage == InspectorPage.Video) "视频制作" else null, { if (preview == null) showInspector=false },
      scrollKey = card?.id to inspectorPage,
      controls = { InspectorHeader(p, card, inspectorPage) { inspectorPage = it } },
     ) {
      if (message.isNotBlank() && (inspectorPage == InspectorPage.Project || message.startsWith("无法") || message.contains("失败")))
       Text(message, color=WorkbenchColors.Muted, fontSize=15.sp)
      if (inspectorPage == InspectorPage.Video) podPlayback()
      when (inspectorPage) {
       InspectorPage.Video -> NodeVideoPanel(p, card, media, onStoryboard = {
        showAssets = true; agentSection = "storyboard"
       }, onPrompt = { prompt ->
        val current = project
        if (current != null && card != null) {
         val updated = current.plan()
         updated.rows("shots").find { it.optString("id") == card.id }?.let { shot ->
          shot.put("videoPrompt180",prompt)
          val next = current.copy(creation=updated.toString())
          store.save(next); project=next; dirty=false
         }
        }
       }, onPreview = { node -> node.video?.let { beginPreview(SpaceGraph.previewClip(p,node.id,node.title,it)) } })
       InspectorPage.Properties -> if (card == null) {
        WorkbenchNotice("选择画布中的节点，查看属性。")
       } else {
        WorkbenchHeading("名称")
        WorkbenchField(card.title, { name ->
         val current = project
         if (current != null) change(current.copy(cards=current.cards.map { if (it.id==card.id) it.copy(title=name) else it }))
        })
        if (card.kind == CardKind.SCENE) {
         Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
          val isEntry = p.entry == card.id
          if (isEntry) {
           Text("当前开场", Modifier.align(Alignment.CenterVertically).padding(horizontal=10.dp),
            color=WorkbenchColors.Accent,fontSize=16.sp)
          } else WorkbenchButton("设为开场", { change(p.copy(entry=card.id,revision=p.revision+1)) })
          WorkbenchButton("预览本段", {
           card.video?.let { video ->
            try { beginPreview(SpaceGraph.previewClip(p,card.id,card.title,video)) }
            catch (failure: PreviewProblem) { message="无法预览：${failure.message}" }
           }
          }, enabled=!saving && !card.video.isNullOrBlank())
         }
        }
        HorizontalDivider(color=WorkbenchColors.Line)
        if (deletingScene == card.id) {
         Text("移除节点和关联连线？素材文件会保留。", color=WorkbenchColors.Muted)
         Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
          WorkbenchButton("确认移除", { removeNode(card.id) }, tone=XrButtonTone.Danger)
          WorkbenchButton("取消", { deletingScene=null })
         }
        } else WorkbenchButton("移除节点", { deletingScene=card.id }, tone=XrButtonTone.Quiet)
       }
       InspectorPage.Interaction -> if (card != null) {
        if (source == card.id) {
         WorkbenchHeading("连线文字")
         WorkbenchField(label, { label=it }, "玩家看到的选项")
         Text(if(linkTargets.isEmpty()) "没有可连接的目标" else "选择画布中高亮的目标节点。",color=WorkbenchColors.Muted)
         WorkbenchButton("取消连线", { source=null })
        } else if (card.isStoryNode()) {
         WorkbenchButton("从此节点连线", { source=card.id; label="继续故事"; editingEdge=null })
        }
        if (card.kind == CardKind.PROP) {
         PropTriggers(p,card) { edge ->
          try { change(SpaceGraph.connect(p,edge)); message="" }
          catch (error: IllegalArgumentException) { message="无法连接：${error.message}" }
         }
        } else if (card.kind == CardKind.SCENE) {
         val outgoing=p.edges.filter { it.source==card.id }
         WorkbenchHeading("后续片段 · ${outgoing.size}")
         if (outgoing.isEmpty()) Text("当前场景是结局。",color=WorkbenchColors.Muted)
         outgoing.forEach { edge ->
          key(edge.source,edge.target) {
           Column(Modifier.fillMaxWidth().workbenchSurface(radius=14.dp).padding(12.dp), verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text("前往  " + p.cards.firstOrNull { it.id==edge.target }?.title.orEmpty(),color=WorkbenchColors.Muted,fontSize=15.sp)
            if (editingEdge==edge) {
             WorkbenchField(edgeText,{edgeText=it})
             Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
              WorkbenchButton("应用文字", { change(p.copy(edges=p.edges.map { if (it==edge) it.copy(label=edgeText.trim()) else it })); editingEdge=null },
               enabled=edgeText.isNotBlank(),tone=XrButtonTone.Primary)
              WorkbenchButton("取消",{editingEdge=null})
             }
            } else {
             Text(edge.label,color=WorkbenchColors.Ink,fontSize=19.sp)
             Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
              WorkbenchButton("编辑文字", { editingEdge=edge; edgeText=edge.label })
              WorkbenchButton("删除连接", { change(p.copy(edges=p.edges-edge)); if(editingEdge==edge) editingEdge=null }, tone=XrButtonTone.Quiet)
             }
            }
           }
          }
         }
        }
        linkEdit?.takeIf { it.after==p }?.let { edit ->
         WorkbenchButton("撤销连线", { change(edit.before.copy(revision=p.revision+1)); linkEdit=null },enabled=!saving)
        }
       }
       InspectorPage.Project -> {
        WorkbenchHeading("项目名称")
        WorkbenchField(p.title,{change(p.copy(title=it))})
        Text("期望时长 · ${projectionLabel(p.projection)}",color=WorkbenchColors.Muted)
        WorkbenchField(p.duration,{change(p.copy(duration=it))},"例如约两分钟")
        if (p.idea.isNotBlank()) Text(p.idea,color=WorkbenchColors.Muted)
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
         WorkbenchButton(if(showAssets) "收起团队" else "创作团队", { showAssets=!showAssets })

        }
        WorkbenchButton("节点归位", {
         var index=0
         change(p.copy(cards=p.cards.map { if (it.isStoryNode()) it.copy(position=compactCardPosition(index++)) else it }))
         message="节点已归位，保存后保留位置"
        })
        HorizontalDivider(color=WorkbenchColors.Line)
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
         WorkbenchButton("项目列表", { requestExit(::leaveProjectList) }, enabled=!saving)
         WorkbenchButton("返回工坊", { requestExit(onExit) }, enabled=!saving)
        }
       }
      }
     }
    }
   }
  if (p != null) {
   val links = remember(p.cards,p.edges,visibleIds,graph) {
    val nodes = p.cards.filter { it.isStoryNode() && (visibleIds==null || it.id in visibleIds) }.associateBy { it.id }
    buildList {
     fun connect(a:String?,b:String?) {
      val from=nodes[a] ?: return
      val to=nodes[b] ?: return
      add(PodLink(from.id,to.id,graph.place(from.position),graph.place(to.position)))
     }
     p.edges.forEach { connect(it.source,it.target) }
     nodes.values.filter { it.kind==CardKind.PROP }.forEach { connect(it.attachedTo,it.id);connect(it.id,it.sourceCard) }
    }.distinct()
   }
   HoloConnections(links,halfWidth*.91f,halfHeight*.73f)
  }
   if (p == null && selectedStory == null) NativePanel("XRZAOProjects") {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=32.dp,vertical=20.dp),
     verticalArrangement=Arrangement.spacedBy(16.dp)) projectList@{
     pendingExit?.let { leave ->
      WorkbenchNotice("离开会放弃当前编辑。", WorkbenchColors.Danger)
      Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
       WorkbenchButton("继续编辑",{pendingExit=null})
       WorkbenchButton("放弃并离开",leave,enabled=!saving,tone=XrButtonTone.Danger)
      }
      return@projectList
     }
     Row(Modifier.fillMaxWidth(), verticalAlignment=Alignment.CenterVertically) {
      Text("项目列表",Modifier.weight(1f).semantics { heading() },color=WorkbenchColors.Ink,fontSize=27.sp)
      WorkbenchButton("返回工坊",{requestExit(onExit)},tone=XrButtonTone.Quiet)
     }
     if (message.isNotBlank()) Text(message,color=WorkbenchColors.Muted,fontSize=16.sp)
     Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp),verticalAlignment=Alignment.CenterVertically){
       WorkbenchButton("本机项目 · ${localProjects.size}",{publishedTab=false},
        modifier=Modifier.semantics{stateDescription=if(!publishedTab)"已选中" else "未选中"},
        tone=XrButtonTone.Quiet, selected=!publishedTab)
       WorkbenchButton("已发布 · ${gallery.size}",{publishedTab=true},
        modifier=Modifier.semantics{stateDescription=if(publishedTab)"已选中" else "未选中"},
        tone=XrButtonTone.Quiet, selected=publishedTab)
      Spacer(Modifier.weight(1f))
       WorkbenchButton(if(creating)"收起表单" else "＋ 新建项目",{creating=!creating},
        tone=if(creating) XrButtonTone.Quiet else XrButtonTone.Primary)
     }
      if(creating){
       Column(Modifier.fillMaxWidth().workbenchSurface(raised=true).padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
        Text("新建项目",color=WorkbenchColors.Ink,fontSize=21.sp,fontWeight=FontWeight.SemiBold)
        WorkbenchField(newTitle,{newTitle=it},"项目名称")
        Text("预览投影",color=WorkbenchColors.Muted,fontSize=15.sp)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp),
         verticalAlignment=Alignment.CenterVertically){
         Text("单眼 180° 等距柱状", color=WorkbenchColors.Muted, fontSize=16.sp)
         Spacer(Modifier.weight(1f))
         WorkbenchButton("创建项目",enabled=!saving,tone=XrButtonTone.Primary,onClick={
          selectedStory=null
          project=SpaceProject("local-"+java.util.UUID.randomUUID(),newTitle.trim().ifBlank{"未命名项目"})
          dirty=true;source=null;selectedCard=null;creating=false;showAssets=true
          message="在左侧整理剧本与分镜，选中节点后在右侧制作视频。"
          saveLayout()
         })
        }
       }
      }
      if(!publishedTab&&localProjects.isEmpty()&&!creating) WorkbenchNotice("本机还没有项目。新建一个，或从已发布作品开始编排。")
     if(!publishedTab)localProjects.forEach{(id,title)->
       Row(Modifier.fillMaxWidth().workbenchSurface(raised=true).padding(14.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
        Text(title,modifier=Modifier.weight(1f),maxLines=2,fontSize=19.sp,color=WorkbenchColors.Ink,overflow=TextOverflow.Ellipsis)
        WorkbenchButton("打开",{deletingProject=null;selectedStory=id},enabled=!loading&&!saving)
        WorkbenchButton("删除",{deletingProject=id},enabled=!loading&&!saving,tone=XrButtonTone.Quiet)
      }
      if(deletingProject==id){
        WorkbenchNotice("删除「$title」的本机编排？素材文件会保留。",WorkbenchColors.Danger)
       Row(horizontalArrangement=Arrangement.spacedBy(12.dp)){
         WorkbenchButton("确认删除",enabled=!saving,tone=XrButtonTone.Danger,onClick={saving=true;scope.launch{try{
         withContext(Dispatchers.IO){store.delete(id)}
         localProjects=store.list()
         if(mediaPrefs.getString("resumeStory",null)==id)mediaPrefs.edit().remove("resumeStory").remove("importWorkspace").apply()
         if(selectedStory==id)selectedStory=null
         deletingProject=null;message="本机项目已删除，素材文件保留"
         }catch(e:Exception){message=e.message?:"删除失败"}finally{saving=false}}})
         WorkbenchButton("取消",{deletingProject=null},enabled=!saving)
       }
      }
     }
     if(publishedTab){
      gallery.forEach{item->
        Row(Modifier.fillMaxWidth().workbenchSurface(raised=true).padding(12.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(16.dp)){
        StoryArtwork(item.cover,Modifier.width(144.dp).height(86.dp).clip(RoundedCornerShape(12.dp)))
         Text(item.title,modifier=Modifier.weight(1f),maxLines=2,fontSize=19.sp,color=WorkbenchColors.Ink,overflow=TextOverflow.Ellipsis)
         WorkbenchButton("打开编排副本",{selectedStory=item.id},enabled=!loading)
       }
      }
       if(gallery.isEmpty())WorkbenchNotice(if(loading)"正在加载作品…" else "暂无已发布作品")
       WorkbenchButton(if(loading)"正在加载…" else "刷新作品",{retry++},enabled=!loading,tone=XrButtonTone.Quiet)
     }
    }
   }
  if (p != null) {
   val scripts=remember(p.creation){p.plan().rows("shots").associateBy{it.optString("id")}}
   val cards = chapterNodes
   val objects=remember(p.creation,selectedCard){
    val planned=if(auto!=null && selectedCard!=null)p.placedObjects(selectedCard!!) else emptyList()
    planned.mapIndexed { index,obj ->
     obj.copy(position=CardPosition((index-(planned.size-1)/2f)*.65f,1.42f,-1.65f))
    }
   }
   val targets=remember(cards,graph,objects) {
    cards.associate { it.id to graph.place(it.position) } + objects.associate { it.id to it.position }
   }
   val pointed=pointedPod(targets,halfWidth,halfHeight)
   if(objects.isNotEmpty()||cards.any{it.kind==CardKind.PROP})SpatialView(initial={scene,_->
    val light=Entity()
    light.components.set(PointLightComponent(Color4(.88f,.95f,1f,1f),125f,4f))
    light.components[TransformComponent::class.java]?.setPosition(Vector3(-.35f,2.1f,-.7f))
    scene.addEntity(light)
   })
   cards.forEach { card -> key(card.id,card.propAssetId) {
    val isSource = source==card.id
    val canLink = card.id in linkTargets
    val chosen = selectedCard==card.id
    val hasCandidateVideo = !scripts[card.id]?.optString("candidateVideoId").isNullOrBlank()
    val state=when { isSource->"连线起点";canLink->"可连接";chosen->"已选择";else->"未选择" }
    val detail=when {
     podIssue?.first==card.id -> podIssue!!.second
     card.kind==CardKind.PROP -> p.cards.find{it.id==card.sourceCard}?.let{"触发 → "+it.title} ?: "选择后可查看互动设置"
     else -> scripts[card.id]?.optString("videoIntent")?.takeIf{it.isNotBlank()}
      ?: if(hasCandidateVideo) "可在节点演出中预览" else if(card.video==null)"待生成节点演出" else p.edges.filter{it.source==card.id}.joinToString(" · "){it.label}.ifBlank{"故事结局"}
    }
    val position=graph.place(card.position)
    val playing=playingPod==card.id && card.video!=null
    val beginLink: () -> Unit = {
     source = card.id
     inspect(card.id, InspectorPage.Interaction)
     label = "继续故事"
     message = ""
    }
    val moveNode: (Float, Float) -> Unit = move@{ dx, dy ->
     val live = project ?: return@move
     val updated = live.cards.map { node ->
      if (node.id != card.id) node else node.copy(position = node.position.copy(
       x = (node.position.x + dx / graph.sx).coerceIn(-3f, 3f),
       y = (node.position.y + dy / graph.sy).coerceIn(.4f, 2.8f)
      ))
     }
     change(live.copy(cards = updated))
    }
    HoloPod(card, position, chosen, state, detail, canLink, isSource, playing,
     card.video != null && source == null, pointed == card.id,
     hasCandidateVideo = hasCandidateVideo,
     onSelect = {
      if (canLink && label.isNotBlank()) linkTo(card.id)
      else if (source == null) {
       if (!chosen) playingPod = null
       inspect(card.id)
      }
     }, onPlay = {
      podIssue = null
      if (card.kind == CardKind.SCENE && card.video != null) {
       playingPod = null
       beginPreview(SpaceGraph.previewClip(p,card.id,card.title,card.video))
      } else if (playing) playingPod = null else {
       inspect(card.id)
       playingPod = card.id
      }
     },
     onLink = if (auto == null && chosen && source == null) beginLink else null,
     onMove = if (auto == null) moveNode else null)
    if(playing)key(card.video){PodFilm(card.video!!,PodScreen(position,halfWidth*.90f,halfHeight*77/117.5f),
     onEnd={playingPod=null},onError={podIssue=card.id to it;playingPod=null})}
   }}
   // Generated props occupy their planned positions only for the scene under inspection.
   objects.forEach { obj -> key("generated",obj.id,obj.model) {
    val parent=selectedCard!!
    val prop=SpaceCard(obj.id,CardKind.PROP,obj.name,interaction=obj.interaction)
    HoloPod(prop,obj.position,false,"剧情道具",obj.target?.let { id->p.cards.find{it.id==id}?.let{"触发 → "+it.title} }
     ?: obj.name,false,false,false,false,pointed==obj.id,{inspect(parent)},{},null,null,generated=obj)
   }}
  }
 }
}

@Composable
private fun WorkbenchShowcasePreview(
 showcase: LobbyShowcase,
 onExit: () -> Unit,
 onChooseTarget: (String) -> Unit,
) {
 var assistedSide by remember { mutableStateOf<ShowcaseSide?>(null) }
 var status by remember { mutableStateOf("") }
 ShowcasePlacement(
  model = showcase.model,
  config = showcase.placement,
  assistedSide = assistedSide,
  floatingLabels = showcase.left.title to showcase.right.title,
  onAssist = { side -> if (assistedSide == null) assistedSide = side },
  onStatus = { status = it },
  guide = { ShowcaseGuide(showcase, status, onExit, exitLabel = "返回编排") },
  onPlaced = { side -> showcase.option(side).target?.let(onChooseTarget) },
 )
}

@Composable internal fun WorkbenchPropLibrary(onSelect: (WorkbenchPropAsset) -> Unit) {
 WorkbenchPropAsset.entries.chunked(2).forEach { pair ->
  Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
   pair.forEach { asset ->
    AssetTile(asset, Modifier.weight(1f)) { onSelect(asset) }
   }
   if (pair.size == 1) Spacer(Modifier.weight(1f))
  }
 }
}

@Composable
private fun WorkbenchToolPanel(
 side: WorkbenchPanel,
 layout: WorkbenchPanelLayout,
 title: String?,
 onClose: () -> Unit,
 scrollKey: Any? = null,
 controls: @Composable () -> Unit = {},
 body: @Composable () -> Unit,
) {
 MovableWorkbenchPanel(side, layout) {
   Column(Modifier.size(side.width, side.height).workbenchGlass().padding(horizontal=24.dp,vertical=22.dp),
    verticalArrangement=Arrangement.spacedBy(10.dp)) {
    Row(Modifier.fillMaxWidth(), verticalAlignment=Alignment.CenterVertically) {
     if (title != null) Text(title, Modifier.weight(1f).semantics { heading() },
      color=WorkbenchColors.Ink,style=workbenchTitle)
     else Spacer(Modifier.weight(1f))
     WorkbenchButton("收起", onClose, tone=XrButtonTone.Quiet)
    }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
     WorkbenchButton(if(side==WorkbenchPanel.Assets) "移到左侧" else "移到右侧",
      {layout.placeAside(side)},Modifier.weight(1f),tone=XrButtonTone.Quiet)
     WorkbenchButton("复位",{layout.reset(side)},Modifier.weight(1f),tone=XrButtonTone.Quiet)
     WorkbenchButton("内折",{layout.fold(side,true)},Modifier.weight(1f),tone=XrButtonTone.Quiet)
     WorkbenchButton("展开",{layout.fold(side,false)},Modifier.weight(1f),tone=XrButtonTone.Quiet)
    }
    controls()
    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(key(scrollKey) { rememberScrollState() }),
     verticalArrangement=Arrangement.spacedBy(17.dp)){body()}
   }
 }
}

@Composable internal fun WorkbenchHeading(title: String) {
 Text(title,Modifier.padding(top=4.dp).semantics { heading() },color=WorkbenchColors.Ink,fontWeight=FontWeight.SemiBold,fontSize=21.sp,lineHeight=29.sp)
}

@Composable
private fun PreviewPropOption(title: String, branchLabel: String, onUse: () -> Unit) {
 Row(
  Modifier.fillMaxWidth().xrSurface(raised = true, radius = 16.dp).padding(14.dp),
  horizontalArrangement = Arrangement.spacedBy(16.dp),
  verticalAlignment = Alignment.CenterVertically,
 ) {
  Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
   Text(
    branchLabel, color = XrColors.Ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold,
    maxLines = 2, overflow = TextOverflow.Ellipsis,
   )
   Text("捏合抓取「$title」，或点击使用", color = XrColors.Muted, fontSize = 16.sp,
    maxLines = 2, overflow = TextOverflow.Ellipsis)
  }
  XrButton(
   "点击使用", onUse, modifier = Modifier.heightIn(min = 64.dp).widthIn(min = 142.dp),
   tone = XrButtonTone.Primary,
  )
 }
}

@Composable private fun WorkbenchNotice(text:String,color:Color=WorkbenchColors.Muted){
 Box(Modifier.fillMaxWidth().workbenchSurface(raised=true,radius=14.dp).padding(16.dp)){
  Text(text,color=color,fontSize=16.sp)
 }
}

@Composable internal fun WorkbenchField(value:String,onValueChange:(String)->Unit,placeholder:String="",modifier:Modifier=Modifier){
 TextField(
  value=value,onValueChange=onValueChange,
  modifier=modifier.fillMaxWidth().heightIn(min=52.dp),
  placeholder={if(placeholder.isNotEmpty())Text(placeholder)},
  colors=TextFieldDefaults.textFieldColors(
   textColor=WorkbenchColors.Ink,backgroundColor=WorkbenchColors.Panel,focusedColor=WorkbenchColors.Raised,
   placeholderColor=WorkbenchColors.Muted,errorColor=WorkbenchColors.Danger,
  ),
 )
}

@Composable private fun CardAttachment(id:String,position:CardPosition,yaw:Float=0f,scale:Float=1f,body:@Composable ()->Unit){
 var entity by remember{mutableStateOf<Entity?>(null)}
 val entranceDelay=0L
 val reveal=entranceProgress(entranceDelay)
 LaunchedEffect(entity,position,yaw,reveal){entity?.components?.get(TransformComponent::class.java)?.apply{setPosition(Vector3(position.x,position.y-.025f*(1f-reveal),position.z-.06f*(1f-reveal)));setEulerAngles(EulerAngles(0f,yaw,0f))}}
 SpatialView(initial={content,attachments->attachments.entity(id)?.let{e->entity=e;e.components[TransformComponent::class.java]?.apply{setScaleVector(Vector3(scale,scale,1f));setPosition(Vector3(position.x,position.y-.025f,position.z-.06f));setEulerAngles(EulerAngles(0f,yaw,0f))};content.addEntity(e)}},attachments={AttachmentPanel(id){SpatialEntrance(entranceDelay){body()}}})
}
