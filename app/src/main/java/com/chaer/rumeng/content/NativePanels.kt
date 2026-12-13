package com.chaer.rumeng.content

import androidx.compose.runtime.*
import com.pico.spatial.ui.platform.containers.LocalSpatialNavigator

/** Stage owns editing state; system windows host the live views of that state. */
internal object NativePanelRegistry {
    val contents = mutableStateMapOf<String, State<@Composable () -> Unit>>()
    val closed = mutableMapOf<String, () -> Unit>()
}

@Composable internal fun NativePanel(id:String, onClosed:()->Unit={}, content:@Composable ()->Unit) {
    val navigator=LocalSpatialNavigator.current
    val liveContent=rememberUpdatedState(content)
    val closeCallback=rememberUpdatedState(onClosed)
    DisposableEffect(id) {
        NativePanelRegistry.contents[id]=liveContent
        NativePanelRegistry.closed[id]={closeCallback.value()}
        onDispose {
            NativePanelRegistry.contents.remove(id)
            NativePanelRegistry.closed.remove(id)
            navigator.closeWindowContainer(id)
        }
    }
    LaunchedEffect(id){
        navigator.openWindowContainer(id)
        android.util.Log.i("XRZAOWindow","open $id")
    }
}

@Composable fun NativePanelContent(id:String) {
    DisposableEffect(id){onDispose{NativePanelRegistry.closed[id]?.invoke()}}
    NativePanelRegistry.contents[id]?.value?.invoke()
}
