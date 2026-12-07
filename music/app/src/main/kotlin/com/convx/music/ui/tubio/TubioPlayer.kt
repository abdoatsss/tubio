/**
 * Tubio Music (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.convx.music.ui.tubio

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import com.convx.music.playback.PlaybackRepeatMode
import com.convx.music.playback.PlayerConnection
import kotlinx.coroutines.delay

private val SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)
private val SLEEP_MINUTES = listOf(15, 30, 45, 60)

private fun speedLabel(speed: Float) = if (speed % 1f == 0f) "${speed.toInt()}x" else "${speed}x"

/** The song player: artwork and transport on the left, Up Next and lyrics on the right. */
@Composable
fun PlayerScreen(model: TubioViewModel, connection: PlayerConnection?, onBack: () -> Unit) {
    val colors = LocalTubioColors.current
    val actions = LocalTubioActions.current
    val song = connection?.mediaMetadata?.collectAsState()?.value
    val play = remember { FocusRequester() }

    Box(Modifier.fillMaxSize().background(Color(0xFF070709))) {
        TubioBackdrop(
            song?.thumbnailUrl,
            alpha = 0.43f,
            saturation = 1.8f,
            scrim = listOf(Color(0x470A0A0E), Color(0x7508080C), Color(0xD6050508)),
            modifier = Modifier.fillMaxSize(),
        )

        Row(
            Modifier.align(Alignment.TopStart).padding(start = 32.dp, top = 25.dp),
            horizontalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            TubioPill("Back", icon = TubioIcon.Back, height = 36.dp, padding = 16.dp, textSize = 14f, key = "pl/back", onClick = onBack)
            TubioPill("Search", icon = TubioIcon.Search, height = 36.dp, padding = 16.dp, textSize = 14f, key = "pl/search") {
                model.showHub()
                model.editSearch = true
            }
        }

        Row(
            Modifier.align(Alignment.TopCenter).padding(top = 25.dp).glass(CircleShape).padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            ModePill("Song", selected = true, key = "pl/song") {}
            ModePill("Video", selected = false, key = "pl/video") { song?.let { actions.watchVideo(it.id) } }
        }

        if (connection == null || song == null) {
            Row(
                Modifier.align(Alignment.Center),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TubioSpinner()
                TText("Loading…", tubioText(14f), color = colors.textSecondary)
            }
            return@Box
        }

        val stored by connection.currentSong.collectAsState(initial = null)
        val liked = stored?.takeIf { it.id == song.id }?.song?.liked == true

        Row(
            Modifier.align(Alignment.TopEnd).padding(end = 32.dp, top = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TubioCircle(
                TubioIcon.Heart,
                tint = if (liked) colors.liked else colors.textPrimary,
                filled = liked,
                key = "pl/like",
            ) { actions.toggleLike(song.id, liked) }
            TubioCircle(TubioIcon.Radio, key = "pl/radio") { actions.startRadio(song) }
            TubioCircle(TubioIcon.Save, key = "pl/save") { actions.saveToPlaylist(song) }
        }

        // Body: a 1120dp block, 44dp inside, with a 420dp column and a 44dp gap.
        Box(Modifier.padding(start = 124.dp, top = 98.dp, bottom = 40.dp).width(420.dp).fillMaxHeight()) {
            PlayerControls(connection, play, Modifier.align(Alignment.Center))
        }
        Box(Modifier.padding(start = 588.dp, top = 98.dp, bottom = 40.dp).width(568.dp).fillMaxHeight()) {
            PlayerPanel(connection, play, Modifier.align(Alignment.Center).fillMaxWidth().height(490.dp))
        }
    }
}

@Composable
private fun ModePill(label: String, selected: Boolean, key: String, onClick: () -> Unit) {
    val colors = LocalTubioColors.current
    Box(
        Modifier
            .tubioFocusable(radius = 15.dp, key = key, ringOffset = 1.dp, onClick = onClick)
            .height(30.dp)
            .clip(CircleShape)
            .background(if (selected) colors.pillWhite else Color.Transparent)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        TText(label, tubioText(13f, FontWeight.Medium), color = if (selected) colors.onWhite else colors.textSecondary)
    }
}

@Composable
private fun PlayerControls(connection: PlayerConnection, play: FocusRequester, modifier: Modifier) {
    val colors = LocalTubioColors.current
    val actions = LocalTubioActions.current
    val song = connection.mediaMetadata.collectAsState().value ?: return
    val playing by connection.isPlaying.collectAsState()
    val playbackState by connection.playbackState.collectAsState()
    val shuffle by connection.shuffleModeEnabled.collectAsState()
    val repeat by connection.repeatMode.collectAsState()
    val muted by connection.isMuted.collectAsState()
    val sleep by connection.sleepTimer.state.collectAsState()
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var sleepLeft by remember { mutableLongStateOf(0L) }
    var speed by remember { mutableStateOf(runCatching { connection.player.playbackParameters.speed }.getOrDefault(1f)) }

    LaunchedEffect(connection, song.id) {
        while (true) {
            runCatching {
                position = connection.player.currentPosition.coerceAtLeast(0L)
                duration = connection.player.duration.takeIf { it > 0 } ?: (song.duration * 1000L)
            }
            sleepLeft = (connection.sleepTimer.remainingMillis() ?: 0L) / 1000
            delay(500)
        }
    }

    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        val lift by animateFloatAsState(if (playing) 1f else 0.92f, tween(250), label = "cover")
        Box(
            Modifier.size(302.dp).graphicsLayer {
                scaleX = lift
                scaleY = lift
            },
            contentAlignment = Alignment.Center,
        ) {
            TubioArt(song.thumbnailUrl, 302.dp, radius = 18.dp)
            if (playbackState == Player.STATE_BUFFERING) TubioSpinner(28.dp)
        }
        Spacer(Modifier.height(22.dp))
        TText(song.title, tubioText(22f, FontWeight.SemiBold), Modifier.fillMaxWidth(), align = TextAlign.Center)
        Spacer(Modifier.height(3.dp))
        val artistId = song.artists.firstOrNull { it.id != null }?.id
        Box(
            Modifier.then(
                if (artistId == null) {
                    Modifier
                } else {
                    Modifier.tubioFocusable(radius = 10.dp, key = "pl/artist", scale = 1.02f, ringOffset = 1.dp) {
                        actions.open(MusicItem(artistId, Kind.ARTIST, song.artistLine(), "", null))
                    }
                },
            ).padding(horizontal = 6.dp),
        ) {
            TText(song.artistLine(), tubioText(14f), color = colors.textSecondary)
        }
        Spacer(Modifier.height(14.dp))
        SeekBar(position, duration) { target ->
            position = target
            connection.seekTo(target)
        }
        Row(Modifier.fillMaxWidth().padding(top = 3.dp)) {
            TText(formatClock(position / 1000), tubioText(12f), Modifier.weight(1f), color = colors.textSecondary)
            TText("-" + formatClock((duration - position) / 1000), tubioText(12f), color = colors.textSecondary)
        }
        Spacer(Modifier.height(14.dp))
        Row(
            Modifier.fillMaxWidth().focusSection(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TransportButton(TubioIcon.Shuffle, "pl/shuffle", lit = shuffle) { connection.setShuffleEnabled(!shuffle) }
            TransportButton(TubioIcon.SkipBack, "pl/prev", filled = true, size = 21) { connection.seekToPrevious() }
            Box(
                Modifier
                    .tubioFocusable(radius = 28.dp, key = "pl/play", isDefault = true, requester = play) {
                        connection.togglePlayPause()
                    }
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(colors.pillWhite),
                contentAlignment = Alignment.Center,
            ) {
                TubioGlyph(if (playing) TubioIcon.Pause else TubioIcon.Play, 22.dp, colors.onWhite, filled = true, stroke = 0f)
            }
            TransportButton(TubioIcon.SkipForward, "pl/next", filled = true, size = 21) { connection.seekToNext() }
            TransportButton(
                if (repeat == Player.REPEAT_MODE_ONE) TubioIcon.RepeatOne else TubioIcon.Repeat,
                "pl/repeat",
                lit = repeat != Player.REPEAT_MODE_OFF,
            ) {
                connection.setRepeatMode(
                    when (repeat) {
                        Player.REPEAT_MODE_OFF -> PlaybackRepeatMode.ALL
                        Player.REPEAT_MODE_ALL -> PlaybackRepeatMode.ONE
                        else -> PlaybackRepeatMode.OFF
                    },
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.focusSection(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            UtilityButton(if (muted) TubioIcon.Muted else TubioIcon.Volume, null, "pl/mute", lit = muted) {
                connection.toggleMute()
            }
            UtilityButton(TubioIcon.Speed, speedLabel(speed), "pl/speed", lit = speed != 1f) {
                actions.show(
                    Overlay.Menu(
                        "Playback speed",
                        SPEEDS.map { rate ->
                            MenuAction(speedLabel(rate), TubioIcon.Speed, checked = rate == speed) {
                                connection.player.setPlaybackSpeed(rate)
                                speed = rate
                            }
                        },
                    ),
                )
            }
            val sleepText = when {
                sleep.pauseWhenTrackEnds -> "Track end"
                sleep.isActive -> formatClock(sleepLeft)
                else -> "Sleep"
            }
            UtilityButton(TubioIcon.Sleep, sleepText, "pl/sleep", lit = sleep.isActive) {
                val options = buildList {
                    add(MenuAction("Off", TubioIcon.Sleep, checked = !sleep.isActive) { connection.sleepTimer.clear() })
                    SLEEP_MINUTES.forEach { minutes ->
                        add(MenuAction("$minutes min", TubioIcon.Sleep) { connection.sleepTimer.start(minutes) })
                    }
                    add(MenuAction("End of track", TubioIcon.Sleep, checked = sleep.pauseWhenTrackEnds) {
                        connection.sleepTimer.start(-1)
                    })
                }
                actions.show(Overlay.Menu("Sleep timer", options))
            }
        }
    }
}

/** Progress line; with focus, Left and Right jump 10 seconds. */
@Composable
private fun SeekBar(position: Long, duration: Long, onSeek: (Long) -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val fraction = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
    Box(
        Modifier
            .fillMaxWidth()
            .height(12.dp)
            .onFocusChanged { focused = it.isFocused }
            .onPreviewKeyEvent { event ->
                val step = when (event.key) {
                    Key.DirectionLeft -> -10_000L
                    Key.DirectionRight -> 10_000L
                    else -> return@onPreviewKeyEvent false
                }
                if (event.type == KeyEventType.KeyDown && duration > 0) {
                    onSeek((position + step).coerceIn(0L, duration))
                }
                true
            }
            .focusable(),
        contentAlignment = Alignment.CenterStart,
    ) {
        val thickness = if (focused) 8.dp else 4.dp
        Box(Modifier.fillMaxWidth().height(thickness).clip(CircleShape).background(Color(0x47FFFFFF))) {
            Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(Color.White))
        }
        if (focused) {
            Box(
                Modifier.offset(x = 420.dp * fraction - 8.dp).size(16.dp).clip(CircleShape).background(Color.White),
            )
        }
    }
}

@Composable
private fun TransportButton(
    icon: TubioIcon,
    key: String,
    filled: Boolean = false,
    lit: Boolean = false,
    size: Int = 18,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .tubioFocusable(radius = 20.dp, key = key, ringOffset = 1.dp, onClick = onClick)
            .size(40.dp)
            .clip(CircleShape)
            .background(if (lit) Color(0x2EFFFFFF) else Color.Transparent),
        contentAlignment = Alignment.Center,
    ) {
        TubioGlyph(icon, size.dp, LocalTubioColors.current.textPrimary, filled = filled, stroke = if (filled) 0f else 2f)
    }
}

@Composable
private fun UtilityButton(icon: TubioIcon, label: String?, key: String, lit: Boolean, onClick: () -> Unit) {
    val colors = LocalTubioColors.current
    val tint = if (lit) Color.White else colors.textSecondary
    Row(
        Modifier
            .tubioFocusable(radius = 15.dp, key = key, ringOffset = 1.dp, onClick = onClick)
            .height(30.dp)
            .clip(CircleShape)
            .background(if (lit) Color(0x29FFFFFF) else Color.Transparent)
            .padding(horizontal = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        TubioGlyph(icon, 15.dp, tint)
        if (label != null) TText(label, tubioText(12f, FontWeight.Medium), color = tint)
    }
}
