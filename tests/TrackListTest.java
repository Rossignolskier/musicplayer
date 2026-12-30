package com.rossignolskier.musicplayer;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;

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

        List<String> catalog = Arrays.asList("first", "middle", "last");
        TrackList.Queue<String> selected =
                TrackList.resolveQueue(catalog, Collections.singletonList("middle"), name -> name, -1);
        expect(selected.tracks.equals(catalog));
        expect(selected.startIndex == 1);
        expect(selected.tracks.get(selected.startIndex + 1).equals("last"));

        TrackList.Queue<String> multiple =
                TrackList.resolveQueue(catalog, Arrays.asList("last", "first"), name -> name, 1);
        expect(multiple.tracks.equals(Arrays.asList("last", "first")));
        expect(multiple.startIndex == 1);
        try {
            TrackList.resolveQueue(catalog, Collections.singletonList("missing"), name -> name, -1);
            throw new AssertionError("Unknown tracks must be rejected");
        } catch (IllegalArgumentException expected) {
            // Expected: the requested ID is not in the selected folder.
        }

        expect(TrackList.page(catalog, 0, 2).equals(Arrays.asList("first", "middle")));
        expect(TrackList.page(catalog, 1, 2).equals(Collections.singletonList("last")));
        expect(TrackList.page(catalog, Integer.MAX_VALUE, Integer.MAX_VALUE).isEmpty());
        expect(TrackList.page(catalog, 0, Integer.MAX_VALUE).equals(catalog));
        Random random = new Random(1);
        for (int size = 1; size <= 5; size++) {
            for (int current = 0; current < size; current++) {
                int[] order = TrackList.shuffledOrder(size, current, random);
                expect(order[0] == current);
                Arrays.sort(order);
                for (int i = 0; i < size; i++) {
                    expect(order[i] == i);
                }
            }
        }
        System.out.println("TrackList tests passed");
    }

    private static void expect(boolean condition) {
        if (!condition) {
            throw new AssertionError();
        }
    }
}
