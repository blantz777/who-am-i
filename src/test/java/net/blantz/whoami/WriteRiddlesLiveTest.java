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

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.blantz.appcommons.Library;
import net.blantz.cloudchat.CloudHttp;
import net.blantz.whoami.WhoAmIProperties.Topic;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Not a test: the tool that writes the riddles files (README, "Writing the riddles"). It runs only
 * when asked to, reads the articles from Qdrant and asks the cluster's models, so it needs the
 * cluster.
 *
 * <pre>
 * cd ~/git/ai/cluster-build
 * WHOAMI_WRITE=star-trek,star-wars ./gradlew :who-am-i:test --rerun -PskipFrontend \
 *     --tests '*WriteRiddlesLiveTest' --info
 * </pre>
 *
 * {@code WHOAMI_WRITE} names the topics; {@code WHOAMI_THREADS} how many articles are worked on at
 * once (3); {@code WHOAMI_RIDDLES} is the setting {@code whoami.riddles}. A topic's file is saved
 * after every batch and a later run keeps what is in it.
 */
@SpringBootTest
@EnabledIfEnvironmentVariable(named = "WHOAMI_WRITE", matches = ".+")
class WriteRiddlesLiveTest {

  private static final Path FOLDER = Path.of("src/main/resources", RiddleBank.FOLDER);

  @Autowired private WhoAmIProperties props;

  @Test
  void writeTheRiddles() throws Exception {
    final Library library =
        new Library(
            props.qdrantUrl(),
            props.qdrantApiKey(),
            props.collection(),
            Duration.ofSeconds(props.timeoutSeconds()));
    final RiddleWriter writer =
        new RiddleWriter(
            new OllamaChat(
                props.gatewayUrl(),
                Map.of(
                    props.writeModel(),
                    new OllamaChat.Model(props.writeNumCtx(), props.writeThink()),
                    props.checkModel(),
                    new OllamaChat.Model(props.checkNumCtx(), props.checkThink())),
                Duration.ofSeconds(props.chatTimeoutSeconds()),
                new CloudHttp(new ObjectMapper())),
            props.writeModel(),
            props.checkModel());
    final String threads = System.getenv().getOrDefault("WHOAMI_THREADS", "3");
    try (ExecutorService workers = Executors.newFixedThreadPool(Integer.parseInt(threads))) {
      final RiddleBuilder builder =
          new RiddleBuilder(new Articles(library, props), library, writer, props, workers);
      for (final String id : System.getenv("WHOAMI_WRITE").split(",", -1)) {
        final Topic topic = props.topic(id.strip()).orElseThrow();
        final Path file = FOLDER.resolve(topic.id() + ".json");
        final List<Riddle> written = builder.build(topic, read(file), r -> save(file, r));
        save(file, written);
        System.out.printf("[whoami] %s: %d riddles in %s%n", topic.id(), written.size(), file);
        assertThat(written).isNotEmpty();
      }
    }
  }

  private static List<Riddle> read(final Path file) throws IOException {
    if (!Files.exists(file)) return List.of();
    try (InputStream in = Files.newInputStream(file)) {
      return RiddleFile.read(in);
    }
  }

  private static void save(final Path file, final List<Riddle> riddles) {
    try {
      Files.createDirectories(file.getParent());
      RiddleFile.write(file, riddles);
    } catch (final IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
