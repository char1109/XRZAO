package com.chaer.rumeng

import com.chaer.rumeng.content.HomeStage
import com.chaer.rumeng.content.NativePanelRegistry
import com.chaer.rumeng.content.workbenchGlass
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.foundation.dsl.DefaultStage
import com.pico.spatial.ui.foundation.dsl.Form
import com.pico.spatial.ui.foundation.dsl.WindowContainer
import com.pico.spatial.ui.foundation.dsl.WindowContainerSize
import com.pico.spatial.ui.foundation.dsl.SpatialAppScope
import com.pico.spatial.ui.platform.resize.ContainerResizeRestriction
import com.pico.spatial.ui.platform.resize.ContainerResizeType
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import com.chaer.rumeng.ui.xrWindow

fun mainApp(scope: SpatialAppScope) =
    with(scope) {
        DefaultStage {
            PicoTheme {
                HomeStage()
            }
        }
        WindowContainer(
            id = "XRZAOWorkshop",
            form = Form.Planar,
            defaultSize = WindowContainerSize(width = 960.dp, height = 540.dp),
            resizeType = ContainerResizeType.ContentSize,
            defaultResizeRestriction = ContainerResizeRestriction.UniformResizable,
            enableMaterialBackground = false,
        ) {
            PicoTheme {
                Box(Modifier.windowConstraints(width = 960.dp, height = 540.dp).fillMaxSize()) {
                    com.chaer.rumeng.content.NativePanelContent("XRZAOWorkshop")
                }
            }
        }
        listOf("XRZAOHome", "XRZAOProjects", "XRZAOAssetPreview").forEach { panelId ->
            val panelWidth = 1040.dp
            val panelHeight = if (panelId == "XRZAOHome") 760.dp else 640.dp
            WindowContainer(
                id=panelId, form=Form.Planar,
                defaultSize=WindowContainerSize(width=panelWidth,height=panelHeight),
                resizeType=ContainerResizeType.ContentSize,
                defaultResizeRestriction=ContainerResizeRestriction.UniformResizable,
                enableMaterialBackground = false,
            ) {
                PicoTheme {
                    if (NativePanelRegistry.contents.containsKey(panelId)) {
                        val windowSurface = if (panelId == "XRZAOHome") Modifier.xrWindow() else Modifier.workbenchGlass()
                        Box(Modifier.windowConstraints(width = panelWidth, height = panelHeight).fillMaxSize().then(windowSurface)) {
                            com.chaer.rumeng.content.NativePanelContent(panelId)
                        }
                    }
                }
            }
        }
    }

