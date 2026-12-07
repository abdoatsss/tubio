package com.liskovsoft.smartyoutubetv2.common.utils;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * In-app bridge between Tubio Video UI and the integrated Convx / Tubio Music experience.
 */
public final class TubioMusicLauncher {
    public interface Bridge {
        boolean openMusic(@NonNull Context context, @Nullable String videoId, @Nullable String playlistId);

        void pauseMusic(@NonNull Context context);
    }

    public static final String EXTRA_FROM_TUBIO = "app.tubio.extra.FROM_TUBIO";
    public static final String EXTRA_TUBIO_PACKAGE = "app.tubio.extra.TUBIO_PACKAGE";
    public static final String EXTRA_VIDEO_ID = "app.tubio.extra.VIDEO_ID";
    public static final String EXTRA_PLAYLIST_ID = "app.tubio.extra.PLAYLIST_ID";

    private static volatile Bridge sBridge;

    private TubioMusicLauncher() {
    }

    public static void setBridge(@Nullable Bridge bridge) {
        sBridge = bridge;
    }

    public static boolean isInstalled(@NonNull Context context) {
        return sBridge != null;
    }

    public static boolean launch(@NonNull Context context) {
        return launch(context, null, null);
    }

    public static boolean launch(
            @NonNull Context context,
            @Nullable String videoId,
            @Nullable String playlistId
    ) {
        Bridge bridge = sBridge;
        if (bridge == null) {
            return false;
        }
        return bridge.openMusic(context, videoId, playlistId);
    }

    public static void pauseMusic(@NonNull Context context) {
        Bridge bridge = sBridge;
        if (bridge != null) {
            bridge.pauseMusic(context);
        }
    }

    public static void openMusicOrPrompt(
            @NonNull Context context,
            @Nullable Runnable fallbackToBuiltInMusic
    ) {
        if (!launch(context) && fallbackToBuiltInMusic != null) {
            fallbackToBuiltInMusic.run();
        }
    }
}
