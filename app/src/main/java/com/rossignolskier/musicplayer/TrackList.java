package com.rossignolskier.musicplayer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.function.Function;

final class TrackList {
    private TrackList() {}

    static boolean supports(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.endsWith(".mp3") || lower.endsWith(".m4a") || lower.endsWith(".flac");
    }

    static final Comparator<String> NAME_ORDER =
            String.CASE_INSENSITIVE_ORDER.thenComparing(Comparator.naturalOrder());

    static final class Queue<T> {
        final List<T> tracks;
        final int startIndex;

        Queue(List<T> tracks, int startIndex) {
            this.tracks = tracks;
            this.startIndex = startIndex;
        }
    }

    /** Random play order of all indices, beginning with the current one. */
    static int[] shuffledOrder(int size, int current, Random random) {
        int[] order = new int[size];
        for (int i = 0; i < size; i++) {
            order[i] = i;
        }
        order[current] = 0;
        order[0] = current;
        for (int i = size - 1; i > 1; i--) {
            int j = 1 + random.nextInt(i);
            int swapped = order[i];
            order[i] = order[j];
            order[j] = swapped;
        }
        return order;
    }

    static <T> Queue<T> resolveQueue(
            List<T> catalog, List<String> requestedIds, Function<T, String> idOf, int startIndex) {
        List<T> resolved = new ArrayList<>();
        Map<String, Integer> indices = new HashMap<>();
        for (int i = 0; i < catalog.size(); i++) {
            indices.putIfAbsent(idOf.apply(catalog.get(i)), i);
        }
        int selectedIndex = -1;
        for (String id : requestedIds) {
            Integer index = indices.get(id);
            if (index == null) {
                throw new IllegalArgumentException("Requested track is not in the selected folder");
            }
            resolved.add(catalog.get(index));
            selectedIndex = index;
        }
        if (requestedIds.size() == 1) {
            return new Queue<>(new ArrayList<>(catalog), selectedIndex);
        }
        return new Queue<>(resolved, startIndex);
    }

    static <T> List<T> page(List<T> tracks, int page, int pageSize) {
        if (page < 0 || pageSize <= 0) {
            throw new IllegalArgumentException("Invalid page");
        }
        long start = (long) page * pageSize;
        if (start >= tracks.size()) {
            return new ArrayList<>();
        }
        int end = (int) Math.min(tracks.size(), start + pageSize);
        return new ArrayList<>(tracks.subList((int) start, end));
    }
}
