package com.chaer.rumeng.platform

import com.pico.spatial.ui.platform.stub.SpatialLaunchActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

object LaunchNavigation {
    var revision by androidx.compose.runtime.mutableIntStateOf(0)
    var restoreEditor = false
}

class LaunchActivity : SpatialLaunchActivity() {
    private fun route(intent:android.content.Intent?) {
        LaunchNavigation.restoreEditor = intent?.getBooleanExtra("restoreEditor",false)==true
        if(!LaunchNavigation.restoreEditor) getSharedPreferences("spacechar-media",0).edit().remove("resumeEditor").apply()
        LaunchNavigation.revision++
    }
    override fun onCreate(state:android.os.Bundle?) { route(intent);super.onCreate(state) }
    override fun onNewIntent(intent:android.content.Intent) { super.onNewIntent(intent);setIntent(intent);route(intent) }
}
