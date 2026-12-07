/**
 * Tubio Music (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.convx.music.ui.tubio

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.convx.music.models.toMediaMetadata
import com.convx.music.playback.queues.YouTubeQueue
import com.convx.music.viewmodels.HomeViewModel
import kotlinx.coroutines.delay
import org.koin.androidx.compose.koinViewModel

private data class HomeRow(val key: String, val title: String, val entries: List<ShelfEntry>)

/** What the big hero shows: the focused card, else the first quick pick. */
private data class Hero(val title: String, val subtitle: String?, val art: String?, val onPlay: () -> Unit, val onRadio: (() -> Unit)?)

@Composable
fun TubioHomeScreen(viewModel: HomeViewModel = koinViewModel()) {
    val actions = LocalTubioActions.current
    val quickPicks by viewModel.quickPicks.collectAsState()
    val keepListening by viewModel.keepListening.collectAsState()
    val listenAgain by viewModel.listenAgain.collectAsState()
    val homePage by viewModel.homePage.collectAsState()
    val accountPlaylists by viewModel.accountPlaylists.collectAsState()
    val forgotten by viewModel.forgottenFavorites.collectAsState()
    val topSongs by viewModel.topSongs.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()

    val rows = remember(quickPicks, keepListening, listenAgain, homePage, accountPlaylists, forgotten, topSongs) {
        buildList {
            quickPicks?.takeIf { it.isNotEmpty() }?.let { songs ->
                add(HomeRow("quick", "Quick picks", songs.map { it.toShelfEntry(actions) }))
            }
            keepListening?.takeIf { it.isNotEmpty() }?.let { items ->
                add(HomeRow("keep", "Keep listening", items.map { it.toShelfEntry(actions) }))
            }
            listenAgain?.takeIf { it.items.isNotEmpty() }?.let { section ->
                add(HomeRow("again", section.title, section.items.map { it.toShelfEntry(actions) }))
            }
            homePage?.sections?.forEachIndexed { index, section ->
                if (section.items.isNotEmpty()) {
                    add(HomeRow("home$index", section.title, section.items.map { it.toShelfEntry(actions) }))
                }
            }
            topSongs?.takeIf { it.isNotEmpty() }?.let { songs ->
                add(HomeRow("top", "Your most played", songs.map { it.toShelfEntry(actions) }))
            }
            forgotten?.takeIf { it.isNotEmpty() }?.let { songs ->
                add(HomeRow("forgotten", "Forgotten favourites", songs.map { it.toShelfEntry(actions) }))
            }
            accountPlaylists?.takeIf { it.isNotEmpty() }?.let { lists ->
                add(HomeRow("playlists", "Your playlists", lists.map { it.toShelfEntry(actions) }))
            }
        }
    }

    val defaultHero = remember(quickPicks) {
        quickPicks?.firstOrNull()?.let { song ->
            val meta = song.toMediaMetadata()
            Hero(
                title = song.title,
                subtitle = song.artists.joinToString { it.name },
                art = song.thumbnailUrl,
                onPlay = { actions.playSong(meta) },
                onRadio = {
                    actions.playerConnection?.playQueue(YouTubeQueue.radio(meta))
                    actions.openNowPlaying()
                },
            )
        }
    }
    var focusedHero by remember { mutableStateOf<Hero?>(null) }
    val hero = focusedHero ?: defaultHero

    val firstCard = remember { FocusRequester() }
    var initialFocusDone by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(rows.isNotEmpty()) {
        if (rows.isNotEmpty() && !initialFocusDone) {
            delay(60)
            if (runCatching { firstCard.requestFocus() }.isSuccess) initialFocusDone = true
        }
    }

    Box(Modifier.fillMaxSize()) {
        TubioBackdrop(hero?.art, dim = 0.3f)
        val listState = rememberLazyListState()
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 48.dp),
        ) {
            item(key = "hero") { HomeHero(hero) }
            if (rows.isEmpty()) {
                item(key = "empty") {
                    TubioMessage(if (isLoading || quickPicks == null) "Loading your music…" else "Nothing here yet. Try Explore or Search.")
                }
            }
            items(rows, key = { it.key }) { row ->
                TubioShelf(
                    title = row.title,
                    entries = row.entries,
                    firstItemFocus = if (row === rows.first()) firstCard else null,
                    onEntryFocused = { entry ->
                        focusedHero = Hero(entry.title, entry.subtitle, entry.thumbnailUrl, entry.onClick, null)
                    },
                )
            }
        }
    }
}

@Composable
private fun HomeHero(hero: Hero?) {
    val colors = LocalTubioColors.current
    Column(
        Modifier
            .fillMaxWidth()
            .height(400.dp)
            .padding(start = TubioSpace.screenStart, end = TubioSpace.screenEnd, top = 150.dp),
    ) {
        if (hero != null) {
            Text(
                hero.title,
                style = TubioType.largeTitle.copy(fontSize = TubioType.largeTitle.fontSize * 1.15f),
                color = colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 820.dp),
            )
            if (!hero.subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(hero.subtitle, style = TubioType.title.copy(fontSize = TubioType.headline.fontSize * 1.2f), color = colors.textSecondary, maxLines = 1)
            }
            Spacer(Modifier.height(22.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                TubioPill("Play", onClick = hero.onPlay, icon = Icons.Rounded.PlayArrow)
                hero.onRadio?.let { TubioPill("Start radio", onClick = it, icon = Icons.Rounded.Radio) }
            }
        }
    }
}
