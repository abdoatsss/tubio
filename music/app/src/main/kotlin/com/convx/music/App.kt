/**
 * Convx Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.convx.music

import android.app.Application
import android.content.Context
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader

class App : Application(), SingletonImageLoader.Factory {

    override fun onCreate() {
        super.onCreate()
        TubioMusicRuntime.init(this, configureStrictMode = true)
    }

    internal fun initializeAfterFirstDraw() {
        TubioMusicRuntime.initializeAfterFirstDraw(this)
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        TubioMusicRuntime.newImageLoader(this, context)

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        TubioMusicRuntime.onTrimMemory(this, level)
    }

    companion object {
        suspend fun forgetAccount(context: Context) {
            TubioMusicRuntime.forgetAccount(context)
        }
    }
}
