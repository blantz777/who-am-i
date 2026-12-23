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
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.blantz.whoami.WhoAmIProperties.Topic;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

/**
 * Every topic's riddles, read once as the app starts from the files that come with it ({@code
 * riddles/<topic>.json}). They were written ahead of time, so playing asks no model and no other
 * service.
 */
@Service
public class RiddleBank {

  /** Where the files are on the classpath. */
  static final String FOLDER = "riddles/";

  private static final Logger LOG = LoggerFactory.getLogger(RiddleBank.class);

  private final Map<String, List<Riddle>> byTopic = new HashMap<>();

  @Autowired
  public RiddleBank(final WhoAmIProperties props) {
    this(props, FOLDER);
  }

  RiddleBank(final WhoAmIProperties props, final String folder) {
    for (final Topic topic : props.topics()) {
      final String name = folder + topic.id() + ".json";
      final ClassPathResource file = new ClassPathResource(name);
      if (!file.exists()) {
        LOG.warn("{} has no riddles file ({})", topic.id(), name);
        continue;
      }
      try (InputStream in = file.getInputStream()) {
        final List<Riddle> riddles = onePerName(RiddleFile.read(in));
        byTopic.put(topic.id(), riddles);
        LOG.info("{}: {} riddles", topic.id(), riddles.size());
      } catch (final IOException e) {
        LOG.warn("{} can't be read: {}", name, e.toString());
      }
    }
  }

  /** A topic's riddles, best-known character first; none for a topic without a file. */
  public List<Riddle> riddles(final String topic) {
    return byTopic.getOrDefault(topic, List.of());
  }

  /** The first riddle of each name: an answer is never also a wrong answer beside itself. */
  private static List<Riddle> onePerName(final List<Riddle> all) {
    final Set<String> seen = new HashSet<>();
    final List<Riddle> kept = new ArrayList<>();
    for (final Riddle q : all) {
      if (seen.add(q.name().toLowerCase(Locale.ROOT))) kept.add(q);
    }
    return List.copyOf(kept);
  }
}
