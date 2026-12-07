/**
 * Tubio Music (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.convx.music.ui.tubio

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/* ---------------------------------- Search ---------------------------------- */

fun LazyListScope.searchResults(model: TubioViewModel, search: Load<SearchData>) {
    item("search") { SearchSections(model, search) }
}

@Composable
private fun SearchSections(model: TubioViewModel, search: Load<SearchData>) {
    val actions = LocalTubioActions.current
    val data = search.data
    if (data == null) {
        if (search.error != null) TubioStatus(search.error) else TubioSkeletonRow()
        return
    }
    val chip = model.chip
    fun wants(target: SearchChip) = chip == SearchChip.ALL || chip == target
    Column {
        Row(
            Modifier.padding(start = PAGE_START, top = 4.dp, bottom = 20.dp).focusSection(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SearchChip.entries.forEach { entry ->
                val count = when (entry) {
                    SearchChip.ALL -> null
                    SearchChip.SONGS -> data.songs.size
                    SearchChip.ARTISTS -> data.artists.size
                    SearchChip.ALBUMS -> data.albums.size
                    SearchChip.VIDEOS -> data.videos.size
                    SearchChip.PLAYLISTS -> data.playlists.size
                }
                Chip(
                    if (count == null) entry.label else "${entry.label} ($count)",
                    selected = chip == entry,
                    key = "chip/${entry.name}",
                    isDefault = entry == SearchChip.ALL,
                ) { model.chip = entry }
            }
        }
        if (wants(SearchChip.ARTISTS) && data.artists.isNotEmpty()) ShelfRow("search/artists", Shelf("Artists", data.artists))
        if (wants(SearchChip.SONGS) && data.songs.isNotEmpty()) {
            SectionTitle("Songs")
            data.songs.take(if (chip == SearchChip.SONGS) 20 else 8).forEachIndexed { index, item ->
                TrackRow(item, index + 1, "search/songs/${item.id}") { item.song?.let(actions::playSong) }
            }
            Spacer(Modifier.height(26.dp))
        }
        if (wants(SearchChip.ALBUMS) && data.albums.isNotEmpty()) ShelfRow("search/albums", Shelf("Albums", data.albums))
        if (wants(SearchChip.VIDEOS) && data.videos.isNotEmpty()) ShelfRow("search/videos", Shelf("Music Videos", data.videos))
        if (wants(SearchChip.PLAYLISTS) && data.playlists.isNotEmpty()) {
            ShelfRow("search/playlists", Shelf("Playlists", data.playlists))
        }
        if (data.songs.isEmpty() && data.artists.isEmpty() && data.albums.isEmpty() &&
            data.videos.isEmpty() && data.playlists.isEmpty()
        ) {
            TubioStatus("No results for “${model.submittedQuery}”.")
        }
    }
}

@Composable
private fun Chip(label: String, selected: Boolean, key: String, isDefault: Boolean, onClick: () -> Unit) {
    val colors = LocalTubioColors.current
    var focused by remember { mutableStateOf(false) }
    androidx.compose.foundation.layout.Box(
        Modifier
            .tubioFocusable(radius = 16.dp, key = key, isDefault = isDefault, onFocus = { focused = it }, onClick = onClick)
            .height(32.dp)
            .clip(CircleShape)
            .background(
                when {
                    selected -> colors.pillWhite
                    focused -> Color(0x29FFFFFF)
                    else -> Color(0x14FFFFFF)
                },
            )
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        TText(
            label,
            tubioText(12.5f, FontWeight.Medium),
            color = if (selected) colors.onWhite else if (focused) colors.textPrimary else colors.textSecondary,
        )
    }
}

/* ---------------------------------- Library ---------------------------------- */

fun LazyListScope.libraryContent(model: TubioViewModel, actions: TubioActions) {
    item("library") { LibrarySections(model, actions) }
}

@Composable
private fun LibrarySections(model: TubioViewModel, actions: TubioActions) {
    val state = model.page("library") { actions.repository.library() }.value
    val data = state.data
    if (data == null) {
        if (state.error != null) TubioStatus(state.error) else TubioStatus("Loading your Music library…", loading = true)
        return
    }
    val colors = LocalTubioColors.current
    Column {
        if (!data.signedIn) {
            HintStrip(
                "Sign in with Google to sync your Liked Songs and YouTube playlists into Tubio Music.",
                "Sign in",
            ) { model.push(Screen.SignIn) }
        }
        if (data.liked.isNotEmpty()) {
            Row(
                Modifier.padding(start = PAGE_START, end = PAGE_END, bottom = 12.dp).fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TubioGlyph(TubioIcon.Heart, 18.dp, colors.textPrimary, filled = true)
                TText("Liked Songs", tubioText(19f, FontWeight.SemiBold, spacing = -0.3f), Modifier.weight(1f))
                TubioPill("Play Liked", icon = TubioIcon.Play, iconFilled = true, selected = true, height = 40.dp, key = "lib/play") {
                    actions.playList("Liked Songs", data.liked)
                }
            }
            data.liked.take(15).forEachIndexed { index, item ->
                TrackRow(item, index + 1, "lib/liked/${item.id}") { actions.playList("Liked Songs", data.liked, index) }
            }
            Spacer(Modifier.height(26.dp))
        }
        Row(
            Modifier.padding(start = PAGE_START, end = PAGE_END, bottom = 12.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TText("Your Playlists", tubioText(19f, FontWeight.SemiBold, spacing = -0.3f), Modifier.weight(1f))
            TubioPill("New playlist", icon = TubioIcon.Plus, key = "lib/new") {
                actions.show(Overlay.NamePlaylist { actions.createPlaylist(it) })
            }
        }
        if (data.playlists.isEmpty()) {
            TubioStatus("No playlists saved yet.")
        } else {
            Column(
                Modifier.padding(start = PAGE_START, bottom = 30.dp).focusSection(),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                data.playlists.chunked(4).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        row.forEach { PlaylistCard(it) { actions.open(it) } }
                    }
                }
            }
        }
        if (data.recent.isNotEmpty()) ShelfRow("lib/recent", Shelf("Recently Played", data.recent))
    }
}

@Composable
private fun PlaylistCard(item: MusicItem, onClick: () -> Unit) {
    val actions = LocalTubioActions.current
    var focused by remember { mutableStateOf(false) }
    Column(
        Modifier
            .width(248.dp)
            .tubioFocusable(
                radius = 12.dp,
                key = "lib/playlist/${item.id}",
                ring = false,
                scale = 1.05f,
                onFocus = { focused = it },
                onLongClick = { actions.menu(item) },
                onClick = onClick,
            ),
    ) {
        androidx.compose.foundation.layout.Box(Modifier.focusRing(focused, 12.dp, offset = 0.dp)) {
            TubioArt(item.thumb, 248.dp, 140.dp, placeholder = TubioIcon.Queue)
        }
        Spacer(Modifier.height(8.dp))
        TText(item.title, tubioText(14f, FontWeight.Medium))
        TText(item.subtitle, tubioText(12.5f), color = LocalTubioColors.current.textSecondary)
    }
}

/* ---------------------------------- Stats ---------------------------------- */

fun LazyListScope.statsContent(model: TubioViewModel, actions: TubioActions) {
    item("stats") { StatsSections(model, actions) }
}

private fun listeningTime(seconds: Long): String = when {
    seconds < 60 -> "${seconds}s"
    seconds < 3600 -> "${seconds / 60}m"
    seconds % 3600 < 60 -> "${seconds / 3600}h"
    else -> "${seconds / 3600}h ${(seconds % 3600) / 60}m"
}

@Composable
private fun StatsSections(model: TubioViewModel, actions: TubioActions) {
    val state = model.page("stats") { actions.repository.stats() }.value
    val data = state.data
    if (data == null) {
        if (state.error != null) TubioStatus(state.error) else TubioStatus("Loading…", loading = true)
        return
    }
    if (data.totalPlays == 0) {
        TubioStatus("Play music in Tubio Music to see your listening time, top songs, and top artists.")
        return
    }
    Column {
        Row(
            Modifier.padding(start = PAGE_START, top = 4.dp, bottom = 28.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            StatCard("Tracks Played", data.totalPlays.toString())
            StatCard("Listening Time", listeningTime(data.totalSeconds))
            StatCard("Top Artist", data.topArtists.firstOrNull()?.title ?: "—")
        }
        if (data.topArtists.isNotEmpty()) ShelfRow("stats/artists", Shelf("Top Artists", data.topArtists))
        if (data.topSongs.isNotEmpty()) {
            SectionTitle("Most Played Songs")
            data.topSongs.forEachIndexed { index, item ->
                TrackRow(item, index + 1, "stats/songs/${item.id}") { actions.playList("Most Played", data.topSongs, index) }
            }
        }
    }
}

@Composable
private fun StatCard(label: String, value: String) {
    Column(
        Modifier.width(337.dp).glass(RoundedCornerShape(16.dp)).padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        TText(label.uppercase(), tubioText(12f, FontWeight.SemiBold, spacing = 0.7f), color = LocalTubioColors.current.textSecondary)
        TText(value, tubioText(26f, FontWeight.SemiBold, spacing = -0.5f))
    }
}
