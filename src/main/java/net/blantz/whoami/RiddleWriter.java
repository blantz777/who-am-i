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

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.blantz.appcommons.Words;
import net.blantz.cloudchat.CloudChatException;
import net.blantz.cloudchat.CloudChatProvider;
import net.blantz.cloudchat.CloudChatRequest;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Writes one character's clues, ahead of time. A model writes them from the start of the article
 * about the character; then they are checked: no clue may give the name away, the sentence shown
 * after the guess must be in the text word for word, and a second model must take the article to be
 * about one individual and, reading the text and the clues but not the name, come up with the
 * character.
 */
public class RiddleWriter {

  /** What an article must be about to get a riddle. */
  static final String CHARACTER = "character";

  /** Told to the caller for an article that is not about one character inside the story. */
  static final String NONE = "none";

  /** The sorting model's word for an article about one person or being. */
  static final String INDIVIDUAL = "individual";

  /** How many clues a riddle has. */
  static final int CLUES = 5;

  /** How often the clues are asked for before the article is given up on. */
  static final int ATTEMPTS = 3;

  static final int MIN_CLUE = 15;
  static final int MAX_CLUE = 200;
  static final int MIN_FACT = 20;
  static final int MAX_FACT = 400;

  /** A name's words shorter than this give nothing away ("of", "T."). */
  static final int MIN_WORD = 3;

  /** Two words that begin with the same this many letters are taken as forms of one word. */
  static final int STEM = 5;

  /** A check's answer this short must be the whole name, not a part of it. */
  static final int MIN_PART = 4;

  private static final Logger LOG = LoggerFactory.getLogger(RiddleWriter.class);
  private static final ObjectMapper MAPPER = new ObjectMapper();
  private static final Pattern NOT_WORD = Pattern.compile("[^\\p{L}\\p{N}]+");

  /** A clue is spoken by the character. */
  private static final Pattern FIRST_PERSON = Pattern.compile("\\b(I|[Mm]y|[Mm]e)\\b");

  /** Words of a clue about the article or its page, not about the character in the story. */
  private static final Pattern ABOUT_THE_TEXT =
      Pattern.compile(
          "\\b(articles?|pages?|wiki|actors?|actress|played by|portrayed|episodes?)\\b",
          Pattern.CASE_INSENSITIVE);

  private static final Pattern SPACES = Pattern.compile("\\s+");
  private static final Set<String> SMALL_WORDS = Set.of("the", "and", "for", "von", "van");

  private static final String WRITE_SYSTEM =
      "You write clues for a family guessing game. Answer with one JSON object and nothing else.";

  private static final String CHECK_SYSTEM =
      "You name a character from clues and a text. Answer with the name only: no sentence, no"
          + " explanation.";

  private static final String SORT_SYSTEM = "You sort encyclopedia articles. Answer with one word.";

  private final CloudChatProvider chat;
  private final String writeModel;
  private final String checkModel;

  /** One try: a riddle, or why there is none. */
  private record Try(@Nullable Riddle riddle, String refused) {}

  /**
   * @param chat where the models are asked
   * @param writeModel the model that writes
   * @param checkModel the model that sorts the article and names the character as a check
   */
  public RiddleWriter(
      final CloudChatProvider chat, final String writeModel, final String checkModel) {
    this.chat = chat;
    this.writeModel = writeModel;
    this.checkModel = checkModel;
  }

  /**
   * A riddle about an article's character.
   *
   * @param name who the article is about: the answer
   * @param text the article's start
   * @return the riddle, or empty when the article is not about a character, no try passed its
   *     checks or a model couldn't be asked
   */
  public Optional<Riddle> write(final String name, final String text) {
    String refused = "";
    for (int i = 0; i < ATTEMPTS; i++) {
      final Try attempt;
      try {
        attempt = attempt(name, text, refused);
      } catch (final CloudChatException e) {
        LOG.warn("{}: no riddle, {}", name, e.getMessage());
        return Optional.empty();
      }
      if (attempt.riddle() != null) return Optional.of(attempt.riddle());
      refused = attempt.refused();
      if (NONE.equals(refused)) {
        LOG.info("{}: not about one character inside the story", name);
        return Optional.empty();
      }
      LOG.info("{}: try {} refused, {}", name, i + 1, refused);
    }
    return Optional.empty();
  }

  private Try attempt(final String name, final String text, final String refusedBefore) {
    final String again =
        refusedBefore.isEmpty() ? "" : "An earlier try was refused: " + refusedBefore + ".\n";
    final String reply =
        chat.send(
                CloudChatRequest.of(
                        writeModel, WRITE_SYSTEM, List.of(), writePrompt(name, again, text))
                    .withMaxTokens(4000)
                    .withTemperature(0.4))
            .text();
    final JsonNode draft = json(reply);
    if (draft == null) return refused("the answer was not a JSON object");
    final String kind = draft.path("kind").asText().strip().toLowerCase(Locale.ROOT);
    if (!CHARACTER.equals(kind)) return new Try(null, NONE);

    final List<String> clues = new ArrayList<>();
    for (final JsonNode clue : draft.path("clues")) {
      clues.add(Words.clean(clue.asText(), MAX_CLUE + 1));
    }
    if (clues.size() != CLUES || new HashSet<>(clues).size() != CLUES) {
      return refused("there must be exactly " + CLUES + " clues, each different");
    }
    for (final String clue : clues) {
      if (clue.length() < MIN_CLUE
          || clue.length() > MAX_CLUE
          || !FIRST_PERSON.matcher(clue).find()) {
        return refused(
            "each clue must be one sentence of at most 25 words that the character says about"
                + " itself, with I or my");
      }
      if (ABOUT_THE_TEXT.matcher(clue).find()) {
        return refused(
            "a clue must be about the character in the story, and may not mention an article, a"
                + " page, an actor or an episode");
      }
      final Optional<String> given = givenAway(name, clue);
      if (given.isPresent()) return refused("a clue used the word \"" + given.get() + "\"");
    }

    final String fact = Words.clean(draft.path("fact").asText(), MAX_FACT);
    if (fact.length() < MIN_FACT || !plain(text).contains(plain(fact))) {
      return refused("the fact must be one sentence copied from the text exactly");
    }

    // The writer takes a planet or a whole people for a character now and then.
    final String sort =
        chat.send(
                CloudChatRequest.of(checkModel, SORT_SYSTEM, List.of(), sortPrompt(name, text))
                    .withMaxTokens(1000)
                    .withTemperature(0.0))
            .text();
    if (!letters(sort).startsWith(INDIVIDUAL)) return new Try(null, NONE);

    final String answer =
        chat.send(
                CloudChatRequest.of(checkModel, CHECK_SYSTEM, List.of(), checkPrompt(clues, text))
                    .withMaxTokens(1000)
                    .withTemperature(0.0))
            .text();
    if (!same(name, answer)) {
      return refused(
          "a reader of the text answered \"" + Words.clean(answer, 60) + "\", so they fit another");
    }
    return new Try(new Riddle(name, clues, fact), "");
  }

  private static String writePrompt(final String name, final String again, final String text) {
    return """
      Below is the start of an encyclopedia article titled "%1$s".

      If "%1$s" is not one character inside the story (a person, an alien, a robot, a creature
      with a name), answer only {"kind": "none"}. That is the answer for a species, a place, a
      ship, an organization, an object, an event, a list, a team, an actor, a writer, a book, a
      film, an episode, or anything about how the stories were made.

      Otherwise write %2$d clues for a guessing game, spoken by "%1$s" in the first person ("I ...",
      "My ...").
      - The clues go from the hardest to the easiest. The first is a detail only a keen fan
        knows. The last is what the character is best known for and nearly gives it away.
      - No clue uses the name "%1$s" or any word of it.
      - Each clue is one sentence of at most 25 words.
      - Only facts from the text, from inside the story: no actors, writers, episodes or films.
      - No two clues say the same thing.
      Also give "fact": one sentence copied word for word from the text that says who "%1$s" is.
      %3$s
      JSON: {"kind": "character", "clues": ["...", "...", "...", "...", "..."], "fact": "..."}

      Text:
      %4$s
      """
        .formatted(name, CLUES, again, text);
  }

  private static String checkPrompt(final List<String> clues, final String text) {
    return """
      Someone in this text says of themselves:
      %s

      Who is speaking? Answer from this text alone, with the name of the one character.

      Text:
      %s
      """
        .formatted(clues.stream().map(c -> "- " + c).collect(Collectors.joining("\n")), text);
  }

  private static String sortPrompt(final String name, final String text) {
    return """
      Below is the start of an encyclopedia article titled "%1$s".

      Is "%1$s" one single individual (one person, one alien, one android or hologram, one
      creature with its own name), or something else (a species or a people, a planet or a place,
      a ship, a group, a thing, an event)? Answer with one word: individual or other.

      Text:
      %2$s
      """
        .formatted(name, text);
  }

  private static Try refused(final String why) {
    return new Try(null, why);
  }

  /** The JSON object in a model's answer, which may come with words or a code fence around it. */
  static @Nullable JsonNode json(final String reply) {
    final int from = reply.indexOf('{');
    final int to = reply.lastIndexOf('}');
    if (from < 0 || to < from) return null;
    try {
      return MAPPER.readTree(reply.substring(from, to + 1));
    } catch (final JsonProcessingException e) {
      return null;
    }
  }

  /**
   * The first word of the name that a clue uses, which would give the answer away. A longer word is
   * also given away by a word that begins as it does ("Cardassia" for "Cardassian") or that has it
   * inside ("Hellfrost" for "Frost").
   */
  static Optional<String> givenAway(final String name, final String clue) {
    final Set<String> used = words(clue).collect(Collectors.toSet());
    final Set<String> stems =
        used.stream()
            .filter(w -> w.length() >= STEM)
            .map(w -> w.substring(0, STEM))
            .collect(Collectors.toSet());
    final List<String> parts =
        words(name).filter(w -> w.length() >= MIN_WORD && !SMALL_WORDS.contains(w)).toList();
    // A name of one word can be hidden inside a longer one; a name of several is not looked for
    // inside other words ("mission" is in "permission").
    final boolean alone = parts.size() == 1;
    return parts.stream()
        .filter(
            w ->
                used.contains(w)
                    || (w.length() >= STEM
                        && (stems.contains(w.substring(0, STEM))
                            || (alone && used.stream().anyMatch(u -> u.contains(w))))))
        .findFirst();
  }

  /** Whether a check's answer names the character: the name, more than it, or a good part of it. */
  static boolean same(final String name, final String answer) {
    final String wanted = letters(name);
    final String got = letters(answer);
    return got.contains(wanted) || (got.length() >= MIN_PART && wanted.contains(got));
  }

  private static Stream<String> words(final String text) {
    return Arrays.stream(NOT_WORD.split(text.toLowerCase(Locale.ROOT)));
  }

  private static String letters(final String text) {
    return NOT_WORD.matcher(text.toLowerCase(Locale.ROOT)).replaceAll("");
  }

  /** Text for comparing: lower case, one space between words, plain quotes and dashes. */
  static String plain(final String text) {
    return SPACES
        .matcher(
            text.toLowerCase(Locale.ROOT)
                .replace('’', '\'')
                .replace('‘', '\'')
                .replace('“', '"')
                .replace('”', '"')
                .replace('–', '-')
                .replace('—', '-'))
        .replaceAll(" ")
        .strip();
  }
}
