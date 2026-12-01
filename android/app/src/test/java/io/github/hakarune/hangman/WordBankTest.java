// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 hakarune
package io.github.hakarune.hangman;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class WordBankTest {

    private static WordBank bank(String... words) {
        return new WordBank(Arrays.asList(words));
    }

    @Test
    public void maxLengthFiltersLongerWords() {
        WordBank filtered = bank("cat", "horse", "elephant").withMaxLength(5);
        assertEquals(2, filtered.size());
    }

    @Test
    public void nonPositiveMaxLengthLeavesTheBankAlone() {
        WordBank original = bank("cat", "elephant");
        assertSame(original, original.withMaxLength(0));
        assertSame(original, original.withMaxLength(-1));
    }

    @Test
    public void overStrictCapYieldsAnEmptyBankRatherThanThrowing() {
        // MainActivity relies on this to fall back instead of calling
        // Random.nextInt(0), which would throw.
        WordBank filtered = bank("elephant", "rhinoceros").withMaxLength(3);
        assertTrue(filtered.isEmpty());
        assertEquals(0, filtered.size());
    }

    @Test
    public void alphabetIsDerivedFromTheWordsAndSorted() {
        assertEquals(Arrays.asList('a', 'b', 'c'), bank("cab", "ba").alphabet());
    }

    @Test
    public void alphabetIgnoresPunctuationButKeepsAccents() {
        List<Character> alphabet = bank("aren't", "café").alphabet();
        assertFalse(alphabet.contains('\''));
        assertTrue(alphabet.contains('é'));
    }

    @Test
    public void alphabetFallsBackToLatinWhenThereAreNoLetters() {
        // A pathological imported list should still leave a usable keyboard.
        List<Character> alphabet = new WordBank(Collections.singletonList("---")).alphabet();
        assertEquals(26, alphabet.size());
        assertTrue(alphabet.contains('a'));
    }

    @Test
    public void randomWordAlwaysComesFromTheBank() {
        WordBank b = bank("one", "two", "three");
        for (int i = 0; i < 50; i++) {
            assertTrue(Arrays.asList("one", "two", "three").contains(b.randomWord()));
        }
    }
}
