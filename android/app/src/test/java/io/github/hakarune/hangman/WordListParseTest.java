// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 hakarune
package io.github.hakarune.hangman;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.Charset;
import java.util.Arrays;
import java.util.List;

public class WordListParseTest {

    private static List<String> parse(String text) throws IOException {
        return WordLists.parse(
                new ByteArrayInputStream(text.getBytes(Charset.forName("UTF-8"))));
    }

    @Test
    public void readsOneEntryPerLine() throws IOException {
        assertEquals(Arrays.asList("cat", "dog"), parse("cat\ndog\n"));
    }

    @Test
    public void keepsMultiWordEntriesIntact() throws IOException {
        // Scanner.next() used to split these on whitespace, so the bundled list's
        // "bird's eye" silently became two separate words.
        assertEquals(Arrays.asList("bird's eye"), parse("bird's eye\n"));
    }

    @Test
    public void trimsAndLowercases() throws IOException {
        assertEquals(Arrays.asList("cat", "dog"), parse("  CAT  \n\tDog\n"));
    }

    @Test
    public void skipsBlankLinesAndComments() throws IOException {
        assertEquals(Arrays.asList("cat"), parse("# a comment\n\n   \ncat\n"));
    }

    @Test
    public void toleratesAMissingFinalNewline() throws IOException {
        assertEquals(Arrays.asList("cat", "dog"), parse("cat\ndog"));
    }
}
