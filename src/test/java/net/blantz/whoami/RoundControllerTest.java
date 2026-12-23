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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

class RoundControllerTest {

  private static final List<Riddle> BANK = Fixtures.bank(40);

  private final RiddleBank bank = mock(RiddleBank.class);
  private RoundController controller;

  @BeforeEach
  void setUp() {
    when(bank.riddles("star-trek")).thenReturn(BANK);
    when(bank.riddles("star-wars")).thenReturn(BANK.subList(0, 3));
    when(bank.riddles("marvel")).thenReturn(BANK.subList(0, 4));
    controller = new RoundController(Fixtures.props(), bank, () -> 777L);
  }

  @Test
  void offersTheTopicsAndTheLevels() {
    final Map<String, Object> choices = controller.choices();
    assertThat(choices.get("topics"))
        .isEqualTo(
            List.of(
                Map.of("id", "star-trek", "label", "Star Trek", "emoji", "🖖", "characters", 40),
                Map.of("id", "star-wars", "label", "Star Wars", "emoji", "🌌", "characters", 3),
                Map.of("id", "marvel", "label", "Marvel", "emoji", "🦸", "characters", 4)));
    assertThat((List<?>) choices.get("levels"))
        .hasSize(3)
        .first()
        .isEqualTo(
            Map.of(
                "id", "easy",
                "label", "Easy",
                "characters", 5,
                "choices", 4,
                "hint", "The best-known characters"));
  }

  @Test
  void makesARoundFromTheTopicsRiddles() {
    final ResponseEntity<Object> res = controller.round("star-trek", "easy", 5L);
    assertThat(res.getStatusCode().value()).isEqualTo(200);
    assertThat(res.getBody()).isEqualTo(RoundMaker.make("star-trek", Level.EASY, 5, BANK));
  }

  @Test
  void withoutASeedOneIsDrawn() {
    assertThat(controller.round("star-trek", "hard", null).getBody())
        .isEqualTo(RoundMaker.make("star-trek", Level.HARD, 777, BANK));
  }

  @Test
  void theAppsOwnSeedsAreSmallAndPositive() {
    final RoundController real = new RoundController(Fixtures.props(), bank);
    for (int i = 0; i < 50; i++) {
      final Round round = (Round) real.round("star-trek", "easy", null).getBody();
      assertThat(round.seed()).isBetween(1L, RoundController.MAX_SEED - 1);
    }
  }

  @Test
  void anUnknownTopicOrLevelIsNotFound() {
    for (final ResponseEntity<Object> res :
        List.of(
            controller.round("dune", "easy", 1L),
            controller.round(null, "easy", 1L),
            controller.round("star-trek", "impossible", 1L),
            controller.round("star-trek", null, 1L))) {
      assertThat(res.getStatusCode().value()).isEqualTo(404);
      assertThat(res.getBody()).isEqualTo(Map.of("error", "There is no such topic or level."));
    }
  }

  @Test
  void aTopicWithTooFewCharactersMakesNoRound() {
    final ResponseEntity<Object> res = controller.round("star-wars", "easy", 1L);
    assertThat(res.getStatusCode().value()).isEqualTo(503);
    assertThat(res.getBody())
        .isEqualTo(Map.of("error", "This topic has too few characters for a round."));
    // Four are enough.
    assertThat(controller.round("marvel", "easy", 1L).getStatusCode().value()).isEqualTo(200);
  }
}
