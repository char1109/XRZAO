package com.chaer.rumeng.domain

data class CardPosition(val x:Float=0f,val y:Float=1.4f,val z:Float=-2f)
enum class CardKind { BRIEF, REFERENCE, SCENE, PROP }
enum class Projection { EQUIRECT_180, EQUIRECT_360 }
data class SpaceCard(
 val id: String,
 val kind: CardKind,
 val title: String,
 val position: CardPosition = CardPosition(),
 val video: String? = null,
 val image: String? = null,
 val sourceCard: String? = null,
 val attachedTo: String? = null,
 val interaction: String = "抓取",
 val propAssetId: String? = null,
 val agentRole: String? = null,
)
data class StoryEdge(val source:String,val target:String,val label:String)
data class SpaceProject(val id:String,val title:String,val revision:Long=0,val entry:String?=null,
 val projection:Projection=Projection.EQUIRECT_180,val cards:List<SpaceCard> = emptyList(),val edges:List<StoryEdge> = emptyList(),
 val idea:String="",val duration:String="",val creation:String?=null)

class PreviewProblem(message:String,val cardId:String?=null):IllegalArgumentException(message)
internal const val WORKBENCH_PREVIEW_FORMAT = "工坊预览仅支持单眼 180° 等距柱状视频"

/** Only story edges carry execution semantics; layout does not affect story order. */
object SpaceGraph {
 fun linkTargets(project: SpaceProject, source: String): Set<String> {
  val linkableKinds = setOf(CardKind.SCENE, CardKind.PROP)
  val from = project.cards.firstOrNull { it.id == source && it.kind in linkableKinds }
   ?: return emptySet()
  return project.cards.filter { target ->
   val existingBinding = (from.kind == CardKind.PROP && from.sourceCard == target.id) ||
    (target.kind == CardKind.PROP && target.attachedTo == from.id)
   if (target.id == from.id || target.kind !in linkableKinds || existingBinding) {
    false
   } else {
    try {
     connect(project, StoryEdge(from.id, target.id, "继续故事"))
     true
    } catch (_: IllegalArgumentException) {
     false
    }
   }
  }.mapTo(mutableSetOf()) { it.id }
 }
 fun connect(p:SpaceProject,e:StoryEdge):SpaceProject {
  require(e.source!=e.target&&e.label.isNotBlank()){ "连接需要不同节点和选项文字" }
  val from=p.cards.first{it.id==e.source};val to=p.cards.first{it.id==e.target}
  if(from.kind==CardKind.PROP||to.kind==CardKind.PROP){
   require((from.kind==CardKind.SCENE&&to.kind==CardKind.PROP)||(from.kind==CardKind.PROP&&to.kind==CardKind.SCENE)){"道具只能连接视频场景"}
   val prop=if(from.kind==CardKind.PROP)from else to
   val updated=if(from.kind==CardKind.SCENE)prop.copy(attachedTo=from.id)else prop.copy(sourceCard=to.id)
   require(updated.attachedTo==null||updated.attachedTo!=updated.sourceCard){"道具不能跳回所属片段"}
   require(p.cards.none{it.id!=prop.id&&it.kind==CardKind.PROP&&it.attachedTo==updated.attachedTo&&updated.attachedTo!=null}){"这个片段已有道具"}
   val old=p.edges.filterNot{it.source==prop.attachedTo&&it.target==prop.sourceCard&&it.label=="拿起${prop.title}"}
   var next=p.copy(cards=p.cards.map{if(it.id==prop.id)updated else it},edges=old,revision=p.revision+1)
   if(updated.attachedTo!=null&&updated.sourceCard!=null&&!next.edges.any{it.source==updated.attachedTo&&it.target==updated.sourceCard})next=connect(next,StoryEdge(updated.attachedTo,updated.sourceCard,"拿起${updated.title}"))
   return next
  }
  require(listOf(e.source,e.target).all{id->p.cards.any{it.id==id&&it.kind==CardKind.SCENE}})
  require(p.edges.none{it.source==e.source&&it.target==e.target}){"连接已存在"}
  require(p.edges.count{it.source==e.source}<3){"最多三个剧情选项"}
  val next=p.copy(revision=p.revision+1,edges=p.edges+e)
  require(!hasCycle(next)){"第一版不支持循环剧情"}
  return next
 }
 fun remove(p:SpaceProject,id:String):SpaceProject{
  val removed=p.cards.firstOrNull{it.id==id}
  return p.copy(revision=p.revision+1,entry=p.entry?.takeUnless{it==id},cards=p.cards.filterNot{it.id==id}.map{if(it.kind==CardKind.PROP)it.copy(attachedTo=it.attachedTo?.takeUnless{v->v==id},sourceCard=it.sourceCard?.takeUnless{v->v==id})else it},edges=p.edges.filterNot{it.source==id||it.target==id||(removed?.kind==CardKind.PROP&&it.source==removed.attachedTo&&it.target==removed.sourceCard&&it.label=="拿起${removed.title}")})
 }
 private fun hasCycle(p:SpaceProject):Boolean {
  val active=mutableSetOf<String>();val done=mutableSetOf<String>()
  fun visit(id:String):Boolean{if(id in active)return true;if(id in done)return false;active.add(id)
   if(p.edges.filter{it.source==id}.any{visit(it.target)})return true
   active.remove(id);done.add(id);return false}
  return p.cards.any{visit(it.id)}
 }
 private fun requirePreviewProjection(project: SpaceProject) {
  if (project.projection != Projection.EQUIRECT_180) throw PreviewProblem(WORKBENCH_PREVIEW_FORMAT)
 }

 fun previewClip(project: SpaceProject, id: String, title: String, video: String): Story {
  requirePreviewProjection(project)
  return Story(project.id, title, id, listOf(Node(id, title, video)))
 }

 fun preview(input:SpaceProject):Story {
  requirePreviewProjection(input)
  // Visible prop bindings are authoritative, including projects saved before derived edges existed.
  val derived=input.cards.filter{it.kind==CardKind.PROP&&it.attachedTo!=null&&it.sourceCard!=null}.map{StoryEdge(it.attachedTo!!,it.sourceCard!!,"拿起${it.title}")}
  val p=input.copy(edges=(input.edges+derived).distinctBy{it.source to it.target})
  require(p.cards.map{it.id}.distinct().size==p.cards.size){"卡牌ID重复"}
  val scenes=p.cards.filter{it.kind==CardKind.SCENE};val ids=scenes.map{it.id}.toSet()
  val props=p.cards.filter{it.kind==CardKind.PROP}
  require(props.map{it.attachedTo}.distinct().size==props.size){"当前每个片段仅支持一个剧情道具"}
  props.forEach{prop->
   if(prop.attachedTo !in ids||prop.sourceCard !in ids)throw PreviewProblem("${prop.title} 需要选择所属片段和触发目标",prop.id)
   require(prop.attachedTo!=prop.sourceCard){"${prop.title} 不能跳回所属片段"}
  }
  val entry=p.entry?.takeIf{it in ids}?:throw PreviewProblem("请指定开场",scenes.firstOrNull()?.id)
  require(p.edges.all{it.source in ids&&it.target in ids&&it.label.isNotBlank()})
  require(!hasCycle(p));require(p.edges.distinctBy{it.source to it.target}.size==p.edges.size)
  val visited=mutableSetOf<String>()
  fun walk(id:String){if(visited.add(id))p.edges.filter{it.source==id}.forEach{walk(it.target)}}
  walk(entry)
  val nodes=scenes.filter{it.id in visited}.map{c->val links=p.edges.filter{it.source==c.id}
   require(links.size in 0..3){"每个场景最多三个选项；单条连接显示继续按钮"}
   val video=c.video?.takeIf{it.isNotBlank()}?:throw PreviewProblem("${c.title} 尚无可播放视频",c.id)
   Node(c.id,c.title,video,choices=links.map{Choice(it.label,it.target)})}
  return Story(p.id,p.title,entry,nodes)
 }
}

/** Input adapter supplies positions already converted into Stage meters. */
class CardInteractionController(private val read:()->SpaceProject,private val write:(SpaceProject)->Unit){
 private var grabbed:String?=null
 private var origin:CardPosition?=null
 private var linkSource:String?=null
 fun beginGrab(id:String){check(grabbed==null);origin=read().cards.first{it.id==id}.position;grabbed=id}
 fun move(position:CardPosition){require(listOf(position.x,position.y,position.z).all{it.isFinite()})
  val id=grabbed?:return;val p=read();write(p.copy(cards=p.cards.map{if(it.id==id)it.copy(position=position)else it}))}
 fun endGrab(cancel:Boolean=false){if(grabbed==null)return;if(cancel)move(origin!!)
  val p=read();write(p.copy(revision=p.revision+1));grabbed=null;origin=null}
 fun beginLink(id:String){require(read().cards.any{it.id==id&&it.kind==CardKind.SCENE});linkSource=id}
 fun completeLink(target:String,label:String){val source=checkNotNull(linkSource);write(SpaceGraph.connect(read(),StoryEdge(source,target,label)));linkSource=null}
 fun cancelLink(){linkSource=null}
}
