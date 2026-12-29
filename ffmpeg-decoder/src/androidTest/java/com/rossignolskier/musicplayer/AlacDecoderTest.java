package com.rossignolskier.musicplayer;

import static org.junit.Assert.assertTrue;

import androidx.annotation.OptIn;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.decoder.ffmpeg.FfmpegLibrary;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public final class AlacDecoderTest {
    @Test
    @OptIn(markerClass = UnstableApi.class)
    public void nativeDecoderSupportsAlac() {
        assertTrue("FFmpeg native library could not be loaded", FfmpegLibrary.isAvailable());
        assertTrue("ALAC decoder is not enabled", FfmpegLibrary.supportsFormat(MimeTypes.AUDIO_ALAC));
    }
}
