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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.LongSupplier;
import net.blantz.whoami.WhoAmIProperties.Topic;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The page's API: the topics and levels on offer, and a round. */
@RestController
@RequestMapping("/api")
public class RoundController {

  /** A topic with fewer characters than this makes no round. */
  static final int MIN_RIDDLES = 4;

  static final long MAX_SEED = 1_000_000;

  private final WhoAmIProperties props;
  private final RiddleBank bank;
  private final LongSupplier seeds;

  @Autowired
  public RoundController(final WhoAmIProperties props, final RiddleBank bank) {
    this(props, bank, () -> ThreadLocalRandom.current().nextLong(1, MAX_SEED));
  }

  RoundController(final WhoAmIProperties props, final RiddleBank bank, final LongSupplier seeds) {
    this.props = props;
    this.bank = bank;
    this.seeds = seeds;
  }

  /** What the page offers: the topics and the levels. */
  @GetMapping("/choices")
  public Map<String, Object> choices() {
    final Map<String, Object> view = new LinkedHashMap<>();
    view.put(
        "topics",
        props.topics().stream()
            .map(
                t ->
                    Map.of(
                        "id", t.id(),
                        "label", t.label(),
                        "emoji", t.emoji(),
                        "characters", bank.riddles(t.id()).size()))
            .toList());
    view.put(
        "levels",
        Arrays.stream(Level.values())
            .map(
                l ->
                    Map.of(
                        "id", l.id(),
                        "label", l.label(),
                        "characters", l.characters(),
                        "choices", l.choices(),
                        "hint", l.hint()))
            .toList());
    return view;
  }

  /**
   * A round. The same topic, level and seed give the same round for as long as the topic's riddles
   * stay the same; without a seed a new one is drawn.
   */
  @GetMapping("/round")
  public ResponseEntity<Object> round(
      @RequestParam(required = false) final @Nullable String topic,
      @RequestParam(required = false) final @Nullable String level,
      @RequestParam(required = false) final @Nullable Long seed) {
    final Optional<Topic> chosen = props.topic(topic);
    final Optional<Level> hard = Level.of(level);
    if (chosen.isEmpty() || hard.isEmpty()) {
      return error(HttpStatus.NOT_FOUND, "There is no such topic or level.");
    }
    final List<Riddle> riddles = bank.riddles(chosen.get().id());
    if (riddles.size() < MIN_RIDDLES) {
      return error(
          HttpStatus.SERVICE_UNAVAILABLE, "This topic has too few characters for a round.");
    }
    return ResponseEntity.ok(
        RoundMaker.make(
            chosen.get().id(), hard.get(), seed == null ? seeds.getAsLong() : seed, riddles));
  }

  private static ResponseEntity<Object> error(final HttpStatus status, final String message) {
    return ResponseEntity.status(status).body(Map.of("error", message));
  }
}
