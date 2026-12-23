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
 * A character to guess, with its clues.
 *
 * @param name the answer: the character's name
 * @param clues what the character says about itself, the hardest clue first
 * @param fact a sentence of the article about the character, shown once it is guessed
 */
public record Riddle(String name, List<String> clues, String fact) {

  /** A list that never changes. */
  public Riddle {
    clues = List.copyOf(clues);
  }
}
