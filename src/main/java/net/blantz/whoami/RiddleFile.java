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

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;

/** A topic's riddles as a file: a JSON list, best-known character first. */
public final class RiddleFile {

  private static final ObjectMapper MAPPER =
      new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);

  private RiddleFile() {}

  /**
   * Reads a riddles file.
   *
   * @throws IOException if it can't be read or isn't a list of riddles
   */
  public static List<Riddle> read(final InputStream in) throws IOException {
    return List.copyOf(MAPPER.readValue(in, new TypeReference<List<Riddle>>() {}));
  }

  /**
   * Writes a riddles file, whole or not at all: to a file beside it first, then moved into place.
   *
   * @throws IOException if it can't be written
   */
  public static void write(final Path file, final List<Riddle> riddles) throws IOException {
    final Path beside = file.resolveSibling(file.getFileName() + ".tmp");
    Files.writeString(beside, MAPPER.writeValueAsString(riddles) + "\n", StandardCharsets.UTF_8);
    Files.move(beside, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
  }
}
