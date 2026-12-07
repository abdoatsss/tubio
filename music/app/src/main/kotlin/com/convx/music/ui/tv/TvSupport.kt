/**
 * Tubio Music / Convx Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.convx.music.ui.tv

import android.app.Activity
import android.app.UiModeManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.animation.core.animateFloatAsState
import com.convx.music.designsystem.MotionTokens
import androidx.compose.foundation.focusable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.convx.music.BuildConfig
import com.convx.music.ui.theme.LocalAccentColor

/** Whether the app is currently running in an Android TV / Leanback environment. */
val LocalIsTv = staticCompositionLocalOf { false }

/** Detects Android TV / Google TV / Leanback form factors. */
fun isTvDevice(context: Context): Boolean {
    val uiModeManager = context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
    if (uiModeManager?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION) {
        return true
    }
    return context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
}

/**
 * Integration bridge between Tubio (YouTube TV) and Tubio Music (embedded or companion).
 */
object TubioBridge {
    interface EmbeddedCallbacks {
        fun openVideo(context: Context, videoId: String)
        fun pauseVideo(context: Context)

        /**
         * The active Tubio colour scheme as ARGB ints, in this order: background, glass fill,
         * light glass fill, panel fill, capsule fill, accent. Null keeps Tubio Music on Graphite.
         */
        fun paletteColors(context: Context): IntArray?
    }

    const val EXTRA_FROM_TUBIO = "app.tubio.extra.FROM_TUBIO"
    const val EXTRA_TUBIO_PACKAGE = "app.tubio.extra.TUBIO_PACKAGE"
    const val EXTRA_VIDEO_ID = "app.tubio.extra.VIDEO_ID"
    const val EXTRA_PLAYLIST_ID = "app.tubio.extra.PLAYLIST_ID"

    private const val PKG_RELEASE = "app.tubio"
    private const val PKG_DEBUG = "app.tubio.debug"

    @JvmStatic
    @Volatile
    var embeddedCallbacks: EmbeddedCallbacks? = null

    @JvmStatic
    val isEmbedded: Boolean
        get() = embeddedCallbacks != null

    fun findTubioPackage(context: Context, preferredPackage: String? = null): String? {
        if (isEmbedded) return context.packageName

        val pm = context.packageManager
        val candidates = buildList {
            if (!preferredPackage.isNullOrBlank() &&
                (preferredPackage == PKG_RELEASE || preferredPackage == PKG_DEBUG)
            ) {
                add(preferredPackage)
            }
            if (BuildConfig.DEBUG) {
                add(PKG_DEBUG)
                add(PKG_RELEASE)
            } else {
                add(PKG_RELEASE)
                add(PKG_DEBUG)
            }
        }.distinct()

        return candidates.firstOrNull { pkg ->
            pm.getLaunchIntentForPackage(pkg) != null
        }
    }

    fun pauseVideoPlayback(context: Context) {
        val callbacks = embeddedCallbacks ?: return
        if (Looper.myLooper() == Looper.getMainLooper()) {
            callbacks.pauseVideo(context)
        } else {
            Handler(Looper.getMainLooper()).post { callbacks.pauseVideo(context) }
        }
    }

    fun openTubio(context: Context, preferredPackage: String? = null): Boolean {
        if (isEmbedded) {
            if (context is Activity) {
                context.finish()
                return true
            }
        }
        val pkg = findTubioPackage(context, preferredPackage) ?: return false
        val launchIntent = context.packageManager.getLaunchIntentForPackage(pkg) ?: return false
        launchIntent.addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
        )
        return runCatching {
            context.startActivity(launchIntent)
            true
        }.getOrDefault(false)
    }

    fun openVideoInTubio(
        context: Context,
        videoId: String,
        preferredPackage: String? = null,
    ): Boolean {
        val callbacks = embeddedCallbacks
        if (callbacks != null) {
            com.convx.music.TubioMusicRuntime.pausePlayback()
            val launchVideo = Runnable {
                callbacks.openVideo(context, videoId)
                if (context is Activity) {
                    context.finish()
                }
            }
            if (Looper.myLooper() == Looper.getMainLooper()) {
                launchVideo.run()
            } else {
                Handler(Looper.getMainLooper()).post(launchVideo)
            }
            return true
        }

        val pkg = findTubioPackage(context, preferredPackage) ?: return false
        val intent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://www.youtube.com/watch?v=$videoId"),
        ).apply {
            setPackage(pkg)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}

/** Prevents focus from reaching hidden/offscreen overlays or collapsed sheets on TV. */
fun Modifier.tvBlockFocusWhen(blocked: Boolean): Modifier =
    if (!blocked) this else this.focusProperties { canFocus = false }

/**
 * Adds crisp Convx-styled Android TV D-pad focus visuals and remote key handling.
 * Completely a no-op on phones/tablets (`!LocalIsTv.current`).
 */
fun Modifier.tvFocusVisual(
    enabled: Boolean = true,
    shape: Shape = RoundedCornerShape(14.dp),
    focusScale: Float = 1.03f,
    ringWidth: Dp = 2.5.dp,
    ringColor: Color = Color.Unspecified,
    focusFillColor: Color = Color.Unspecified,
    addFocusTarget: Boolean = false,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
): Modifier = composed {
    if (!LocalIsTv.current) return@composed this

    val accent = LocalAccentColor.current
    var isFocused by remember { mutableStateOf(false) }
    var centerLongPressed by remember { mutableStateOf(false) }

    val scale by animateFloatAsState(
        targetValue = if (enabled && isFocused) focusScale else 1f,
        animationSpec = MotionTokens.tvFocusScale(),
        label = "tvFocusScale",
    )
    val focusAlpha by animateFloatAsState(
        targetValue = if (enabled && isFocused) 1f else 0f,
        animationSpec = MotionTokens.tvFocusAlpha(),
        label = "tvFocusAlpha",
    )

    val resolvedRing = if (ringColor.isSpecified) ringColor else Color.White
    val glowRing = accent.copy(alpha = 0.45f)

    this
        .graphicsLayer {
            if (scale != 1f) {
                scaleX = scale
                scaleY = scale
            }
        }
        .onFocusChanged { isFocused = it.isFocused || it.hasFocus }
        .onPreviewKeyEvent { event ->
            if (!enabled) return@onPreviewKeyEvent false
            val native = event.nativeKeyEvent
            val isConfirmKey = event.key == Key.DirectionCenter ||
                event.key == Key.Enter ||
                event.key == Key.NumPadEnter

            if (onLongClick != null && event.key == Key.Menu && event.type == KeyEventType.KeyUp) {
                onLongClick()
                return@onPreviewKeyEvent true
            }

            if (isConfirmKey) {
                if (event.type == KeyEventType.KeyDown) {
                    if (onLongClick != null && native.isLongPress) {
                        centerLongPressed = true
                        onLongClick()
                        return@onPreviewKeyEvent true
                    }
                    if (native.repeatCount == 0) {
                        centerLongPressed = false
                    }
                    if (addFocusTarget && onClick != null) {
                        return@onPreviewKeyEvent true
                    }
                } else if (event.type == KeyEventType.KeyUp) {
                    if (centerLongPressed) {
                        centerLongPressed = false
                        return@onPreviewKeyEvent true
                    }
                    if (addFocusTarget && onClick != null) {
                        onClick()
                        return@onPreviewKeyEvent true
                    }
                }
            }
            false
        }
        .then(if (addFocusTarget) Modifier.focusable(enabled = enabled) else Modifier)
        .drawWithCache {
            val outline = shape.createOutline(size, layoutDirection, this)
            val innerStroke = Stroke(width = ringWidth.toPx())
            val outerStroke = Stroke(width = (ringWidth + 2.5.dp).toPx())
            onDrawWithContent {
                if (focusAlpha > 0.01f && focusFillColor.isSpecified) {
                    drawOutline(
                        outline = outline,
                        color = focusFillColor,
                        alpha = focusAlpha,
                    )
                }
                drawContent()
                if (focusAlpha > 0.01f) {
                    drawOutline(
                        outline = outline,
                        color = glowRing,
                        alpha = focusAlpha * 0.65f,
                        style = outerStroke,
                    )
                    drawOutline(
                        outline = outline,
                        color = resolvedRing,
                        alpha = focusAlpha * 0.95f,
                        style = innerStroke,
                    )
                }
            }
        }
}

/** Enables D-pad Left/Right scrubbing on a focused playback seek bar on Android TV. */
fun Modifier.tvSeekKeys(
    enabled: Boolean,
    stepMs: Long = 10_000L,
    positionProvider: () -> Long,
    durationProvider: () -> Long,
    onSeekTo: (Long) -> Unit,
): Modifier = composed {
    if (!LocalIsTv.current || !enabled) return@composed this
    onPreviewKeyEvent { event ->
        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
        val duration = durationProvider()
        if (duration <= 0L) return@onPreviewKeyEvent false
        when (event.key) {
            Key.DirectionLeft, Key.MediaRewind -> {
                onSeekTo((positionProvider() - stepMs).coerceAtLeast(0L))
                true
            }
            Key.DirectionRight, Key.MediaFastForward -> {
                onSeekTo((positionProvider() + stepMs).coerceAtMost(duration))
                true
            }
            else -> false
        }
    }
}

/** Handles global Android TV remote media keys (Play/Pause, Next, Previous, Stop). */
fun handleTvMediaKeyEvent(
    nativeEvent: AndroidKeyEvent,
    onPlayPause: () -> Unit,
    onPlay: () -> Unit,
    onPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onStop: () -> Unit,
): Boolean {
    if (nativeEvent.action != AndroidKeyEvent.ACTION_DOWN || nativeEvent.repeatCount > 0) {
        return false
    }
    return when (nativeEvent.keyCode) {
        AndroidKeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
            onPlayPause()
            true
        }
        AndroidKeyEvent.KEYCODE_MEDIA_PLAY -> {
            onPlay()
            true
        }
        AndroidKeyEvent.KEYCODE_MEDIA_PAUSE -> {
            onPause()
            true
        }
        AndroidKeyEvent.KEYCODE_MEDIA_NEXT -> {
            onNext()
            true
        }
        AndroidKeyEvent.KEYCODE_MEDIA_PREVIOUS -> {
            onPrevious()
            true
        }
        AndroidKeyEvent.KEYCODE_MEDIA_STOP -> {
            onStop()
            true
        }
        else -> false
    }
}
