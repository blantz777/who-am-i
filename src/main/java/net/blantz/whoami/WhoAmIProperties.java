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

import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Who Am I?'s settings ({@code whoami.*}). Playing uses only the topics; everything else is for
 * writing the riddles ahead of time.
 *
 * @param topics the topics on offer
 * @param qdrantUrl Qdrant's REST address
 * @param qdrantApiKey its API key; blank sends none
 * @param collection the collection (or alias) the articles are read from
 * @param timeoutSeconds how long one Qdrant request may take
 * @param articles how many of a topic's biggest articles are asked for
 * @param riddles how many riddles a topic's file should hold
 * @param chunks how many chunks from an article's start the model reads
 * @param realWorldMarkers an article whose first chunk has one of these is left out
 * @param skip names that never get a riddle, whatever their case; also a name that ends in one as
 *     its last words ("model" skips "D7 class model")
 * @param gatewayUrl the router's gateway to the node whose models write the riddles
 * @param writeModel the model that writes a riddle
 * @param writeNumCtx its context window, as every client of that model sends it
 * @param writeThink how much it thinks first ({@link OllamaChat.Model})
 * @param checkModel the model that names the character from the text and the clues, as a check
 * @param checkNumCtx its context window
 * @param checkThink how much it thinks first
 * @param chatTimeoutSeconds how long one answer of a model may take
 */
@ConfigurationProperties(prefix = "whoami")
public record WhoAmIProperties(
    @DefaultValue List<Topic> topics,
    @DefaultValue("http://localhost:6333") String qdrantUrl,
    @DefaultValue("") String qdrantApiKey,
    @DefaultValue("documents") String collection,
    @DefaultValue("90") long timeoutSeconds,
    @DefaultValue("500") int articles,
    @DefaultValue("100") int riddles,
    @DefaultValue("4") int chunks,
    @DefaultValue("") List<String> realWorldMarkers,
    @DefaultValue("") List<String> skip,
    @DefaultValue("http://localhost:8080/ollama/ultra128") String gatewayUrl,
    @DefaultValue("gpt-oss:120b") String writeModel,
    @DefaultValue("32768") int writeNumCtx,
    @DefaultValue("low") String writeThink,
    @DefaultValue("qwen3.5:4b") String checkModel,
    @DefaultValue("16384") int checkNumCtx,
    @DefaultValue("false") String checkThink,
    @DefaultValue("300") long chatTimeoutSeconds) {

  /** Lists that are never null and never change. */
  public WhoAmIProperties {
    topics = List.copyOf(topics);
    realWorldMarkers = List.copyOf(realWorldMarkers);
    skip = List.copyOf(skip);
  }

  /**
   * A topic: one {@code source} of the collection.
   *
   * @param id its name in a round's address, and of its riddles file
   * @param label its name on the page
   * @param emoji its picture on the page
   * @param source the {@code source} payload value of its chunks
   */
  public record Topic(String id, String label, String emoji, String source) {}

  /** The topic with this id. */
  public Optional<Topic> topic(final @Nullable String id) {
    return topics.stream().filter(t -> t.id().equals(id)).findFirst();
  }
}
