package com.rossignolskier.musicplayer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.ComponentName;
import android.content.Context;

import androidx.media3.common.MediaItem;
import androidx.media3.session.LibraryResult;
import androidx.media3.session.MediaBrowser;
import androidx.media3.session.SessionToken;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.common.collect.ImmutableList;
import com.google.common.util.concurrent.ListenableFuture;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

@RunWith(AndroidJUnit4.class)
public final class MediaLibraryTest {
    @Test
    public void browserCanDiscoverTracksWithoutOpeningActivity() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        AtomicReference<ListenableFuture<MediaBrowser>> connection = new AtomicReference<>();
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            SessionToken token = new SessionToken(context,
                    new ComponentName(context, PlaybackService.class));
            connection.set(new MediaBrowser.Builder(context, token).buildAsync());
        });
        MediaBrowser browser = connection.get().get(15, TimeUnit.SECONDS);
        try {
            AtomicReference<ListenableFuture<LibraryResult<MediaItem>>> rootFuture =
                    new AtomicReference<>();
            InstrumentationRegistry.getInstrumentation().runOnMainSync(
                    () -> rootFuture.set(browser.getLibraryRoot(null)));
            LibraryResult<MediaItem> root = rootFuture.get().get(15, TimeUnit.SECONDS);
            assertEquals(LibraryResult.RESULT_SUCCESS, root.resultCode);
            assertNotNull(root.value);
            assertTrue(Boolean.TRUE.equals(root.value.mediaMetadata.isBrowsable));

            AtomicReference<ListenableFuture<LibraryResult<ImmutableList<MediaItem>>>> childrenFuture =
                    new AtomicReference<>();
            InstrumentationRegistry.getInstrumentation().runOnMainSync(
                    () -> childrenFuture.set(browser.getChildren(root.value.mediaId, 0, 10, null)));
            LibraryResult<ImmutableList<MediaItem>> children =
                    childrenFuture.get().get(15, TimeUnit.SECONDS);
            assertEquals(LibraryResult.RESULT_SUCCESS, children.resultCode);
            assertNotNull(children.value);
            assertEquals(1, children.value.size());
            MediaItem folder = children.value.get(0);
            assertTrue(Boolean.TRUE.equals(folder.mediaMetadata.isBrowsable));
            assertFalse(Boolean.TRUE.equals(folder.mediaMetadata.isPlayable));
        } finally {
            InstrumentationRegistry.getInstrumentation().runOnMainSync(browser::release);
        }
    }

    @Test
    public void platformBrowserCanDiscoverTracksWithoutOpeningActivity() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        AtomicReference<android.media.browse.MediaBrowser> browserRef = new AtomicReference<>();
        CountDownLatch connected = new CountDownLatch(1);
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            android.media.browse.MediaBrowser browser = new android.media.browse.MediaBrowser(
                    context, new ComponentName(context, PlaybackService.class),
                    new android.media.browse.MediaBrowser.ConnectionCallback() {
                        @Override
                        public void onConnected() {
                            connected.countDown();
                        }
                    }, null);
            browserRef.set(browser);
            browser.connect();
        });
        try {
            assertTrue("Platform browser did not connect", connected.await(15, TimeUnit.SECONDS));
            CountDownLatch loaded = new CountDownLatch(1);
            AtomicReference<List<android.media.browse.MediaBrowser.MediaItem>> children =
                    new AtomicReference<>();
            InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
                android.media.browse.MediaBrowser browser = browserRef.get();
                browser.subscribe(browser.getRoot(),
                        new android.media.browse.MediaBrowser.SubscriptionCallback() {
                            @Override
                            public void onChildrenLoaded(String parentId,
                                    List<android.media.browse.MediaBrowser.MediaItem> items) {
                                children.set(items);
                                loaded.countDown();
                            }
                        });
            });
            assertTrue("Platform browser did not load the library",
                    loaded.await(15, TimeUnit.SECONDS));
            assertEquals(1, children.get().size());
            assertTrue(children.get().get(0).isBrowsable());
            assertFalse(children.get().get(0).isPlayable());
        } finally {
            InstrumentationRegistry.getInstrumentation().runOnMainSync(
                    () -> browserRef.get().disconnect());
        }
    }
}
