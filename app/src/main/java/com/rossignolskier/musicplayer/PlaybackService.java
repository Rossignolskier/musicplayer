package com.rossignolskier.musicplayer;

import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Process;
import android.util.Log;

import androidx.annotation.Nullable;
import androidx.annotation.OptIn;
import androidx.media3.common.AudioAttributes;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.DefaultRenderersFactory;
import androidx.media3.exoplayer.ExoPlayer;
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
import java.util.concurrent.Executors;

@OptIn(markerClass = UnstableApi.class)
public final class PlaybackService extends MediaLibraryService {
    private static final String TAG = "MusicPlayer";
    private static final String ROOT_ID = "music-root";
    private static final String TRACKS_ID = "music-tracks";

    private ExoPlayer player;
    private MediaLibrarySession session;
    private final ListeningExecutorService scanner =
            MoreExecutors.listeningDecorator(Executors.newSingleThreadExecutor());
    private final SharedPreferences.OnSharedPreferenceChangeListener folderListener =
            (preferences, key) -> {
                if (MusicFolder.REVISION.equals(key) && session != null) {
                    session.notifyChildrenChanged(ROOT_ID, Integer.MAX_VALUE, null);
                    session.notifyChildrenChanged(TRACKS_ID, Integer.MAX_VALUE, null);
                }
            };

    private final MediaLibrarySession.Callback callback = new MediaLibrarySession.Callback() {
        @Override
        public ListenableFuture<LibraryResult<MediaItem>> onGetLibraryRoot(
                MediaLibrarySession session, MediaSession.ControllerInfo browser,
                @Nullable LibraryParams params) {
            return Futures.immediateFuture(LibraryResult.ofItem(
                    folderItem(ROOT_ID, "Musikplayer"), params));
        }

        @Override
        public ListenableFuture<LibraryResult<MediaItem>> onGetItem(
                MediaLibrarySession session, MediaSession.ControllerInfo browser, String mediaId) {
            if (ROOT_ID.equals(mediaId)) {
                return Futures.immediateFuture(LibraryResult.ofItem(
                        folderItem(ROOT_ID, "Musikplayer"), null));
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
                    return libraryError(SessionError.ERROR_BAD_VALUE, "Titel nicht gefunden.");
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
                        libraryError(SessionError.ERROR_BAD_VALUE, "Ordner nicht gefunden."));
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
        session = new MediaLibrarySession.Builder(this, player, callback).build();
        MusicFolder.preferences(this).registerOnSharedPreferenceChangeListener(folderListener);
    }

    @Nullable
    @Override
    public MediaLibrarySession onGetSession(MediaSession.ControllerInfo controllerInfo) {
        return session;
    }

    private List<MusicFolder.Track> readTracks() {
        Uri folder = MusicFolder.selectedFolder(this);
        if (folder == null) {
            throw new IllegalStateException("Bitte zuerst am Smartphone einen Musikordner auswählen.");
        }
        List<MusicFolder.Track> tracks = MusicFolder.scan(this, folder);
        if (!folder.equals(MusicFolder.selectedFolder(this))) {
            throw new IllegalStateException("Der Musikordner wurde geändert. Bitte erneut versuchen.");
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
                ? "Bitte Musikordner am Smartphone auswählen" : "Titel");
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

    private static <T> LibraryResult<T> folderError(RuntimeException error) {
        Log.e(TAG, "Could not read the music folder", error);
        if (error instanceof SecurityException) {
            return libraryError(SessionError.ERROR_PERMISSION_DENIED,
                    "Kein Zugriff auf den Musikordner. Bitte am Smartphone erneut auswählen.");
        }
        if (error instanceof IllegalStateException) {
            String message = error.getMessage();
            return libraryError(SessionError.ERROR_SESSION_SETUP_REQUIRED,
                    message != null ? message : "Bitte Musikordner am Smartphone erneut auswählen.");
        }
        return libraryError(SessionError.ERROR_IO, "Musikordner konnte nicht gelesen werden.");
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
