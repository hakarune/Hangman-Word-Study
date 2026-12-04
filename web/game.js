// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 hakarune
//
// The rules, with no DOM in sight. Kept separate from the interface so it can be
// tested with node, which is the only part of the web app that can be checked
// without a browser. These are the same rules as the Android HangmanGame; the
// port is a hundred lines, far less than bridging a shared runtime would cost.

/** Letters in rough order of use, for padding a small key set. */
const FILLER = 'etaoinshrdlcumwfgypbvkjxqz';

/** A letter is guessable if it is a letter - which includes kana, Han and Cyrillic. */
export function isGuessable(ch) {
  return /\p{L}/u.test(ch);
}

/**
 * The keys for a round: every letter the list uses, padded to `minimum`.
 *
 * A small custom list has few distinct letters, and with the guess count set
 * high that left more guesses than letters to spend them on - the round could
 * not be lost. Only Latin script is padded; a-z beside Cyrillic would be
 * nonsense.
 */
export function alphabetFor(words, minimum = 0) {
  const letters = new Set();
  for (const word of words) {
    for (const ch of word.toLowerCase()) {
      if (isGuessable(ch)) letters.add(ch);
    }
  }
  if (letters.size === 0) {
    for (let c = 97; c <= 122; c++) letters.add(String.fromCharCode(c));
  }
  const latin = [...letters].every((c) => c >= 'a' && c <= 'z');
  if (latin) {
    for (const c of FILLER) {
      if (letters.size >= minimum) break;
      letters.add(c);
    }
  }
  return [...letters].sort();
}

export class Game {
  /** @param {string} word @param {number} maxErrors */
  constructor(word, maxErrors) {
    this.word = String(word || '').toLowerCase();
    this.maxErrors = Math.max(1, maxErrors | 0);
    this.guessed = new Set();
    this.wrong = [];
  }

  /** Letters in the word that can actually be guessed at. */
  get targetLetters() {
    return new Set([...this.word].filter(isGuessable));
  }

  get errors() { return this.wrong.length; }
  get guessesLeft() { return Math.max(0, this.maxErrors - this.errors); }

  get won() {
    for (const ch of this.targetLetters) {
      if (!this.guessed.has(ch)) return false;
    }
    return true;
  }

  get lost() { return this.errors >= this.maxErrors; }
  get over() { return this.won || this.lost; }

  /** True when at least one letter is still hidden - what a hint needs. */
  get hasHiddenLetter() {
    for (const ch of this.targetLetters) {
      if (!this.guessed.has(ch)) return true;
    }
    return false;
  }

  alreadyGuessed(ch) { return this.guessed.has(ch); }

  /**
   * Plays a letter. Returns true if it was in the word. Repeats and anything
   * after the round has ended are ignored, and cost nothing.
   */
  guess(ch) {
    const letter = String(ch || '').toLowerCase();
    if (this.over || !letter || this.guessed.has(letter)) return false;
    this.guessed.add(letter);
    const hit = this.targetLetters.has(letter);
    if (!hit) this.wrong.push(letter);
    return hit;
  }

  /** Reveals a hidden letter without costing a guess. Returns it, or null. */
  revealLetter() {
    for (const ch of this.word) {
      if (isGuessable(ch) && !this.guessed.has(ch)) {
        this.guessed.add(ch);
        return ch;
      }
    }
    return null;
  }

  /** The word as it should be shown: hidden letters as underscores. */
  display() {
    return [...this.word]
      .map((ch) => (!isGuessable(ch) ? ch : this.guessed.has(ch) ? ch : '_'))
      .join(' ');
  }
}
