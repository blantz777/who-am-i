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

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

class RiddleBankTest {

  /**
   * star-trek.json has four riddles (one name twice), marvel.json is broken, star-wars has no file.
   */
  private final RiddleBank bank = new RiddleBank(Fixtures.props(), "test-riddles/");

  @Test
  void aTopicsRiddlesAreReadInOrderOnePerName() {
    assertThat(bank.riddles("star-trek"))
        .extracting(Riddle::name)
        .containsExactly("Spock", "Worf", "Data");
    assertThat(bank.riddles("star-trek").get(0))
        .isEqualTo(
            new Riddle(
                "Spock",
                List.of("I bear serial number S 179-276 SP.", "I am famed for my logic."),
                "Spock was a male Human/Vulcan hybrid."));
  }

  @Test
  void aTopicWithoutAFileOrWithABrokenOneHasNoRiddles() {
    assertThat(bank.riddles("star-wars")).isEmpty();
    assertThat(bank.riddles("marvel")).isEmpty();
    assertThat(bank.riddles("dune")).isEmpty();
  }

  @Test
  void aTopicWithoutAFileIsSaidSoAndOneWithABrokenFileIsSaidToBeUnreadable() {
    final Logger log = (Logger) LoggerFactory.getLogger(RiddleBank.class);
    final ListAppender<ILoggingEvent> events = new ListAppender<>();
    events.start();
    log.addAppender(events);
    try {
      new RiddleBank(Fixtures.props(), "test-riddles/");
    } finally {
      log.detachAppender(events);
    }
    final List<String> warnings =
        events.list.stream()
            .filter(e -> e.getLevel() == Level.WARN)
            .map(ILoggingEvent::getFormattedMessage)
            .toList();
    assertThat(warnings)
        .anyMatch(m -> m.equals("star-wars has no riddles file (test-riddles/star-wars.json)"))
        .anyMatch(m -> m.startsWith("test-riddles/marvel.json can't be read: "))
        .noneMatch(m -> m.startsWith("test-riddles/star-wars.json can't be read"));
  }

  @Test
  void theAppsOwnFilesAreInTheRiddlesFolder() {
    assertThat(RiddleBank.FOLDER).isEqualTo("riddles/");
    // Whatever files the app has so far are read without an error.
    final RiddleBank real = new RiddleBank(Fixtures.props());
    assertThat(real.riddles("dune")).isEmpty();
  }
}
