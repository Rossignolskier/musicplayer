package com.rossignolskier.musicplayer;

import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

final class MusicFolder {
    static final String PREFERENCES = "musicplayer";
    static final String FOLDER = "folder";
    static final String REVISION = "folder_revision";
    static final String SHUFFLE = "shuffle";

    static final class Track {
        final String name;
        final Uri uri;

        Track(String name, Uri uri) {
            this.name = name;
            this.uri = uri;
        }
    }

    private MusicFolder() {}

    static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE);
    }

    @Nullable
    static Uri selectedFolder(Context context) {
        String folder = preferences(context).getString(FOLDER, null);
        return folder == null ? null : Uri.parse(folder);
    }

    static void select(Context context, Uri folder) {
        SharedPreferences preferences = preferences(context);
        preferences.edit()
                .putString(FOLDER, folder.toString())
                .putLong(REVISION, preferences.getLong(REVISION, 0) + 1)
                .apply();
    }

    static List<Track> scan(Context context, Uri folder) {
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(
                folder, DocumentsContract.getTreeDocumentId(folder));
        String[] projection = {
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE
        };
        List<Track> found = new ArrayList<>();
        try (Cursor cursor = context.getContentResolver().query(children, projection, null, null, null)) {
            if (cursor == null) {
                throw new IllegalStateException("Document provider returned no cursor");
            }
            int idColumn = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID);
            int nameColumn = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME);
            int mimeColumn = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE);
            while (cursor.moveToNext()) {
                String name = cursor.getString(nameColumn);
                String id = cursor.getString(idColumn);
                String mime = cursor.getString(mimeColumn);
                if (name != null && id != null && TrackList.supports(name)
                        && !DocumentsContract.Document.MIME_TYPE_DIR.equals(mime)) {
                    found.add(new Track(name, DocumentsContract.buildDocumentUriUsingTree(folder, id)));
                }
            }
        }
        found.sort(Comparator.comparing(track -> track.name, TrackList.NAME_ORDER));
        return found;
    }
}
