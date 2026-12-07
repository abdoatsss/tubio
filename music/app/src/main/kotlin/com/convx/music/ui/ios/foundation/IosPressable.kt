/**
 * Convx Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.convx.music.ui.ios.foundation

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.convx.music.ui.tv.tvFocusVisual

/**
 * The iOS row press state: the row fills with a flat grey for as long as a finger is on
 * it, and clears the instant it lifts.
 *
 * This is the whole feedback model on iOS — no ripple, no spread, no release animation.
 * Rows built with a bare `clickable` gave no feedback at all, which reads as a dead
 * control rather than a restrained one.
 *
 * The highlight is drawn *behind* the row content, so it has to sit before any padding
 * in the chain and after whatever clips the row's corners.
 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.iosRowPress(
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val highlight = IosTheme.colors.systemFill

    this
        .then(
            if (onClick != null || onLongClick != null) {
                Modifier.tvFocusVisual(
                    enabled = enabled,
                    shape = RoundedCornerShape(12.dp),
                    focusScale = 1.015f,
                    focusFillColor = highlight,
                    onLongClick = onLongClick,
                )
            } else {
                Modifier
            }
        )
        .then(
            when {
                onClick != null && onLongClick != null -> Modifier.combinedClickable(
                    interactionSource = interactionSource,
                    indication = null,
                    enabled = enabled,
                    onLongClick = onLongClick,
                    onClick = onClick,
                )
                onClick != null -> Modifier.clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    enabled = enabled,
                    onClick = onClick,
                )
                else -> Modifier
            }
        )
        .background(if (pressed && enabled) highlight else Color.Transparent)
}
