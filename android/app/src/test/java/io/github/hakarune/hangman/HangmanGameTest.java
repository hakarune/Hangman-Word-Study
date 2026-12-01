// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 hakarune
package io.github.hakarune.hangman;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class HangmanGameTest {

    @Test
    public void masksEveryLetterBeforeAnyGuess() {
        assertEquals("____", new HangmanGame("word").maskedWord());
    }

    @Test
    public void revealsEveryOccurrenceOfALetter() {
        HangmanGame game = new HangmanGame("banana");
        assertTrue(game.guess('a'));
        assertEquals("_a_a_a", game.maskedWord());
        assertEquals(0, game.errorCount());
    }

    @Test
    public void nonLetterCharactersAreVisibleFromTheStart() {
        // The bundled list contains entries like "aren't"; spaces are legal in
        // user-supplied lists. Neither should ever have to be guessed.
        HangmanGame game = new HangmanGame("aren't");
        assertEquals("____'_", game.maskedWord());
    }

    @Test
    public void winsWhenEveryLetterIsRevealed() {
        HangmanGame game = new HangmanGame("ox");
        game.guess('o');
        assertEquals(HangmanGame.State.PLAYING, game.state());
        game.guess('x');
        assertEquals(HangmanGame.State.WON, game.state());
        assertTrue(game.isOver());
    }

    @Test
    public void losesOnTheSixthWrongGuessAndNotBefore() {
        HangmanGame game = new HangmanGame("a");
        char[] misses = {'b', 'c', 'd', 'e', 'f'};
        for (char c : misses) {
            game.guess(c);
            assertEquals(HangmanGame.State.PLAYING, game.state());
        }
        assertEquals(5, game.errorCount());
        game.guess('g');
        assertEquals(6, game.errorCount());
        assertEquals(HangmanGame.State.LOST, game.state());
    }

    @Test
    public void repeatedWrongGuessIsNotCountedTwice() {
        HangmanGame game = new HangmanGame("a");
        game.guess('z');
        game.guess('z');
        game.guess('z');
        assertEquals(1, game.errorCount());
    }

    @Test
    public void guessesAfterTheGameEndsAreIgnored() {
        HangmanGame game = new HangmanGame("a");
        for (char c = 'b'; c <= 'g'; c++) {
            game.guess(c);
        }
        assertEquals(HangmanGame.State.LOST, game.state());
        game.guess('h');
        assertEquals(HangmanGame.DEFAULT_MAX_ERRORS, game.errorCount());
        assertFalse(game.alreadyGuessed('h'));
    }

    @Test
    public void errorCountNeverExceedsTheMaximum() {
        HangmanGame game = new HangmanGame("a");
        for (char c = 'b'; c <= 'z'; c++) {
            game.guess(c);
        }
        assertEquals(HangmanGame.DEFAULT_MAX_ERRORS, game.errorCount());
    }

    @Test
    public void honoursACustomErrorLimit() {
        // The difficulty tiers work by varying this, so a round with more guesses must
        // survive past the point a classic round would have ended.
        HangmanGame game = new HangmanGame("a", 10);
        for (char c = 'b'; c <= 'g'; c++) {
            game.guess(c);
        }
        assertEquals(6, game.errorCount());
        assertEquals(HangmanGame.State.PLAYING, game.state());
        for (char c = 'h'; c <= 'k'; c++) {
            game.guess(c);
        }
        assertEquals(10, game.errorCount());
        assertEquals(HangmanGame.State.LOST, game.state());
    }

    @Test
    public void errorCountNeverExceedsACustomLimit() {
        HangmanGame game = new HangmanGame("a", 16);
        for (char c = 'b'; c <= 'z'; c++) {
            game.guess(c);
        }
        assertEquals(16, game.errorCount());
    }

    @Test
    public void defaultLimitIsStillSix() {
        assertEquals(6, new HangmanGame("a").maxErrors());
    }

    @Test
    public void wrongLettersListsOnlyMissesInGuessOrder() {
        HangmanGame game = new HangmanGame("cat");
        game.guess('z');
        game.guess('c');
        game.guess('q');
        assertEquals("zq", game.wrongLetters());
    }

    @Test
    public void hintRevealsAnUnguessedLetterWithoutCostingALife() {
        HangmanGame game = new HangmanGame("cat");
        char revealed = game.revealLetter();
        assertTrue(game.alreadyGuessed(revealed));
        assertEquals(0, game.errorCount());
        assertEquals("c__", game.maskedWord());
    }

    @Test
    public void hintSkipsLettersAlreadyGuessed() {
        HangmanGame game = new HangmanGame("cat");
        game.guess('c');
        assertEquals('a', game.revealLetter());
    }

    @Test
    public void hintCanFinishAWordAndWinIt() {
        HangmanGame game = new HangmanGame("ox");
        game.revealLetter();
        game.revealLetter();
        assertEquals(HangmanGame.State.WON, game.state());
        assertFalse(game.hasHiddenLetter());
    }

    @Test
    public void hintDoesNothingOnceTheGameIsOver() {
        HangmanGame game = new HangmanGame("a");
        for (char c = 'b'; c <= 'g'; c++) {
            game.guess(c);
        }
        assertEquals(HangmanGame.State.LOST, game.state());
        assertEquals(0, game.revealLetter());
    }

    @Test
    public void nonLetterCharactersAreNotTreatedAsHiddenLetters() {
        HangmanGame game = new HangmanGame("a-b");
        game.guess('a');
        game.guess('b');
        assertFalse(game.hasHiddenLetter());
    }

    @Test
    public void cyrillicLettersMustBeGuessed() {
        HangmanGame game = new HangmanGame("кошка");
        assertEquals("_____", game.maskedWord());
        assertTrue(game.guess('к'));
        assertEquals("к__к_", game.maskedWord());
    }

    @Test
    public void kanaMustBeGuessed() {
        // Kana are letters with no case. The old isLowerCase test revealed them for
        // free, which made a kana list unplayable.
        HangmanGame game = new HangmanGame("ねこ");
        assertEquals("__", game.maskedWord());
        assertTrue(game.guess('ね'));
        assertEquals("ね_", game.maskedWord());
    }

    @Test
    public void hanCharactersMustBeGuessed() {
        HangmanGame game = new HangmanGame("猫");
        assertEquals("_", game.maskedWord());
        game.guess('猫');
        assertEquals(HangmanGame.State.WON, game.state());
    }

    @Test
    public void digitsAreShownRatherThanGuessed() {
        HangmanGame game = new HangmanGame("covid-19");
        assertEquals("_____-19", game.maskedWord());
    }

    @Test
    public void guessIsCaseInsensitive() {
        HangmanGame game = new HangmanGame("cat");
        assertTrue(game.guess('C'));
        assertTrue(game.alreadyGuessed('c'));
        assertEquals("c__", game.maskedWord());
    }
}
