package com.chaer.rumeng.content

import android.util.Log
import com.chaer.rumeng.R
import com.pico.spatial.core.ecs.Entity
import kotlinx.coroutines.CancellationException

internal enum class WorkbenchPropAsset(
    val id: String,
    val title: String,
    val thumbnailRes: Int?,
    val detail: String,
) {
    EnergyBall("energy-ball", "能量球", null, "内置 · 12 厘米"),
    ImperialSeal("imperial-seal", "龙纹玉玺", R.drawable.workbench_prop_imperial_seal, "宫廷 · 约 14 厘米"),
    LacquerDocumentStand("lacquer-document-stand", "黑漆文书托", R.drawable.workbench_prop_lacquer_document_stand, "宫廷 · 约 23 厘米"),
    ExecutivePortfolio("executive-portfolio", "签批夹", R.drawable.workbench_prop_executive_portfolio, "办公 · 约 18 厘米"),
    ExecutiveInboxTray("executive-inbox-tray", "签批托盘", R.drawable.workbench_prop_executive_inbox_tray, "办公 · 约 24 厘米"),
    TigerTally("tiger-tally", "青铜虎符", R.drawable.workbench_prop_tiger_tally, "古代 · 约 18 厘米"),
    CommandPlinth("command-plinth", "青铜令台", R.drawable.workbench_prop_command_plinth, "古代 · 约 22 厘米");

    companion object {
        fun fromId(id: String?): WorkbenchPropAsset = entries.firstOrNull { it.id == id } ?: EnergyBall
    }
}

/** Each loaded root is centered for hand interaction rather than aligned to a showcase prop's seat. */
internal suspend fun loadWorkbenchProp(asset: WorkbenchPropAsset): Entity? = try {
    when (asset) {
        WorkbenchPropAsset.EnergyBall -> null
        WorkbenchPropAsset.ImperialSeal -> loadShowcasePropAsset(ShowcaseModel.ImperialSeal)
        WorkbenchPropAsset.LacquerDocumentStand -> loadShowcaseStationAsset(ShowcaseModel.ImperialSeal)
        WorkbenchPropAsset.ExecutivePortfolio -> loadShowcasePropAsset(ShowcaseModel.Portfolio)
        WorkbenchPropAsset.ExecutiveInboxTray -> loadShowcaseStationAsset(ShowcaseModel.Portfolio)
        WorkbenchPropAsset.TigerTally -> loadShowcasePropAsset(ShowcaseModel.TigerTally)
        WorkbenchPropAsset.CommandPlinth -> loadShowcaseCradleAsset()
    }
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (failure: Exception) {
    Log.w("XRZAOWorkbench", "Unable to load ${asset.id}", failure)
    null
}
