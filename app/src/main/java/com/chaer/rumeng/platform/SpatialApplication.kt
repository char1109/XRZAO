package com.chaer.rumeng.platform

import android.app.Application
import com.pico.spatial.ui.foundation.dsl.launch
import com.chaer.rumeng.mainApp

class SpatialApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        launch(::mainApp)
    }
}
