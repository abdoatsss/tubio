/**
 * Tubio Music (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.convx.music.ui.tubio

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.convx.music.ui.utils.resize

/** Focus "lift": quick scale, no bounce (Tubio motion: <= 150ms). */
private const val FOCUS_MS = 140

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.tubioClickable(
    interactionSource: MutableInteractionSource,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
): Modifier = this.combinedClickable(
    interactionSource = interactionSource,
    indication = null,
    onLongClick = onLongClick,
    onClick = onClick,
)

/** Glass pill button. Focused = solid white pill with dark text, like Tubio's tab capsule. */
@Composable
fun TubioPill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    selected: Boolean = false,
    glass: Boolean = true,
    style: TextStyle = TubioType.headline,
) {
    val colors = LocalTubioColors.current
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val fill by animateColorAsState(
        when {
            focused -> colors.focusFill
            selected -> Color(0x33FFFFFF)
            glass -> colors.glassFillLight
            else -> Color.Transparent
        },
        tween(FOCUS_MS),
        label = "pillFill",
    )
    val content = if (focused) colors.focusText else colors.textPrimary
    val scale by animateFloatAsState(if (focused) 1.05f else 1f, tween(FOCUS_MS), label = "pillScale")
    Row(
        modifier = modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(TubioShapes.pill)
            .background(fill)
            .tubioClickable(source, onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(22.dp))
        Text(text, style = style, color = content, maxLines = 1)
    }
}

/** Round icon button: glass disc that turns into a white disc when focused. */
@Composable
fun TubioIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 52.dp,
    active: Boolean = false,
    borderless: Boolean = false,
) {
    val colors = LocalTubioColors.current
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val fill by animateColorAsState(
        when {
            focused -> colors.focusFill
            borderless -> Color.Transparent
            else -> colors.glassFillLight
        },
        tween(FOCUS_MS),
        label = "iconFill",
    )
    val scale by animateFloatAsState(if (focused) 1.1f else 1f, tween(FOCUS_MS), label = "iconScale")
    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(CircleShape)
            .background(fill)
            .tubioClickable(source, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = contentDescription,
            tint = when {
                focused -> colors.focusText
                active -> colors.accent
                else -> colors.textPrimary
            },
            modifier = Modifier.size(size * 0.5f),
        )
    }
}

enum class TubioArtShape { Square, Wide, Circle }

/**
 * Content card: solid artwork (no glass on content), title + subtitle underneath, the whole
 * card lifts and gains a white rim when focused, matching Tubio's video cards.
 */
@Composable
fun TubioCard(
    title: String,
    subtitle: String?,
    thumbnailUrl: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 196.dp,
    artShape: TubioArtShape = TubioArtShape.Square,
    placeholder: ImageVector = Icons.Rounded.MusicNote,
    isPlaying: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    onFocused: (() -> Unit)? = null,
) {
    val colors = LocalTubioColors.current
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    if (focused && onFocused != null) {
        androidx.compose.runtime.LaunchedEffect(Unit) { onFocused() }
    }
    val scale by animateFloatAsState(if (focused) 1.08f else 1f, tween(FOCUS_MS), label = "cardScale")
    val shape: Shape = if (artShape == TubioArtShape.Circle) CircleShape else TubioShapes.card
    Column(
        modifier = modifier
            .width(width)
            .tubioClickable(source, onLongClick = onLongClick, onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(if (artShape == TubioArtShape.Wide) 16f / 9f else 1f)
                .graphicsLayer { scaleX = scale; scaleY = scale }
                .clip(shape)
                .background(colors.cardPlaceholder)
                .then(if (focused) Modifier.border(3.dp, Color.White, shape) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            Icon(placeholder, null, tint = colors.textTertiary, modifier = Modifier.size(48.dp))
            if (!thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = thumbnailUrl.resize(544, 544),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (isPlaying) NowPlayingBadge(Modifier.align(Alignment.BottomEnd).padding(10.dp))
        }
        Spacer(Modifier.height(if (focused) 16.dp else 12.dp))
        Text(
            title,
            style = TubioType.body,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = if (artShape == TubioArtShape.Circle) androidx.compose.ui.text.style.TextAlign.Center else null,
            modifier = Modifier.fillMaxWidth(),
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                subtitle,
                style = TubioType.callout,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = if (artShape == TubioArtShape.Circle) androidx.compose.ui.text.style.TextAlign.Center else null,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
fun NowPlayingBadge(modifier: Modifier = Modifier) {
    val colors = LocalTubioColors.current
    Box(
        modifier
            .clip(TubioShapes.pill)
            .background(colors.glassFill)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text("Playing", style = TubioType.caption, color = colors.textPrimary)
    }
}

/** Placeholder icon for a card by content kind. */
fun placeholderFor(kind: String): ImageVector = when (kind) {
    "album" -> Icons.Rounded.Album
    "artist" -> Icons.Rounded.Person
    "playlist" -> Icons.Rounded.QueueMusic
    else -> Icons.Rounded.MusicNote
}

/** Section header above a shelf (Tubio's "Top charts" style: calm, secondary). */
@Composable
fun TubioSectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = TubioType.headline.copy(fontSize = TubioType.title.fontSize * 0.8f),
        color = LocalTubioColors.current.textSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.padding(start = TubioSpace.screenStart, bottom = 14.dp),
    )
}

/** Full-bleed artwork backdrop fading into the page background (left and bottom). */
@Composable
fun TubioBackdrop(imageUrl: String?, modifier: Modifier = Modifier, dim: Float = 0.35f) {
    val colors = LocalTubioColors.current
    Box(modifier.fillMaxSize().background(colors.background)) {
        if (!imageUrl.isNullOrBlank()) {
            androidx.compose.animation.Crossfade(targetState = imageUrl, animationSpec = tween(200), label = "backdrop") { url ->
                AsyncImage(
                    model = url.resize(1280, 1280),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopEnd,
                    modifier = Modifier.fillMaxSize().graphicsLayer { alpha = 1f - dim },
                )
            }
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.horizontalGradient(
                    0f to colors.background,
                    0.55f to colors.background.copy(alpha = 0.55f),
                    1f to Color.Transparent,
                ),
            ),
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Color.Transparent,
                    0.45f to colors.background.copy(alpha = 0.35f),
                    0.8f to colors.background,
                ),
            ),
        )
    }
}

/** Centered calm message (loading / empty / error). */
@Composable
fun TubioMessage(text: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(64.dp), contentAlignment = Alignment.Center) {
        Text(text, style = TubioType.headline, color = LocalTubioColors.current.textSecondary)
    }
}
