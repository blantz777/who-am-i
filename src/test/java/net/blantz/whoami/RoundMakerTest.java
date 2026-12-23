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

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class RoundMakerTest {

  private static final String[] EXPECTED = {
    "P32 P47 P69 P54 P19 P68",
    "P51 P21 P50 P41 P76 P39",
    "P29 P15 P19 P33 P58 P4",
    "P39 P79 P6 P41 P67 P42",
    "P66 P30 P43 P42 P7 P15",
  };

  @Test
  void theSameTopicLevelAndSeedMakeTheSameRound() {
    final List<Riddle> bank = Fixtures.bank(80);
    final Round round = RoundMaker.make("star-trek", Level.MEDIUM, 42, bank);

    assertThat(round).isEqualTo(RoundMaker.make("star-trek", Level.MEDIUM, 42, bank));
    assertThat(round.topic()).isEqualTo("star-trek");
    assertThat(round.level()).isEqualTo("medium");
    assertThat(round.seed()).isEqualTo(42);
    assertThat(round.items())
        .isNotEqualTo(RoundMaker.make("star-trek", Level.MEDIUM, 43, bank).items());
    // The level is part of the draw: the same seed has other characters at another level.
    assertThat(RoundMaker.make("star-trek", Level.EASY, 42, Fixtures.bank(10)).items())
        .extracting(Round.Item::because)
        .isNotEqualTo(
            RoundMaker.make("star-trek", Level.MEDIUM, 42, Fixtures.bank(10)).items().stream()
                .map(Round.Item::because)
                .toList());
  }

  @Test
  void aSeedAndLevelAlwaysDrawTheSameCharactersInTheSameOrder() {
    final Round round = RoundMaker.make("t", Level.MEDIUM, 42, Fixtures.bank(80));
    assertThat(round.items())
        .extracting(i -> String.join(" ", i.choices()))
        .containsExactly(EXPECTED);
  }

  @Test
  void aRoundHasAsManyDifferentCharactersAsItsLevelSays() {
    for (final Level level : Level.values()) {
      final Round round = RoundMaker.make("t", level, 7, Fixtures.bank(200));
      assertThat(round.items()).hasSize(level.characters());
      assertThat(round.items()).extracting(Round.Item::because).doesNotHaveDuplicates();
      for (final Round.Item item : round.items()) {
        assertThat(item.choices()).hasSize(level.choices()).doesNotHaveDuplicates();
      }
    }
  }

  @Test
  void theRightNameIsAmongTheChoicesWithItsCluesAndItsSentence() {
    final Round round = RoundMaker.make("t", Level.HARD, 1, Fixtures.bank(60));
    final Set<Integer> places = new HashSet<>();
    for (final Round.Item item : round.items()) {
      final String right = item.choices().get(item.answer());
      assertThat(item.clues())
          .containsExactly("I am the first clue of " + right + ".", "My name is " + right + ".");
      assertThat(item.because()).isEqualTo(right + " is this one.");
      places.add(item.answer());
    }
    // The right name is not always in the same place.
    assertThat(places).hasSizeGreaterThan(1);
  }

  @Test
  void theOtherNamesAreDrawnFromAllTheOthersNotTheFirstOnes() {
    final List<Riddle> people = Fixtures.bank(60);
    final List<String> others =
        RoundMaker.make("t", Level.HARD, 5, people).items().stream()
            .flatMap(
                item ->
                    item.choices().stream()
                        .filter(name -> !name.equals(item.choices().get(item.answer()))))
            .toList();
    assertThat(others)
        .anyMatch(name -> people.stream().skip(12).anyMatch(r -> r.name().equals(name)));
  }

  @Test
  void easyCharactersComeFromTheBestKnownOnlyButTheirOtherNamesFromAll() {
    final List<Riddle> bank = Fixtures.bank(200);
    final Set<String> asked = new HashSet<>();
    final Set<String> offered = new HashSet<>();
    final Set<String> askedHard = new HashSet<>();
    for (long seed = 1; seed <= 400; seed++) {
      for (final Round.Item item : RoundMaker.make("t", Level.EASY, seed, bank).items()) {
        asked.add(item.choices().get(item.answer()));
        offered.addAll(item.choices());
      }
      RoundMaker.make("t", Level.HARD, seed, bank)
          .items()
          .forEach(i -> askedHard.add(i.choices().get(i.answer())));
    }
    // The pool's last character can be asked for, and none beyond it.
    assertThat(asked).contains("P0", "P39").hasSize(Level.EASY.pool());
    assertThat(offered).contains("P199");
    assertThat(askedHard).contains("P199");
  }

  @Test
  void aSmallBankMakesAShorterRoundWithFewerNames() {
    final Round round = RoundMaker.make("t", Level.HARD, 1, Fixtures.bank(3));
    assertThat(round.items()).hasSize(3);
    for (final Round.Item item : round.items()) {
      assertThat(item.choices()).containsExactlyInAnyOrder("P0", "P1", "P2");
    }
    assertThat(RoundMaker.make("t", Level.EASY, 1, List.of()).items()).isEmpty();
  }
}
