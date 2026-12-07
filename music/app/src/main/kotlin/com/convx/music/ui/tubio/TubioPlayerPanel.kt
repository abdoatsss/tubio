/**
 * Tubio Music (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.convx.music.ui.tubio

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.convx.music.db.entities.LyricsEntity
import com.convx.music.extensions.metadata
import com.convx.music.lyrics.LyricsEntry
import com.convx.music.lyrics.LyricsUtils
import com.convx.music.playback.PlayerConnection
import kotlinx.coroutines.delay

/** Nothing sits directly left of the panel, so Left has to be told where to go. */
private fun Modifier.leftTo(target: FocusRequester): Modifier = focusProperties { left = target }

/** Up Next and Lyrics. The lyrics view drops the glass panel, like the desktop player. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun PlayerPanel(connection: PlayerConnection, controls: FocusRequester, modifier: Modifier) {
    var lyricsTab by rememberSaveable { mutableStateOf(false) }
    val song = connection.mediaMetadata.collectAsState().value
    val entity by connection.currentLyrics.collectAsState(initial = null)
    val text = entity?.takeIf { it.id == song?.id }?.lyrics?.trim()
    val synced = remember(text) {
        if (text != null && text.startsWith("[")) {
            LyricsUtils.parseLyrics(text).filter { it.text.isNotBlank() && !it.isBackground }
        } else {
            emptyList()
        }
    }

    val shape = RoundedCornerShape(22.dp)
    val selectedTab = remember { FocusRequester() }
    Column(
        modifier
            .focusRestorer(selectedTab)
            .focusGroup()
            .then(if (lyricsTab) Modifier else Modifier.glass(shape))
            .padding(horizontal = if (lyricsTab) 6.dp else 18.dp, vertical = if (lyricsTab) 8.dp else 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            Modifier.then(if (lyricsTab) Modifier.glass(CircleShape).padding(4.dp) else Modifier),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            PanelTab("Up Next", !lyricsTab, "pl/upnext", selectedTab.takeIf { !lyricsTab }, Modifier.leftTo(controls)) {
                lyricsTab = false
            }
            PanelTab(
                if (synced.isNotEmpty()) "Lyrics · Synced" else "Lyrics",
                lyricsTab,
                "pl/lyrics",
                selectedTab.takeIf { lyricsTab },
            ) { lyricsTab = true }
        }
        Box(Modifier.fillMaxWidth().weight(1f)) {
            when {
                !lyricsTab -> UpNext(connection, controls)
                synced.isNotEmpty() -> SyncedLyrics(connection, synced, controls)
                else -> PlainLyrics(
                    controls = controls,
                    text = when {
                        text == null -> "Looking for lyrics…"
                        text == LyricsEntity.LYRICS_NOT_FOUND || text.isEmpty() -> "No lyrics available for this track."
                        else -> text
                    },
                )
            }
        }
    }
}

@Composable
private fun PanelTab(
    label: String,
    selected: Boolean,
    key: String,
    requester: FocusRequester?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = LocalTubioColors.current
    Box(
        modifier
            .tubioFocusable(radius = 15.dp, key = key, ringOffset = 1.dp, scale = 1.04f, requester = requester, onClick = onClick)
            .clip(CircleShape)
            .background(if (selected) Color(0x2EFFFFFF) else Color.Transparent)
            .padding(horizontal = 14.dp, vertical = 6.dp),
    ) {
        TText(
            label,
            tubioText(13f, if (selected) FontWeight.SemiBold else FontWeight.Medium),
            color = if (selected) Color.White else colors.textSecondary,
        )
    }
}

@Composable
private fun UpNext(connection: PlayerConnection, controls: FocusRequester) {
    val actions = LocalTubioActions.current
    val colors = LocalTubioColors.current
    val windows by connection.queueWindows.collectAsState()
    val current by connection.currentWindowIndex.collectAsState()
    val upcoming = remember(windows, current) { windows.drop(current + 1) }

    if (upcoming.isEmpty()) {
        TText("Nothing queued yet.", tubioText(13.5f), Modifier.padding(10.dp), color = colors.textSecondary)
        return
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 2.dp, vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        itemsIndexed(upcoming, key = { index, window -> "$index/${window.mediaItem.mediaId}" }) { _, window ->
            val metadata = window.mediaItem.metadata ?: return@itemsIndexed
            val queueIndex = window.firstPeriodIndex
            var focused by remember { mutableStateOf(false) }
            Row(
                Modifier
                    .fillMaxWidth()
                    .leftTo(controls)
                    .tubioFocusable(
                        radius = 10.dp,
                        key = "queue/${metadata.id}",
                        scale = 1f,
                        ringOffset = 0.dp,
                        onFocus = { focused = it },
                        onLongClick = { actions.menu(metadata.toItem(), queueIndex) },
                    ) { connection.playQueueItem(queueIndex) }
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (focused) Color(0x24FFFFFF) else Color.Transparent)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TubioArt(metadata.thumbnailUrl, 42.dp, radius = 7.dp)
                Column(Modifier.weight(1f)) {
                    TText(metadata.title, tubioText(13.5f, FontWeight.Medium))
                    TText(metadata.artistLine(), tubioText(12f), color = colors.textSecondary)
                }
            }
        }
    }
}

/** The active line stays a third of the way down; OK on a line jumps there. */
@Composable
private fun SyncedLyrics(connection: PlayerConnection, lines: List<LyricsEntry>, controls: FocusRequester) {
    val state = rememberLazyListState()
    var active by remember(lines) { mutableIntStateOf(-1) }
    var browsedAt by remember { mutableLongStateOf(0L) }
    val lead = with(LocalDensity.current) { 140.dp.roundToPx() }

    LaunchedEffect(lines) {
        while (true) {
            active = LyricsUtils.findCurrentLineIndex(lines, runCatching { connection.player.currentPosition }.getOrDefault(0L))
            delay(200)
        }
    }
    LaunchedEffect(active) {
        // Leave the list alone while someone is reading around with the remote.
        if (SystemClock.elapsedRealtime() - browsedAt > 5_000) {
            state.animateScrollToItem(active.coerceAtLeast(0), -lead)
        }
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        state = state,
        contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 46.dp, bottom = 280.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        itemsIndexed(lines) { index, line ->
            var focused by remember { mutableStateOf(false) }
            val isActive = index == active
            val distance = if (active < 0) 1 else minOf(3, kotlin.math.abs(index - active))
            val alpha = when {
                isActive || focused -> 1f
                index < active -> listOf(0.38f, 0.38f, 0.24f, 0.16f)[distance]
                else -> listOf(0.34f, 0.62f, 0.38f, 0.22f)[distance]
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .leftTo(controls)
                    .tubioFocusable(
                        radius = 8.dp,
                        key = "lyric/$index",
                        scale = 1f,
                        ringOffset = 2.dp,
                        onFocus = {
                            focused = it
                            if (it) browsedAt = SystemClock.elapsedRealtime()
                        },
                    ) {
                        browsedAt = 0L
                        connection.seekTo(line.time)
                        connection.play()
                    },
            ) {
                TText(
                    line.text,
                    if (isActive) {
                        tubioText(25f, FontWeight.Bold, spacing = -0.4f)
                    } else {
                        tubioText(21f, FontWeight.SemiBold, spacing = -0.3f)
                    },
                    color = Color.White.copy(alpha = alpha),
                    maxLines = 4,
                )
            }
        }
    }
}

@Composable
private fun PlainLyrics(text: String, controls: FocusRequester) {
    val colors = LocalTubioColors.current
    val paragraphs = remember(text) { text.split("\n") }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(8.dp)) {
        itemsIndexed(paragraphs) { index, line ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .leftTo(controls)
                    .tubioFocusable(radius = 6.dp, key = "plain/$index", scale = 1f, ring = false) {}
                    .padding(vertical = 2.dp),
            ) {
                TText(line.ifEmpty { " " }, tubioText(15f), color = colors.textPrimary.copy(alpha = 0.88f), maxLines = 6)
            }
        }
    }
}
