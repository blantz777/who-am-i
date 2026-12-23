/*
 * Copyright (C) 2026 Brian Lantz
 *
 * This program is free software: you can redistribute it and/or modify it under
 * the terms of the GNU General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later
 * version.
 *
 * This program is distributed in the hope that it will be useful, but WITHOUT ANY
 * WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A
 * PARTICULAR PURPOSE. See the GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License along with
 * this program. If not, see <https://www.gnu.org/licenses/>.
 */
package net.blantz.whoami;

import java.util.List;

/**
 * A round.
 *
 * @param topic its topic's id
 * @param level its level's id
 * @param seed what it was drawn from: the same topic, level and seed make the same round
 * @param items its characters, in order
 */
public record Round(String topic, String level, long seed, List<Item> items) {

  /** A list that never changes. */
  public Round {
    items = List.copyOf(items);
  }

  /**
   * One character to guess.
   *
   * @param clues its clues, the hardest first
   * @param choices the names on offer
   * @param answer which of them is right, from 0
   * @param because a sentence of the article about the character
   */
  public record Item(List<String> clues, List<String> choices, int answer, String because) {

    /** Lists that never change. */
    public Item {
      clues = List.copyOf(clues);
      choices = List.copyOf(choices);
    }
  }
}
