// A real run of the app in a DOM, not just a parse.
// Run with:  cd web && npm install && npm test
import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { JSDOM } from 'jsdom';

const HERE = path.dirname(new URL(import.meta.url).pathname);

/** Serves the web directory to the app's fetch calls, straight off disk. */
function installFetch() {
  global.fetch = async (url) => {
    const file = path.join(HERE, String(url).replace(/^\.?\//, ''));
    if (!fs.existsSync(file)) {
      return { ok: false, status: 404, json: async () => ({}) };
    }
    const body = fs.readFileSync(file, 'utf8');
    return { ok: true, status: 200, json: async () => JSON.parse(body), text: async () => body };
  };
}

async function boot() {
  const html = fs.readFileSync(path.join(HERE, 'index.html'), 'utf8');
  const dom = new JSDOM(html, { url: 'https://example.test/', pretendToBeVisual: true });
  const { window } = dom;
  global.window = window;
  global.document = window.document;
  // node defines navigator as a getter-only global, so it has to be replaced
  // rather than assigned.
  Object.defineProperty(global, 'navigator', {
    value: window.navigator, configurable: true, writable: true,
  });
  global.localStorage = window.localStorage;
  global.SpeechSynthesisUtterance = class {};
  global.requestAnimationFrame = (fn) => setTimeout(fn, 0);
  global.addEventListener = window.addEventListener.bind(window);
  global.Audio = class { constructor() { this.volume = 1; } play() { return Promise.resolve(); } pause() {} };
  window.matchMedia = () => ({ matches: false, addEventListener() {}, removeEventListener() {} });
  installFetch();

  await import(`./app.js?cachebust=${Math.random()}`);
  // start() is async; let its fetches settle.
  for (let i = 0; i < 25; i++) await new Promise((r) => setTimeout(r, 10));
  return window.document;
}

test('the app starts, builds a keyboard and shows a word', async () => {
  const doc = await boot();
  const keys = doc.getElementById('keys').children;
  // 21 is a floor, not a target. The default sight list already uses 25 distinct
  // letters, so it is not padded; it is a small custom list that would be.
  assert.ok(keys.length >= 21, `expected at least 21 keys, got ${keys.length}`);
  assert.ok(keys.length <= 26, `expected no more than the alphabet, got ${keys.length}`);
  assert.match(doc.getElementById('word').textContent, /[_a-z]/);
  assert.match(doc.getElementById('status').textContent, /guesses left/);
});

test('clicking a key registers a guess', async () => {
  const doc = await boot();
  const before = doc.getElementById('status').textContent;
  const key = doc.getElementById('keys').children[0];
  key.dispatchEvent(new doc.defaultView.MouseEvent('click', { bubbles: true }));
  await new Promise((r) => setTimeout(r, 30));
  assert.equal(key.dataset.used, 'true', 'the key should be marked used');
  assert.ok(doc.getElementById('status').textContent !== before
    || doc.getElementById('word').textContent.includes(key.textContent));
});

test('a theme is applied to the custom properties', async () => {
  const doc = await boot();
  const bg = doc.documentElement.style.getPropertyValue('--bg');
  assert.match(bg, /^#[0-9a-fA-F]{6}$/, `--bg should be a colour, got "${bg}"`);
});

test('the settings screen lists the built-in word lists', async () => {
  const doc = await boot();
  const labels = doc.getElementById('list-picker').querySelectorAll('label');
  assert.ok(labels.length >= 7, `expected the built-in lists, got ${labels.length}`);
});

test('flash cards render a card', async () => {
  const doc = await boot();
  doc.getElementById('btn-cards').dispatchEvent(
    new doc.defaultView.MouseEvent('click', { bubbles: true }));
  await new Promise((r) => setTimeout(r, 120));
  assert.equal(doc.getElementById('view-cards').hidden, false);
  assert.ok(doc.getElementById('card-progress').textContent.includes('of'));
});

test('the theme button cycles to a different theme', async () => {
  const doc = await boot();
  const first = doc.documentElement.style.getPropertyValue('--bar');
  doc.getElementById('btn-theme').dispatchEvent(
    new doc.defaultView.MouseEvent('click', { bubbles: true }));
  await new Promise((r) => setTimeout(r, 30));
  assert.notEqual(doc.documentElement.style.getPropertyValue('--bar'), first);
});
