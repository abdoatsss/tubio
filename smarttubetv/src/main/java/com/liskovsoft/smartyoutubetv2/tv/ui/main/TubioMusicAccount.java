package com.liskovsoft.smartyoutubetv2.tv.ui.main;

import android.content.Context;

import androidx.annotation.NonNull;

import com.convx.music.ui.tv.TubioBridge;
import com.liskovsoft.mediaserviceinterfaces.ContentService;
import com.liskovsoft.mediaserviceinterfaces.ServiceManager;
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.YTSignInPresenter;
import com.liskovsoft.smartyoutubetv2.tv.ui.signin.SignInActivity;
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The current Tubio profile's account for Tubio Music: the same TV QR sign-in as the video side,
 * and the account's liked music and playlists through the TV client.
 */
final class TubioMusicAccount implements TubioBridge.AccountProvider {
    private static final int MAX_PAGES = 4;
    /** Opening a playlist needs the item it was listed with. */
    private final Map<String, MediaItem> mPlaylists = new ConcurrentHashMap<>();

    private static ServiceManager service() {
        return YouTubeServiceManager.instance();
    }

    @Override
    public boolean isSignedIn() {
        return service().getSignInService().isSigned();
    }

    @Override
    public void openSignIn(@NonNull Context context) {
        SignInActivity.openedFromMusic();
        YTSignInPresenter.instance(context).start();
    }

    @NonNull
    @Override
    public List<TubioBridge.AccountItem> likedSongs() {
        // The first row of the music section is the account's liked music.
        List<MediaGroup> rows = service().getContentService().getMusicObserve().blockingFirst();
        return rows == null || rows.isEmpty() ? new ArrayList<>() : songs(rows.get(0));
    }

    @NonNull
    @Override
    public List<TubioBridge.AccountItem> playlists() {
        List<TubioBridge.AccountItem> result = new ArrayList<>();
        MediaGroup group = service().getContentService().getPlaylistsObserve().blockingFirst();

        if (group == null || group.getMediaItems() == null) {
            return result;
        }

        for (MediaItem item : group.getMediaItems()) {
            String id = item.getPlaylistId() != null ? item.getPlaylistId() : item.getReloadPageKey();

            if (id != null) {
                mPlaylists.put(id, item);
                result.add(toAccountItem(id, item));
            }
        }

        return result;
    }

    @NonNull
    @Override
    public List<TubioBridge.AccountItem> playlistTracks(@NonNull String playlistId) {
        if (!mPlaylists.containsKey(playlistId)) {
            playlists();
        }

        MediaItem playlist = mPlaylists.get(playlistId);

        return playlist == null ? new ArrayList<>() : songs(service().getContentService().getGroup(playlist));
    }

    @Override
    public void setLiked(@NonNull String videoId, boolean liked) {
        MediaItem item = Video.from(videoId).toMediaItem();

        if (liked) {
            service().getMediaItemService().setLike(item);
        } else {
            service().getMediaItemService().removeLike(item);
        }
    }

    @Override
    public void addToPlaylist(@NonNull String playlistId, @NonNull String videoId) {
        service().getMediaItemService().addToPlaylistObserve(playlistId, videoId).blockingSubscribe();
    }

    @Override
    public void setSubscribed(@NonNull String channelId, boolean subscribed) {
        if (subscribed) {
            service().getMediaItemService().subscribe(channelId);
        } else {
            service().getMediaItemService().unsubscribe(channelId);
        }
    }

    private static List<TubioBridge.AccountItem> songs(MediaGroup group) {
        List<TubioBridge.AccountItem> result = new ArrayList<>();
        ContentService content = service().getContentService();

        for (int page = 0; group != null && group.getMediaItems() != null && page < MAX_PAGES; page++) {
            for (MediaItem item : group.getMediaItems()) {
                if (item.getVideoId() != null) {
                    result.add(toAccountItem(item.getVideoId(), item));
                }
            }

            group = page + 1 < MAX_PAGES ? content.continueGroup(group) : null;
        }

        return result;
    }

    private static TubioBridge.AccountItem toAccountItem(String id, MediaItem item) {
        CharSequence second = item.getSecondTitle();

        return new TubioBridge.AccountItem(
                id,
                item.getTitle() != null ? item.getTitle() : "",
                second != null ? second.toString() : "",
                item.getCardImageUrl(),
                (int) (item.getDurationMs() / 1000));
    }
}
