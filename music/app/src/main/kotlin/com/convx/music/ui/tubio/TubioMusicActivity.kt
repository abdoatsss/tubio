/**
 * Tubio Music (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.convx.music.ui.tubio

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.core.view.doOnPreDraw
import androidx.lifecycle.lifecycleScope
import com.convx.music.MainActivity
import com.convx.music.R
import com.convx.music.TubioMusicRuntime
import com.convx.music.db.MusicDatabase
import com.convx.music.playback.MusicService
import com.convx.music.playback.PlaybackServiceConnector
import com.convx.music.playback.PlayerConnection
import com.convx.music.ui.tv.TubioBridge
import com.convx.music.ui.tv.handleTvMediaKeyEvent
import org.koin.android.ext.android.inject

/**
 * Tubio Music: the Tubio-styled TV frontend over the Convx engine (player service, InnerTube,
 * library database, lyrics). Convx's own phone UI ([MainActivity]) stays reachable from
 * More for the long tail of settings and extras.
 */
class TubioMusicActivity : ComponentActivity() {
    private val database: MusicDatabase by inject()
    private val playbackServiceConnector: PlaybackServiceConnector by inject()

    internal var playerConnection by mutableStateOf<PlayerConnection?>(null)
        private set

    /** Latest intent the Compose root has not consumed yet (bridge extras, deep links). */
    internal var pendingIntent by mutableStateOf<Intent?>(null)

    private var activityStarted = false
    private var pendingBind: Runnable? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        TubioBridge.pauseVideoPlayback(this)
        window.decorView.layoutDirection = View.LAYOUT_DIRECTION_LTR
        WindowCompat.setDecorFitsSystemWindows(window, false)
        pendingIntent = intent

        val palette = TubioBridge.embeddedCallbacks?.paletteColors(this)
        setContent {
            TubioMusicTheme(palette) {
                TubioMusicRoot(activity = this, database = database)
            }
        }
        window.decorView.doOnPreDraw {
            window.decorView.post {
                android.os.Looper.myQueue().addIdleHandler {
                    TubioMusicRuntime.initializeAfterFirstDraw(application)
                    false
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        activityStarted = true
        if (MusicService.isRunning) {
            bindPlayback()
        } else {
            val bind = Runnable {
                pendingBind = null
                if (activityStarted) bindPlayback()
            }
            pendingBind = bind
            window.decorView.postDelayed(bind, 32L)
        }
    }

    override fun onStop() {
        activityStarted = false
        pendingBind?.let(window.decorView::removeCallbacks)
        pendingBind = null
        playbackServiceConnector.unbind(this)
        super.onStop()
    }

    private fun bindPlayback() {
        playbackServiceConnector.bind(this, lifecycleScope) { connection ->
            playerConnection = connection
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        TubioBridge.pauseVideoPlayback(this)
        pendingIntent = intent
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val connection = playerConnection
        if (connection != null && handleTvMediaKeyEvent(
                nativeEvent = event,
                onPlayPause = { connection.togglePlayPause() },
                onPlay = { connection.play() },
                onPause = { connection.pause() },
                onNext = { connection.seekToNext() },
                onPrevious = { connection.seekToPrevious() },
                onStop = { connection.player.stop() },
            )
        ) {
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun finish() {
        super.finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(R.anim.convx_page_pop_enter, R.anim.convx_page_pop_exit)
    }

    /** Opens one of Convx's classic screens (settings, equalizer, stats...) on top of Tubio Music. */
    internal fun openClassic(route: String) {
        startActivity(classicIntent(this, route))
    }

    companion object {
        const val EXTRA_CLASSIC_ROUTE = "app.tubio.music.extra.CLASSIC_ROUTE"

        fun classicIntent(context: Context, route: String): Intent =
            Intent(context, MainActivity::class.java)
                .putExtra(TubioBridge.EXTRA_FROM_TUBIO, true)
                .putExtra(EXTRA_CLASSIC_ROUTE, route)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
}
