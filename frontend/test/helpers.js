// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Brian Lantz

import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { vi } from 'vitest'

const html = readFileSync(resolve(__dirname, '../index.html'), 'utf8')
const markup = html.slice(html.indexOf('<body>') + 6, html.indexOf('<script'))

export const CHOICES = {
  topics: [
    { id: 'star-trek', label: 'Star Trek', emoji: '🖖', characters: 100 },
    { id: 'marvel', label: 'Marvel <&">', emoji: '🦸', characters: 90 },
  ],
  levels: [
    { id: 'easy', label: 'Easy', characters: 5, choices: 4, hint: 'The best-known characters' },
    { id: 'hard', label: 'Hard', characters: 8, choices: 10, hint: 'Anyone in the library' },
  ],
}

/** Two characters of three clues each; the right names are the second and the first. */
export const ROUND = {
  topic: 'star-trek',
  level: 'easy',
  seed: 7,
  items: [
    {
      clues: ['I kept a pet targ.', 'I married a <Trill> scientist.', 'I was the first Klingon in Starfleet.'],
      choices: ['Spock', 'Worf', 'Data'],
      answer: 1,
      because: 'Worf was the first Klingon in Starfleet.',
    },
    {
      clues: ['My serial number is S 179.', 'I was betrothed as a child.', 'I am famed for my logic.'],
      choices: ['Spock <S>', 'Kirk', 'Bones & co'],
      answer: 0,
      because: 'Spock was a Human/Vulcan hybrid.',
    },
  ],
}

export const ROUND_URL = 'GET /api/round?topic=star-trek&level=easy'

/** A fetch Response stand-in. */
export function reply(body, { status = 200 } = {}) {
  return {
    ok: status >= 200 && status < 300,
    status,
    json: () => (body instanceof Error ? Promise.reject(body) : Promise.resolve(body)),
  }
}

/**
 * Fresh page + fresh module state, at the address "/" + search. `routes` maps "METHOD path" to a
 * reply, an Error (the fetch fails) or an array of those used in turn (the last one repeats).
 * /api/choices and the Star Trek easy round are answered unless a route says otherwise.
 */
export async function boot(routes = {}, search = '') {
  document.body.innerHTML = markup
  history.replaceState(null, '', `/${search}`)
  const all = { 'GET /api/choices': reply(CHOICES), [ROUND_URL]: reply(ROUND), ...routes }
  const turns = {}
  const fetchMock = vi.fn(async url => {
    const key = `GET ${url}`
    if (!(key in all)) throw new Error(`unexpected fetch ${key}`)
    let r = all[key]
    if (Array.isArray(r)) {
      turns[key] = turns[key] ?? 0
      r = r[Math.min(turns[key]++, r.length - 1)]
    }
    if (r instanceof Error) throw r
    return r
  })
  vi.stubGlobal('fetch', fetchMock)
  // jsdom has no scrolling.
  window.scrollTo = vi.fn()
  vi.resetModules()
  const app = await import('../src/app.js')
  await app.start()
  return { app, fetchMock }
}

export const $ = id => document.getElementById(id)
export const visible = id => !$(id).classList.contains('hidden')
export const text = id => $(id).textContent

/** Lets pending promise callbacks run. */
export const flush = async () => {
  for (let i = 0; i < 20; i++) await Promise.resolve()
}

/** The card of a character, by its number from 0. */
export const card = i => document.querySelector(`#items [data-item="${i}"]`)

/** A name's button: character i, name j. */
export const choice = (i, j) => card(i).querySelector(`[data-choice="${j}"]`)

/** A character's "Next clue" button. */
export const more = i => card(i).querySelector('.more')

/** The clues of a character that are shown. */
export const shown = i => [...card(i).querySelectorAll('.clue:not(.unseen)')].map(c => c.textContent)

/** What a character's card says it is worth, or got. */
export const says = i => card(i).querySelector('.item-worth').textContent

/** The classes that mark a character's names, in order: "right", "wrong" or "". */
export const marks = i =>
  [...card(i).querySelectorAll('.answer')].map(b => ['right', 'wrong'].find(c => b.classList.contains(c)) ?? '')

/** Starts the default round from the form. */
export async function make() {
  $('btn-make').click()
  await flush()
}
