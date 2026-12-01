// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 hakarune
package io.github.hakarune.hangman;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Reads an imported word list.
 *
 * <p>No Android imports, so every rule below is pinned by plain JVM tests rather than
 * discovered on a device.
 *
 * <h3>Headers</h3>
 *
 * <p>A first line naming its columns removes all ambiguity, and is the recommended
 * form:
 *
 * <pre>
 *   word,definition           word,category,definition
 *   heart,it pumps blood      heart,organ,it pumps blood
 * </pre>
 *
 * <p>Columns may appear in any order and unknown ones are ignored, so a file exported
 * from a spreadsheet or another app usually imports untouched.
 *
 * <h3>Without a header</h3>
 *
 * <p>The shape has to be guessed, and a comma means different things in different
 * files: {@code cat, dog, bird} is three words, {@code cat,a small pet} is a word and
 * its meaning. The guess is made once for the whole file rather than per line, so a
 * file cannot change meaning halfway down.
 *
 * <p>The guess is genuinely ambiguous for one shape: {@code heart,organ} could be two
 * words or a word and a one-word definition. It is read as two words, which is why
 * headers exist and why the documentation leads with them. A language list of
 * {@code word,translation} pairs <em>needs</em> a header to import correctly.
 */
public final class ListParser {

    /** Share of lines that must look like a pair before a headerless file is pairs. */
    private static final double PAIR_THRESHOLD = 0.6;

    private static final List<String> WORD_NAMES =
            Arrays.asList("word", "term", "words", "answer", "spelling");
    private static final List<String> DEFINITION_NAMES =
            Arrays.asList("definition", "meaning", "translation", "description",
                    "def", "clue");
    private static final List<String> CATEGORY_NAMES =
            Arrays.asList("category", "topic", "theme", "group", "subject", "hint");

    private ListParser() {
    }

    /** Parsed entries, in file order, de-duplicated by word. */
    @NonNull
    public static List<WordEntry> parse(@Nullable String text) {
        Map<String, WordEntry> out = new LinkedHashMap<>();
        if (text == null || text.isEmpty()) {
            return new ArrayList<>();
        }

        List<List<String>> rows = new ArrayList<>();
        for (String raw : text.split("\\r?\\n")) {
            String line = raw.trim();
            if (line.isEmpty() || line.charAt(0) == '#') {
                continue;
            }
            rows.add(splitRow(line));
        }
        if (rows.isEmpty()) {
            return new ArrayList<>();
        }

        int[] columns = headerColumns(rows.get(0));
        if (columns != null) {
            rows.remove(0);
            readWithHeader(rows, columns, out);
        } else if (looksLikePairs(rows)) {
            for (List<String> row : rows) {
                add(out, clean(row.get(0)),
                        row.size() > 1 ? row.get(1).trim() : "", "");
            }
        } else {
            for (List<String> row : rows) {
                for (String field : row) {
                    add(out, clean(field), "", "");
                }
            }
        }
        return new ArrayList<>(out.values());
    }

    private static void readWithHeader(List<List<String>> rows, int[] columns,
                                       Map<String, WordEntry> out) {
        int wordCol = columns[0], defCol = columns[1], catCol = columns[2];
        boolean wordOnly = defCol < 0 && catCol < 0;
        for (List<String> row : rows) {
            if (wordOnly) {
                // A file that declares only a word column still gets comma-separated
                // words read as words, which is what someone pasting a list means.
                for (String field : row) {
                    add(out, clean(field), "", "");
                }
                continue;
            }
            String word = wordCol < row.size() ? clean(row.get(wordCol)) : "";
            String def = defCol >= 0 && defCol < row.size() ? row.get(defCol).trim() : "";
            String cat = catCol >= 0 && catCol < row.size() ? row.get(catCol).trim() : "";
            add(out, word, def, cat);
        }
    }

    private static void add(Map<String, WordEntry> out, String word,
                            String definition, String category) {
        if (word.isEmpty()) {
            return;
        }
        WordEntry fresh = new WordEntry(word, definition, category);
        WordEntry existing = out.get(word);
        // First occurrence wins, but a later row may fill in a field it left blank.
        out.put(word, existing == null ? fresh : existing.mergedWith(fresh));
    }

    /**
     * Column indices for word, definition and category, or null when the row is not a
     * header. A header must name a word column and nothing it does not understand.
     */
    @Nullable
    private static int[] headerColumns(List<String> row) {
        int word = -1, def = -1, cat = -1;
        for (int i = 0; i < row.size(); i++) {
            String name = row.get(i).trim().toLowerCase(Locale.US);
            if (WORD_NAMES.contains(name)) {
                if (word < 0) {
                    word = i;
                }
            } else if (DEFINITION_NAMES.contains(name)) {
                if (def < 0) {
                    def = i;
                }
            } else if (CATEGORY_NAMES.contains(name)) {
                if (cat < 0) {
                    cat = i;
                }
            } else {
                // An unrecognised name means this is data, not a header - otherwise a
                // list whose first word happens to be "word" would lose its first row.
                return null;
            }
        }
        return word < 0 ? null : new int[]{word, def, cat};
    }

    /** True when a headerless file reads as word-and-definition. */
    private static boolean looksLikePairs(List<List<String>> rows) {
        int pairish = 0;
        for (List<String> row : rows) {
            if (row.size() == 2 && row.get(1).trim().contains(" ")) {
                pairish++;
            }
        }
        return pairish >= Math.max(1, (int) Math.ceil(rows.size() * PAIR_THRESHOLD));
    }

    /**
     * Splits one line into fields.
     *
     * <p>A tab wins over a comma: it is unambiguous and cannot appear inside a word.
     * Commas are read as CSV, honouring double quotes, so a definition containing a
     * comma survives a round trip through export.
     */
    @NonNull
    static List<String> splitRow(@NonNull String line) {
        List<String> out = new ArrayList<>();
        if (line.indexOf('\t') >= 0) {
            out.addAll(Arrays.asList(line.split("\t", -1)));
            return out;
        }
        StringBuilder field = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (quoted) {
                if (c == '"') {
                    if (i + 1 < line.length() && line.charAt(i + 1) == '"') {
                        field.append('"');
                        i++;
                    } else {
                        quoted = false;
                    }
                } else {
                    field.append(c);
                }
            } else if (c == '"' && field.toString().trim().isEmpty()) {
                field.setLength(0);
                quoted = true;
            } else if (c == ',') {
                out.add(field.toString());
                field.setLength(0);
            } else {
                field.append(c);
            }
        }
        out.add(field.toString());
        return out;
    }

    /** Lowercases, strips disallowed characters and collapses whitespace runs. */
    static String clean(@Nullable String raw) {
        if (raw == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char c = Character.toLowerCase(raw.charAt(i));
            if (Character.isLetter(c) || c == ' ' || c == '-' || c == '\'') {
                sb.append(c);
            } else if (Character.isWhitespace(c)) {
                sb.append(' ');
            }
        }
        String s = sb.toString().replaceAll("\\s+", " ").trim();
        // Punctuation on its own is not a word.
        return s.replace("-", "").replace("'", "").replace(" ", "").isEmpty() ? "" : s;
    }

    /**
     * Writes entries back out as CSV with a header, so re-importing the file is
     * unambiguous rather than relying on the guesswork above.
     */
    @NonNull
    public static String toCsv(@NonNull List<WordEntry> entries) {
        boolean anyCategory = false, anyDefinition = false;
        for (WordEntry e : entries) {
            anyCategory |= !e.category.isEmpty();
            anyDefinition |= !e.definition.isEmpty();
        }
        StringBuilder sb = new StringBuilder();
        sb.append("word");
        if (anyCategory) {
            sb.append(",category");
        }
        if (anyDefinition) {
            sb.append(",definition");
        }
        sb.append('\n');
        for (WordEntry e : entries) {
            sb.append(csvField(e.word));
            if (anyCategory) {
                sb.append(',').append(csvField(e.category));
            }
            if (anyDefinition) {
                sb.append(',').append(csvField(e.definition));
            }
            sb.append('\n');
        }
        return sb.toString();
    }

    private static String csvField(String s) {
        return s.indexOf(',') >= 0 || s.indexOf('"') >= 0 || s.indexOf('\n') >= 0
                ? '"' + s.replace("\"", "\"\"") + '"'
                : s;
    }
}
