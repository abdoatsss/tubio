/**
 * Tubio Music (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.convx.music.ui.tubio

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.core.view.doOnPreDraw
import androidx.lifecycle.lifecycleScope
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
 * Tubio Music: the native TV version of Tubio Desktop's music frontend, running on the Convx
 * engine (player service, InnerTube, library database, lyrics).
 */
class TubioMusicActivity : ComponentActivity() {
    private val database: MusicDatabase by inject()
    private val playbackServiceConnector: PlaybackServiceConnector by inject()
    private val model: TubioViewModel by viewModels()

    internal var playerConnection by mutableStateOf<PlayerConnection?>(null)
        private set

    /** Latest intent the Compose root has not consumed yet (bridge extras, deep links). */
    internal var pendingIntent by mutableStateOf<Intent?>(null)

    private var actions: TubioActions? = null
    private var activityStarted = false
    private var pendingBind: Runnable? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        TubioBridge.pauseVideoPlayback(this)
        window.decorView.layoutDirection = View.LAYOUT_DIRECTION_LTR
        WindowCompat.setDecorFitsSystemWindows(window, false)
        pendingIntent = intent

        val colors = TubioColors.fromPalette(TubioBridge.embeddedCallbacks?.paletteColors(this))
        setContent {
            TubioDesignScale(colors) {
                val actions = remember {
                    TubioActions(this, lifecycleScope, model, TubioRepository(database), database) { playerConnection }
                        .also { actions = it }
                }
                TubioRoot(this, model, actions)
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

    override fun onResume() {
        super.onResume()
        visible = true
        actions?.refreshAccount()
    }

    override fun onPause() {
        visible = false
        super.onPause()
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

    companion object {
        /** True while Tubio Music is the foreground screen; phone casts are routed to it then. */
        @Volatile
        @JvmStatic
        var visible = false
            private set
    }
}
