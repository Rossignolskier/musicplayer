package com.rossignolskier.musicplayer;

import java.util.Comparator;
import java.util.Locale;

final class TrackList {
    private TrackList() {}

    static boolean supports(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.endsWith(".mp3") || lower.endsWith(".m4a") || lower.endsWith(".flac");
    }

    static final Comparator<String> NAME_ORDER =
            String.CASE_INSENSITIVE_ORDER.thenComparing(Comparator.naturalOrder());
}
