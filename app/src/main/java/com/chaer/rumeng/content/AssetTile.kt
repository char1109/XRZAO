package com.chaer.rumeng.content

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.foundation.hover.spatialHoverEffect

@Composable
internal fun AssetTile(
    asset: WorkbenchPropAsset,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val interaction = if (onClick == null) Modifier else {
        Modifier.spatialHoverEffect().clickable(role = Role.Button, onClick = onClick)
    }
    Column(modifier.fillMaxWidth().height(170.dp).workbenchSurface().then(interaction)) {
        WorkbenchPropArtwork(asset, Modifier.fillMaxWidth().weight(1f))
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(asset.title, color = WorkbenchColors.Ink, style = PicoTheme.typography.titleSmall,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(asset.detail, color = WorkbenchColors.Muted, style = PicoTheme.typography.bodySmall,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
internal fun WorkbenchPropArtwork(asset: WorkbenchPropAsset, modifier: Modifier) {
    Box(
        modifier.background(Brush.verticalGradient(listOf(WorkbenchColors.PropTop, WorkbenchColors.PropBottom))),
        contentAlignment = Alignment.Center,
    ) {
        if (asset.thumbnailRes != null) {
            Image(
                painterResource(asset.thumbnailRes),
                contentDescription = null,
                modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 3.dp),
                contentScale = ContentScale.Fit,
            )
        } else {
            Box(Modifier.fillMaxHeight(.64f).aspectRatio(1f).clip(CircleShape).background(
                Brush.radialGradient(listOf(WorkbenchColors.Panel, WorkbenchColors.Success, WorkbenchColors.Accent)),
            ))
        }
    }
}
