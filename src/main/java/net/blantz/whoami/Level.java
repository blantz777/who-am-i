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

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/** How hard a round is: how many characters, how many names to choose from, how well known. */
public enum Level {
  /** The best-known characters only, four names each. */
  EASY("Easy", 5, 4, 40, "The best-known characters"),
  /** Lesser-known characters too, six names each. */
  MEDIUM("Medium", 5, 6, 90, "Lesser-known characters too"),
  /** Every character the topic has, ten names each. */
  HARD("Hard", 8, 10, Integer.MAX_VALUE, "Anyone in the library");

  private final String label;
  private final int characters;
  private final int choices;
  private final int pool;
  private final String hint;

  Level(
      final String label,
      final int characters,
      final int choices,
      final int pool,
      final String hint) {
    this.label = label;
    this.characters = characters;
    this.choices = choices;
    this.pool = pool;
    this.hint = hint;
  }

  /** The level with this id ("easy"). */
  public static Optional<Level> of(final @Nullable String id) {
    return Arrays.stream(values()).filter(l -> l.id().equals(id)).findFirst();
  }

  public String id() {
    return name().toLowerCase(Locale.ROOT);
  }

  public String label() {
    return label;
  }

  /** How many characters a round has. */
  public int characters() {
    return characters;
  }

  /** How many names each character is chosen from, the right one among them. */
  public int choices() {
    return choices;
  }

  /** Characters are drawn from this many of the topic's best known. */
  public int pool() {
    return pool;
  }

  public String hint() {
    return hint;
  }
}
