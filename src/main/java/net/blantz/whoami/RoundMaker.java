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

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** Draws a round from a topic's riddles: which characters, and the other names beside each. */
public final class RoundMaker {

  private RoundMaker() {}

  /**
   * A round. The same topic, level, seed and riddles always make the same one.
   *
   * @param topic the topic's id
   * @param level how hard
   * @param seed what the drawing starts from
   * @param bank the topic's riddles, best-known character first, one per name
   * @return the round: fewer characters than the level asks when the bank is small, and fewer names
   *     to choose from when it has too few
   */
  public static Round make(
      final String topic, final Level level, final long seed, final List<Riddle> bank) {
    // The level is part of the draw, so the same seed is a different round at each level.
    final Random random = new Random(seed * 31 + level.id().hashCode());
    final List<Riddle> pool = new ArrayList<>(bank.subList(0, Math.min(level.pool(), bank.size())));
    Collections.shuffle(pool, random);
    final List<Round.Item> items = new ArrayList<>();
    for (final Riddle asked : pool.subList(0, Math.min(level.characters(), pool.size()))) {
      final List<String> choices = new ArrayList<>();
      choices.add(asked.name());
      choices.addAll(others(asked, bank, level.choices() - 1, random));
      Collections.shuffle(choices, random);
      items.add(
          new Round.Item(asked.clues(), choices, choices.indexOf(asked.name()), asked.fact()));
    }
    return new Round(topic, level.id(), seed, items);
  }

  /** Other characters' names to stand beside the right one. */
  private static List<String> others(
      final Riddle asked, final List<Riddle> bank, final int count, final Random random) {
    final List<String> names = new ArrayList<>();
    for (final Riddle r : bank) {
      if (!r.name().equals(asked.name())) names.add(r.name());
    }
    Collections.shuffle(names, random);
    return names.subList(0, Math.min(count, names.size()));
  }
}
