/**
 * Tubio Music (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.convx.music.ui.tubio

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.convx.music.LocalDatabase
import com.convx.music.LocalPlayerConnection
import com.convx.music.db.MusicDatabase
import com.convx.music.di.ValueProvider
import com.convx.music.models.toMediaMetadata
import com.convx.music.playback.queues.YouTubeQueue
import com.convx.music.ui.tv.LocalIsTv
import com.convx.music.ui.tv.TubioBridge
import com.music.innertube.YouTube
import com.music.innertube.models.WatchEndpoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber

object TubioRoutes {
    const val HOME = "home"
    const val EXPLORE = "explore"
    const val LIBRARY = "library"
    const val SEARCH = "search_input"
    const val MORE = "more"
    const val NOW_PLAYING = "now_playing"

    val tabs = listOf(HOME, EXPLORE, LIBRARY, SEARCH, MORE)
}

@Composable
fun TubioMusicRoot(activity: TubioMusicActivity, database: MusicDatabase) {
    val colors = LocalTubioColors.current
    val nav = rememberNavController()
    val playerConnection = activity.playerConnection
    var menu by remember { mutableStateOf<TubioMenu?>(null) }
    val actions = remember(nav) {
        TubioActions(nav, { activity.playerConnection }, activity) { menu = it }
    }
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    val onTab = route in TubioRoutes.tabs

    HandleIncomingIntent(activity, nav)

    CompositionLocalProvider(
        LocalTubioActions provides actions,
        LocalPlayerConnection provides playerConnection,
        LocalDatabase provides ValueProvider { database },
        LocalIsTv provides true,
    ) {
        Box(Modifier.fillMaxSize().background(colors.background)) {
            Box(Modifier.fillMaxSize().focusProperties { canFocus = menu == null }) {
                TubioNavGraph(nav)
                AnimatedVisibility(
                    visible = onTab,
                    enter = fadeIn(tween(180)),
                    exit = fadeOut(tween(120)),
                ) {
                    TubioTopBar(
                        currentRoute = route,
                        onSelect = { target -> nav.selectTab(target) },
                        onVideos = { TubioBridge.openTubio(activity) },
                    )
                }
            }
            menu?.let { current -> TubioMenuPopover(current, onDismiss = { menu = null }) }
        }
    }
}

private fun NavHostController.selectTab(target: String) {
    if (currentDestination?.route == target) return
    navigate(target) {
        popUpTo(TubioRoutes.HOME) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

@Composable
private fun TubioNavGraph(nav: NavHostController) {
    NavHost(
        navController = nav,
        startDestination = TubioRoutes.HOME,
        enterTransition = { fadeIn(tween(180)) },
        exitTransition = { fadeOut(tween(120)) },
        popEnterTransition = { fadeIn(tween(180)) },
        popExitTransition = { fadeOut(tween(120)) },
    ) {
        composable(TubioRoutes.HOME) { TubioHomeScreen() }
        composable(TubioRoutes.EXPLORE) { TubioExploreScreen() }
        composable(TubioRoutes.LIBRARY) { TubioLibraryScreen() }
        composable(TubioRoutes.SEARCH) { TubioSearchScreen() }
        composable(TubioRoutes.MORE) { TubioMoreScreen() }
        composable(TubioRoutes.NOW_PLAYING) { TubioNowPlayingScreen(onClose = { nav.popBackStack() }) }
        composable(
            route = "search/{query}",
            arguments = listOf(navArgument("query") { type = NavType.StringType }),
        ) { TubioSearchResultsScreen() }
        composable(
            route = "album/{albumId}?thumb={thumb}&morphId={morphId}",
            arguments = listOf(
                navArgument("albumId") { type = NavType.StringType },
                navArgument("thumb") { type = NavType.StringType; nullable = true; defaultValue = null },
                navArgument("morphId") { type = NavType.StringType; nullable = true; defaultValue = null },
            ),
        ) { TubioAlbumScreen() }
        composable(
            route = "artist/{artistId}?thumb={thumb}",
            arguments = listOf(
                navArgument("artistId") { type = NavType.StringType },
                navArgument("thumb") { type = NavType.StringType; nullable = true; defaultValue = null },
            ),
        ) { TubioArtistScreen() }
        composable(
            route = "online_playlist/{playlistId}?title={title}&thumbnail={thumbnail}",
            arguments = listOf(
                navArgument("playlistId") { type = NavType.StringType },
                navArgument("title") { type = NavType.StringType; nullable = true; defaultValue = null },
                navArgument("thumbnail") { type = NavType.StringType; nullable = true; defaultValue = null },
            ),
        ) { TubioOnlinePlaylistScreen() }
        composable(
            route = "local_playlist/{playlistId}?thumb={thumb}",
            arguments = listOf(
                navArgument("playlistId") { type = NavType.StringType },
                navArgument("thumb") { type = NavType.StringType; nullable = true; defaultValue = null },
            ),
        ) { TubioLocalPlaylistScreen() }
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
private fun HandleIncomingIntent(activity: TubioMusicActivity, nav: NavHostController) {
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
        activity.pendingIntent = null
        incoming.removeExtra(TubioBridge.EXTRA_VIDEO_ID)
        incoming.removeExtra(TubioBridge.EXTRA_PLAYLIST_ID)
        withContext(Dispatchers.IO) { YouTube.queue(videoId?.let(::listOf), playlistId) }
            .onSuccess { queue ->
                val first = queue.firstOrNull()
                player.playQueue(
                    YouTubeQueue(
                        endpoint = WatchEndpoint(videoId = first?.id ?: videoId, playlistId = playlistId),
                        preloadItem = first?.toMediaMetadata(),
                    ),
                )
                nav.navigate(TubioRoutes.NOW_PLAYING) { launchSingleTop = true }
            }
            .onFailure { Timber.e(it, "Tubio Music: cannot open %s / %s", videoId, playlistId) }
    }
}

/** Collects the now-playing metadata (null without a connection). */
@Composable
fun rememberNowPlaying() = LocalPlayerConnection.current?.mediaMetadata?.collectAsState()?.value
