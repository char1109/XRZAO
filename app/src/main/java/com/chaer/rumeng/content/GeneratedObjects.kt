package com.chaer.rumeng.content

import android.content.Context
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import com.chaer.rumeng.domain.SceneObject
import com.pico.spatial.core.ecs.*
import com.pico.spatial.core.math.*
import com.pico.spatial.tracking.hand.HandJoint
import com.pico.spatial.tracking.hand.HandTrackingProvider
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.foundation.gesture.TargetEntity
import com.pico.spatial.ui.foundation.gesture.detectSpatialTapGesture
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.security.MessageDigest
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collect
import androidx.compose.foundation.layout.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chaer.rumeng.domain.CardPosition

internal suspend fun localModel(context:Context,url:String):File = withContext(Dispatchers.IO) {
    val uri=URI(url)
    if(uri.scheme=="file"){
        val file=File(uri).canonicalFile
        require(file.toPath().startsWith(context.filesDir.canonicalFile.toPath()) && file.isFile)
        return@withContext file
    }
    require(uri.scheme=="https"||uri.scheme=="http")
    val dir=File(context.cacheDir,"published-models").apply { mkdirs() }
    val key=MessageDigest.getInstance("SHA-256").digest(url.toByteArray()).joinToString(""){"%02x".format(it)}
    val cached=File(dir,"$key.glb")
    if(cached.isFile)return@withContext cached
    val tmp=File.createTempFile("model-",".part",dir)
    val con=uri.toURL().openConnection() as HttpURLConnection
    try{
        con.instanceFollowRedirects=false;con.connectTimeout=12000;con.readTimeout=60000
        check(con.responseCode==200 && con.contentType?.substringBefore(';')=="model/gltf-binary")
        con.inputStream.use{input->tmp.outputStream().use{out->
            val buf=ByteArray(65536);var total=0L
            while(true){ensureActive();val n=input.read(buf);if(n<0)break;total+=n;require(total<=256L*1024*1024);out.write(buf,0,n)}
            check(total>=12 && (con.contentLengthLong<0||total==con.contentLengthLong))
        }}
        check(tmp.renameTo(cached)||cached.isFile);cached
    }finally{tmp.delete();con.disconnect()}
}

@Composable internal fun GeneratedObjects(objects:List<SceneObject>,canTrigger:Boolean,onChoose:(String)->Unit){
    val displayed=remember(objects,canTrigger){
        objects.mapIndexed { index,item ->
            if(canTrigger) item.copy(
                position=CardPosition((index-(objects.size-1)/2f)*.48f,1.35f,-.75f),
                sizeMeters=item.sizeMeters.coerceIn(.32f,.42f),anchor="floating")
            else item.copy(sizeMeters=item.sizeMeters.coerceAtLeast(.24f))
        }
    }
    key(displayed,canTrigger){RenderedObjects(displayed,canTrigger,onChoose)}
}

@Composable private fun RenderedObjects(objects:List<SceneObject>,canTrigger:Boolean,onChoose:(String)->Unit){
    if(objects.isEmpty())return
    val context=LocalContext.current
    val targets=remember(objects){mutableStateMapOf<Long,SceneObject>()}
    val entities=remember(objects){mutableListOf<Entity>()}
    val enabled by rememberUpdatedState(canTrigger)
    val choose by rememberUpdatedState(onChoose)
    val failures=remember(objects){mutableStateListOf<String>()}
    fun trigger(item:SceneObject){if(enabled && item.interaction!="展示")item.target?.let(choose)}
    DisposableEffect(objects){onDispose{entities.forEach{runCatching{it.destroy(true)}};entities.clear();targets.clear()}}
    SpatialView(modifier=Modifier.fillMaxSize().pointerInput(objects){
        detectSpatialTapGesture(context,targetedToEntity=TargetEntity.any{ it.id in targets && enabled }){tap->
            targets[tap.targetEntity?.id]?.let(::trigger)
        }
    },initial={content,attachments->
        attachments.entity("object-status")?.let{panel->
            panel.components[TransformComponent::class.java]?.setPosition(Vector3(0f,1.02f,-.85f))
            content.addEntity(panel)
        }
        val light=Entity()
        light.components.set(PointLightComponent(Color4(1f,.96f,.89f,1f),140f,3f))
        light.components[TransformComponent::class.java]?.setPosition(Vector3(-.35f,1.85f,-.5f))
        content.addEntity(light)
        objects.forEach{item->try {
            val file=localModel(context,item.model)
            val model=Entity.loadSuspend(file)
            val root=Entity()
            try{
                check(root.addChild(model))
                val b=model.getVisualBounds(root,true,false)
                val lo=b.min;val hi=b.max
                val extent=maxOf(hi.x-lo.x,hi.y-lo.y,hi.z-lo.z)
                require(extent.isFinite() && extent>0.00001f)
                val scale=item.sizeMeters/extent
                model.components[TransformComponent::class.java]?.apply{
                    setScaleVector(Vector3(scale,scale,scale))
                    val y=if(item.anchor=="floating") (lo.y+hi.y)/2 else lo.y
                    setPosition(Vector3(-(lo.x+hi.x)*scale/2,-y*scale,-(lo.z+hi.z)*scale/2))
                }
                root.components[TransformComponent::class.java]?.apply{
                    setPosition(Vector3(item.position.x,item.position.y,item.position.z))
                    setEulerAngles(EulerAngles(0f,item.yawDegrees,0f))
                }
                if(item.interaction!="展示"){
                    root.createCollisionShapes(true)
                    fun register(e:Entity){targets[e.id]=item;e.getChildren().forEach(::register)}
                    register(root)
                }
                content.addEntity(root);entities.add(root)
                android.util.Log.i("XRZAOProps","Attached generated model ${item.id}, ${item.sizeMeters} m, ${item.anchor}")
            }catch(e:Exception){root.destroy(true);throw e}
        }catch(e:CancellationException){throw e}
         catch(e:Exception){failures.add(item.name);android.util.Log.w("XRZAOProps","Cannot load generated model",e)}}
    },attachments={AttachmentPanel("object-status"){
        if(canTrigger||failures.isNotEmpty())Column(Modifier.width(440.dp).workbenchGlass().padding(14.dp),
            verticalArrangement=Arrangement.spacedBy(8.dp)){
            if(failures.isNotEmpty())com.pico.spatial.ui.design.Text("模型加载失败 · "+failures.joinToString("、"),color=com.chaer.rumeng.ui.XrColors.Ink)
            if(canTrigger)for(item in objects.filter{it.name !in failures}){
                com.pico.spatial.ui.design.Text(item.name,color=WorkbenchColors.Ink,fontSize=21.sp)
                if(item.interaction!="展示"&&item.target!=null){
                    com.pico.spatial.ui.design.Text(
                        if(item.interaction=="抓取")"捏取前方道具，或点击下方按钮继续" else "点击前方道具，或点击下方按钮继续",
                        color=WorkbenchColors.Muted,fontSize=16.sp)
                    WorkbenchButton("使用"+item.name,{trigger(item)},Modifier.fillMaxWidth(),
                        tone=com.chaer.rumeng.ui.XrButtonTone.Primary)
                }else com.pico.spatial.ui.design.Text("前方道具可近距离观察",color=WorkbenchColors.Muted,fontSize=16.sp)
            }
        }
    }})
    LaunchedEffect(objects,canTrigger){
        val grabbable=objects.filter{it.interaction=="抓取" && it.target!=null}
        if(!canTrigger||grabbable.isEmpty())return@LaunchedEffect
        val provider=HandTrackingProvider()
        val armed=booleanArrayOf(false,false)
        try{
            provider.start()
            provider.dataFlow.collect{data->
                listOf(data.left,data.right).forEachIndexed{index,pose->
                    val a=pose?.joint(HandJoint.Index.THUMB_TIP)?.position
                    val b=pose?.joint(HandJoint.Index.INDEX_TIP)?.position
                    if(a==null||b==null){armed[index]=false;return@forEachIndexed}
                    val dx=a.x-b.x;val dy=a.y-b.y;val dz=a.z-b.z
                    val gap=dx*dx+dy*dy+dz*dz
                    if(gap>.045f*.045f)armed[index]=true
                    if(armed[index]&&gap<.025f*.025f){
                        armed[index]=false
                        val nearest=grabbable.firstOrNull{obj->
                            val p=obj.position;val x=(a.x+b.x)/2-p.x;val y=(a.y+b.y)/2-p.y;val z=(a.z+b.z)/2-p.z
                            val radius=obj.sizeMeters*.6f+.06f
                            x*x+y*y+z*z<=radius*radius
                        }
                        if(nearest!=null && nearest in targets.values)trigger(nearest)
                    }
                }
            }
        }catch(e:CancellationException){throw e}
        catch(e:Exception){android.util.Log.w("XRZAOProps","Hand input unavailable",e)}
        finally{runCatching{provider.stop()}}
    }
}
