package com.rossignolskier.musicplayer;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class TrackListTest {
    public static void main(String[] args) {
        expect(TrackList.supports("Titel.MP3"));
        expect(TrackList.supports("Musik.m4a"));
        expect(TrackList.supports("Stück.flac"));
        expect(!TrackList.supports("Titel.mp3.txt"));
        expect(!TrackList.supports("Musik.wav"));

        List<String> names = new ArrayList<>(Arrays.asList("z.mp3", "b.mp3", "A.mp3", "a.mp3"));
        Collections.sort(names, TrackList.NAME_ORDER);
        expect(names.equals(Arrays.asList("A.mp3", "a.mp3", "b.mp3", "z.mp3")));
        System.out.println("TrackList tests passed");
    }

    private static void expect(boolean condition) {
        if (!condition) {
            throw new AssertionError();
        }
    }
}
