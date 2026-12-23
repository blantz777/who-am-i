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

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.io.ClassPathResource;

/**
 * The mechanical rules for the riddles files that come with the app, so that a later run of the
 * writer can't put back what was taken out by hand.
 */
class RiddleFilesTest {

  private static List<Riddle> read(final String topic) throws IOException {
    try (InputStream in =
        new ClassPathResource(RiddleBank.FOLDER + topic + ".json").getInputStream()) {
      return RiddleFile.read(in);
    }
  }

  private static List<String> skipped() throws IOException {
    final Properties app = new Properties();
    try (InputStream in = new ClassPathResource("application.properties").getInputStream()) {
      app.load(in);
    }
    return List.of(app.getProperty("whoami.skip").split(","));
  }

  @ParameterizedTest
  @ValueSource(strings = {"star-trek", "star-wars", "marvel", "arrowverse"})
  void everyRiddleHasItsCluesAndKeepsItsAnswerToItself(final String topic) throws IOException {
    final List<String> bad = new ArrayList<>();
    final Set<String> seen = new HashSet<>();
    final List<Riddle> riddles = read(topic);
    for (final Riddle r : riddles) {
      if (!seen.add(r.name().toLowerCase(Locale.ROOT))) bad.add(r.name() + ": twice");
      if (r.clues().size() != RiddleWriter.CLUES) bad.add(r.name() + ": " + r.clues().size());
      if (new HashSet<>(r.clues()).size() != r.clues().size()) bad.add(r.name() + ": same clue");
      for (final String clue : r.clues()) {
        if (RiddleWriter.givenAway(r.name(), clue).isPresent()) {
          bad.add(r.name() + ": gives its answer away");
        }
      }
      if (r.fact().isBlank()) bad.add(r.name() + ": no fact");
    }
    assertThat(bad).isEmpty();
    assertThat(riddles).hasSizeGreaterThanOrEqualTo(RoundController.MIN_RIDDLES);
  }

  @ParameterizedTest
  @ValueSource(strings = {"star-trek", "star-wars", "marvel", "arrowverse"})
  void noRiddleIsAboutAnArticleTheSettingsSkip(final String topic) throws IOException {
    final List<String> skipped = skipped();
    final List<String> bad =
        read(topic).stream()
            .map(Riddle::name)
            .filter(name -> skipped.stream().anyMatch(s -> Articles.skips(s.strip(), name)))
            .toList();
    assertThat(bad).isEmpty();
  }

  @Test
  void theSkippedNamesAreNotBlank() throws IOException {
    assertThat(skipped()).allSatisfy(s -> assertThat(s.strip()).isNotEmpty());
  }
}
