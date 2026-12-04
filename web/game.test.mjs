// Run with: node --test web/game.test.mjs
import test from 'node:test';
import assert from 'node:assert/strict';
import { Game, alphabetFor, isGuessable } from './game.js';

test('a correct guess costs nothing and a wrong one costs a life', () => {
  const g = new Game('cat', 6);
  assert.equal(g.guess('c'), true);
  assert.equal(g.errors, 0);
  assert.equal(g.guess('z'), false);
  assert.equal(g.errors, 1);
  assert.equal(g.guessesLeft, 5);
});

test('repeating a guess is free', () => {
  const g = new Game('cat', 6);
  g.guess('z'); g.guess('z'); g.guess('z');
  assert.equal(g.errors, 1);
});

test('the round is won when every letter is found', () => {
  const g = new Game('cat', 6);
  for (const c of 'cat') g.guess(c);
  assert.equal(g.won, true);
  assert.equal(g.over, true);
});

test('the round is lost at the error limit', () => {
  const g = new Game('cat', 2);
  g.guess('x'); g.guess('y');
  assert.equal(g.lost, true);
  assert.equal(g.guessesLeft, 0);
});

test('guesses after the end are ignored', () => {
  const g = new Game('cat', 1);
  g.guess('x');
  assert.equal(g.lost, true);
  g.guess('q');
  assert.equal(g.errors, 1);
});

test('a hint reveals a letter and costs nothing', () => {
  const g = new Game('cat', 6);
  assert.equal(g.revealLetter(), 'c');
  assert.equal(g.errors, 0);
  assert.equal(g.display(), 'c _ _');
});

test('punctuation shows through and is never guessable', () => {
  const g = new Game("bird's", 6);
  assert.equal(g.display(), "_ _ _ _ ' _");
  assert.equal(isGuessable("'"), false);
  for (const c of 'birds') g.guess(c);
  assert.equal(g.won, true);
});

test('non-Latin letters are guessable', () => {
  assert.equal(isGuessable('я'), true);
  assert.equal(isGuessable('猫'), true);
  assert.equal(isGuessable('ね'), true);
  const g = new Game('дом', 6);
  for (const c of 'дом') g.guess(c);
  assert.equal(g.won, true);
});

test('a small list is padded up to the minimum', () => {
  const words = ['said', 'what', 'this', 'they', 'me', 'for', 'of'];
  assert.ok(alphabetFor(words).length < 21);
  assert.equal(alphabetFor(words, 21).length, 21);
});

test('padding keeps every letter the list uses', () => {
  const padded = alphabetFor(['cat', 'dog'], 21);
  for (const c of alphabetFor(['cat', 'dog'])) assert.ok(padded.includes(c));
});

test('padding stops at the alphabet', () => {
  assert.equal(alphabetFor(['cat'], 40).length, 26);
});

test('non-Latin lists are not padded', () => {
  const cyrillic = ['слово', 'дом'];
  assert.equal(alphabetFor(cyrillic, 21).length, alphabetFor(cyrillic).length);
});
