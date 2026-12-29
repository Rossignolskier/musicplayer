package com.rossignolskier.musicplayer;

import static org.junit.Assert.assertEquals;

import android.content.Context;
import android.content.res.Configuration;
import android.content.res.Resources;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Locale;

@RunWith(AndroidJUnit4.class)
public final class LocalizationTest {
    @Test
    public void selectsDeviceLanguageAndFallsBackToEnglish() {
        assertEquals("Music Player", resources("en").getString(R.string.app_name));
        assertEquals("Musikplayer", resources("de").getString(R.string.app_name));
        assertEquals("Lecteur de musique", resources("fr").getString(R.string.app_name));
        assertEquals("Музыкальный плеер", resources("ru").getString(R.string.app_name));
        assertEquals("Music Player", resources("es").getString(R.string.app_name));
        assertEquals("Lecture : sample.mp3",
                resources("fr").getString(R.string.playing_title, "sample.mp3"));
    }

    @Test
    public void usesRussianTrackCountForms() {
        Resources resources = resources("ru");
        assertEquals("1 трек в выбранной папке",
                resources.getQuantityString(R.plurals.tracks_in_folder, 1, 1));
        assertEquals("2 трека в выбранной папке",
                resources.getQuantityString(R.plurals.tracks_in_folder, 2, 2));
        assertEquals("5 треков в выбранной папке",
                resources.getQuantityString(R.plurals.tracks_in_folder, 5, 5));
        assertEquals("21 трек в выбранной папке",
                resources.getQuantityString(R.plurals.tracks_in_folder, 21, 21));
    }

    private Resources resources(String language) {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        Configuration configuration = new Configuration(context.getResources().getConfiguration());
        configuration.setLocale(Locale.forLanguageTag(language));
        return context.createConfigurationContext(configuration).getResources();
    }
}
