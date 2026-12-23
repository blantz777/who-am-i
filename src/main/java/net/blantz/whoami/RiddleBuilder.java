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

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.function.Consumer;
import net.blantz.appcommons.Library;
import net.blantz.whoami.Articles.Article;
import net.blantz.whoami.WhoAmIProperties.Topic;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Builds a topic's riddles file ahead of time: one riddle for each of its best-known articles that
 * is about a character, until there are as many as the settings ask for. Riddles already written
 * are kept, so a run that stopped early carries on where it left off.
 */
public class RiddleBuilder {

  /** How many articles are worked on before the riddles so far are handed over. */
  static final int BATCH = 12;

  private static final Logger LOG = LoggerFactory.getLogger(RiddleBuilder.class);

  private final Articles articles;
  private final Library library;
  private final RiddleWriter writer;
  private final WhoAmIProperties props;
  private final ExecutorService workers;

  /**
   * @param articles picks a topic's articles
   * @param library reads an article's start
   * @param writer writes a riddle
   * @param props how many riddles, how much of an article
   * @param workers run the writing; as many at once as the models should be asked at once
   */
  public RiddleBuilder(
      final Articles articles,
      final Library library,
      final RiddleWriter writer,
      final WhoAmIProperties props,
      final ExecutorService workers) {
    this.articles = articles;
    this.library = library;
    this.writer = writer;
    this.props = props;
    this.workers = workers;
  }

  /**
   * A topic's riddles, best-known article first.
   *
   * @param topic the topic
   * @param existing the riddles written before, which are kept for the articles still picked
   * @param progress handed the riddles so far after every batch, to save them; until the run has
   *     all it wants, they include the kept riddles of articles not reached yet
   * @return the riddles: as many as the settings ask for, or fewer when the articles ran out
   * @throws IOException if Qdrant can't be asked which articles the topic has
   * @throws InterruptedException if interrupted while waiting
   */
  public List<Riddle> build(
      final Topic topic, final List<Riddle> existing, final Consumer<List<Riddle>> progress)
      throws IOException, InterruptedException {
    final Map<String, Riddle> written = new HashMap<>();
    existing.forEach(q -> written.putIfAbsent(q.name().toLowerCase(Locale.ROOT), q));
    final List<Article> picked = articles.of(topic);
    // The riddles kept for articles not reached yet: saved with every batch, so that a run
    // which stops early loses none of them.
    final Map<String, Riddle> later = new LinkedHashMap<>();
    for (final Article article : picked) {
      final String key = article.name().toLowerCase(Locale.ROOT);
      final Riddle kept = written.get(key);
      if (kept != null) later.put(key, kept);
    }
    final List<Riddle> riddles = new ArrayList<>();
    for (int from = 0; from < picked.size() && riddles.size() < props.riddles(); from += BATCH) {
      final List<Article> batch = picked.subList(from, Math.min(from + BATCH, picked.size()));
      final List<Callable<Optional<Riddle>>> jobs = new ArrayList<>();
      for (final Article article : batch) {
        final Riddle before = later.remove(article.name().toLowerCase(Locale.ROOT));
        jobs.add(before != null ? () -> Optional.of(before) : () -> write(article));
      }
      for (final Future<Optional<Riddle>> done : workers.invokeAll(jobs)) {
        try {
          done.get().filter(q -> riddles.size() < props.riddles()).ifPresent(riddles::add);
        } catch (final ExecutionException e) {
          throw new IllegalStateException("writing a riddle failed", e);
        }
      }
      LOG.info(
          "{}: {} riddles from the first {} articles",
          topic.id(),
          riddles.size(),
          from + batch.size());
      final List<Riddle> soFar = new ArrayList<>(riddles);
      if (riddles.size() < props.riddles()) soFar.addAll(later.values());
      progress.accept(List.copyOf(soFar));
    }
    return List.copyOf(riddles);
  }

  private Optional<Riddle> write(final Article article) throws InterruptedException {
    final String text;
    try {
      text = library.opening(article.path(), props.chunks());
    } catch (final IOException e) {
      LOG.warn("{}: its text can't be read, {}", article.name(), e.toString());
      return Optional.empty();
    }
    return text.isBlank() ? Optional.empty() : writer.write(article.name(), text);
  }
}
