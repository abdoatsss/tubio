/**
 * Tubio Music (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.convx.music.ui.tubio

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.convx.music.playback.PlayerConnection
import com.convx.music.playback.queues.YouTubeQueue
import com.convx.music.ui.tv.TubioBridge
import com.music.innertube.models.WatchEndpoint

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TubioRoot(activity: TubioMusicActivity, model: TubioViewModel, actions: TubioActions) {
    val colors = LocalTubioColors.current
    val connection = activity.playerConnection
    val holder = rememberSaveableStateHolder()

    fun back() {
        val focus = model.top.focus
        when {
            actions.overlay != null -> actions.closeOverlay()
            model.stack.size > 1 -> model.pop()?.let { holder.removeState(it.key) }
            model.submittedQuery != null -> {
                model.clearSearch()
                focus.lastKey = "search"
                focus.restore()
            }
            model.tab != HubTab.HOME -> {
                model.tab = HubTab.HOME
                focus.lastKey = "tab/HOME"
                focus.restore()
            }
            else -> activity.finish()
        }
    }

    HandleIncomingIntent(activity, model, actions)

    CompositionLocalProvider(
        LocalTubioActions provides actions,
        LocalBringIntoViewSpec provides TubioBringIntoView,
    ) {
        BackHandler { back() }
        Box(Modifier.fillMaxSize().background(colors.canvas)) {
            val entry = model.top
            key(entry.key) {
                holder.SaveableStateProvider(entry.key) {
                    CompositionLocalProvider(LocalFocusMemory provides entry.focus) {
                        ScreenContent(entry.screen, model, connection) { back() }
                    }
                }
            }
            actions.overlay?.let { overlay ->
                key(overlay) { OverlayHost(overlay, onDismiss = actions::closeOverlay) }
            }
        }
    }
}

@Composable
private fun ScreenContent(screen: Screen, model: TubioViewModel, connection: PlayerConnection?, onBack: () -> Unit) {
    val actions = LocalTubioActions.current
    val repository = actions.repository
    when (screen) {
        Screen.Player -> PlayerScreen(model, connection, onBack)
        Screen.SignIn -> SignInScreen {
            listOf("home", "library", "explore").forEach(model::drop)
            onBack()
        }
        else -> Box(Modifier.fillMaxSize()) {
            when (screen) {
                Screen.Hub -> HubScreen(model)
                is Screen.Artist -> ArtistScreen(model, screen.id, onBack)
                is Screen.Album -> CollectionScreen(model, "album/${screen.id}", { repository.album(screen.id) }, onBack)
                is Screen.Playlist -> CollectionScreen(model, "playlist/${screen.id}", { repository.playlist(screen.id) }, onBack)
                is Screen.LocalPlaylist -> {
                    val key = "local/${screen.id}"
                    // Local playlists change as songs are saved to them.
                    LaunchedEffect(key) { model.refresh(key) { repository.localPlaylist(screen.id, screen.title) } }
                    CollectionScreen(model, key, { repository.localPlaylist(screen.id, screen.title) }, onBack)
                }
                is Screen.MoodPage -> MoodScreen(model, screen, onBack)
                Screen.Player, Screen.SignIn -> Unit
            }
            Rail(model, connection, Modifier.align(Alignment.CenterStart))
            if (connection != null) MiniPlayer(connection, Modifier.align(Alignment.BottomEnd), actions::openPlayer)
        }
    }
}

/** The floating rail of Tubio Desktop, with the destinations that exist inside music mode. */
@Composable
private fun Rail(model: TubioViewModel, connection: PlayerConnection?, modifier: Modifier) {
    val context = LocalContext.current
    val actions = LocalTubioActions.current
    val shape = CircleShape
    val logo = context.applicationInfo.loadIcon(context.packageManager)
    Box(
        modifier
            .padding(start = 16.dp, top = 17.dp, bottom = 17.dp)
            .width(64.dp)
            .fillMaxHeight()
            .clip(shape)
            .background(Color(0xE61E1F25))
            .border(1.dp, Color(0x24FFFFFF), shape),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(top = 16.dp).focusSection(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AsyncImage(model = logo, contentDescription = null, modifier = Modifier.size(36.dp).clip(CircleShape))
            Spacer(Modifier.height(16.dp))
            RailButton(TubioIcon.Search, "rail/search") {
                model.showHub()
                model.editSearch = true
            }
            RailButton(TubioIcon.Home, "rail/home") { TubioBridge.openTubio(context) }
            RailButton(TubioIcon.Music, "rail/music", active = true) {
                if (connection?.mediaMetadata?.value != null) actions.openPlayer() else model.selectTab(HubTab.HOME)
            }
            Spacer(Modifier.height(42.dp))
            RailButton(TubioIcon.History, "rail/history") { model.selectTab(HubTab.STATS) }
            RailButton(TubioIcon.Playlists, "rail/playlists") { model.selectTab(HubTab.LIBRARY) }
            Spacer(Modifier.height(42.dp))
            RailButton(TubioIcon.Compass, "rail/explore") { model.selectTab(HubTab.EXPLORE) }
            RailButton(TubioIcon.Artist, "rail/account") { model.push(Screen.SignIn) }
        }
    }
}

@Composable
private fun RailButton(icon: TubioIcon, key: String, active: Boolean = false, onClick: () -> Unit) {
    val colors = LocalTubioColors.current
    Box(
        Modifier
            .padding(vertical = 7.dp)
            .tubioFocusable(radius = 18.dp, key = key, ringOffset = 3.dp, onClick = onClick)
            .size(36.dp)
            .clip(CircleShape)
            .background(if (active) colors.pillWhite else Color(0x14FFFFFF)),
        contentAlignment = Alignment.Center,
    ) {
        TubioGlyph(icon, 17.dp, if (active) colors.onWhite else colors.textPrimary)
    }
}

/** The desktop's floating now-playing card; OK returns to the player. */
@Composable
private fun MiniPlayer(connection: PlayerConnection, modifier: Modifier, onOpen: () -> Unit) {
    val song = connection.mediaMetadata.collectAsState().value ?: return
    val playing by connection.isPlaying.collectAsState()
    val colors = LocalTubioColors.current
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier
            .padding(end = 20.dp, bottom = 20.dp)
            .width(300.dp)
            .tubioFocusable(radius = 16.dp, key = "mini", scale = 1.04f, onClick = onOpen)
            .glass(shape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        TubioArt(song.thumbnailUrl, 44.dp, radius = 9.dp)
        Column(Modifier.weight(1f)) {
            TText(song.title, tubioText(13f, FontWeight.SemiBold))
            TText(song.artistLine(), tubioText(11.5f), color = colors.textSecondary)
        }
        TubioGlyph(if (playing) TubioIcon.Pause else TubioIcon.Play, 15.dp, colors.textPrimary, filled = true)
    }
}

private val allowedId = Regex("^[A-Za-z0-9_\\-]+$")

private fun cleanId(raw: String?, max: Int): String? =
    raw?.trim()?.takeIf { it.length in 4..max && allowedId.matches(it) }

/**
 * Consumes Tubio's bridge extras (a video or playlist sent from the video app) and plain
 * YouTube / YouTube Music links.
 */
@Composable
private fun HandleIncomingIntent(activity: TubioMusicActivity, model: TubioViewModel, actions: TubioActions) {
    val intent = activity.pendingIntent
    val connection = activity.playerConnection
    LaunchedEffect(intent, connection) {
        val incoming: Intent = intent ?: return@LaunchedEffect
        val videoId = cleanId(incoming.getStringExtra(TubioBridge.EXTRA_VIDEO_ID), 32)
            ?: cleanId(incoming.data?.getQueryParameter("v"), 32)
        val playlistId = cleanId(incoming.getStringExtra(TubioBridge.EXTRA_PLAYLIST_ID), 128)
            ?: cleanId(incoming.data?.getQueryParameter("list"), 128)
        if (videoId == null && playlistId == null) {
            activity.pendingIntent = null
            return@LaunchedEffect
        }
        // Wait for the playback service; the effect restarts once it connects.
        val player = connection ?: return@LaunchedEffect
        incoming.removeExtra(TubioBridge.EXTRA_VIDEO_ID)
        incoming.removeExtra(TubioBridge.EXTRA_PLAYLIST_ID)
        val preload = videoId?.let { actions.repository.songFor(it) }
        player.playQueue(
            YouTubeQueue(WatchEndpoint(videoId = videoId, playlistId = playlistId), preload),
            force = true,
        )
        model.push(Screen.Player)
        activity.pendingIntent = null
    }
}
