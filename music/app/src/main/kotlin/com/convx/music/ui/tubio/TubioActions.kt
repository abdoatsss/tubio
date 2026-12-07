/**
 * Tubio Music (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.convx.music.ui.tubio

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.convx.music.db.entities.Album
import com.convx.music.db.entities.Artist
import com.convx.music.db.entities.LocalItem
import com.convx.music.db.entities.Playlist
import com.convx.music.db.entities.Song
import com.convx.music.extensions.toMediaItem
import com.convx.music.models.MediaMetadata
import com.convx.music.models.toMediaMetadata
import com.convx.music.playback.PlayerConnection
import com.convx.music.playback.queues.ListQueue
import com.convx.music.playback.queues.YouTubeQueue
import com.convx.music.ui.tv.TubioBridge
import com.convx.music.ui.utils.albumRoute
import com.convx.music.ui.utils.artistRoute
import com.convx.music.ui.utils.localPlaylistRoute
import com.convx.music.ui.utils.onlinePlaylistRoute
import com.music.innertube.models.AlbumItem
import com.music.innertube.models.ArtistItem
import com.music.innertube.models.PlaylistItem
import com.music.innertube.models.SongItem
import com.music.innertube.models.WatchEndpoint
import com.music.innertube.models.YTItem

/** One row of the glass action popover. */
data class TubioAction(val label: String, val icon: ImageVector, val run: () -> Unit)

/** A popover request: a title (the item) and its actions. */
data class TubioMenu(val title: String, val subtitle: String?, val actions: List<TubioAction>)

/**
 * Everything a screen needs to act on content: open it, play it, or show its actions.
 * Provided once by [TubioMusicRoot].
 */
class TubioActions(
    private val nav: NavController,
    private val player: () -> PlayerConnection?,
    private val context: android.content.Context,
    private val showMenu: (TubioMenu) -> Unit,
) {
    val playerConnection: PlayerConnection? get() = player()

    fun openYt(item: YTItem) {
        when (item) {
            is SongItem -> playSong(item.toMediaMetadata(), item.endpoint)
            is AlbumItem -> nav.navigate(albumRoute(item.id, item.thumbnail))
            is ArtistItem -> nav.navigate(artistRoute(item.id, item.thumbnail))
            is PlaylistItem -> nav.navigate(
                if (item.id.startsWith("LP")) localPlaylistRoute(item.id, item.thumbnail)
                else onlinePlaylistRoute(item.id, item.title, item.thumbnail),
            )
        }
    }

    fun openLocal(item: LocalItem) {
        when (item) {
            is Song -> playSong(item.toMediaMetadata())
            is Album -> nav.navigate(albumRoute(item.id, item.thumbnailUrl))
            is Artist -> nav.navigate(artistRoute(item.id, item.thumbnailUrl))
            is Playlist -> nav.navigate(localPlaylistRoute(item.id, item.thumbnailUrl))
        }
    }

    /** Plays a single song; tapping the song that is already playing opens Now Playing instead. */
    fun playSong(song: MediaMetadata, endpoint: WatchEndpoint? = null) {
        val connection = player() ?: return
        if (connection.mediaMetadata.value?.id == song.id) {
            openNowPlaying()
            return
        }
        connection.playQueue(YouTubeQueue(endpoint ?: WatchEndpoint(videoId = song.id), song))
        openNowPlaying()
    }

    /** Plays a list (album, playlist, library) starting at [index]. */
    fun playList(title: String?, songs: List<MediaMetadata>, index: Int = 0, shuffle: Boolean = false) {
        val connection = player() ?: return
        if (songs.isEmpty()) return
        val ordered = if (shuffle) songs.shuffled() else songs
        connection.playQueue(
            ListQueue(title = title, items = ordered.map { it.toMediaItem() }, startIndex = if (shuffle) 0 else index),
        )
        openNowPlaying()
    }

    fun playEndpoint(endpoint: WatchEndpoint?, preload: MediaMetadata? = null) {
        val connection = player() ?: return
        endpoint ?: return
        connection.playQueue(YouTubeQueue(endpoint, preload))
        openNowPlaying()
    }

    fun openNowPlaying() {
        if (nav.currentDestination?.route != TubioRoutes.NOW_PLAYING) {
            nav.navigate(TubioRoutes.NOW_PLAYING) { launchSingleTop = true }
        }
    }

    fun navigate(route: String) = nav.navigate(route) { launchSingleTop = true }

    /** Long-press menu for a song. */
    fun songMenu(song: MediaMetadata) {
        val actions = buildList {
            add(TubioAction("Play", Icons.Rounded.PlayArrow) { playSong(song) })
            add(TubioAction("Play next", Icons.AutoMirrored.Rounded.PlaylistPlay) {
                player()?.playNext(song.toMediaItem())
            })
            add(TubioAction("Add to queue", Icons.AutoMirrored.Rounded.QueueMusic) {
                player()?.addToQueue(song.toMediaItem())
            })
            add(TubioAction("Start radio", Icons.Rounded.Radio) {
                player()?.playQueue(YouTubeQueue.radio(song))
                openNowPlaying()
            })
            song.artists.firstOrNull { it.id != null }?.let { artist ->
                add(TubioAction("Go to ${artist.name}", Icons.Rounded.Person) {
                    nav.navigate(artistRoute(artist.id!!, null))
                })
            }
            song.album?.let { album ->
                add(TubioAction("Go to album", Icons.Rounded.Album) { nav.navigate(albumRoute(album.id, null)) })
            }
            if (!song.isLocalFile) {
                add(TubioAction("Watch video in Tubio", Icons.Rounded.SmartDisplay) {
                    TubioBridge.openVideoInTubio(context, song.id)
                })
            }
        }
        showMenu(TubioMenu(song.title, song.artists.joinToString { it.name }, actions))
    }

    fun ytMenu(item: YTItem) {
        when (item) {
            is SongItem -> songMenu(item.toMediaMetadata())
            is AlbumItem -> showMenu(
                TubioMenu(
                    item.title, item.artists?.joinToString { it.name },
                    listOf(
                        TubioAction("Open album", Icons.Rounded.Album) { openYt(item) },
                        TubioAction("Play", Icons.Rounded.PlayArrow) {
                            playEndpoint(WatchEndpoint(playlistId = item.playlistId))
                        },
                    ),
                ),
            )
            is PlaylistItem -> showMenu(
                TubioMenu(
                    item.title, item.author?.name,
                    listOfNotNull(
                        TubioAction("Open playlist", Icons.AutoMirrored.Rounded.QueueMusic) { openYt(item) },
                        item.playEndpoint?.let { e -> TubioAction("Play", Icons.Rounded.PlayArrow) { playEndpoint(e) } },
                        item.shuffleEndpoint?.let { e -> TubioAction("Shuffle", Icons.Rounded.Shuffle) { playEndpoint(e) } },
                        item.radioEndpoint?.let { e -> TubioAction("Start radio", Icons.Rounded.Radio) { playEndpoint(e) } },
                    ),
                ),
            )
            is ArtistItem -> showMenu(
                TubioMenu(
                    item.title, null,
                    listOfNotNull(
                        TubioAction("Open artist", Icons.Rounded.Person) { openYt(item) },
                        item.shuffleEndpoint?.let { e -> TubioAction("Shuffle", Icons.Rounded.Shuffle) { playEndpoint(e) } },
                        item.radioEndpoint?.let { e -> TubioAction("Start radio", Icons.Rounded.Radio) { playEndpoint(e) } },
                    ),
                ),
            )
        }
    }

    fun localMenu(item: LocalItem) {
        when (item) {
            is Song -> songMenu(item.toMediaMetadata())
            else -> openLocal(item)
        }
    }
}

val LocalTubioActions = staticCompositionLocalOf<TubioActions> { error("No TubioActions") }

/** Subtitle line for a remote item: artists / author. Nothing invented. */
fun YTItem.tubioSubtitle(): String? = when (this) {
    is SongItem -> artists.joinToString { it.name }
    is AlbumItem -> listOfNotNull(artists?.joinToString { it.name }, year?.toString()).joinToString(" · ")
    is PlaylistItem -> author?.name ?: songCountText
    is ArtistItem -> null
}

fun YTItem.tubioArtShape(): TubioArtShape = if (this is ArtistItem) TubioArtShape.Circle else TubioArtShape.Square

fun YTItem.tubioPlaceholderKind(): String = when (this) {
    is SongItem -> "song"
    is AlbumItem -> "album"
    is ArtistItem -> "artist"
    is PlaylistItem -> "playlist"
}

/**
 * The glass action popover (Tubio's player-menu pattern): dark glass panel, small-caps header,
 * plain rows, the focused row becomes a white pill.
 */
@Composable
fun TubioMenuPopover(menu: TubioMenu, onDismiss: () -> Unit) {
    val colors = LocalTubioColors.current
    val first = remember { FocusRequester() }
    androidx.activity.compose.BackHandler(onBack = onDismiss)
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0x99000000)),
        contentAlignment = Alignment.CenterEnd,
    ) {
        Column(
            Modifier
                .padding(end = 72.dp)
                .width(420.dp)
                .background(colors.glassFill, TubioShapes.panel)
                .border(1.dp, colors.glassStroke, TubioShapes.panel)
                .padding(16.dp),
        ) {
            Text(
                menu.title.uppercase(),
                style = TubioType.caption,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 16.dp, top = 6.dp, end = 16.dp),
            )
            if (!menu.subtitle.isNullOrBlank()) {
                Text(
                    menu.subtitle,
                    style = TubioType.callout,
                    color = colors.textTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                )
            }
            menu.actions.forEachIndexed { index, action ->
                TubioPill(
                    text = action.label,
                    icon = action.icon,
                    glass = false,
                    style = TubioType.body,
                    onClick = {
                        onDismiss()
                        action.run()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (index == 0) Modifier.focusRequester(first) else Modifier),
                )
            }
        }
    }
    LaunchedEffect(menu) { runCatching { first.requestFocus() } }
}
