package com.convx.music

import androidx.core.content.FileProvider

/** Isolated FileProvider subclass so Tubio's updater FileProvider does not collide on merge. */
class MusicFileProvider : FileProvider()
