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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import net.blantz.appcommons.Library;
import net.blantz.whoami.Articles.Article;
import org.junit.jupiter.api.Test;

class ArticlesTest {

  private final Library library = mock(Library.class);

  @Test
  void aTopicsArticlesAreItsBiggestByNameOncePerName() throws Exception {
    when(library.biggestArticles("memory-alpha", 50))
        .thenReturn(
            List.of(
                "memory-alpha/Spock.md",
                "memory-alpha/Caretaker (episode).md",
                "memory-alpha/Rick Berman.md",
                "memory-alpha/TREKKIE.md",
                "memory-alpha/Old Trekkie.md",
                "memory-alpha/Trekkies.md",
                "memory-alpha/Worf.md",
                "memory-alpha/spock (mirror).md",
                "memory-alpha/Deep Space 9.md"));
    final List<String> named =
        List.of(
            "memory-alpha/Spock.md",
            "memory-alpha/Rick Berman.md",
            "memory-alpha/Trekkies.md",
            "memory-alpha/Worf.md",
            "memory-alpha/Deep Space 9.md");
    // The library leaves out the one about a real person.
    when(library.without(named, List.of("birthday:")))
        .thenReturn(
            List.of(
                "memory-alpha/Spock.md",
                "memory-alpha/Trekkies.md",
                "memory-alpha/Worf.md",
                "memory-alpha/Deep Space 9.md"));

    assertThat(new Articles(library, Fixtures.props()).of(Fixtures.TREK))
        .containsExactly(
            new Article("memory-alpha/Spock.md", "Spock"),
            new Article("memory-alpha/Trekkies.md", "Trekkies"),
            new Article("memory-alpha/Worf.md", "Worf"),
            new Article("memory-alpha/Deep Space 9.md", "Deep Space 9"));
    // No episode, no skipped name or name ending in one, no second article of the same name is
    // asked about.
    verify(library).without(named, List.of("birthday:"));
  }

  @Test
  void aTopicWithoutArticlesHasNone() throws Exception {
    when(library.biggestArticles("wookieepedia", 50)).thenReturn(List.of());
    when(library.without(List.of(), List.of("birthday:"))).thenReturn(List.of());
    assertThat(new Articles(library, Fixtures.props()).of(Fixtures.WARS)).isEmpty();
  }
}
