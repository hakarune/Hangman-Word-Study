// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 hakarune
package io.github.hakarune.hangman;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Word lists the user owns: any number of them, each named and independent.
 *
 * <p>A student revising anatomy and astronomy wants two lists they can study apart or
 * together, which the previous single-slot import could not express - a second import
 * silently destroyed the first.
 *
 * <p>Each list is one UTF-8 file under {@code filesDir/lists/}, named by a generated
 * id so a rename is a metadata change rather than a file move. The first line holds
 * the display name; the rest are {@code word<TAB>definition} with the definition
 * optional. Plain text on purpose: it survives inspection, backup and hand-editing,
 * and it is the same shape the importer and exporter already speak.
 *
 * <p>App storage, not external: these files are the user's own work and must outlive
 * an app update, which anything regenerated from assets would not.
 */
public final class UserLists {

    private static final String TAG = "UserLists";
    private static final String DIR = "lists";
    private static final String NAME_PREFIX = "#name:";
    private static final String EXT = ".tsv";

    /** Refuse absurd imports rather than trying to hold them in memory. */
    private static final long MAX_IMPORT_BYTES = 8L * 1024 * 1024;

    public static final int MAX_LISTS = 50;

    private UserLists() {
    }

    /** A user list's identity, without its words. */
    public static final class Info {
        @NonNull public final String id;
        @NonNull public final String name;
        public final int size;

        Info(@NonNull String id, @NonNull String name, int size) {
            this.id = id;
            this.name = name;
            this.size = size;
        }

        /** The id as it appears in preferences and {@link WordLists}. */
        @NonNull
        public String sourceId() {
            return "user:" + id;
        }
    }

    // ---- enumeration ----------------------------------------------------------

    @NonNull
    public static List<Info> all(Context context) {
        List<Info> out = new ArrayList<>();
        File[] files = dir(context).listFiles();
        if (files == null) {
            return out;
        }
        for (File f : files) {
            if (!f.getName().endsWith(EXT)) {
                continue;
            }
            String id = f.getName().substring(0, f.getName().length() - EXT.length());
            out.add(new Info(id, nameOf(f, id), read(f).size()));
        }
        Collections.sort(out, (a, b) -> a.name.compareToIgnoreCase(b.name));
        return out;
    }

    @Nullable
    public static Info find(Context context, @Nullable String id) {
        if (id == null) {
            return null;
        }
        String bare = id.startsWith("user:") ? id.substring(5) : id;
        for (Info i : all(context)) {
            if (i.id.equals(bare)) {
                return i;
            }
        }
        return null;
    }

    public static boolean isUserList(@Nullable String sourceId) {
        return sourceId != null && sourceId.startsWith("user:");
    }

    // ---- reading and writing --------------------------------------------------

    /** The entries of one list, empty when the list is missing. */
    @NonNull
    public static List<WordEntry> words(Context context, @NonNull String id) {
        return read(fileFor(context, id));
    }

    /**
     * Creates or replaces a list.
     *
     * @return the list's id
     */
    @NonNull
    public static String save(Context context, @Nullable String id, @NonNull String name,
                              @NonNull List<WordEntry> words) throws IOException {
        String listId = id == null || id.isEmpty() ? newId() : bare(id);
        File target = fileFor(context, listId);
        File staging = new File(target.getPath() + ".tmp");
        StringBuilder sb = new StringBuilder();
        sb.append(NAME_PREFIX).append(name.replace("\n", " ").trim()).append('\n');
        for (WordEntry e : words) {
            sb.append(e.word)
              .append('\t').append(e.category.replace("\n", " ").replace("\t", " "))
              .append('\t').append(e.definition.replace("\n", " ").replace("\t", " "))
              .append('\n');
        }
        // Write aside and rename, so a failure part-way cannot leave a half-written
        // list where a working one used to be.
        try (OutputStream out = new java.io.FileOutputStream(staging)) {
            out.write(sb.toString().getBytes(Charset.forName("UTF-8")));
        }
        if (target.exists() && !target.delete()) {
            throw new IOException("Could not replace the existing list");
        }
        if (!staging.renameTo(target)) {
            throw new IOException("Could not save the list");
        }
        return listId;
    }

    public static boolean delete(Context context, @NonNull String id) {
        File f = fileFor(context, id);
        return !f.exists() || f.delete();
    }

    // ---- import and export ----------------------------------------------------

    /**
     * Reads a document into a new list. The file's own name becomes the list's name,
     * which is almost always what the user meant.
     *
     * @return the new list's id
     */
    @NonNull
    public static String importFrom(Context context, @NonNull Uri uri) throws IOException {
        Context app = context.getApplicationContext();
        if (all(app).size() >= MAX_LISTS) {
            throw new IOException("You already have " + MAX_LISTS + " lists");
        }
        byte[] raw = readAll(app, uri);
        List<WordEntry> words = ListParser.parse(new String(raw, Charset.forName("UTF-8")));
        if (words.isEmpty()) {
            throw new IOException("No words found in that file");
        }
        return save(app, null, displayName(app, uri), words);
    }

    /** Writes a list out as CSV, which is the format the importer reads back. */
    public static void exportTo(Context context, @NonNull String id, @NonNull Uri uri)
            throws IOException {
        List<WordEntry> words = words(context, id);
        try (OutputStream out = context.getContentResolver().openOutputStream(uri)) {
            if (out == null) {
                throw new IOException("Could not open that location for writing");
            }
            out.write(ListParser.toCsv(words).getBytes(Charset.forName("UTF-8")));
        }
    }

    private static byte[] readAll(Context app, Uri uri) throws IOException {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        try (InputStream in = app.getContentResolver().openInputStream(uri)) {
            if (in == null) {
                throw new IOException("Could not open the selected file");
            }
            byte[] chunk = new byte[8192];
            int n;
            long total = 0;
            while ((n = in.read(chunk)) != -1) {
                total += n;
                if (total > MAX_IMPORT_BYTES) {
                    throw new IOException("File is larger than 8 MB");
                }
                buf.write(chunk, 0, n);
            }
        }
        return buf.toByteArray();
    }

    // ---- internals ------------------------------------------------------------

    private static File dir(Context context) {
        File d = new File(context.getApplicationContext().getFilesDir(), DIR);
        if (!d.exists() && !d.mkdirs()) {
            Log.w(TAG, "Could not create " + d);
        }
        return d;
    }

    private static String bare(String id) {
        return id.startsWith("user:") ? id.substring(5) : id;
    }

    private static File fileFor(Context context, String id) {
        return new File(dir(context), bare(id) + EXT);
    }

    private static String newId() {
        return Long.toString(System.currentTimeMillis(), 36)
                + Integer.toString((int) (Math.random() * 1296), 36);
    }

    private static String nameOf(File f, String fallback) {
        try (InputStream in = new java.io.FileInputStream(f)) {
            java.io.BufferedReader r = new java.io.BufferedReader(
                    new java.io.InputStreamReader(in, Charset.forName("UTF-8")));
            String first = r.readLine();
            if (first != null && first.startsWith(NAME_PREFIX)) {
                String name = first.substring(NAME_PREFIX.length()).trim();
                if (!name.isEmpty()) {
                    return name;
                }
            }
        } catch (IOException e) {
            Log.e(TAG, "Could not read the name of " + f, e);
        }
        return fallback;
    }

    private static List<WordEntry> read(File f) {
        List<WordEntry> out = new ArrayList<>();
        if (!f.exists()) {
            return out;
        }
        try (InputStream in = new java.io.FileInputStream(f)) {
            java.io.BufferedReader r = new java.io.BufferedReader(
                    new java.io.InputStreamReader(in, Charset.forName("UTF-8")));
            String line;
            boolean first = true;
            while ((line = r.readLine()) != null) {
                if (first) {
                    first = false;
                    if (line.startsWith(NAME_PREFIX)) {
                        continue;
                    }
                }
                if (line.isEmpty()) {
                    continue;
                }
                String[] f3 = line.split("\t", -1);
                out.add(new WordEntry(f3[0],
                        f3.length > 2 ? f3[2] : "",
                        f3.length > 1 ? f3[1] : ""));
            }
        } catch (IOException e) {
            Log.e(TAG, "Could not read " + f, e);
        }
        return out;
    }

    private static String displayName(Context context, Uri uri) {
        try (Cursor c = context.getContentResolver().query(
                uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst() && !c.isNull(0)) {
                String n = c.getString(0);
                int dot = n.lastIndexOf('.');
                return (dot > 0 ? n.substring(0, dot) : n).trim();
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "Could not read the display name of " + uri, e);
        }
        return "Imported list";
    }

    /** A name safe to show and sort by; never empty. */
    @NonNull
    public static String sanitiseName(@Nullable String raw) {
        String s = raw == null ? "" : raw.replace('\n', ' ').replace('\t', ' ').trim();
        if (s.length() > 48) {
            s = s.substring(0, 48).trim();
        }
        return s.isEmpty() ? "Untitled list" : s;
    }

    static String lower(String s) {
        return s == null ? "" : s.toLowerCase(Locale.US);
    }
}
