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

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RiddleFileTest {

  @TempDir Path dir;

  @Test
  void whatIsWrittenIsReadBack() throws Exception {
    final Path file = dir.resolve("star-trek.json");
    final List<Riddle> riddles =
        List.of(
            new Riddle("Q", List.of("I snap my fingers.", "I am of the Continuum."), "“Home” – Q."),
            Fixtures.riddle("Worf"));

    RiddleFile.write(file, List.of(Fixtures.riddle("Old")));
    RiddleFile.write(file, riddles);

    try (InputStream in = Files.newInputStream(file)) {
      assertThat(RiddleFile.read(in)).isEqualTo(riddles);
    }
    // One field a line, so a change to one riddle is one small change in git; nothing left over.
    assertThat(Files.readString(file))
        .contains("\"name\" : \"Q\"")
        .contains("\"clues\" : [ \"I snap my fingers.\", \"I am of the Continuum.\" ]")
        .contains("“Home” – Q.")
        .endsWith("]\n");
    try (Stream<Path> files = Files.list(dir)) {
      assertThat(files).containsExactly(file);
    }
  }

  @Test
  void aFileThatIsNotAListOfRiddlesIsAnError() {
    assertThatThrownBy(
            () ->
                RiddleFile.read(
                    new ByteArrayInputStream("{\"a\":1}".getBytes(StandardCharsets.UTF_8))))
        .isInstanceOf(IOException.class);
  }
}
