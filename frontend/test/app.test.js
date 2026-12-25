// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Brian Lantz

import { describe, expect, it, vi } from 'vitest'
import { $, CHOICES, ROUND, ROUND_URL, boot, card, choice, flush, make, marks, more, reply, says, shown, text, visible } from './helpers.js'

describe('the form', () => {
  it('offers the topics and levels, the first of each chosen', async () => {
    await boot()
    expect([...$('topics').children].map(b => b.textContent)).toEqual(['🖖Star Trek100 characters', '🦸Marvel <&">90 characters'])
    expect($('topics').querySelector('.selected').dataset.id).toBe('star-trek')
    expect($('levels').querySelector('.selected').dataset.id).toBe('easy')
    expect(text('level-hint')).toBe('5 characters, 4 names to choose from. The best-known characters.')
    expect(visible('panel-form')).toBe(true)
    expect(visible('panel-round')).toBe(false)
  })

  it('takes another topic and level', async () => {
    const { fetchMock } = await boot({ 'GET /api/round?topic=marvel&level=hard': reply({ ...ROUND, topic: 'marvel', level: 'hard' }) })
    $('topics').querySelector('[data-id="marvel"] .choice-emoji').click()
    $('levels').querySelector('[data-id="hard"]').click()
    $('topics').click() // between the buttons: nothing changes
    expect($('topics').querySelector('.selected').dataset.id).toBe('marvel')
    expect(text('level-hint')).toBe('8 characters, 10 names to choose from. Anyone in the library.')
    await make()
    expect(fetchMock).toHaveBeenLastCalledWith('/api/round?topic=marvel&level=hard')
    expect(text('round-title')).toBe('Marvel <&"> · Hard')
  })

  it('says so when the server can’t be reached', async () => {
    await boot({ 'GET /api/choices': new Error('offline') })
    expect(text('error-box')).toBe('The server can’t be reached. Try again in a moment.')
    expect(visible('error-box')).toBe(true)
    expect($('topics').children).toHaveLength(0)
  })

  it('shows the server’s own error, or its status', async () => {
    await boot({ [ROUND_URL]: [reply({ error: 'Too few characters.' }, { status: 503 }), reply(new Error('not json'), { status: 500 }), reply(ROUND)] })
    await make()
    expect(text('error-box')).toBe('Too few characters.')
    expect(visible('panel-form')).toBe(true)
    await make()
    expect(text('error-box')).toBe('Something went wrong (500).')
    await make()
    expect(visible('error-box')).toBe(false)
    expect(visible('panel-round')).toBe(true)
  })

  it('finds its API under the folder the page is served in', async () => {
    const { app } = await boot()
    expect(app.api('api/round?topic=a', 'https://www.example.net/whoami/')).toBe('/whoami/api/round?topic=a')
    expect(app.api('api/choices')).toBe('/api/choices')
  })
})

describe('a round', () => {
  it('shows each character’s first clue, its names and the round’s address', async () => {
    await boot()
    await make()
    expect(visible('panel-round')).toBe(true)
    expect(visible('panel-form')).toBe(false)
    expect(text('round-title')).toBe('Star Trek · Easy')
    expect(text('status')).toBe('Round 7 · 0 of 2 guessed · 0 of 6 points')
    expect($('items').children).toHaveLength(2)
    expect(card(0).querySelector('.item-title').textContent).toBe('Character 1')
    expect(card(1).querySelector('.item-title').textContent).toBe('Character 2')
    expect(shown(0)).toEqual(['I kept a pet targ.'])
    expect(card(0).querySelectorAll('.clue')).toHaveLength(3)
    expect(says(0)).toBe('Worth 3 points')
    expect([...card(0).querySelectorAll('.answer')].map(b => b.textContent)).toEqual(['Spock', 'Worf', 'Data'])
    // What the server sends is shown as text, never as markup.
    expect(choice(1, 0).textContent).toBe('Spock <S>')
    expect(choice(1, 2).textContent).toBe('Bones & co')
    expect(card(0).querySelector('.because').classList.contains('hidden')).toBe(true)
    expect(more(0).disabled).toBe(false)
    expect(location.search).toBe('?topic=star-trek&level=easy&seed=7')
    expect(window.scrollTo).toHaveBeenCalledWith(0, 0)
    expect(visible('done')).toBe(false)
  })

  it('comes back from its address', async () => {
    const { fetchMock } = await boot(
      { 'GET /api/round?topic=marvel&level=hard&seed=42': reply({ ...ROUND, topic: 'marvel', level: 'hard', seed: 42 }) },
      '?topic=marvel&level=hard&seed=42')
    expect(fetchMock).toHaveBeenLastCalledWith('/api/round?topic=marvel&level=hard&seed=42')
    expect(text('status')).toBe('Round 42 · 0 of 2 guessed · 0 of 6 points')
    expect($('topics').querySelector('.selected').dataset.id).toBe('marvel')
    expect($('levels').querySelector('.selected').dataset.id).toBe('hard')
  })

  it('an address with a topic only gets the first level and a new seed', async () => {
    const { fetchMock } = await boot({}, '?topic=star-trek')
    expect(fetchMock).toHaveBeenLastCalledWith('/api/round?topic=star-trek&level=easy')
    expect(visible('panel-round')).toBe(true)
  })

  it('an address with a level only stays on the form with that level chosen', async () => {
    const { fetchMock } = await boot({}, '?level=hard')
    expect(fetchMock).toHaveBeenCalledTimes(1)
    expect($('levels').querySelector('.selected').dataset.id).toBe('hard')
    expect(visible('panel-form')).toBe(true)
  })

  it('prints its answers in a line for the foot of the page', async () => {
    await boot()
    await make()
    expect(text('key')).toBe('Answers: 1 Worf · 2 Spock <S>')
    const print = vi.spyOn(window, 'print').mockImplementation(() => {})
    $('btn-print').click()
    expect(print).toHaveBeenCalledTimes(1)
  })
})

describe('guessing', () => {
  it('the next clue is shown when asked for, and a guess is worth one point less', async () => {
    await boot()
    await make()
    more(0).click()
    expect(shown(0)).toEqual(['I kept a pet targ.', 'I married a <Trill> scientist.'])
    expect(says(0)).toBe('Worth 2 points')
    expect(more(0).disabled).toBe(false)
    more(0).click()
    expect(shown(0)).toHaveLength(3)
    expect(says(0)).toBe('Worth 1 point')
    // No clue is left to ask for.
    expect(more(0).disabled).toBe(true)
    more(0).click()
    more(0).dispatchEvent(new MouseEvent('click', { bubbles: true }))
    expect(shown(0)).toHaveLength(3)
    expect(shown(1)).toHaveLength(1)
    expect(text('status')).toBe('Round 7 · 0 of 2 guessed · 0 of 6 points')
  })

  it('a right guess on the first clue gets every point, and shows the rest', async () => {
    await boot()
    await make()
    choice(0, 1).click()
    expect(marks(0)).toEqual(['', 'right', ''])
    expect(says(0)).toBe('3 points')
    expect(shown(0)).toHaveLength(3)
    expect(card(0).querySelector('.because').textContent).toBe('Worf was the first Klingon in Starfleet.')
    expect(card(0).querySelector('.because').classList.contains('hidden')).toBe(false)
    expect([...card(0).querySelectorAll('button')].every(b => b.disabled)).toBe(true)
    expect(text('status')).toBe('Round 7 · 1 of 2 guessed · 3 of 6 points')
    expect(marks(1)).toEqual(['', '', ''])
    expect(visible('done')).toBe(false)
  })

  it('a wrong guess is crossed out and shows the next clue', async () => {
    await boot()
    await make()
    choice(0, 2).click()
    expect(marks(0)).toEqual(['', '', 'wrong'])
    expect(choice(0, 2).disabled).toBe(true)
    expect(choice(0, 0).disabled).toBe(false)
    expect(shown(0)).toHaveLength(2)
    expect(says(0)).toBe('Worth 2 points')
    expect(card(0).querySelector('.because').classList.contains('hidden')).toBe(true)
    expect(text('status')).toBe('Round 7 · 0 of 2 guessed · 0 of 6 points')
    // The same wrong name can't be guessed again.
    choice(0, 2).click()
    expect(shown(0)).toHaveLength(2)
    choice(0, 1).click()
    expect(marks(0)).toEqual(['', 'right', 'wrong'])
    expect(says(0)).toBe('2 points')
  })

  it('a right guess on the last clue gets one point', async () => {
    await boot()
    await make()
    more(0).click()
    more(0).click()
    choice(0, 1).click()
    expect(says(0)).toBe('1 point')
    expect(text('status')).toBe('Round 7 · 1 of 2 guessed · 1 of 6 points')
  })

  it('a wrong guess on the last clue settles the character with no points', async () => {
    await boot()
    await make()
    choice(0, 0).click()
    choice(0, 2).click()
    expect(shown(0)).toHaveLength(3)
    expect(says(0)).toBe('Worth 1 point')
    more(1).click()
    more(1).click()
    choice(1, 1).click()
    expect(marks(1)).toEqual(['right', 'wrong', ''])
    expect(says(1)).toBe('0 points')
    expect(card(1).querySelector('.because').classList.contains('hidden')).toBe(false)
    expect(text('status')).toBe('Round 7 · 1 of 2 guessed · 0 of 6 points')
  })

  it('a character is settled once, and only buttons do anything', async () => {
    await boot()
    await make()
    choice(0, 1).click()
    choice(0, 0).click()
    choice(0, 1).dispatchEvent(new MouseEvent('click', { bubbles: true }))
    card(0).querySelector('.clue').click() // not on a button: nothing happens
    $('items').click() // between the cards: nothing happens
    expect(marks(0)).toEqual(['', 'right', ''])
    expect(text('status')).toBe('Round 7 · 1 of 2 guessed · 3 of 6 points')
  })

  it('nearly every point is a master’s round, with paper falling', async () => {
    const { app } = await boot()
    await make()
    choice(0, 1).click()
    expect(visible('done')).toBe(false)
    expect(visible('done-foot')).toBe(false)
    more(1).click()
    choice(1, 0).click()
    expect(visible('done')).toBe(true)
    expect(text('done-emoji')).toBe('🏆')
    expect(text('done-title')).toBe('A master of clues!')
    expect(text('done-sub')).toBe('You got 5 of 6 points.')
    // The same again at the foot, between the characters and the buttons
    expect(visible('done-foot')).toBe(true)
    expect(text('done-foot-emoji')).toBe('🏆')
    expect(text('done-foot-title')).toBe('A master of clues!')
    expect(text('done-foot-sub')).toBe('You got 5 of 6 points.')
    expect($('done-foot').previousElementSibling.id).toBe('key')
    expect($('done-foot').nextElementSibling.className).toBe('action-row')
    const paper = [...$('confetti').children]
    expect(paper).toHaveLength(app.PIECES)
    expect(paper[9].dataset.tint).toBe('1')
    expect(paper[3].style.left).toBe('11%')
    expect(paper[13].style.animationDelay).toBe('70ms')
    expect(paper[8].style.animationDuration).toBe('2020ms')
  })

  it('half the points is well done, without paper', async () => {
    await boot()
    await make()
    choice(0, 1).click()
    choice(1, 1).click()
    choice(1, 2).click()
    more(1).click()
    expect(shown(1)).toHaveLength(3)
    $('btn-answers').click()
    expect(text('done-emoji')).toBe('🎉')
    expect(text('done-title')).toBe('Well done!')
    expect(text('done-sub')).toBe('You got 3 of 6 points.')
    expect($('confetti').children).toHaveLength(0)
  })

  it('says how a score reads: four fifths or more, half or more, less', async () => {
    const { app } = await boot()
    expect(app.verdict(10, 10).title).toBe('A master of clues!')
    expect(app.verdict(8, 10).title).toBe('A master of clues!')
    expect(app.verdict(7, 10).title).toBe('Well done!')
    expect(app.verdict(5, 10).title).toBe('Well done!')
    expect(app.verdict(4, 10)).toEqual({ emoji: '📚', title: 'Good try!' })
    expect(app.verdict(0, 3).title).toBe('Good try!')
    expect(app.worth(5, 1)).toBe(5)
    expect(app.worth(5, 5)).toBe(1)
    expect(app.points(0) + ', ' + app.points(1) + ', ' + app.points(2)).toBe('0 points, 1 point, 2 points')
  })

  it('shows the answers of the characters left, which get no points', async () => {
    await boot()
    await make()
    more(0).click()
    choice(0, 1).click()
    $('btn-answers').click()
    expect(marks(0)).toEqual(['', 'right', ''])
    expect(marks(1)).toEqual(['right', '', ''])
    expect(shown(1)).toHaveLength(3)
    expect(says(0)).toBe('2 points')
    expect(says(1)).toBe('0 points')
    expect(card(1).querySelector('.because').textContent).toBe('Spock was a Human/Vulcan hybrid.')
    expect($('btn-answers').disabled).toBe(true)
    expect(text('status')).toBe('Round 7 · 2 of 2 guessed · 2 of 6 points')
    expect(text('done-title')).toBe('Good try!')
    expect(text('done-sub')).toBe('You got 2 of 6 points.')
  })
})

describe('moving on', () => {
  it('a new round starts with nothing guessed', async () => {
    const { fetchMock } = await boot({ [ROUND_URL]: [reply(ROUND), reply({ ...ROUND, seed: 8 })] })
    await make()
    choice(0, 1).click()
    choice(1, 0).click()
    $('btn-again').click()
    await flush()
    expect(fetchMock).toHaveBeenLastCalledWith('/api/round?topic=star-trek&level=easy')
    expect(text('status')).toBe('Round 8 · 0 of 2 guessed · 0 of 6 points')
    expect(visible('done')).toBe(false)
    expect(visible('done-foot')).toBe(false)
    expect($('confetti').children).toHaveLength(0)
    expect($('btn-answers').disabled).toBe(false)
    expect(marks(0)).toEqual(['', '', ''])
    expect(shown(0)).toHaveLength(1)
    expect(location.search).toBe('?topic=star-trek&level=easy&seed=8')

    $('btn-new').click()
    await flush()
    expect(fetchMock).toHaveBeenCalledTimes(4)
  })

  it('changing the topic goes back to the form and clears the address', async () => {
    await boot()
    await make()
    choice(0, 1).click()
    choice(1, 0).click()
    $('btn-change').click()
    expect(visible('panel-form')).toBe(true)
    expect(visible('panel-round')).toBe(false)
    expect(visible('done')).toBe(false)
    expect(visible('done-foot')).toBe(false)
    expect($('confetti').children).toHaveLength(0)
    expect(location.search).toBe('')
    expect(CHOICES.topics).toHaveLength(2)
  })
})
