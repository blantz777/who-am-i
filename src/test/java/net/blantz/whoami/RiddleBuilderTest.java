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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import net.blantz.appcommons.Library;
import net.blantz.appcommons.testing.DirectExecutorService;
import net.blantz.whoami.Articles.Article;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

class RiddleBuilderTest {

  private final Articles articles = mock(Articles.class);
  private final Library library = mock(Library.class);
  private final RiddleWriter writer = mock(RiddleWriter.class);
  private final List<List<Riddle>> saved = new ArrayList<>();

  private RiddleBuilder builder(final int riddles) {
    return new RiddleBuilder(
        articles, library, writer, Fixtures.props(riddles), new DirectExecutorService());
  }

  /** Articles A0, A1, ...: each has text, and the writer writes a riddle about each. */
  private void articles(final int count) throws Exception {
    final List<Article> picked =
        IntStream.range(0, count).mapToObj(i -> new Article("m/A" + i + ".md", "A" + i)).toList();
    when(articles.of(Fixtures.TREK)).thenReturn(picked);
    when(library.opening(anyString(), any(Integer.class)))
        .thenAnswer(call -> "text of " + call.getArgument(0));
    when(writer.write(anyString(), anyString()))
        .thenAnswer(call -> Optional.of(Fixtures.riddle(call.getArgument(0))));
  }

  @Test
  void aRiddleIsWrittenForEachArticleFromItsOpeningChunks() throws Exception {
    articles(2);

    assertThat(builder(10).build(Fixtures.TREK, List.of(), saved::add))
        .containsExactly(Fixtures.riddle("A0"), Fixtures.riddle("A1"));

    verify(library).opening("m/A0.md", 4);
    verify(writer).write("A0", "text of m/A0.md");
    verify(writer).write("A1", "text of m/A1.md");
    assertThat(saved).hasSize(1);
    assertThat(saved.get(0)).hasSize(2);
  }

  @Test
  void riddlesWrittenBeforeAreKeptAndNotWrittenAgain() throws Exception {
    articles(3);
    final Riddle before = new Riddle("a1", List.of("Which one was written before?"), "A1.");
    final Riddle gone = Fixtures.riddle("No longer picked");

    assertThat(
            builder(10)
                .build(Fixtures.TREK, List.of(before, gone, Fixtures.riddle("A1")), saved::add))
        .containsExactly(Fixtures.riddle("A0"), before, Fixtures.riddle("A2"));

    verify(writer, never()).write("A1", "text of m/A1.md");
    verify(library, never()).opening("m/A1.md", 4);
  }

  @Test
  void aSaveInTheMiddleOfARunHoldsTheKeptRiddlesNotReachedYet() throws Exception {
    final int last = RiddleBuilder.BATCH + 1;
    articles(last + 1);
    final Riddle kept = new Riddle("A" + last, List.of("Which one waits its turn?"), "It.");

    final List<Riddle> built = builder(100).build(Fixtures.TREK, List.of(kept), saved::add);

    assertThat(saved).hasSize(2);
    // A run that stopped after its first batch would still have the riddle of the last article.
    assertThat(saved.get(0)).hasSize(RiddleBuilder.BATCH + 1).endsWith(kept);
    assertThat(saved.get(1)).isEqualTo(built).hasSize(last + 1).endsWith(kept);
  }

  @Test
  void theLastSaveOfAFullRunIsWhatWasBuiltWithoutTheRiddlesNeverReached() throws Exception {
    articles(RiddleBuilder.BATCH + 5);
    final Riddle beyond =
        new Riddle("A" + (RiddleBuilder.BATCH + 2), List.of("Which one is too far?"), "It.");

    final List<Riddle> built =
        builder(RiddleBuilder.BATCH).build(Fixtures.TREK, List.of(beyond), saved::add);

    assertThat(built).hasSize(RiddleBuilder.BATCH).doesNotContain(beyond);
    assertThat(saved).containsExactly(built);
  }

  @Test
  void anArticleWithoutTextOrWithoutARiddleIsPassedOver() throws Exception {
    articles(5);
    when(library.opening("m/A0.md", 4)).thenReturn("  \n");
    when(library.opening("m/A1.md", 4)).thenThrow(new IOException("Qdrant error: HTTP 500"));
    when(writer.write("A2", "text of m/A2.md")).thenReturn(Optional.empty());

    assertThat(builder(10).build(Fixtures.TREK, List.of(), saved::add))
        .extracting(Riddle::name)
        .containsExactly("A3", "A4");
    verify(writer, never()).write("A0", "  \n");
  }

  @Test
  void eachBatchSaysHowManyArticlesHaveBeenWorkedThrough() throws Exception {
    articles(RiddleBuilder.BATCH + 2);
    final Logger log = (Logger) LoggerFactory.getLogger(RiddleBuilder.class);
    final ListAppender<ILoggingEvent> events = new ListAppender<>();
    events.start();
    log.addAppender(events);
    try {
      builder(100).build(Fixtures.TREK, List.of(), saved::add);
    } finally {
      log.detachAppender(events);
    }
    assertThat(events.list)
        .extracting(ILoggingEvent::getFormattedMessage)
        .contains(
            "star-trek: "
                + RiddleBuilder.BATCH
                + " riddles from the first "
                + RiddleBuilder.BATCH
                + " articles",
            "star-trek: "
                + (RiddleBuilder.BATCH + 2)
                + " riddles from the first "
                + (RiddleBuilder.BATCH + 2)
                + " articles");
  }

  @Test
  void itStopsAtAsManyRiddlesAsAskedForAndSavesAfterEveryBatch() throws Exception {
    articles(3 * RiddleBuilder.BATCH);

    // One more than a batch: the second batch is worked on, and only its first riddle kept.
    final int wanted = RiddleBuilder.BATCH + 1;
    final List<Riddle> built = builder(wanted).build(Fixtures.TREK, List.of(), saved::add);

    assertThat(built).hasSize(wanted);
    assertThat(built).extracting(Riddle::name).last().isEqualTo("A" + RiddleBuilder.BATCH);
    assertThat(saved).hasSize(2);
    assertThat(saved.get(0)).hasSize(RiddleBuilder.BATCH);
    assertThat(saved.get(1)).isEqualTo(built);
    verify(library, never()).opening("m/A" + 2 * RiddleBuilder.BATCH + ".md", 4);
  }

  @Test
  void exactlyABatchOfRiddlesNeedsNoSecondBatch() throws Exception {
    articles(3 * RiddleBuilder.BATCH);
    assertThat(builder(RiddleBuilder.BATCH).build(Fixtures.TREK, List.of(), saved::add))
        .hasSize(RiddleBuilder.BATCH);
    assertThat(saved).hasSize(1);
    verify(library, never()).opening("m/A" + RiddleBuilder.BATCH + ".md", 4);
  }

  @Test
  void whenTheArticlesRunOutThereAreFewerRiddles() throws Exception {
    articles(RiddleBuilder.BATCH + 2);
    assertThat(builder(100).build(Fixtures.TREK, List.of(), saved::add))
        .hasSize(RiddleBuilder.BATCH + 2);
    assertThat(saved).hasSize(2);

    when(articles.of(Fixtures.WARS)).thenReturn(List.of());
    assertThat(builder(100).build(Fixtures.WARS, List.of(), saved::add)).isEmpty();
    assertThat(saved).hasSize(2);
  }

  @Test
  void aWriterThatBreaksStopsTheRun() throws Exception {
    articles(1);
    when(writer.write("A0", "text of m/A0.md")).thenThrow(new IllegalArgumentException("broken"));
    assertThatThrownBy(() -> builder(10).build(Fixtures.TREK, List.of(), saved::add))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("writing a riddle failed")
        .hasRootCauseInstanceOf(IllegalArgumentException.class);
    assertThat(saved).isEmpty();
  }
}
