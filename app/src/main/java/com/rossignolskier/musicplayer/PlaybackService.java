package com.rossignolskier.musicplayer;

import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.net.Uri;
import android.os.Process;
import android.util.Log;

import androidx.annotation.Nullable;
import androidx.annotation.OptIn;
import androidx.media3.common.AudioAttributes;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;
import androidx.media3.common.Player;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.DefaultRenderersFactory;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.ShuffleOrder;
import androidx.media3.session.CommandButton;
import androidx.media3.session.LibraryResult;
import androidx.media3.session.MediaLibraryService;
import androidx.media3.session.MediaSession;
import androidx.media3.session.SessionError;

import com.google.common.collect.ImmutableList;
import com.google.common.util.concurrent.Futures;
import com.google.common.util.concurrent.ListenableFuture;
import com.google.common.util.concurrent.ListeningExecutorService;
import com.google.common.util.concurrent.MoreExecutors;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.concurrent.Executors;

@OptIn(markerClass = UnstableApi.class)
public final class PlaybackService extends MediaLibraryService {
    private static final String TAG = "MusicPlayer";
    private static final String ROOT_ID = "music-root";
    private static final String TRACKS_ID = "music-tracks";

    private ExoPlayer player;
    private final Random random = new Random();
    private MediaLibrarySession session;
    private final ListeningExecutorService scanner =
            MoreExecutors.listeningDecorator(Executors.newSingleThreadExecutor());
    private final SharedPreferences.OnSharedPreferenceChangeListener folderListener =
            (preferences, key) -> {
                if (MusicFolder.REVISION.equals(key) && session != null) {
                    session.notifyChildrenChanged(ROOT_ID, Integer.MAX_VALUE, null);
                    session.notifyChildrenChanged(TRACKS_ID, Integer.MAX_VALUE, null);
                }
                if (MusicFolder.SHUFFLE.equals(key) && player != null) {
                    player.setShuffleModeEnabled(preferences.getBoolean(key, false));
                }
            };

    private final MediaLibrarySession.Callback callback = new MediaLibrarySession.Callback() {
        @Override
        public ListenableFuture<LibraryResult<MediaItem>> onGetLibraryRoot(
                MediaLibrarySession session, MediaSession.ControllerInfo browser,
                @Nullable LibraryParams params) {
            return Futures.immediateFuture(LibraryResult.ofItem(
                    folderItem(ROOT_ID, getString(R.string.app_name)), params));
        }

        @Override
        public ListenableFuture<LibraryResult<MediaItem>> onGetItem(
                MediaLibrarySession session, MediaSession.ControllerInfo browser, String mediaId) {
            if (ROOT_ID.equals(mediaId)) {
                return Futures.immediateFuture(LibraryResult.ofItem(
                        folderItem(ROOT_ID, getString(R.string.app_name)), null));
            }
            if (TRACKS_ID.equals(mediaId)) {
                return Futures.immediateFuture(LibraryResult.ofItem(
                        tracksFolderItem(), null));
            }
            return scanner.submit(() -> {
                try {
                    for (MusicFolder.Track track : readTracks()) {
                        if (track.uri.toString().equals(mediaId)) {
                            return LibraryResult.ofItem(trackItem(track, false), null);
                        }
                    }
                    return libraryError(SessionError.ERROR_BAD_VALUE, getString(R.string.track_not_found));
                } catch (RuntimeException e) {
                    return folderError(e);
                }
            });
        }

        @Override
        public ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> onGetChildren(
                MediaLibrarySession session, MediaSession.ControllerInfo browser, String parentId,
                int page, int pageSize, @Nullable LibraryParams params) {
            if (ROOT_ID.equals(parentId)) {
                List<MediaItem> folders = Collections.singletonList(tracksFolderItem());
                return Futures.immediateFuture(
                        LibraryResult.ofItemList(TrackList.page(folders, page, pageSize), params));
            }
            if (!TRACKS_ID.equals(parentId)) {
                return Futures.immediateFuture(
                        libraryError(SessionError.ERROR_BAD_VALUE, getString(R.string.folder_not_found)));
            }
            return scanner.submit(() -> {
                try {
                    List<MediaItem> items = new ArrayList<>();
                    for (MusicFolder.Track track : TrackList.page(readTracks(), page, pageSize)) {
                        items.add(trackItem(track, false));
                    }
                    return LibraryResult.ofItemList(items, params);
                } catch (RuntimeException e) {
                    return folderError(e);
                }
            });
        }

        @Override
        public ListenableFuture<MediaSession.MediaItemsWithStartPosition> onSetMediaItems(
                MediaSession mediaSession, MediaSession.ControllerInfo controller,
                List<MediaItem> mediaItems, int startIndex, long startPositionMs) {
            if (controller.getUid() == Process.myUid()) {
                return Futures.immediateFuture(new MediaSession.MediaItemsWithStartPosition(
                        mediaItems, startIndex, startPositionMs));
            }
            return scanner.submit(() -> {
                try {
                    List<String> requestedIds = new ArrayList<>();
                    for (MediaItem item : mediaItems) {
                        requestedIds.add(item.mediaId);
                    }
                    TrackList.Queue<MusicFolder.Track> queue = TrackList.resolveQueue(
                            readTracks(), requestedIds, track -> track.uri.toString(), startIndex);
                    List<MediaItem> resolved = new ArrayList<>();
                    for (MusicFolder.Track track : queue.tracks) {
                        resolved.add(trackItem(track, true));
                    }
                    return new MediaSession.MediaItemsWithStartPosition(
                            resolved, queue.startIndex, startPositionMs);
                } catch (RuntimeException e) {
                    Log.e(TAG, "Could not resolve requested tracks", e);
                    throw e;
                }
            });
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        DefaultRenderersFactory renderers = new DefaultRenderersFactory(this)
                .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER);
        player = new ExoPlayer.Builder(this, renderers).build();
        player.setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .build(), true);
        player.setHandleAudioBecomingNoisy(true);
        player.addListener(new Player.Listener() {
            @Override
            public void onShuffleModeEnabledChanged(boolean shuffleModeEnabled) {
                player.setRepeatMode(shuffleModeEnabled
                        ? Player.REPEAT_MODE_ALL : Player.REPEAT_MODE_OFF);
            }

            @Override
            public void onEvents(Player unused, Player.Events events) {
                if (events.containsAny(Player.EVENT_MEDIA_ITEM_TRANSITION,
                        Player.EVENT_TIMELINE_CHANGED, Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED)) {
                    reshuffleAtEnd();
                }
            }
        });
        player.setShuffleModeEnabled(MusicFolder.preferences(this)
                .getBoolean(MusicFolder.SHUFFLE, false));
        session = new MediaLibrarySession.Builder(this, player, callback)
                .setMediaButtonPreferences(carMediaButtonPreferences())
                .build();
        MusicFolder.preferences(this).registerOnSharedPreferenceChangeListener(folderListener);
    }

    // Reshuffle on reaching the last track, so that the random order never repeats.
    private void reshuffleAtEnd() {
        int count = player.getMediaItemCount();
        int current = player.getCurrentMediaItemIndex();
        if (player.getShuffleModeEnabled() && count > 1
                && current == player.getCurrentTimeline().getLastWindowIndex(true)) {
            player.setShuffleOrder(new ShuffleOrder.DefaultShuffleOrder(
                    TrackList.shuffledOrder(count, current, random), random.nextLong()));
        }
    }

    private List<CommandButton> carMediaButtonPreferences() {
        CommandButton previous = new CommandButton.Builder(CommandButton.ICON_PREVIOUS)
                .setPlayerCommand(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                .setDisplayName(getString(R.string.previous_track))
                .setSlots(CommandButton.SLOT_BACK)
                .build();
        CommandButton playPause = new CommandButton.Builder(CommandButton.ICON_PLAY)
                .setPlayerCommand(Player.COMMAND_PLAY_PAUSE)
                .setDisplayName(getString(R.string.play))
                .setSlots(CommandButton.SLOT_CENTRAL)
                .build();
        CommandButton next = new CommandButton.Builder(CommandButton.ICON_NEXT)
                .setPlayerCommand(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                .setDisplayName(getString(R.string.next_track))
                .setSlots(CommandButton.SLOT_FORWARD)
                .build();
        return ImmutableList.of(previous, playPause, next);
    }

    @Nullable
    @Override
    public MediaLibrarySession onGetSession(MediaSession.ControllerInfo controllerInfo) {
        return session;
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (session != null) {
            session.notifyChildrenChanged(ROOT_ID, Integer.MAX_VALUE, null);
            session.notifyChildrenChanged(TRACKS_ID, Integer.MAX_VALUE, null);
        }
    }

    private List<MusicFolder.Track> readTracks() {
        Uri folder = MusicFolder.selectedFolder(this);
        if (folder == null) {
            throw new FolderStateException(R.string.select_folder_on_phone,
                    getString(R.string.select_folder_on_phone));
        }
        List<MusicFolder.Track> tracks = MusicFolder.scan(this, folder);
        if (!folder.equals(MusicFolder.selectedFolder(this))) {
            throw new FolderStateException(R.string.folder_changed_retry,
                    getString(R.string.folder_changed_retry));
        }
        return tracks;
    }

    private static MediaItem folderItem(String id, String title) {
        return new MediaItem.Builder()
                .setMediaId(id)
                .setMediaMetadata(new MediaMetadata.Builder()
                        .setTitle(title)
                        .setIsBrowsable(true)
                        .setIsPlayable(false)
                        .build())
                .build();
    }

    private MediaItem tracksFolderItem() {
        return folderItem(TRACKS_ID, MusicFolder.selectedFolder(this) == null
                ? getString(R.string.select_folder_on_phone) : getString(R.string.tracks));
    }

    private static MediaItem trackItem(MusicFolder.Track track, boolean playable) {
        MediaItem.Builder item = new MediaItem.Builder()
                .setMediaId(track.uri.toString())
                .setMediaMetadata(new MediaMetadata.Builder()
                        .setTitle(track.name)
                        .setIsBrowsable(false)
                        .setIsPlayable(true)
                        .build());
        if (playable) {
            item.setUri(track.uri);
        }
        return item.build();
    }

    private static <T> LibraryResult<T> libraryError(int code, String message) {
        return LibraryResult.ofError(new SessionError(code, message));
    }

    private <T> LibraryResult<T> folderError(RuntimeException error) {
        Log.e(TAG, "Could not read the music folder", error);
        if (error instanceof SecurityException) {
            return libraryError(SessionError.ERROR_PERMISSION_DENIED,
                    getString(R.string.folder_permission_lost));
        }
        if (error instanceof FolderStateException) {
            return libraryError(SessionError.ERROR_SESSION_SETUP_REQUIRED,
                    getString(((FolderStateException) error).messageId));
        }
        return libraryError(SessionError.ERROR_IO, getString(R.string.folder_read_failed));
    }

    private static final class FolderStateException extends IllegalStateException {
        final int messageId;

        FolderStateException(int messageId, String message) {
            super(message);
            this.messageId = messageId;
        }
    }

    @Override
    public void onDestroy() {
        MusicFolder.preferences(this).unregisterOnSharedPreferenceChangeListener(folderListener);
        session.release();
        player.release();
        scanner.shutdown();
        super.onDestroy();
    }
}
