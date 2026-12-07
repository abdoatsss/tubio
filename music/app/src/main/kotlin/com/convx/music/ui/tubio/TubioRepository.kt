/**
 * Tubio Music (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.convx.music.ui.tubio

import com.convx.music.db.MusicDatabase
import com.convx.music.db.entities.ArtistEntity
import com.convx.music.models.toMediaMetadata
import com.convx.music.ui.tv.TubioBridge
import com.music.innertube.YouTube
import com.music.innertube.SearchFilter
import com.music.innertube.models.AlbumItem
import com.music.innertube.models.ArtistItem
import com.music.innertube.models.BrowseEndpoint
import com.music.innertube.models.PlaylistItem
import com.music.innertube.models.SongItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import timber.log.Timber

data class HomeData(val quickPicks: List<MusicItem>, val shelves: List<Shelf>)
data class Mood(val title: String, val color: Long, val browseId: String, val params: String?)
data class ExploreData(
    val moods: List<Mood>,
    val newReleases: List<MusicItem>,
    val trending: List<MusicItem>,
    val newVideos: List<MusicItem>,
)
data class LibraryData(
    val signedIn: Boolean,
    val liked: List<MusicItem>,
    val playlists: List<MusicItem>,
    val recent: List<MusicItem>,
)
data class StatsData(
    val totalPlays: Int,
    val totalSeconds: Long,
    val topArtists: List<MusicItem>,
    val topSongs: List<MusicItem>,
)
data class SearchData(
    val songs: List<MusicItem>,
    val artists: List<MusicItem>,
    val albums: List<MusicItem>,
    val videos: List<MusicItem>,
    val playlists: List<MusicItem>,
)
data class ArtistData(
    val id: String,
    val channelId: String?,
    val name: String,
    val avatar: String?,
    val eyebrow: String?,
    val description: String?,
    val topSongs: List<MusicItem>,
    val shelves: List<Shelf>,
)
data class CollectionData(
    val title: String,
    val eyebrow: String,
    val thumb: String?,
    val artistName: String?,
    val artistId: String?,
    val year: String?,
    val tracks: List<MusicItem>,
)

/** Everything the screens show, read from InnerTube and the Convx library database. */
class TubioRepository(private val database: MusicDatabase) {

    /** The Tubio profile's TV account, when it is signed in. */
    private val account: TubioBridge.AccountProvider?
        get() = TubioBridge.account?.takeIf { it.isSignedIn() }

    /** A YouTube Music web session saved by earlier versions. */
    private val webSession: Boolean get() = YouTube.cookie?.contains("SAPISID") == true

    val signedIn: Boolean get() = account != null || webSession

    private fun <T> TubioBridge.AccountProvider.attempt(fallback: T, call: TubioBridge.AccountProvider.() -> T): T =
        runCatching { call() }.onFailure { Timber.w(it, "Tubio account") }.getOrDefault(fallback)

    private suspend fun history(limit: Int): List<MusicItem> =
        database.events().first().asSequence().map { it.song }.distinctBy { it.id }
            .take(limit).map { it.toItem() }.toList()

    suspend fun home(): HomeData = withContext(Dispatchers.IO) {
        var page = YouTube.home().getOrThrow()
        val sections = page.sections.toMutableList()
        var pages = 0
        while (pages < 2 && page.continuation != null) {
            page = YouTube.home(page.continuation).getOrNull() ?: break
            sections += page.sections
            pages++
        }
        val shelves = sections
            .map { section -> Shelf(section.title, section.items.map { it.toItem() }.distinctBy { it.id }) }
            .filter { it.items.isNotEmpty() }
            .distinctBy { it.title }

        var picks = database.quickPicks().first().map { it.toItem() }.shuffled().take(QUICK_PICKS)
        if (picks.size < QUICK_PICKS) {
            picks = (picks + shelves.flatMap { it.items }.filter { it.isTrack }).distinctBy { it.id }.take(QUICK_PICKS)
        }
        if (picks.size < QUICK_PICKS) {
            // A brand-new guest often gets only playlists on Home: fill up with what is trending.
            val trending = YouTube.browse("FEmusic_explore", null).getOrNull()?.items.orEmpty()
                .flatMap { it.items }.filterIsInstance<SongItem>().map { it.toItem() }
            picks = (picks + trending).distinctBy { it.id }.take(QUICK_PICKS)
        }

        val recent = history(24)
        val listenAgain = if (recent.isNotEmpty() && shelves.none { it.title.equals("Listen again", true) }) {
            listOf(Shelf("Listen again", recent))
        } else {
            emptyList()
        }
        // The quick picks grid already shows these songs.
        val shown = picks.map { it.id }.toSet()
        HomeData(picks, listenAgain + shelves.filterNot { shelf -> shelf.items.all { it.id in shown } })
    }

    suspend fun explore(): ExploreData = withContext(Dispatchers.IO) {
        coroutineScope {
            val explore = async { YouTube.explore().getOrThrow() }
            // The same page again for its song shelves: trending first, then new music videos.
            val shelves = async { YouTube.browse("FEmusic_explore", null).getOrNull()?.items.orEmpty() }
            val page = explore.await()
            val songShelves = shelves.await()
                .map { group -> group.items.filterIsInstance<SongItem>().map { it.toItem() }.distinctBy { it.id } }
                .filter { it.isNotEmpty() }
            ExploreData(
                moods = page.moodAndGenres.take(24).map {
                    Mood(it.title, it.stripeColor, it.endpoint.browseId, it.endpoint.params)
                },
                newReleases = page.newReleaseAlbums.map { it.toItem() },
                trending = songShelves.getOrNull(0).orEmpty().take(12),
                newVideos = songShelves.getOrNull(1).orEmpty().take(20),
            )
        }
    }

    suspend fun mood(browseId: String, params: String?): List<Shelf> = withContext(Dispatchers.IO) {
        YouTube.browse(browseId, params).getOrThrow().items
            .map { group -> Shelf(group.title.orEmpty(), group.items.map { it.toItem() }) }
            .filter { it.items.isNotEmpty() }
    }

    suspend fun library(): LibraryData = withContext(Dispatchers.IO) {
        coroutineScope {
            val tv = account
            val web = tv == null && webSession
            val remoteLiked = async {
                when {
                    tv != null -> tv.attempt(emptyList()) { likedSongs() }.map { it.toSong() }
                    web -> YouTube.playlist("LM").getOrNull()?.songs?.map { it.toItem() }.orEmpty()
                    else -> emptyList()
                }
            }
            val remotePlaylists = async {
                when {
                    tv != null -> tv.attempt(emptyList()) { playlists() }.map { it.toPlaylist() }
                    web -> YouTube.library("FEmusic_liked_playlists").getOrNull()?.items.orEmpty()
                        .filterIsInstance<PlaylistItem>().filterNot { it.id == "LM" || it.id == "SE" }
                        .map { it.toItem() }
                    else -> emptyList()
                }
            }
            val localLiked = database.likedSongsByCreateDateAsc().first().asReversed().map { it.toItem() }
            val local = database.playlistsByCreateDateAsc().first().asReversed()
            val remote = remotePlaylists.await()
            val remoteIds = remote.map { it.id }.toSet()
            LibraryData(
                signedIn = signedIn,
                liked = (localLiked + remoteLiked.await()).distinctBy { it.id },
                playlists = remote + local.filter { it.playlist.browseId !in remoteIds }.map { it.toItem() },
                recent = history(30),
            )
        }
    }

    suspend fun accountPlaylist(id: String, title: String): CollectionData = withContext(Dispatchers.IO) {
        val tracks = checkNotNull(account) { "Sign in to open this playlist." }
            .playlistTracks(id).map { it.toSong() }.distinctBy { it.id }
        CollectionData(
            title = title,
            eyebrow = if (tracks.size == 1) "1 song" else "${tracks.size} songs",
            thumb = tracks.firstOrNull()?.thumb,
            artistName = null,
            artistId = null,
            year = null,
            tracks = tracks,
        )
    }

    /** Mirrors a like to the Tubio account; the local library is updated by the player. */
    suspend fun likeOnAccount(videoId: String, liked: Boolean) = withContext(Dispatchers.IO) {
        account?.attempt(Unit) { setLiked(videoId, liked) }
    }

    suspend fun addToAccountPlaylist(playlistId: String, videoId: String) = withContext(Dispatchers.IO) {
        checkNotNull(account).addToPlaylist(playlistId, videoId)
    }

    suspend fun stats(): StatsData = withContext(Dispatchers.IO) {
        val events = database.events().first()
        val songs = events.groupBy { it.song.id }.values.sortedByDescending { it.size }.take(15).map { plays ->
            val item = plays.first().song.toItem()
            item.copy(subtitle = "${item.subtitle} · ${plays.size.plays()}")
        }
        val artists = events.flatMap { event -> event.song.artists.map { it to event } }
            .groupBy { it.first.id }.values.sortedByDescending { it.size }.take(15).map { plays ->
                val artist = plays.first().first
                MusicItem(
                    id = artist.id,
                    kind = Kind.ARTIST,
                    title = artist.name,
                    subtitle = plays.size.plays(),
                    thumb = artist.thumbnailUrl ?: plays.first().second.song.song.thumbnailUrl,
                )
            }
        StatsData(events.size, events.sumOf { it.event.playTime } / 1000, artists, songs)
    }

    private fun Int.plays() = if (this == 1) "1 play" else "$this plays"

    suspend fun search(query: String): SearchData = withContext(Dispatchers.IO) {
        coroutineScope {
            fun run(filter: SearchFilter) = async {
                YouTube.search(query, filter).onFailure { Timber.w(it, "search") }.getOrNull()?.items.orEmpty()
            }
            val songs = run(SearchFilter.FILTER_SONG)
            val artists = run(SearchFilter.FILTER_ARTIST)
            val albums = run(SearchFilter.FILTER_ALBUM)
            val videos = run(SearchFilter.FILTER_VIDEO)
            val featured = run(SearchFilter.FILTER_FEATURED_PLAYLIST)
            val community = run(SearchFilter.FILTER_COMMUNITY_PLAYLIST)
            val data = SearchData(
                songs = songs.await().filterIsInstance<SongItem>().map { it.toItem() }.distinctBy { it.id },
                artists = artists.await().filterIsInstance<ArtistItem>().map { it.toItem() }.distinctBy { it.id },
                albums = albums.await().filterIsInstance<AlbumItem>().map { it.toItem() }.distinctBy { it.id },
                videos = videos.await().filterIsInstance<SongItem>()
                    .map { it.toItem().copy(kind = Kind.VIDEO) }.distinctBy { it.id },
                playlists = (featured.await() + community.await()).filterIsInstance<PlaylistItem>()
                    .map { it.toItem() }.distinctBy { it.id },
            )
            if (data.songs.isEmpty() && data.artists.isEmpty() && data.albums.isEmpty() &&
                data.videos.isEmpty() && data.playlists.isEmpty()
            ) {
                // Surface the real failure (offline, blocked) instead of "no results".
                YouTube.search(query, SearchFilter.FILTER_SONG).getOrThrow()
            }
            data
        }
    }

    suspend fun artist(id: String): ArtistData = withContext(Dispatchers.IO) {
        val page = YouTube.artist(id).getOrThrow()
        val songSection = page.sections.firstOrNull { section -> section.items.all { it is SongItem } }
        // The artist page lists only a few songs; "more" has the full top list.
        val topSongs = songSection?.moreEndpoint?.let { endpoint: BrowseEndpoint ->
            YouTube.artistItems(endpoint).getOrNull()?.items?.filterIsInstance<SongItem>()
        }.orEmpty().ifEmpty { songSection?.items?.filterIsInstance<SongItem>().orEmpty() }
        ArtistData(
            id = id,
            channelId = page.artist.channelId,
            name = page.artist.title,
            avatar = page.artist.thumbnail,
            eyebrow = page.monthlyListenerCount ?: page.subscriberCountText,
            description = page.description,
            topSongs = topSongs.map { it.toItem() }.distinctBy { it.id }.take(8),
            shelves = page.sections.filter { it !== songSection }
                .map { section -> Shelf(section.title, section.items.map { it.toItem() }.distinctBy { it.id }) }
                .filter { it.items.isNotEmpty() },
        )
    }

    suspend fun album(id: String): CollectionData = withContext(Dispatchers.IO) {
        val page = YouTube.album(id).getOrThrow()
        val artist = page.album.artists?.firstOrNull()
        CollectionData(
            title = page.album.title,
            eyebrow = "Album",
            thumb = page.album.thumbnail,
            artistName = page.album.artists?.joinToString { it.name },
            artistId = artist?.id,
            year = page.album.year?.toString(),
            tracks = page.songs.map { it.toItem() },
        )
    }

    suspend fun playlist(id: String): CollectionData = withContext(Dispatchers.IO) {
        val page = YouTube.playlist(id).getOrThrow()
        val songs = page.songs.toMutableList()
        var next = page.songsContinuation ?: page.continuation
        var pages = 0
        while (next != null && pages < 4) {
            val more = YouTube.playlistContinuation(next).getOrNull() ?: break
            songs += more.songs
            next = more.continuation
            pages++
        }
        CollectionData(
            title = page.playlist.title,
            eyebrow = page.playlist.songCountText ?: "Playlist",
            thumb = page.playlist.thumbnail,
            artistName = page.playlist.author?.name,
            artistId = page.playlist.author?.id,
            year = null,
            tracks = songs.map { it.toItem() }.distinctBy { it.id },
        )
    }

    suspend fun localPlaylist(id: String, title: String): CollectionData = withContext(Dispatchers.IO) {
        val tracks = database.playlistSongs(id).first().map { it.song.toItem() }
        CollectionData(
            title = title,
            eyebrow = if (tracks.size == 1) "1 song" else "${tracks.size} songs",
            thumb = tracks.firstOrNull()?.thumb,
            artistName = null,
            artistId = null,
            year = null,
            tracks = tracks,
        )
    }

    suspend fun albumTracks(item: MusicItem): List<MusicItem> = when {
        item.account -> accountPlaylist(item.id, item.title).tracks
        item.local -> localPlaylist(item.id, item.title).tracks
        item.kind == Kind.ALBUM -> album(item.id).tracks
        else -> playlist(item.id).tracks
    }

    suspend fun isSubscribed(artistId: String): Boolean = withContext(Dispatchers.IO) {
        database.artist(artistId).first()?.artist?.bookmarkedAt != null
    }

    /** Follows locally and, when signed in, on YouTube. Returns the new state. */
    suspend fun toggleSubscribe(data: ArtistData): Boolean = withContext(Dispatchers.IO) {
        val stored = database.artist(data.id).first()?.artist
        val entity = stored ?: ArtistEntity(
            id = data.id,
            name = data.name,
            thumbnailUrl = data.avatar,
            channelId = data.channelId,
        )
        if (stored == null) database.insert(entity)
        val next = entity.toggleLike()
        database.update(next)
        data.channelId?.let { channel -> account?.attempt(Unit) { setSubscribed(channel, next.bookmarkedAt != null) } }
        next.bookmarkedAt != null
    }

    suspend fun songFor(videoId: String) = withContext(Dispatchers.IO) {
        YouTube.queue(listOf(videoId)).getOrNull()?.firstOrNull()?.toMediaMetadata()
    }

    private companion object {
        const val QUICK_PICKS = 12
    }
}
