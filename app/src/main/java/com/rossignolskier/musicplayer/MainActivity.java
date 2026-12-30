package com.rossignolskier.musicplayer;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.Switch;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.session.MediaController;
import androidx.media3.session.SessionToken;

import com.google.common.util.concurrent.ListenableFuture;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity {
    private static final String TAG = "MusicPlayer";
    private static final int PICK_FOLDER = 1;
    private static final int NOTIFICATION_PERMISSION = 2;

    private final ExecutorService scanner = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final List<MusicFolder.Track> tracks = new ArrayList<>();
    private final List<String> rows = new ArrayList<>();
    private ArrayAdapter<String> adapter;
    private TextView folderStatus;
    private TextView playbackStatus;
    private Button folderButton;
    private ImageButton previousButton;
    private ImageButton playButton;
    private ImageButton nextButton;
    private Switch shuffleSwitch;
    private ListView listView;
    private ListenableFuture<MediaController> controllerFuture;
    private MediaController controller;
    private int scanGeneration;
    private boolean destroyed;
    private boolean clearQueueOnConnection;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        createUi();
        connectPlayer();
        Uri savedFolder = MusicFolder.selectedFolder(this);
        if (savedFolder != null) {
            loadFolder(savedFolder);
        }
    }

    private void createUi() {
        int padding = (int) (16 * getResources().getDisplayMetrics().density);
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(padding, padding, padding, padding);
        layout.setOnApplyWindowInsetsListener((view, insets) -> {
            view.setPadding(padding + insets.getSystemWindowInsetLeft(),
                    padding + insets.getSystemWindowInsetTop(),
                    padding + insets.getSystemWindowInsetRight(),
                    padding + insets.getSystemWindowInsetBottom());
            return insets;
        });
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);

        TextView title = new TextView(this);
        title.setText(R.string.app_name);
        title.setTextSize(26);
        layout.addView(title);

        folderButton = new Button(this);
        folderButton.setText(R.string.choose_folder);
        folderButton.setOnClickListener(v -> chooseFolder());
        layout.addView(folderButton);

        folderStatus = new TextView(this);
        folderStatus.setText(R.string.choose_folder_prompt);
        folderStatus.setPadding(0, padding / 2, 0, padding / 2);
        layout.addView(folderStatus);

        shuffleSwitch = new Switch(this);
        shuffleSwitch.setText(R.string.shuffle_playback);
        shuffleSwitch.setPadding(0, padding / 2, 0, padding / 2);
        shuffleSwitch.setChecked(MusicFolder.preferences(this)
                .getBoolean(MusicFolder.SHUFFLE, false));
        shuffleSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            MusicFolder.preferences(this).edit()
                    .putBoolean(MusicFolder.SHUFFLE, isChecked)
                    .apply();
            if (controller != null) {
                controller.setShuffleModeEnabled(isChecked);
            }
        });
        layout.addView(shuffleSwitch);

        playbackStatus = new TextView(this);
        playbackStatus.setText(R.string.connecting_player);
        playbackStatus.setPadding(0, padding / 2, 0, padding / 2);
        layout.addView(playbackStatus);

        LinearLayout controls = new LinearLayout(this);
        controls.setGravity(Gravity.CENTER);
        previousButton = createControl(R.drawable.ic_previous, R.string.previous_track, false);
        previousButton.setOnClickListener(v -> controller.seekToPreviousMediaItem());
        controls.addView(previousButton, controlLayoutParams(56, 8));
        playButton = createControl(R.drawable.ic_play, R.string.play, true);
        playButton.setOnClickListener(v -> togglePlayback());
        controls.addView(playButton, controlLayoutParams(64, 8));
        nextButton = createControl(R.drawable.ic_next, R.string.next_track, false);
        nextButton.setOnClickListener(v -> controller.seekToNextMediaItem());
        controls.addView(nextButton, controlLayoutParams(56, 8));
        layout.addView(controls);

        listView = new ListView(this);
        adapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, rows);
        listView.setAdapter(adapter);
        listView.setOnItemClickListener((parent, view, position, id) -> playTrack(position));
        layout.addView(listView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(layout);
        updateControls();
    }

    private ImageButton createControl(int icon, int description, boolean primary) {
        ImageButton button = new ImageButton(this);
        button.setImageResource(icon);
        button.setContentDescription(getString(description));
        button.setImageTintList(ColorStateList.valueOf(Color.WHITE));
        GradientDrawable background = new GradientDrawable();
        background.setShape(GradientDrawable.OVAL);
        background.setColor(Color.parseColor(primary ? "#087F8C" : "#263550"));
        button.setBackground(new RippleDrawable(
                ColorStateList.valueOf(0x66FFFFFF), background, null));
        return button;
    }

    private LinearLayout.LayoutParams controlLayoutParams(int sizeDp, int marginDp) {
        float density = getResources().getDisplayMetrics().density;
        int size = (int) (sizeDp * density + 0.5f);
        int margin = (int) (marginDp * density + 0.5f);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(size, size);
        params.setMargins(margin, margin, margin, margin);
        return params;
    }

    private void connectPlayer() {
        SessionToken token = new SessionToken(this, new ComponentName(this, PlaybackService.class));
        controllerFuture = new MediaController.Builder(this, token).buildAsync();
        controllerFuture.addListener(() -> {
            if (destroyed) {
                return;
            }
            try {
                controller = controllerFuture.get();
                if (clearQueueOnConnection) {
                    controller.stop();
                    controller.clearMediaItems();
                    clearQueueOnConnection = false;
                }
                controller.addListener(new Player.Listener() {
                    @Override
                    public void onEvents(Player player, Player.Events events) {
                        updateControls();
                    }

                    @Override
                    public void onPlayerError(PlaybackException error) {
                        Log.e(TAG, "Playback failed", error);
                        folderStatus.setText(getString(
                                R.string.playback_error, error.getErrorCodeName()));
                    }
                });
                controller.setShuffleModeEnabled(MusicFolder.preferences(this)
                        .getBoolean(MusicFolder.SHUFFLE, false));
                shuffleSwitch.setChecked(controller.getShuffleModeEnabled());
                updateControls();
            } catch (ExecutionException e) {
                Log.e(TAG, "Could not connect to player", e);
                playbackStatus.setText(R.string.player_connection_failed);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                Log.e(TAG, "Player connection interrupted", e);
                playbackStatus.setText(R.string.player_connection_interrupted);
            }
        }, command -> mainHandler.post(command));
    }

    private void chooseFolder() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try {
            startActivityForResult(intent, PICK_FOLDER);
        } catch (ActivityNotFoundException e) {
            Log.e(TAG, "No folder picker available", e);
            folderStatus.setText(R.string.folder_picker_unavailable);
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != PICK_FOLDER || resultCode != RESULT_OK || data == null
                || data.getData() == null) {
            return;
        }
        Uri folder = data.getData();
        try {
            getContentResolver().takePersistableUriPermission(folder,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (SecurityException e) {
            Log.e(TAG, "Could not retain folder permission", e);
            folderStatus.setText(R.string.folder_permission_save_failed);
            return;
        }
        String oldFolder = MusicFolder.preferences(this).getString(MusicFolder.FOLDER, null);
        if (controller != null) {
            controller.stop();
            controller.clearMediaItems();
        } else {
            clearQueueOnConnection = true;
        }
        MusicFolder.select(this, folder);
        if (oldFolder != null && !oldFolder.equals(folder.toString())) {
            try {
                getContentResolver().releasePersistableUriPermission(Uri.parse(oldFolder),
                        Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (SecurityException e) {
                Log.w(TAG, "Previous folder permission was already unavailable", e);
            }
        }
        loadFolder(folder);
    }

    private void loadFolder(Uri folder) {
        int generation = ++scanGeneration;
        tracks.clear();
        folderStatus.setText(R.string.loading_folder);
        updateControls();
        scanner.execute(() -> {
            try {
                List<MusicFolder.Track> found = MusicFolder.scan(this, folder);
                mainHandler.post(() -> {
                    if (destroyed || generation != scanGeneration) {
                        return;
                    }
                    tracks.clear();
                    tracks.addAll(found);
                    folderStatus.setText(found.isEmpty()
                            ? getString(R.string.no_supported_files)
                            : getResources().getQuantityString(
                                    R.plurals.tracks_in_folder, found.size(), found.size()));
                    updateControls();
                });
            } catch (RuntimeException e) {
                Log.e(TAG, "Could not read selected folder", e);
                mainHandler.post(() -> {
                    if (!destroyed && generation == scanGeneration) {
                        folderStatus.setText(R.string.folder_read_retry);
                        updateControls();
                    }
                });
            }
        });
    }

    private void playTrack(int position) {
        if (controller == null || position < 0 || position >= tracks.size()) {
            return;
        }
        List<MediaItem> items = new ArrayList<>();
        for (MusicFolder.Track track : tracks) {
            items.add(new MediaItem.Builder()
                    .setMediaId(track.uri.toString())
                    .setUri(track.uri)
                    .setMediaMetadata(new MediaMetadata.Builder().setTitle(track.name).build())
                    .build());
        }
        controller.setMediaItems(items, position, 0);
        controller.prepare();
        controller.play();
        requestNotificationPermission();
    }

    private void togglePlayback() {
        if (controller == null) {
            return;
        }
        if (controller.getPlayWhenReady()
                && controller.getPlaybackState() != Player.STATE_IDLE
                && controller.getPlaybackState() != Player.STATE_ENDED) {
            stopPlayback();
        } else if (controller.getMediaItemCount() == 0) {
            playTrack(0);
        } else {
            if (controller.getPlaybackState() == Player.STATE_ENDED) {
                controller.seekToDefaultPosition(0);
            }
            if (controller.getPlaybackState() == Player.STATE_IDLE) {
                controller.prepare();
            }
            controller.play();
            requestNotificationPermission();
        }
    }

    private void stopPlayback() {
        if (controller != null && controller.getMediaItemCount() > 0) {
            int index = controller.getCurrentMediaItemIndex();
            controller.stop();
            controller.seekToDefaultPosition(index);
        }
    }

    private void requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},
                    NOTIFICATION_PERMISSION);
        }
    }

    private void updateControls() {
        boolean connected = controller != null;
        folderButton.setEnabled(connected);
        shuffleSwitch.setEnabled(connected);
        if (connected) {
            boolean shuffleEnabled = controller.getShuffleModeEnabled();
            shuffleSwitch.setChecked(shuffleEnabled);
            if (shuffleEnabled != MusicFolder.preferences(this)
                    .getBoolean(MusicFolder.SHUFFLE, false)) {
                MusicFolder.preferences(this).edit()
                        .putBoolean(MusicFolder.SHUFFLE, shuffleEnabled)
                        .apply();
            }
        }
        boolean hasQueue = connected && controller.getMediaItemCount() > 0;
        playButton.setEnabled(connected && (hasQueue || !tracks.isEmpty()));
        previousButton.setEnabled(hasQueue && controller.hasPreviousMediaItem());
        nextButton.setEnabled(hasQueue && controller.hasNextMediaItem());
        previousButton.setAlpha(previousButton.isEnabled() ? 1f : 0.4f);
        playButton.setAlpha(playButton.isEnabled() ? 1f : 0.4f);
        nextButton.setAlpha(nextButton.isEnabled() ? 1f : 0.4f);
        listView.setEnabled(connected);
        if (connected) {
            boolean playing = controller.getPlayWhenReady()
                    && controller.getPlaybackState() != Player.STATE_IDLE
                    && controller.getPlaybackState() != Player.STATE_ENDED;
            playButton.setImageResource(playing ? R.drawable.ic_stop : R.drawable.ic_play);
            playButton.setContentDescription(getString(playing ? R.string.stop : R.string.play));
            MediaItem current = controller.getCurrentMediaItem();
            if (current == null) {
                playbackStatus.setText(R.string.nothing_playing);
            } else {
                int state = controller.isPlaying() ? R.string.playing_title
                        : playing ? R.string.loading_title : R.string.stopped_title;
                playbackStatus.setText(getString(state, current.mediaMetadata.title));
            }
        }
        rows.clear();
        String currentId = connected && controller.getCurrentMediaItem() != null
                ? controller.getCurrentMediaItem().mediaId : null;
        for (MusicFolder.Track track : tracks) {
            rows.add((track.uri.toString().equals(currentId) ? "▶  " : "") + track.name);
        }
        adapter.notifyDataSetChanged();
    }

    @Override
    protected void onDestroy() {
        destroyed = true;
        scanGeneration++;
        scanner.shutdownNow();
        if (controllerFuture != null) {
            MediaController.releaseFuture(controllerFuture);
        }
        super.onDestroy();
    }
}
