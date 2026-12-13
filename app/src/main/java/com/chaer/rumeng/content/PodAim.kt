package com.chaer.rumeng.content

import android.os.SystemClock
import androidx.compose.runtime.*
import com.chaer.rumeng.domain.CardPosition
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.tracking.controller.ControllerTrackingProvider
import com.pico.spatial.tracking.hand.HandTrackingProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

// Resolve the nearest intersection with the same physical bounds used by the pod attachments.
private fun hitPod(pos: Vector3?, q: Quat?, targets: Map<String,CardPosition>, w: Float,h: Float):String? {
    if(pos==null || q==null)return null
    val x=-2f*(q.x*q.z+q.w*q.y)
    val y=-2f*(q.y*q.z-q.w*q.x)
    val z=2f*(q.x*q.x+q.y*q.y)-1f
    if(z>=-.01f)return null
    var closest=Float.POSITIVE_INFINITY
    var id:String?=null
    for((key,p) in targets) {
        val t=(p.z+w*.19f-pos.z)/z
        if(t<=0 || t>=closest)continue
        if(kotlin.math.abs(pos.x+t*x-p.x)<=w && kotlin.math.abs(pos.y+t*y-p.y)<=h){closest=t;id=key}
    }
    return id
}

@Composable internal fun pointedPod(targets:Map<String,CardPosition>,w:Float,h:Float):String? {
    val live by rememberUpdatedState(targets)
    var item by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(w,h,targets.isEmpty()) {
        item=null
        if(targets.isEmpty())return@LaunchedEffect
        val controllers=ControllerTrackingProvider()
        val hands=HandTrackingProvider()
        var controllerHit:String?=null
        var handHit:String?=null
        var lastController=0L
        var lastHand=0L
        launch {
            try {
                controllers.start()
                controllers.dataFlow.collect { frame ->
                    lastController=SystemClock.uptimeMillis()
                    controllerHit=hitPod(frame.right?.position,frame.right?.rotation,live,w,h)
                        ?:hitPod(frame.left?.position,frame.left?.rotation,live,w,h)
                }
            }catch(e:CancellationException){throw e}
             catch(e:Exception){android.util.Log.w("XRZAOPod","Controller aim unavailable",e)}
            finally{controllers.stop()}
        }
        launch {
            try {
                hands.start()
                hands.dataFlow.collect { frame ->
                    lastHand=SystemClock.uptimeMillis()
                    val r=frame.rightAim?.aimPose
                    val l=frame.leftAim?.aimPose
                    handHit=hitPod(r?.position,r?.rotation,live,w,h) ?:hitPod(l?.position,l?.rotation,live,w,h)
                }
            }catch(e:CancellationException){throw e}
             catch(e:Exception){android.util.Log.w("XRZAOPod","Hand aim unavailable",e)}
            finally{hands.stop()}
        }
        while(isActive) {
            val now=SystemClock.uptimeMillis()
            item=controllerHit.takeIf { now-lastController<350 } ?:handHit.takeIf { now-lastHand<350 }
            delay(40)
        }
    }
    return item
}
