// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Brian Lantz

// Who Am I?'s page: pick a topic and a level, then guess each character from its clues. The clues
// come one at a time, the hardest first; a wrong guess or "Next clue" shows the next one, and the
// fewer clues a guess needs, the more points it gets. A round's address (topic, level, seed)
// brings the same round back.

const el = id => document.getElementById(id)

/**
 * A path of this app, from the folder its page is served in: "/api/round" at the top of a site,
 * "/whoami/api/round" behind a reverse proxy that serves the app under "/whoami/".
 */
export function api(path, base = document.baseURI) {
  const url = new URL(path, base)
  return url.pathname + url.search
}

function escHtml(s) {
  return String(s)
    .replace(/&/g, '&amp;').replace(/</g, '&lt;')
    .replace(/>/g, '&gt;').replace(/"/g, '&quot;')
}

async function getJson(path) {
  let res
  try {
    res = await fetch(api(path))
  } catch {
    throw new Error('The server can’t be reached. Try again in a moment.')
  }
  const body = await res.json().catch(() => ({}))
  if (!res.ok) throw new Error(body.error || `Something went wrong (${res.status}).`)
  return body
}

function showError(message) {
  el('error-box').textContent = message
  el('error-box').classList.remove('hidden')
}

function show(panel) {
  for (const p of ['form', 'round']) el(`panel-${p}`).classList.toggle('hidden', p !== panel)
}

// ── Choosing ─────────────────────────────────────────────────────────────────

let choices = { topics: [], levels: [] }
let topic = ''
let level = ''

function renderChoices() {
  el('topics').innerHTML = choices.topics.map(t =>
    `<button type="button" class="choice${t.id === topic ? ' selected' : ''}" data-id="${escHtml(t.id)}">` +
    `<span class="choice-emoji">${escHtml(t.emoji)}</span>${escHtml(t.label)}` +
    `<span class="choice-count">${t.characters} characters</span></button>`).join('')
  el('levels').innerHTML = choices.levels.map(l =>
    `<button type="button" class="choice${l.id === level ? ' selected' : ''}" data-id="${escHtml(l.id)}">` +
    `${escHtml(l.label)}</button>`).join('')
  const l = choices.levels.find(x => x.id === level)
  el('level-hint').textContent = l ? `${l.characters} characters, ${l.choices} names to choose from. ${l.hint}.` : ''
}

function choose(e, set) {
  const button = e.target.closest('.choice')
  if (!button) return
  set(button.dataset.id)
  renderChoices()
}

// ── The round ────────────────────────────────────────────────────────────────

let round = null
/**
 * How far each character is, by its number from 0: how many clues are shown, which names were
 * guessed wrongly, and its points once it is settled (null until then).
 */
let state = []

/** How many pieces of paper fall after a very good round, and how many colours they have. */
export const PIECES = 60
export const TINTS = 8

/** What a right guess gets: one point for every clue not needed, and one for the guess. */
export const worth = (clues, shown) => clues - shown + 1

/** "1 point", "3 points". */
export const points = n => `${n} ${n === 1 ? 'point' : 'points'}`

const settled = () => state.filter(s => s.points !== null).length
const score = () => state.reduce((sum, s) => sum + (s.points ?? 0), 0)
const most = () => round.items.reduce((sum, item) => sum + item.clues.length, 0)

function status() {
  el('status').textContent =
    `Round ${round.seed} · ${settled()} of ${round.items.length} guessed · ${score()} of ${most()} points`
}

/** What is said once every character is settled, by the points got out of all there were. */
export function verdict(got, all) {
  if (got * 5 >= all * 4) return { emoji: '🏆', title: 'A master of clues!' }
  if (got * 2 >= all) return { emoji: '🎉', title: 'Well done!' }
  return { emoji: '📚', title: 'Good try!' }
}

/** Where a finished round is told: above the characters, and again below them, over the buttons. */
const DONE = ['done', 'done-foot']

/** Every character is settled: says how it went, twice, and drops paper over the page for the best. */
function finished() {
  const got = score()
  const all = most()
  const said = verdict(got, all)
  for (const id of DONE) {
    el(`${id}-emoji`).textContent = said.emoji
    el(`${id}-title`).textContent = said.title
    el(`${id}-sub`).textContent = `You got ${got} of ${all} points.`
    el(id).classList.remove('hidden')
  }
  if (said.emoji !== '🏆') return
  // Spread by the piece's number, not by chance: across the page, a few at a time.
  el('confetti').innerHTML = Array.from({ length: PIECES }, (_, i) =>
    `<i data-tint="${i % TINTS}" style="left:${(i * 37) % 100}%;animation-delay:${(i % 12) * 70}ms;animation-duration:${1800 + (i % 7) * 220}ms"></i>`).join('')
}

/** A new round, or none: nothing is finished. */
function unfinished() {
  for (const id of DONE) el(id).classList.add('hidden')
  el('confetti').innerHTML = ''
}

/** One character's card as it stands. */
function cardHtml(i) {
  const item = round.items[i]
  const s = state[i]
  const over = s.points !== null
  const says = over ? points(s.points) : `Worth ${points(worth(item.clues.length, s.shown))}`
  return `<div class="item-head"><span class="item-title">Character ${i + 1}</span>` +
    `<span class="item-worth">${says}</span></div>` +
    `<ol class="clues">${item.clues.map((c, j) =>
      `<li class="clue${j < s.shown ? '' : ' unseen'}">${escHtml(c)}</li>`).join('')}</ol>` +
    `<button type="button" class="btn-outline more"${over || s.shown === item.clues.length ? ' disabled' : ''}>Next clue</button>` +
    `<div class="answers">${item.choices.map((c, j) => {
      const mark = over && j === item.answer ? ' right' : s.wrong.has(j) ? ' wrong' : ''
      return `<button type="button" class="answer${mark}" data-choice="${j}"${over || s.wrong.has(j) ? ' disabled' : ''}>${escHtml(c)}</button>`
    }).join('')}</div>` +
    `<div class="because${over ? '' : ' hidden'}">${escHtml(item.because)}</div>`
}

function renderCard(i) {
  el('items').querySelector(`[data-item="${i}"]`).innerHTML = cardHtml(i)
}

function renderRound() {
  const t = choices.topics.find(x => x.id === round.topic)
  const l = choices.levels.find(x => x.id === round.level)
  el('round-title').textContent = `${t.label} · ${l.label}`
  el('items').innerHTML = round.items.map((_, i) => `<li class="item" data-item="${i}">${cardHtml(i)}</li>`).join('')
  el('key').textContent =
    `Answers: ${round.items.map((item, i) => `${i + 1} ${item.choices[item.answer]}`).join(' · ')}`
  el('btn-answers').disabled = false
  status()
}

/** Settles a character with these points: every clue is shown, and the right name marked. */
function settle(i, got) {
  state[i].points = got
  state[i].shown = round.items[i].clues.length
  renderCard(i)
}

/** A click in a card: a guess, or the next clue. */
function act(e) {
  const card = e.target.closest('.item')
  const button = e.target.closest('button')
  if (!card || !button || button.disabled) return
  const i = Number(card.dataset.item)
  const item = round.items[i]
  const s = state[i]
  if (button.classList.contains('more')) {
    s.shown++
    renderCard(i)
  } else if (Number(button.dataset.choice) === item.answer) {
    settle(i, worth(item.clues.length, s.shown))
  } else if (s.shown === item.clues.length) {
    // Wrong with every clue shown: nothing is left to guess with.
    s.wrong.add(Number(button.dataset.choice))
    settle(i, 0)
  } else {
    s.wrong.add(Number(button.dataset.choice))
    s.shown++
    renderCard(i)
  }
  status()
  if (settled() === round.items.length) finished()
}

/** Shows the answers of the characters not yet settled; they get no points. */
function answers() {
  state.forEach((s, i) => {
    if (s.points === null) settle(i, 0)
  })
  el('btn-answers').disabled = true
  status()
  finished()
}

async function load(seed) {
  el('error-box').classList.add('hidden')
  const q = new URLSearchParams({ topic, level })
  if (seed) q.set('seed', seed)
  try {
    round = await getJson(`api/round?${q}`)
  } catch (e) {
    showError(e.message)
    show('form')
    return
  }
  state = round.items.map(() => ({ shown: 1, wrong: new Set(), points: null }))
  unfinished()
  renderRound()
  show('round')
  history.replaceState(null, '', `?topic=${round.topic}&level=${round.level}&seed=${round.seed}`)
  window.scrollTo(0, 0)
}

function change() {
  unfinished()
  show('form')
  history.replaceState(null, '', location.pathname)
}

export async function start() {
  el('topics').addEventListener('click', e => choose(e, id => { topic = id }))
  el('levels').addEventListener('click', e => choose(e, id => { level = id }))
  el('btn-make').addEventListener('click', () => load())
  el('btn-new').addEventListener('click', () => load())
  el('btn-again').addEventListener('click', () => load())
  el('btn-print').addEventListener('click', () => window.print())
  el('btn-answers').addEventListener('click', answers)
  el('btn-change').addEventListener('click', change)
  el('items').addEventListener('click', act)

  try {
    choices = await getJson('api/choices')
  } catch (e) {
    showError(e.message)
    return
  }
  const asked = new URLSearchParams(location.search)
  topic = asked.get('topic') || choices.topics[0].id
  level = asked.get('level') || choices.levels[0].id
  renderChoices()
  if (asked.get('topic')) await load(asked.get('seed'))
}
