/**
 * Tubio Music (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.convx.music.ui.tubio

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.convx.music.LocalPlayerConnection
import com.convx.music.ui.utils.resize

private data class Tab(val route: String, val label: String)

private val tabs = listOf(
    Tab(TubioRoutes.HOME, "Home"),
    Tab(TubioRoutes.EXPLORE, "Explore"),
    Tab(TubioRoutes.LIBRARY, "Library"),
    Tab(TubioRoutes.MORE, "More"),
)

/**
 * Tubio's floating glass tab capsule (same shape and order of weight as the video home),
 * a "Now Playing" chip while music plays, and the Tubio Music wordmark at the right.
 */
@Composable
fun TubioTopBar(currentRoute: String?, onSelect: (String) -> Unit, onVideos: () -> Unit) {
    val colors = LocalTubioColors.current
    val actions = LocalTubioActions.current
    val nowPlaying = rememberNowPlaying()
    val isPlaying = LocalPlayerConnection.current?.isPlaying?.collectAsState()?.value == true
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = TubioSpace.screenStart, end = TubioSpace.screenEnd, top = 26.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier
                .clip(TubioShapes.pill)
                .background(colors.capsuleFill)
                .border(1.dp, colors.glassStroke, TubioShapes.pill)
                .padding(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            tabs.forEach { tab ->
                CapsuleTab(tab.label, selected = currentRoute == tab.route, onClick = { onSelect(tab.route) })
            }
            CapsuleIcon(selected = currentRoute == TubioRoutes.SEARCH, onClick = { onSelect(TubioRoutes.SEARCH) })
            CapsuleTab("Videos", selected = false, onClick = onVideos)
        }
        Spacer(Modifier.weight(1f))
        if (nowPlaying != null) {
            NowPlayingChip(
                title = nowPlaying.title,
                artist = nowPlaying.artists.joinToString { it.name },
                thumbnail = nowPlaying.thumbnailUrl,
                playing = isPlaying,
                onClick = actions::openNowPlaying,
            )
            Spacer(Modifier.size(20.dp))
        }
        Wordmark()
    }
}

@Composable
private fun CapsuleTab(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = LocalTubioColors.current
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val fill by animateColorAsState(
        when {
            focused -> colors.focusFill
            selected -> Color(0x40FFFFFF)
            else -> Color.Transparent
        },
        tween(120),
        label = "tabFill",
    )
    Box(
        Modifier
            .clip(TubioShapes.pill)
            .background(fill)
            .tubioClickable(source, onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 10.dp),
    ) {
        Text(
            label,
            style = TubioType.headline,
            color = if (focused) colors.focusText else colors.textPrimary,
        )
    }
}

@Composable
private fun CapsuleIcon(selected: Boolean, onClick: () -> Unit) {
    val colors = LocalTubioColors.current
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    Box(
        Modifier
            .size(46.dp)
            .clip(CircleShape)
            .background(
                when {
                    focused -> colors.focusFill
                    selected -> Color(0x40FFFFFF)
                    else -> Color.Transparent
                },
            )
            .tubioClickable(source, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Rounded.Search,
            contentDescription = "Search",
            tint = if (focused) colors.focusText else colors.textPrimary,
            modifier = Modifier.size(26.dp),
        )
    }
}

@Composable
private fun NowPlayingChip(title: String, artist: String, thumbnail: String?, playing: Boolean, onClick: () -> Unit) {
    val colors = LocalTubioColors.current
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    Row(
        Modifier
            .widthIn(max = 360.dp)
            .clip(TubioShapes.pill)
            .background(if (focused) colors.focusFill else colors.capsuleFill)
            .border(1.dp, colors.glassStroke, TubioShapes.pill)
            .tubioClickable(source, onClick = onClick)
            .padding(start = 6.dp, end = 20.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(42.dp).clip(CircleShape).background(colors.cardPlaceholder)) {
            if (thumbnail != null) {
                AsyncImage(
                    model = thumbnail.resize(120, 120),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(42.dp),
                )
            }
        }
        Spacer(Modifier.size(12.dp))
        Column(Modifier.weight(1f, fill = false)) {
            Text(
                title,
                style = TubioType.callout.copy(fontWeight = FontWeight.Medium),
                color = if (focused) colors.focusText else colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                artist,
                style = TubioType.callout.copy(fontSize = 13.sp),
                color = if (focused) colors.focusText.copy(alpha = 0.7f) else colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (playing) {
            Spacer(Modifier.size(10.dp))
            Icon(
                Icons.Rounded.GraphicEq,
                contentDescription = null,
                tint = if (focused) colors.focusText else colors.accent,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

/** "tubio" wordmark with a small "music" label, in the brand's white type. */
@Composable
private fun Wordmark() {
    val colors = LocalTubioColors.current
    Column(horizontalAlignment = Alignment.End) {
        Text("tubio", style = TubioType.largeTitle.copy(fontWeight = FontWeight.Bold, fontSize = 40.sp), color = Color.White)
        Text("MUSIC", style = TubioType.caption.copy(letterSpacing = 4.sp), color = colors.textSecondary)
    }
}
