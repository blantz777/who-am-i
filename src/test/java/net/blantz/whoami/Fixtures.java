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
import java.util.List;
import net.blantz.whoami.WhoAmIProperties.Topic;

/** Settings, topics and riddles for tests. */
final class Fixtures {

  static final Topic TREK = new Topic("star-trek", "Star Trek", "🖖", "memory-alpha");
  static final Topic WARS = new Topic("star-wars", "Star Wars", "🌌", "wookieepedia");
  static final Topic MARVEL = new Topic("marvel", "Marvel", "🦸", "marvel-database");

  private Fixtures() {}

  static WhoAmIProperties props() {
    return props(3);
  }

  /** Settings that ask for this many riddles. */
  static WhoAmIProperties props(final int riddles) {
    return new WhoAmIProperties(
        List.of(TREK, WARS, MARVEL),
        "http://x",
        "",
        "documents",
        2,
        50,
        riddles,
        4,
        List.of("birthday:"),
        List.of("Trekkie"),
        "http://x/ollama/node",
        "writer",
        32_768,
        "low",
        "checker",
        16_384,
        "false",
        5);
  }

  /** A character with two clues of its own. */
  static Riddle riddle(final String name) {
    return new Riddle(
        name,
        List.of("I am the first clue of " + name + ".", "My name is " + name + "."),
        name + " is this one.");
  }

  /** A bank of this many characters: P0, P1, ... */
  static List<Riddle> bank(final int people) {
    final List<Riddle> bank = new ArrayList<>();
    for (int i = 0; i < people; i++) bank.add(riddle("P" + i));
    return bank;
  }
}
