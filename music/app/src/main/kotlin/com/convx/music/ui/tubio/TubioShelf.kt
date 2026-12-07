/**
 * Tubio Music (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.convx.music.ui.tubio

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.convx.music.db.entities.Album
import com.convx.music.db.entities.Artist
import com.convx.music.db.entities.LocalItem
import com.convx.music.db.entities.Playlist
import com.convx.music.db.entities.Song
import com.music.innertube.models.YTItem

/** One tile in a shelf, already wired to its actions. */
@Immutable
data class ShelfEntry(
    val key: String,
    val title: String,
    val subtitle: String?,
    val thumbnailUrl: String?,
    val shape: TubioArtShape = TubioArtShape.Square,
    val kind: String = "song",
    val onClick: () -> Unit,
    val onLongClick: (() -> Unit)? = null,
)

fun YTItem.toShelfEntry(actions: TubioActions) = ShelfEntry(
    key = id,
    title = title,
    subtitle = tubioSubtitle(),
    thumbnailUrl = thumbnail,
    shape = tubioArtShape(),
    kind = tubioPlaceholderKind(),
    onClick = { actions.openYt(this) },
    onLongClick = { actions.ytMenu(this) },
)

fun LocalItem.toShelfEntry(actions: TubioActions) = ShelfEntry(
    key = id,
    title = title,
    subtitle = when (this) {
        is Song -> artists.joinToString { it.name }
        is Album -> artists.joinToString { it.name }
        is Artist -> null
        is Playlist -> "$songCount songs"
    },
    thumbnailUrl = thumbnailUrl,
    shape = if (this is Artist) TubioArtShape.Circle else TubioArtShape.Square,
    kind = when (this) {
        is Song -> "song"
        is Album -> "album"
        is Artist -> "artist"
        is Playlist -> "playlist"
    },
    onClick = { actions.openLocal(this) },
    onLongClick = { actions.localMenu(this) },
)

/**
 * A titled horizontal row of cards. Remembers the last focused card, so moving up and down
 * between rows lands where you left off (Leanback-like), and reports focus for the hero.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun TubioShelf(
    title: String?,
    entries: List<ShelfEntry>,
    modifier: Modifier = Modifier,
    cardWidth: Dp = 196.dp,
    firstItemFocus: FocusRequester? = null,
    onEntryFocused: ((ShelfEntry) -> Unit)? = null,
) {
    if (entries.isEmpty()) return
    Column(modifier.fillMaxWidth().padding(bottom = TubioSpace.rowGap)) {
        if (!title.isNullOrBlank()) TubioSectionTitle(title)
        LazyRow(
            modifier = Modifier.fillMaxWidth().focusRestorer(),
            contentPadding = PaddingValues(start = TubioSpace.screenStart, end = TubioSpace.screenEnd, top = 8.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(TubioSpace.cardGap),
        ) {
            itemsIndexed(entries, key = { index, entry -> "${entry.key}#$index" }) { index, entry ->
                TubioCard(
                    title = entry.title,
                    subtitle = entry.subtitle,
                    thumbnailUrl = entry.thumbnailUrl,
                    onClick = entry.onClick,
                    onLongClick = entry.onLongClick,
                    artShape = entry.shape,
                    placeholder = placeholderFor(entry.kind),
                    width = cardWidth,
                    onFocused = onEntryFocused?.let { { it(entry) } },
                    modifier = if (index == 0 && firstItemFocus != null) Modifier.focusRequester(firstItemFocus) else Modifier,
                )
            }
        }
    }
}
