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

    @Test
    public void smallBanksArePaddedUpToTheMinimum() {
        // Ten short sight words come to about fifteen distinct letters, which at
        // the higher guess settings left more guesses than letters to spend them
        // on - the round could not be lost.
        WordBank small = bank("said", "what", "this", "they", "me", "for", "of");
        assertTrue("unpadded bank should be small", small.alphabet().size() < 21);
        assertEquals(21, small.alphabet(21).size());
    }

    @Test
    public void paddingKeepsEveryLetterTheBankUses() {
        WordBank small = bank("cat", "dog");
        List<Character> padded = small.alphabet(21);
        for (Character c : small.alphabet()) {
            assertTrue("padding dropped " + c, padded.contains(c));
        }
    }

    @Test
    public void paddingStopsAtTheAlphabetEvenIfAskedForMore() {
        WordBank small = bank("cat");
        assertEquals(26, small.alphabet(40).size());
    }

    @Test
    public void aBankWithEnoughLettersIsNotPadded() {
        WordBank big = bank("quickbrownfox", "jumpsoverthelazydg");
        int natural = big.alphabet().size();
        assertEquals(natural, big.alphabet(21).size());
    }

    @Test
    public void nonLatinBanksAreLeftAlone() {
        // a-z beside Cyrillic would be nonsense, and the right filler for another
        // script is not something to guess at.
        WordBank cyrillic = bank("\u0441\u043b\u043e\u0432\u043e", "\u0434\u043e\u043c");
        assertEquals(cyrillic.alphabet().size(), cyrillic.alphabet(21).size());
    }

    @Test
    public void zeroMinimumGivesTheLettersActuallyUsed() {
        WordBank small = bank("cat");
        assertEquals(3, small.alphabet(0).size());
    }
}
