// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 hakarune
//
// The interface. Rules live in game.js, which is tested separately; everything
// here is wiring, fetching and drawing.

import { Game, alphabetFor } from './game.js';

const $ = (id) => document.getElementById(id);
const MIN_KEYS = 21;

const state = {
  themes: [], theme: null, catalogue: [],
  bank: [], alphabet: [], game: null, hintsLeft: 1,
  defs: new Map(), loadedShards: new Set(),
  cards: [], cardIndex: 0, cardFlipped: false,
  audio: null, view: 'game',
};

/* ---------- preferences ------------------------------------------------- */

const prefs = {
  read(key, fallback) {
    try {
      const raw = localStorage.getItem('ws.' + key);
      return raw === null ? fallback : JSON.parse(raw);
    } catch { return fallback; }   // private mode, or a value from an older build
  },
  write(key, value) {
    try { localStorage.setItem('ws.' + key, JSON.stringify(value)); } catch { /* full or blocked */ }
  },
};

/* ---------- data -------------------------------------------------------- */

const getJSON = (path) => fetch(path).then((r) => {
  if (!r.ok) throw new Error(`${path}: ${r.status}`);
  return r.json();
});

/** Definitions are sharded by first letter; fetch a shard once, then remember it. */
async function definitionOf(word) {
  const first = word[0]?.toLowerCase() ?? '';
  const shard = first >= 'a' && first <= 'z' ? first : '_';
  if (!state.loadedShards.has(shard)) {
    state.loadedShards.add(shard);
    try {
      const data = await getJSON(`data/defs/${shard}.json`);
      for (const [k, v] of Object.entries(data)) state.defs.set(k, v);
    } catch { /* a missing shard just means no definition */ }
  }
  return state.defs.get(word) ?? null;
}

function customLists() { return prefs.read('custom', {}); }

async function wordsFor(id) {
  const custom = customLists();
  if (custom[id]) return custom[id].words.map((w) => w.word);
  return getJSON(`data/words/${id}.json`);
}

/** Every entry of the chosen lists, custom definitions included. */
async function entriesFor(ids) {
  const custom = customLists();
  const out = [];
  for (const id of ids) {
    if (custom[id]) {
      out.push(...custom[id].words);
    } else {
      for (const w of await wordsFor(id)) out.push({ word: w });
    }
  }
  return out;
}

/* ---------- themes ------------------------------------------------------ */

function applyTheme(theme) {
  state.theme = theme;
  const root = document.documentElement.style;
  root.setProperty('--bg', theme.bg);
  root.setProperty('--ink', theme.ink);
  root.setProperty('--bar', theme.bar);
  root.setProperty('--bar-icon', theme.barIcon);
  root.setProperty('--key-fill', theme.keyFill);
  root.setProperty('--key-fill-used', theme.keyFillUsed);
  root.setProperty('--key-stroke', theme.keyStroke);
  root.setProperty('--key-text', theme.keyText);
  root.setProperty('--key-text-used', theme.keyTextUsed);
  root.setProperty('--accent', theme.accent);
  document.querySelector('meta[name="theme-color"]')?.setAttribute('content', theme.bar);

  for (const [el, key] of [
    ['scene-backdrop', 'backdrop'], ['scene-frame', 'frame'],
    ['scene-left', 'decorLeft'], ['scene-right', 'decorRight'],
    ['card-backdrop', 'backdrop'], ['card-frame', 'frame'],
    ['card-left', 'decorLeft'], ['card-right', 'decorRight'],
  ]) {
    const node = $(el);
    if (theme[key]) node.src = `assets/${theme[key]}`;
    else node.removeAttribute('src');
  }
  prefs.write('theme', theme.id);
  placeWindows();
  $('opt-theme').value = theme.id;
}

/**
 * Put the figure and the card inside the frame's window.
 *
 * The window is given as fractions of the frame image, measured from the artwork
 * by the Android generator, so this is the same geometry the Android app uses.
 * Without a frame the window is the whole box.
 */
function placeWindows() {
  const insets = state.theme?.frameInsets;
  const FIT = 0.86;
  for (const [sceneId, innerId] of [['scene', 'figure-wrap'], ['card-scene', 'card-inner']]) {
    const scene = $(sceneId);
    const inner = $(innerId);
    if (!scene || !inner) continue;
    const w = scene.clientWidth, h = scene.clientHeight;
    if (!w || !h) continue;
    if (!state.theme?.frame || !insets) {
      Object.assign(inner.style, { left: '0px', top: '0px', width: `${w}px`, height: `${h}px` });
      continue;
    }
    // The frame image is object-fit: contain, then scaled by FIT.
    const img = $(sceneId === 'scene' ? 'scene-frame' : 'card-frame');
    const iw = img.naturalWidth || 1, ih = img.naturalHeight || 1;
    const s = Math.min(w / iw, h / ih) * FIT;
    const fw = iw * s, fh = ih * s;
    const fx = (w - fw) / 2, fy = (h - fh) / 2;
    const [l, t, r, b] = insets;
    Object.assign(inner.style, {
      left: `${fx + fw * l}px`, top: `${fy + fh * t}px`,
      width: `${fw * (1 - l - r)}px`, height: `${fh * (1 - t - b)}px`,
    });
  }
}

/* ---------- the figure -------------------------------------------------- */

/**
 * The gallows and figure, drawn in stages.
 *
 * Drawn here rather than ported from the Android robot: those are VectorDrawable
 * XML and the artwork is about to be replaced anyway. Strokes use currentColor so
 * every theme gets it for free.
 */
function drawFigure(errors, maxErrors, lost) {
  const parts = [
    '<line x1="10" y1="150" x2="70" y2="150"/>',
    '<line x1="30" y1="150" x2="30" y2="14"/>',
    '<line x1="30" y1="14" x2="82" y2="14"/>',
    '<line x1="82" y1="14" x2="82" y2="32"/>',
    '<circle cx="82" cy="46" r="14"/>',
    '<line x1="82" y1="60" x2="82" y2="104"/>',
    '<line x1="82" y1="72" x2="64" y2="90"/>',
    '<line x1="82" y1="72" x2="100" y2="90"/>',
    '<line x1="82" y1="104" x2="66" y2="132"/>',
    '<line x1="82" y1="104" x2="98" y2="132"/>',
    '<line x1="64" y1="90" x2="58" y2="96"/>',
    '<line x1="100" y1="90" x2="106" y2="96"/>',
    '<line x1="66" y1="132" x2="58" y2="136"/>',
    '<line x1="98" y1="132" x2="106" y2="136"/>',
    '<circle cx="77" cy="43" r="1.6" fill="currentColor"/>',
    '<circle cx="87" cy="43" r="1.6" fill="currentColor"/>',
  ];
  // Spread however many parts there are across however many guesses are allowed,
  // so 6 guesses and 16 both end with a complete figure.
  const shown = maxErrors <= 0 ? 0
    : Math.min(parts.length, Math.round((errors / maxErrors) * parts.length));
  let body = parts.slice(0, shown).join('');
  if (lost) {
    body += '<path d="M72 39 l6 6 M78 39 l-6 6 M86 39 l6 6 M92 39 l-6 6"/>'
         + '<path d="M75 54 q7 -6 14 0"/>';
  }
  $('figure').innerHTML =
    `<g fill="none" stroke="currentColor" stroke-width="3"
        stroke-linecap="round" stroke-linejoin="round">${body}</g>`;
}

/* ---------- the game ---------------------------------------------------- */

function selectedLists() {
  const chosen = prefs.read('lists', ['sight']);
  return chosen.length ? chosen : ['sight'];
}

async function loadBank() {
  const ids = selectedLists();
  const entries = await entriesFor(ids);
  state.bank = entries.filter((e) => e.word && e.word.trim());
  if (!state.bank.length) {
    toast('That list is empty.');
    return;
  }
  const columns = window.matchMedia('(min-width: 600px)').matches ? 9 : 7;
  const minimum = Math.ceil(MIN_KEYS / columns) * columns;
  state.alphabet = alphabetFor(state.bank.map((e) => e.word), minimum);
  buildKeys();
  newRound();
}

function buildKeys() {
  const host = $('keys');
  host.textContent = '';
  for (const letter of state.alphabet) {
    const b = document.createElement('button');
    b.textContent = letter;
    b.setAttribute('aria-label', `Guess ${letter}`);
    b.addEventListener('click', () => guess(letter));
    host.append(b);
  }
}

async function newRound() {
  if (!state.bank.length) return;
  const entry = state.bank[Math.floor(Math.random() * state.bank.length)];
  state.game = new Game(entry.word, Number(prefs.read('guesses', 16)));
  state.entry = entry;
  state.hintsLeft = 1;
  $('over').hidden = true;
  const clue = prefs.read('clue', true)
    ? entry.category || entry.definition || (await definitionOf(entry.word)) || ''
    : '';
  $('clue').textContent = clue;
  render();
}

function guess(letter) {
  if (!state.game || state.game.over) return;
  state.game.guess(letter);
  render();
}

async function render() {
  const g = state.game;
  if (!g) return;
  $('word').textContent = g.display();
  $('wrong').textContent = g.wrong.join(' ');
  $('status').textContent = g.over ? '' : `${g.guessesLeft} guesses left`;
  drawFigure(g.errors, g.maxErrors, g.lost);

  for (const b of $('keys').children) {
    b.dataset.used = String(g.alreadyGuessed(b.textContent));
  }
  const hint = $('btn-hint');
  hint.dataset.spent = String(!(state.hintsLeft > 0 && g.hasHiddenLetter) || g.over);
  hint.hidden = g.over;
  $('btn-speak').hidden = g.over || !('speechSynthesis' in window);

  if (g.over) {
    $('over').hidden = false;
    $('over-text').textContent = g.won ? 'Correct' : g.word.toUpperCase();
    const def = state.entry?.definition || (await definitionOf(g.word));
    $('over-def').textContent = def || '';
    $('btn-again').focus({ preventScroll: true });
  }
}

/* ---------- speech and music -------------------------------------------- */

/** Picks a voice from the script, so Cyrillic is not read with an English voice. */
function localeFor(text) {
  if (/[Ѐ-ӿ]/.test(text)) return 'ru-RU';
  if (/[぀-ヿ]/.test(text)) return 'ja-JP';
  if (/[一-鿿]/.test(text)) return 'zh-CN';
  if (/[가-힯]/.test(text)) return 'ko-KR';
  return navigator.language || 'en-US';
}

function say(text) {
  if (!text || !('speechSynthesis' in window) || !prefs.read('tts', true)) return;
  try {
    speechSynthesis.cancel();
    const u = new SpeechSynthesisUtterance(text);
    u.lang = localeFor(text);
    duck(true);
    u.onend = u.onerror = () => duck(false);
    speechSynthesis.speak(u);
  } catch { /* no engine; speech is a convenience */ }
}

function duck(on) {
  if (state.audio) state.audio.volume = baseVolume() * (on ? 0.18 : 1);
}
const baseVolume = () => Number(prefs.read('volume', 35)) / 100;

function applyMusic() {
  const on = prefs.read('music', false);
  $('btn-music').setAttribute('aria-pressed', String(on));
  if (!on) {
    state.audio?.pause();
    return;
  }
  if (!state.audio) {
    state.audio = new Audio('assets/music_calm.ogg');
    state.audio.loop = true;
  }
  state.audio.volume = baseVolume();
  // Browsers refuse audio until the page has been interacted with; a rejected
  // play() is normal on load, not an error worth showing anyone.
  state.audio.play().catch(() => {});
}

/* ---------- flash cards -------------------------------------------------- */

async function openCards() {
  show('cards');
  const entries = await entriesFor(selectedLists());
  state.cards = entries.filter((e) => e.word);
  if (prefs.read('shuffle', true)) {
    for (let i = state.cards.length - 1; i > 0; i--) {
      const j = Math.floor(Math.random() * (i + 1));
      [state.cards[i], state.cards[j]] = [state.cards[j], state.cards[i]];
    }
  }
  state.cardIndex = 0;
  state.cardFlipped = false;
  renderCard();
}

async function renderCard() {
  const card = state.cards[state.cardIndex];
  const wordFirst = prefs.read('wordFirst', true);
  $('card-direction').textContent = wordFirst ? 'Word first' : 'Meaning first';
  if (!card) {
    $('card-front').textContent = 'No cards in this list.';
    $('card-back').textContent = '';
    $('card-progress').textContent = '';
    return;
  }
  const back = card.definition || card.category || (await definitionOf(card.word))
    || 'No meaning recorded';
  $('card-progress').textContent = `${state.cardIndex + 1} of ${state.cards.length}`;
  $('card-front').textContent = wordFirst ? card.word : back;
  $('card-back').textContent = state.cardFlipped
    ? (wordFirst ? back : card.word) : 'Tap Show';
  $('card-flip').textContent = state.cardFlipped ? 'Hide' : 'Show';
  placeWindows();
}

function moveCard(delta) {
  if (!state.cards.length) return;
  state.cardIndex = (state.cardIndex + delta + state.cards.length) % state.cards.length;
  state.cardFlipped = false;
  renderCard();
}

/* ---------- lists -------------------------------------------------------- */

function renderPickers() {
  const chosen = new Set(selectedLists());
  const custom = customLists();
  const build = (host, items) => {
    host.textContent = '';
    for (const item of items) {
      const label = document.createElement('label');
      const box = document.createElement('input');
      box.type = 'checkbox';
      box.checked = chosen.has(item.id);
      box.addEventListener('change', () => {
        const next = new Set(selectedLists());
        box.checked ? next.add(item.id) : next.delete(item.id);
        if (!next.size) { box.checked = true; toast('Keep at least one list.'); return; }
        prefs.write('lists', [...next]);
        loadBank();
      });
      label.append(box, `${item.label} (${item.count})`);
      host.append(label);
    }
  };
  build($('list-picker'), state.catalogue);
  build($('custom-lists'), Object.values(custom).map((l) => ({
    id: l.id, label: l.name, count: l.words.length,
  })));
  if (!Object.keys(custom).length) {
    $('custom-lists').innerHTML = '<p class="help">None yet.</p>';
  }
}

/**
 * Reads a CSV with a header row, or a plain word-per-line list.
 *
 * The header is what settles what a comma means. Without one, a line with a
 * comma is a word and its meaning, which is the common case; this is the same
 * rule the Android importer follows.
 */
export function parseList(text) {
  const lines = text.split(/\r?\n/).map((l) => l.trim()).filter((l) => l && !l.startsWith('#'));
  if (!lines.length) return [];
  const split = (line) => {
    const out = []; let cur = ''; let quoted = false;
    for (let i = 0; i < line.length; i++) {
      const c = line[i];
      if (c === '"') {
        if (quoted && line[i + 1] === '"') { cur += '"'; i++; } else quoted = !quoted;
      } else if (c === ',' && !quoted) { out.push(cur); cur = ''; } else cur += c;
    }
    out.push(cur);
    return out.map((s) => s.trim());
  };
  const head = split(lines[0]).map((h) => h.toLowerCase());
  const known = ['word', 'definition', 'category', 'meaning', 'hint'];
  const hasHeader = head.some((h) => known.includes(h));
  const cols = hasHeader ? head : ['word', 'definition'];
  const rows = hasHeader ? lines.slice(1) : lines;
  const out = [];
  for (const line of rows) {
    const cells = split(line);
    const entry = { word: '', definition: '', category: '' };
    cols.forEach((col, i) => {
      const v = cells[i] ?? '';
      if (col === 'word') entry.word = v;
      else if (col === 'category') entry.category = v;
      else if (col === 'definition' || col === 'meaning' || col === 'hint') entry.definition = v;
    });
    if (entry.word) out.push(entry);
  }
  return out;
}

function importFile(file) {
  const reader = new FileReader();
  reader.onload = () => {
    const words = parseList(String(reader.result));
    if (!words.length) { toast('No words found in that file.'); return; }
    const id = `custom_${Date.now().toString(36)}`;
    const custom = customLists();
    custom[id] = { id, name: file.name.replace(/\.[^.]+$/, ''), words };
    prefs.write('custom', custom);
    prefs.write('lists', [...new Set([...selectedLists(), id])]);
    renderPickers();
    loadBank();
    toast(`Imported ${words.length} words.`);
  };
  reader.readAsText(file);
}

function exportSelected() {
  entriesFor(selectedLists()).then((entries) => {
    const esc = (s) => (/[",\n]/.test(s ?? '') ? `"${String(s).replace(/"/g, '""')}"` : (s ?? ''));
    const body = 'word,definition,category\n'
      + entries.map((e) => [esc(e.word), esc(e.definition), esc(e.category)].join(',')).join('\n');
    const url = URL.createObjectURL(new Blob([body], { type: 'text/csv' }));
    const a = document.createElement('a');
    a.href = url; a.download = 'word-study.csv';
    a.click();
    URL.revokeObjectURL(url);
  });
}

/* ---------- shell -------------------------------------------------------- */

function show(view) {
  state.view = view;
  for (const v of ['game', 'cards', 'settings']) $(`view-${v}`).hidden = v !== view;
  requestAnimationFrame(placeWindows);
}

let toastTimer;
function toast(message) {
  const el = $('toast');
  el.textContent = message;
  el.hidden = false;
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => { el.hidden = true; }, 2600);
}

function bind() {
  $('btn-theme').addEventListener('click', () => {
    const i = state.themes.findIndex((t) => t.id === state.theme?.id);
    const next = state.themes[(i + 1) % state.themes.length];
    applyTheme(next);
    toast(`Theme: ${next.label}`);
  });
  $('btn-music').addEventListener('click', () => {
    prefs.write('music', !prefs.read('music', false));
    $('opt-music').checked = prefs.read('music', false);
    applyMusic();
  });
  $('btn-cards').addEventListener('click', () =>
    show(state.view === 'cards' ? 'game' : 'cards') || (state.view === 'cards' && openCards()));
  $('btn-settings').addEventListener('click', () =>
    show(state.view === 'settings' ? 'game' : 'settings'));

  $('btn-hint').addEventListener('click', () => {
    if (state.hintsLeft <= 0 || !state.game || state.game.over) return;
    if (state.game.revealLetter()) { state.hintsLeft--; render(); }
  });
  $('btn-speak').addEventListener('click', () => say(state.entry?.word));
  $('btn-again').addEventListener('click', newRound);

  $('card-next').addEventListener('click', () => moveCard(1));
  $('card-prev').addEventListener('click', () => moveCard(-1));
  $('card-flip').addEventListener('click', () => {
    state.cardFlipped = !state.cardFlipped; renderCard();
  });
  $('card-direction').addEventListener('click', () => {
    prefs.write('wordFirst', !prefs.read('wordFirst', true));
    state.cardFlipped = false; renderCard();
  });
  $('card-speak').addEventListener('click', () => say(state.cards[state.cardIndex]?.word));

  $('import').addEventListener('change', (e) => {
    const file = e.target.files?.[0];
    if (file) importFile(file);
    e.target.value = '';
  });
  $('export').addEventListener('click', exportSelected);

  const option = (id, key, fallback, after) => {
    const el = $(id);
    const isCheck = el.type === 'checkbox';
    const value = prefs.read(key, fallback);
    if (isCheck) el.checked = value; else el.value = value;
    el.addEventListener('change', () => {
      prefs.write(key, isCheck ? el.checked : el.value);
      after?.();
    });
  };
  option('opt-guesses', 'guesses', 16, newRound);
  option('opt-clue', 'clue', true, newRound);
  option('opt-tts', 'tts', true);
  option('opt-music', 'music', false, applyMusic);
  option('opt-volume', 'volume', 35, () => { if (state.audio) state.audio.volume = baseVolume(); });
  option('opt-shuffle', 'shuffle', true);
  $('opt-theme').addEventListener('change', () => {
    const t = state.themes.find((x) => x.id === $('opt-theme').value);
    if (t) applyTheme(t);
  });

  document.addEventListener('keydown', (e) => {
    if (state.view !== 'game' || e.metaKey || e.ctrlKey || e.altKey) return;
    if (e.key === 'Enter' && state.game?.over) { newRound(); return; }
    const k = e.key.toLowerCase();
    if (state.alphabet.includes(k)) guess(k);
  });
  addEventListener('resize', placeWindows);
  for (const img of document.querySelectorAll('.frame')) {
    img.addEventListener('load', placeWindows);
  }
}

async function start() {
  bind();
  const [themes, catalogue, meta] = await Promise.all([
    getJSON('data/themes.json'), getJSON('data/lists.json'), getJSON('data/meta.json'),
  ]);
  state.themes = themes;
  state.catalogue = catalogue;
  $('about').textContent =
    `${meta.lists} built-in lists, ${meta.words.toLocaleString()} words, `
    + `${meta.definitions.toLocaleString()} definitions. Works offline once loaded.`;

  $('opt-theme').innerHTML = themes
    .map((t) => `<option value="${t.id}">${t.label}</option>`).join('');
  const saved = prefs.read('theme', 'light');
  applyTheme(themes.find((t) => t.id === saved) ?? themes[0]);

  renderPickers();
  applyMusic();
  await loadBank();

  if ('serviceWorker' in navigator) {
    navigator.serviceWorker.register('sw.js').catch(() => {});
  }
}

start().catch((err) => {
  document.body.insertAdjacentHTML('afterbegin',
    `<p class="help" style="padding:12px">Could not start: ${err.message}</p>`);
});
