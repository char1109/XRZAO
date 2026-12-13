package com.chaer.rumeng.content

import androidx.compose.runtime.*
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pico.spatial.core.ecs.*
import com.pico.spatial.core.ecs.resource.*
import com.pico.spatial.core.math.*
import com.pico.spatial.tracking.hand.*
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.design.*
import com.chaer.rumeng.ui.XrButton
import com.chaer.rumeng.ui.XrButtonTone
import com.chaer.rumeng.ui.XrColors
import com.chaer.rumeng.ui.xrSurface
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.sqrt

/** Close-range joint-based grabbing: no ray or mouse fallback masquerading as hand input. */
@Composable internal fun GrabBallTest(
 storyMode:Boolean=false,
 propTitle:String="剧情道具",
 onGrab:(()->Unit)?=null,
 showStoryControls:Boolean=true,
 propAsset:WorkbenchPropAsset=WorkbenchPropAsset.EnergyBall,
 onBack:()->Unit,
){
 val showControls = !storyMode || showStoryControls
 val isEnergyBall = propAsset == WorkbenchPropAsset.EnergyBall
 val showAssetNotice = storyMode && !showControls && !isEnergyBall
 val pickupRadius = if (isEnergyBall) .11f else .13f
 val grabCallback by rememberUpdatedState(onGrab)
 var status by remember{mutableStateOf("请把手伸到球旁，张开后再捏合")}
 var reset by remember{mutableIntStateOf(0)}
 var rest by remember(propAsset) { mutableStateOf(Vector3(0f,1.25f,-.45f)) }
 var prop by remember(propAsset){mutableStateOf<Entity?>(null)}
 var paint by remember(propAsset){mutableStateOf<PhysicallyBasedMaterial?>(null)}
 var assetUnavailable by remember(propAsset){mutableStateOf(false)}
 var fired by remember(propAsset,reset){mutableStateOf(false)}
 val unavailableNotice = "未能显示「$propTitle」，可点击使用继续。"
 val handDots=remember{mutableListOf<List<Entity>>()}
 val pinchDots=remember{mutableListOf<Entity>()}
 var latestHand by remember{mutableStateOf<Vector3?>(null)}
 var resetAtHand by remember{mutableStateOf(false)}
 fun useProp(){
  if(fired)return
  fired=true
  grabCallback?.invoke()
 }
 DisposableEffect(prop){
  val loaded=prop
  onDispose { if(!isEnergyBall)loaded?.destroy(true) }
 }
 LaunchedEffect(prop,reset){
  val entity=prop?:return@LaunchedEffect
  val provider=HandTrackingProvider()
  var center=if(resetAtHand)latestHand?:rest else rest
  var owner:Int?=null
  var offset=Vector3(0f,0f,0f)
  val closed=booleanArrayOf(true,true)
  var grabScheduled=false
  var lastRender=0L
  var lastFrame=android.os.SystemClock.elapsedRealtime()
  fun place(){entity.components[TransformComponent::class.java]?.setPosition(center)}
  fun distance(a:Vector3,b:Vector3):Float{val x=a.x-b.x;val y=a.y-b.y;val z=a.z-b.z;return sqrt(x*x+y*y+z*z)}
  fun valid(v:Vector3)=v.x.isFinite()&&v.y.isFinite()&&v.z.isFinite()&&distance(v,Vector3(0f,0f,0f))>.01f
  fun hideHand(i:Int){handDots.getOrNull(i)?.forEach{it.components[ModelComponent::class.java]?.isVisible=false};pinchDots.getOrNull(i)?.components?.get(ModelComponent::class.java)?.isVisible=false}
  place()
  try{
   val result=provider.start()
   android.util.Log.i("XRZAOGrab","hand provider start=$result")
   status=if(isEnergyBall)"手追踪：$result · 球直径12厘米" else "手追踪：$result"
   val watchdog=launch{while(true){delay(300);if(android.os.SystemClock.elapsedRealtime()-lastFrame>700){owner=null;closed.fill(true);latestHand=null;hideHand(0);hideHand(1);status="未收到手部数据，请启用摄像头手势并保持窗口焦点";paint?.setBaseColor(Color4(.2f,.65f,1f,1f))}}}
   try{provider.dataFlow.collectLatest{data->
    lastFrame=android.os.SystemClock.elapsedRealtime()
    if(lastFrame-lastRender<33)return@collectLatest
    lastRender=lastFrame
    val poses=listOf(data.left,data.right)
    var nearest=Float.MAX_VALUE
    var tracked=false
    latestHand=null
    for(i in 0..1){
     val pose=poses[i]
     val thumb=pose?.joint(HandJoint.Index.THUMB_TIP)?.position
     val index=pose?.joint(HandJoint.Index.INDEX_TIP)?.position
     if(thumb==null||index==null||!valid(thumb)||!valid(index)){if(owner==i)owner=null;closed[i]=true;hideHand(i);continue}
     tracked=true
     val midpoint=Vector3((thumb.x+index.x)/2,(thumb.y+index.y)/2,(thumb.z+index.z)/2)
     latestHand=midpoint
     HandJoint.Index.entries.forEachIndexed{j,key->
      val dot=handDots.getOrNull(i)?.getOrNull(j)
      val point=pose?.joint(key)?.position
      dot?.components?.get(ModelComponent::class.java)?.isVisible=point!=null&&valid(point)
      if(point!=null&&valid(point))dot?.components?.get(TransformComponent::class.java)?.setPosition(point)
     }
     pinchDots.getOrNull(i)?.let{it.components[ModelComponent::class.java]?.isVisible=true;it.components[TransformComponent::class.java]?.setPosition(midpoint)}
     val gap=distance(thumb,index)
     val wasClosed=closed[i]
     closed[i]=if(wasClosed)gap<.045f else gap<.025f
     val proximity=distance(midpoint,center)
     nearest=minOf(nearest,proximity)
     if(owner==i){
      if(!closed[i]){owner=null;android.util.Log.i("XRZAOGrab","released hand=$i")}
      else{center=Vector3(midpoint.x+offset.x,midpoint.y+offset.y,midpoint.z+offset.z);place()}
     }else if(owner==null&&!wasClosed&&closed[i]&&proximity<pickupRadius){
      owner=i;offset=Vector3(center.x-midpoint.x,center.y-midpoint.y,center.z-midpoint.z)
      android.util.Log.i("XRZAOGrab","grabbed hand=$i")
      if(!fired&&!grabScheduled){grabScheduled=true;launch{delay(220);useProp()}}
     }
    }
    val near=nearest<pickupRadius
    paint?.setBaseColor(if(owner!=null)Color4(1f,.65f,.15f,1f) else if(near)Color4(.25f,1f,.55f,1f) else Color4(.2f,.65f,1f,1f))
    status=if(owner!=null)"已抓住 · 保持捏合移动，张开放下" else if(!tracked)"未识别到手 · 请将手放进摄像头视野" else if(near)"已靠近 · 张开拇指食指，再捏合抓取" else "手已识别 · 距离道具 ${(nearest*100).toInt()} 厘米"
   }}finally{watchdog.cancel()}
  }catch(e:Exception){if(e is kotlinx.coroutines.CancellationException)throw e;status="手追踪不可用：${e.message}";android.util.Log.e("XRZAOGrab","tracking failed",e)}finally{runCatching{provider.stop()}.onFailure{android.util.Log.e("XRZAOGrab","stop failed",it)}}
 }
 SpatialView(modifier=Modifier.fillMaxSize(),initial=remember(propAsset,storyMode,showControls,showAssetNotice){{content,attachments->
  val frame = if (storyMode) interactionFrame(.45f) else null
  rest = frame?.toWorld(Vector3(0f,0f,-.45f)) ?: Vector3(0f,1.25f,-.45f)
  val model=if(isEnergyBall){
   val material=PhysicallyBasedMaterial.create(BlendingMode.OPAQUE)
   material.setRoughness(.3f);material.setMetallic(.25f)
   material.setBaseColor(Color4(.2f,.65f,1f,1f))
   paint=material
   Entity().apply{components.set(ModelComponent(MeshResource.createSphere(.06f),material))}
  }else{
   try{
    loadWorkbenchProp(propAsset)
   }catch(cancelled:CancellationException){
    throw cancelled
   }catch(error:Exception){
    android.util.Log.w("XRZAOGrab","Unable to load workbench prop ${propAsset.id}",error)
    null
   }
  }
  if(model==null){
   assetUnavailable=true
   android.util.Log.w("XRZAOGrab","Workbench prop unavailable: ${propAsset.id}")
  }else{
   model.components[TransformComponent::class.java]?.setPosition(rest)
   if (frame!=null) model.components[TransformComponent::class.java]?.setQuaternion(frame.rotation)
   content.addEntity(model)
   prop=model
   if(!isEnergyBall)android.util.Log.i("XRZAOGrab","Workbench prop visible: ${propAsset.id}")
  }
  val light=Entity();light.components.set(PointLightComponent(Color4(1f,.94f,.84f,1f),180f,2f));light.components[TransformComponent::class.java]?.setPosition(frame?.toWorld(Vector3(-.25f,.2f,-.2f)) ?: Vector3(-.25f,1.6f,-.2f));content.addEntity(light)
  handDots.clear();pinchDots.clear()
  if(!storyMode)for(i in 0..1){
   val handMaterial=UnlitMaterial.create(BlendingMode.TRANSPARENT)
   handMaterial.setBaseColor(if(i==0)Color4(.35f,.9f,1f,.55f) else Color4(1f,.65f,.85f,.55f))
   handMaterial.setOpacity(.55f)
   val jointMesh=MeshResource.createSphere(.009f)
   handDots.add(HandJoint.Index.entries.map{
    Entity().also{dot->dot.components.set(ModelComponent(jointMesh,handMaterial));dot.components[ModelComponent::class.java]?.isVisible=false;content.addEntity(dot)}
   })
   val markerMaterial=UnlitMaterial.create(BlendingMode.OPAQUE);markerMaterial.setBaseColor(Color4(1f,1f,.6f,1f))
   pinchDots.add(Entity().also{dot->dot.components.set(ModelComponent(MeshResource.createSphere(.007f),markerMaterial));dot.components[ModelComponent::class.java]?.isVisible=false;content.addEntity(dot)})
  }
   if(showControls||showAssetNotice) attachments.entity("grab-test-controls")?.let{it.components[TransformComponent::class.java]?.setPosition(frame?.toWorld(Vector3(0f,-.28f,-1.2f)) ?: Vector3(0f,.92f,-1.2f)); if(frame!=null) it.components[TransformComponent::class.java]?.setQuaternion(frame.rotation);content.addEntity(it)}
 }},attachments={if(showControls||showAssetNotice) AttachmentPanel("grab-test-controls"){
  if(!showControls){
   if(assetUnavailable) Text(
    unavailableNotice,
    Modifier.width(410.dp).xrSurface(radius=18.dp).padding(18.dp),
    color=XrColors.Ink,fontSize=17.sp,
   ) else Spacer(Modifier.size(1.dp))
   return@AttachmentPanel
  }
  Column(
   Modifier.width(if(storyMode) 400.dp else 580.dp).xrSurface(radius=20.dp).padding(20.dp),
   verticalArrangement=Arrangement.spacedBy(12.dp),
  ) {
   Text(
    if(storyMode) propTitle else "手势抓取测试",
    modifier=Modifier.semantics { heading() },
    color=XrColors.Ink,
    fontSize=23.sp,
    fontWeight=FontWeight.SemiBold,
   )
   if(storyMode) {
    Text(
     when {
      assetUnavailable -> unavailableNotice
      prop==null && !isEnergyBall -> "正在加载「$propTitle」…"
      else -> "靠近道具并捏合拇指和食指"
     },
     color=XrColors.Muted,fontSize=17.sp,
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.spacedBy(12.dp)) {
     XrButton("返回编排", onBack, Modifier.weight(1f))
     XrButton("点击使用", ::useProp, Modifier.weight(1f), tone=XrButtonTone.Primary)
    }
   } else {
    Text(status, color=XrColors.Accent, fontSize=18.sp, lineHeight=25.sp)
    Text("蓝色等待靠近，绿色可抓取，金色已抓住", color=XrColors.Muted, fontSize=17.sp)
    Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.spacedBy(12.dp)) {
     XrButton("道具归位", { resetAtHand=false;reset++ }, tone=XrButtonTone.Primary)
     XrButton("放到手边", { resetAtHand=true;reset++ }, enabled=latestHand!=null)
     XrButton("返回作品库", onBack, tone=XrButtonTone.Quiet)
    }
   }
  }
 }})
}
