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

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.stream.Collectors;
import net.blantz.cloudchat.CloudChatException;
import net.blantz.cloudchat.CloudChatProvider;
import net.blantz.cloudchat.CloudChatRequest;
import net.blantz.cloudchat.CloudChatResponse;
import org.junit.jupiter.api.Test;

class RiddleWriterTest {

  private static final String TEXT =
      "# Worf\n\nspecies: Klingon\n\nWorf was the first Klingon in Starfleet.\n"
          + "He served aboard the USS Enterprise-D   and “Deep Space 9” – for years.";

  private static final String FACT = "Worf was the first Klingon in Starfleet.";

  private static final List<String> CLUES =
      List.of(
          "I kept a pet targ as a child.",
          "My adoptive parents raised me on Gault.",
          "I served aboard the USS Enterprise-D.",
          "The Trill scientist Jadzia married me.",
          "I was the first Klingon in Starfleet.");

  private static final String GOOD = draft("Character", CLUES, FACT);

  /** Answers with what it is given, in turn; an exception given is thrown. */
  private static final class Chat implements CloudChatProvider {
    private final Deque<Object> replies = new ArrayDeque<>();
    private final List<CloudChatRequest> asked = new ArrayList<>();

    Chat(final Object... replies) {
      this.replies.addAll(List.of(replies));
    }

    @Override
    public String name() {
      return "test";
    }

    @Override
    public CloudChatResponse send(final CloudChatRequest request) {
      asked.add(request);
      final Object reply = replies.remove();
      if (reply instanceof CloudChatException e) throw e;
      return new CloudChatResponse((String) reply, "stop");
    }
  }

  private static RiddleWriter writer(final Chat chat) {
    return new RiddleWriter(chat, "writer", "checker");
  }

  private static String draft(final String kind, final List<String> clues, final String fact) {
    return "{\"kind\": \""
        + kind
        + "\", \"clues\": ["
        + clues.stream().map(c -> "\"" + c + "\"").collect(Collectors.joining(", "))
        + "], \"fact\": \""
        + fact
        + "\"}";
  }

  /** The good clues with one of them, by its number from 0, replaced. */
  private static List<String> with(final int at, final String clue) {
    final List<String> clues = new ArrayList<>(CLUES);
    clues.set(at, clue);
    return clues;
  }

  /** What the second try is told about the first, which is given this draft. */
  private static String refusal(final String firstDraft, final String... checkAnswer) {
    final List<Object> replies = new ArrayList<>(List.of(firstDraft));
    replies.addAll(List.of(checkAnswer));
    replies.add("{\"kind\": \"none\"}");
    final Chat chat = new Chat(replies.toArray());
    assertThat(writer(chat).write("Worf", TEXT)).isEmpty();
    final String told = chat.asked.get(chat.asked.size() - 1).userPrompt();
    return told.substring(
        told.indexOf("An earlier try was refused: ") + 28, told.indexOf(".\n\nJSON"));
  }

  @Test
  void theCluesAreWrittenByOneModelAndTheCharacterNamedByAnotherAsACheck() {
    final Chat chat =
        new Chat(
            "Here it is:\n```json\n" + GOOD + "\n```\n**Sources:** Worf", "individual", "Worf");

    assertThat(writer(chat).write("Worf", TEXT)).contains(new Riddle("Worf", CLUES, FACT));

    assertThat(chat.asked).hasSize(3);
    final CloudChatRequest write = chat.asked.get(0);
    assertThat(write.model()).isEqualTo("writer");
    assertThat(write.system()).contains("one JSON object");
    assertThat(write.userPrompt())
        .contains("article titled \"Worf\"")
        .contains("write 5 clues for a guessing game, spoken by \"Worf\"")
        .contains("No clue uses the name \"Worf\"")
        .contains("{\"kind\": \"none\"}")
        .contains("Text:\n" + TEXT)
        .doesNotContain("An earlier try");
    assertThat(write.maxTokens()).isEqualTo(4000);
    assertThat(write.temperature()).isEqualTo(0.4);
    final CloudChatRequest sort = chat.asked.get(1);
    assertThat(sort.model()).isEqualTo("checker");
    assertThat(sort.system()).contains("one word");
    assertThat(sort.userPrompt())
        .startsWith(
            "Below is the start of an encyclopedia article titled \"Worf\".\n\nIs \"Worf\" one")
        .contains("individual or other")
        .contains("Text:\n" + TEXT);
    assertThat(sort.maxTokens()).isEqualTo(1000);
    assertThat(sort.temperature()).isEqualTo(0.0);
    final CloudChatRequest check = chat.asked.get(2);
    assertThat(check.model()).isEqualTo("checker");
    assertThat(check.system()).contains("the name only");
    assertThat(check.userPrompt())
        .startsWith(
            "Someone in this text says of themselves:\n- I kept a pet targ as a child.\n- My"
                + " adoptive parents raised me on Gault.\n")
        .contains("- I was the first Klingon in Starfleet.\n\nWho is speaking?")
        .contains("Text:\n" + TEXT);
    assertThat(check.maxTokens()).isEqualTo(1000);
    assertThat(check.temperature()).isEqualTo(0.0);
    assertThat(RiddleWriter.CLUES).isEqualTo(5);
  }

  @Test
  void aRefusedTryIsToldToTheNextOne() {
    final Chat chat = new Chat("no json here", GOOD, "Individual.", "It is Worf.");

    assertThat(writer(chat).write("Worf", TEXT)).isPresent();

    assertThat(chat.asked).hasSize(4);
    assertThat(chat.asked.get(1).userPrompt())
        .contains("An earlier try was refused: the answer was not a JSON object.\n");
  }

  @Test
  void afterThreeRefusedTriesTheArticleIsGivenUpOn() {
    final Chat chat = new Chat("{", "}{", "{\"clues\": 1");
    assertThat(writer(chat).write("Worf", TEXT)).isEmpty();
    assertThat(chat.asked).hasSize(3);
    assertThat(RiddleWriter.ATTEMPTS).isEqualTo(3);
  }

  @Test
  void anArticleThatIsNotAboutACharacterIsGivenUpOnAtOnce() {
    for (final String reply :
        List.of("{\"kind\": \" None \"}", draft("ship", CLUES, FACT), "{\"clues\": []}")) {
      final Chat chat = new Chat(reply);
      assertThat(writer(chat).write("Studio models", TEXT)).as(reply).isEmpty();
      assertThat(chat.asked).hasSize(1);
    }
    assertThat(
            writer(new Chat(draft(" CHARACTER ", CLUES, FACT), "individual", "Worf"))
                .write("Worf", TEXT))
        .isPresent();
  }

  @Test
  void anArticleTheSortingModelTakesForSomethingElseIsGivenUpOnAtOnce() {
    for (final String sorted : List.of("other", "Other.", "", "It is an individual", "a planet")) {
      final Chat chat = new Chat(GOOD, sorted);
      assertThat(writer(chat).write("Earth", TEXT)).as(sorted).isEmpty();
      assertThat(chat.asked).hasSize(2);
    }
    for (final String sorted :
        List.of("individual", " **Individual**.\n", "Individual: a Klingon")) {
      assertThat(writer(new Chat(GOOD, sorted, "Worf")).write("Worf", TEXT)).as(sorted).isPresent();
    }
    assertThat(RiddleWriter.INDIVIDUAL).isEqualTo("individual");
  }

  @Test
  void whenAModelCantBeAskedThereIsNoRiddle() {
    final Chat down = new Chat(new CloudChatException("router error (connection failed)", null));
    assertThat(writer(down).write("Worf", TEXT)).isEmpty();
    assertThat(down.asked).hasSize(1);

    final Chat sortDown = new Chat(GOOD, new CloudChatException("router error (HTTP 500)", null));
    assertThat(writer(sortDown).write("Worf", TEXT)).isEmpty();
    assertThat(sortDown.asked).hasSize(2);

    final Chat checkDown =
        new Chat(GOOD, "individual", new CloudChatException("router error (HTTP 500)", null));
    assertThat(writer(checkDown).write("Worf", TEXT)).isEmpty();
    assertThat(checkDown.asked).hasSize(3);
  }

  @Test
  void thereMustBeExactlyFiveDifferentClues() {
    final String five = "there must be exactly 5 clues, each different";
    assertThat(refusal(draft("character", CLUES.subList(0, 4), FACT))).isEqualTo(five);
    final List<String> six = new ArrayList<>(CLUES);
    six.add("I am the son of Mogh, of a great house.");
    assertThat(refusal(draft("character", six, FACT))).isEqualTo(five);
    assertThat(refusal(draft("character", with(4, CLUES.get(0)), FACT))).isEqualTo(five);
    // Six of which five differ are still six.
    six.set(5, CLUES.get(0));
    assertThat(refusal(draft("character", six, FACT))).isEqualTo(five);
    assertThat(refusal("{\"kind\": \"character\"}")).isEqualTo(five);
  }

  @Test
  void aClueIsOneShortSentenceTheCharacterSaysAboutItself() {
    final String shape =
        "each clue must be one sentence of at most 25 words that the character says about itself,"
            + " with I or my";
    final String tooShort = "I had one tar.";
    assertThat(tooShort).hasSize(RiddleWriter.MIN_CLUE - 1);
    assertThat(refusal(draft("character", with(0, tooShort), FACT))).isEqualTo(shape);
    // One letter over the longest; a much longer one is no better.
    final String tooLong = "I " + "x".repeat(RiddleWriter.MAX_CLUE - 1);
    assertThat(tooLong).hasSize(RiddleWriter.MAX_CLUE + 1);
    assertThat(refusal(draft("character", with(4, tooLong), FACT))).isEqualTo(shape);
    assertThat(refusal(draft("character", with(2, "I " + "was ".repeat(80) + "he."), FACT)))
        .isEqualTo(shape);
    // Said about the character, not by it; "My" inside another word is not "my".
    assertThat(refusal(draft("character", with(4, "He kept a pet targ as a child."), FACT)))
        .isEqualTo(shape);
    assertThat(refusal(draft("character", with(1, "Mystery and mead surround him always."), FACT)))
        .isEqualTo(shape);
    assertThat(refusal(draft("character", with(1, "Honor is the theme of his whole life."), FACT)))
        .isEqualTo(shape);
  }

  @Test
  void theShortestAndLongestCluesAndEveryFirstPersonWordArePassed() {
    final String shortest = "I had one targ.";
    assertThat(shortest).hasSize(RiddleWriter.MIN_CLUE);
    final String longest = "I " + "x".repeat(RiddleWriter.MAX_CLUE - 2);
    assertThat(longest).hasSize(RiddleWriter.MAX_CLUE);
    for (final String clue :
        List.of(
            shortest,
            longest,
            "The targ was a pet of my childhood.",
            "They raised me on the colony Gault.",
            "My sons joined Starfleet too.",
            "Me and the targ were never apart.")) {
      for (final int at : List.of(0, 4)) {
        assertThat(
                writer(new Chat(draft("character", with(at, clue), FACT), "individual", "Worf"))
                    .write("Worf", TEXT))
            .as(clue)
            .map(r -> r.clues().get(at))
            .contains(clue);
      }
    }
  }

  @Test
  void aClueMayNotBeAboutTheArticleOrTheMakingOfTheStories() {
    final String why =
        "a clue must be about the character in the story, and may not mention an article, a page,"
            + " an actor or an episode";
    for (final String clue :
        List.of(
            "I am the subject of this article.",
            "My pages tell of a Klingon in Starfleet.",
            "I am on the wiki as a Klingon.",
            "I was played by an Actor of note.",
            "My actress won an award for me.",
            "I was portrayed as a warrior.",
            "I appear in every Episode of the last season.")) {
      assertThat(refusal(draft("character", with(4, clue), FACT))).as(clue).isEqualTo(why);
    }
    assertThat(refusal(draft("character", with(0, "I have my own wiki page."), FACT)))
        .isEqualTo(why);
    // "Pages" and "actors" inside other words are fine.
    assertThat(
            writer(
                    new Chat(
                        draft("character", with(2, "I led a pageant of factors and me."), FACT),
                        "individual",
                        "Worf"))
                .write("Worf", TEXT))
        .isPresent();
  }

  @Test
  void aClueMayNotGiveItsAnswerAway() {
    assertThat(refusal(draft("character", with(3, "I am WORF, the son of Mogh."), FACT)))
        .isEqualTo("a clue used the word \"worf\"");
    assertThat(refusal(draft("character", with(0, "My name, Worf, is feared."), FACT)))
        .isEqualTo("a clue used the word \"worf\"");

    assertThat(RiddleWriter.givenAway("Jean-Luc Picard", "I am called Luc by friends."))
        .contains("luc");
    assertThat(RiddleWriter.givenAway("Qo'noS", "My world is called Nos.")).contains("nos");
    // A word with the name inside it gives it away; a short name inside a longer word does not.
    assertThat(RiddleWriter.givenAway("Frost", "I became Hellfrost and absorbed Deathstorm."))
        .contains("frost");
    // Part of another word is not the word; small words and initials give nothing away.
    assertThat(RiddleWriter.givenAway("Data", "I keep a database of poems.")).isEmpty();
    assertThat(RiddleWriter.givenAway("James T. Kirk", "I have a T as a middle initial."))
        .isEmpty();
    assertThat(RiddleWriter.givenAway("Q", "I said Q was here.")).isEmpty();
    assertThat(RiddleWriter.givenAway("The Doctor", "I am the hologram of Voyager.")).isEmpty();
    assertThat(RiddleWriter.givenAway("The Doctor", "I am the holographic doctor."))
        .contains("doctor");
    assertThat(RiddleWriter.givenAway("Sons of Mogh", "We are of the house and for it.")).isEmpty();
    assertThat(RiddleWriter.givenAway("Tom and Van for Von", "We are and for van von.")).isEmpty();
    assertThat(RiddleWriter.givenAway("Tom and Van for Von", "I am Tom.")).contains("tom");
    // Another form of a longer word gives it away too.
    assertThat(RiddleWriter.givenAway("Cardassian", "My people live on Cardassia Prime."))
        .contains("cardassian");
    assertThat(RiddleWriter.givenAway("Worf", "I met the Klingon worfs.")).isEmpty();
    assertThat(RiddleWriter.givenAway("Bajoran", "I live on Bajor.")).contains("bajoran");
    assertThat(RiddleWriter.givenAway("Trill", "I trim the hedge.")).isEmpty();
    // A name of several words is not looked for inside other words.
    assertThat(RiddleWriter.givenAway("Away Mission", "I asked permission to go.")).isEmpty();
    assertThat(RiddleWriter.givenAway("Mission", "I asked permission to go.")).contains("mission");
    assertThat(RiddleWriter.givenAway("Frost", "I froze the lake.")).isEmpty();
  }

  @Test
  void theFactMustBeInTheTextWordForWord() {
    final String copied = "the fact must be one sentence copied from the text exactly";
    assertThat(refusal(draft("character", CLUES, "Worf was the best Klingon in Starfleet.")))
        .isEqualTo(copied);
    assertThat(refusal(draft("character", CLUES, "Worf was"))).isEqualTo(copied);
    assertThat(refusal(GOOD.replace(", \"fact\": \"" + FACT + "\"", ""))).isEqualTo(copied);

    // Case, runs of white space, and curly quotes and long dashes written plainly don't matter.
    final String loose =
        "he served aboard the uss  enterprise-d and \\\"Deep Space 9\\\" - for years.";
    assertThat(
            writer(new Chat(draft("character", CLUES, loose), "individual", "Worf"))
                .write("Worf", TEXT))
        .map(Riddle::fact)
        .contains("he served aboard the uss enterprise-d and \"Deep Space 9\" - for years.");
    assertThat(RiddleWriter.plain(" ‘A’  “B”\n–\t— C ")).isEqualTo("'a' \"b\" - - c");
    // The shortest fact passed.
    final String shortest = "the first Klingon in";
    assertThat(shortest).hasSize(RiddleWriter.MIN_FACT);
    assertThat(
            writer(new Chat(draft("character", CLUES, shortest), "individual", "Worf"))
                .write("Worf", TEXT))
        .isPresent();
  }

  @Test
  void cluesThatAReaderTakesForAnotherCharacterAreRefused() {
    assertThat(refusal(GOOD, "individual", "Jadzia   Dax\n"))
        .isEqualTo("a reader of the text answered \"Jadzia Dax\", so they fit another");
    assertThat(refusal(GOOD, "individual", "")).startsWith("a reader of the text answered \"\"");

    assertThat(RiddleWriter.same("Worf", "**Worf**, son of Mogh")).isTrue();
    assertThat(RiddleWriter.same("James T. Kirk", "kirk")).isTrue();
    assertThat(RiddleWriter.same("James T. Kirk", "James Kirk")).isFalse();
    assertThat(RiddleWriter.same("Qo'noS", "Qonos")).isTrue();
    // A part must be at least four letters: "Q" is not "Quark".
    assertThat(RiddleWriter.same("Quark", "Q")).isFalse();
    assertThat(RiddleWriter.same("Quark", "Qua")).isFalse();
    assertThat(RiddleWriter.same("Q", "Q")).isTrue();
    assertThat(RiddleWriter.same("Worf", "?!")).isFalse();
  }

  @Test
  void theJsonObjectIsFoundAmongOtherWords() {
    assertThat(RiddleWriter.json("x {\"a\": {\"b\": 1}} y").path("a").path("b").asInt())
        .isEqualTo(1);
    assertThat(RiddleWriter.json("{}")).isNotNull();
    assertThat(RiddleWriter.json("no braces")).isNull();
    assertThat(RiddleWriter.json("} before {")).isNull();
    assertThat(RiddleWriter.json("only {")).isNull();
    assertThat(RiddleWriter.json("only }")).isNull();
    assertThat(RiddleWriter.json("{not json}")).isNull();
  }
}
