# who-am-i

Who Am I? page + API: pick a world (Star Trek, Star Wars, Marvel, the Arrowverse) and a level, and
guess each character of a round from its clues. A character gives five clues in its own voice, the
hardest first; guess after any of them. A wrong guess, or "Next clue", shows the next one, and the
fewer clues a right guess needs, the more points it gets (5 down to 1; none for a wrong guess on
the last clue). Print a round with every clue and its answers in a line at the foot, or ask for
the answers. Java app (Spring Boot, port 8101). New 2026-12-21 (cluster-build#77): in Forgejo, CI
and cluster-build's composite build, and a container on `mini1`, the same day; public at
`https://www.blantz.net/whoami/` since then too.

**Try it: [www.blantz.net/whoami](https://www.blantz.net/whoami/)**

Playing asks no model and no other service: the clues were written ahead of time and come with
the app, one file per world (`src/main/resources/riddles/<topic>.json`).

## A riddle

```json
{
  "name" : "Worf",
  "clues" : [
    "I bear a scar on my arm from a beast that mauled me during a childhood ritual hunt on the Khitomer colony.",
    "I once kept a pet targ while growing up on the farming colony of Gault.",
    "I was the first Klingon ever to join Starfleet, serving aboard the USS Enterprise and Deep Space 9.",
    "I courted and married the brilliant scientist Jadzia Dax, becoming her husband.",
    "I am best known as the Klingon officer who served on the USS Enterprise (NCC-1701-D)."
  ],
  "fact" : "I am a Klingon warrior and a Starfleet officer."
}
```

Every riddle is about one article of the document collection that is about a character, and its
answer is the article's name. The other names on offer are other characters of the same world.
The `fact`, a sentence of the article, is shown once the character is settled. A file lists its
riddles best-known character first (the biggest article of the world first), one per name.

## The round

`RoundMaker.make(topic, level, seed, riddles)` is plain code with a seeded `java.util.Random`:
the same topic, level and seed give the same round for as long as the topic's file stays the
same, so a round's address (`?topic=star-trek&level=hard&seed=5`) can be shared or printed again.

| Level | Characters | Names to choose from | Drawn from the topic's best-known |
|---|---|---|---|
| Easy | 5 | 4 | 40 |
| Medium | 5 | 6 | 90 |
| Hard | 8 | 10 | all |

The other names are drawn from all of the topic's characters at every level. The scoring is the
page's (`frontend/src/app.js`): the server sends a round with its answers.

## Writing the riddles

Ahead of time, by `WriteRiddlesLiveTest` (test sources; a tool that runs only when `WHOAMI_WRITE`
names the topics). It needs the cluster: Qdrant and two models.

```bash
cd ~/git/ai/cluster-build
WHOAMI_WRITE=star-trek,star-wars,marvel,arrowverse ./gradlew :who-am-i:test --rerun \
    -PskipFrontend --tests '*WriteRiddlesLiveTest' --info
```

1. **The articles** (`Articles`, on app-commons' `Library` and `ArticleTitles`, as in Trivia
   Quiz): the topic's 500 biggest articles, by name, one per name, without lists, works, real
   people (`whoami.real-world-markers`) and the names in `whoami.skip`.
2. **Writing** (`RiddleWriter`): the writing model (`cluster.model.brainiac`) reads the article's
   first four chunks (about 4,000 characters, `Library.opening`) and answers with JSON: the kind,
   five clues in the first person from the hardest to the easiest, and a sentence of the text
   that says who it is. An article that is not about one character inside the story (a species,
   a ship, a place, a list) is answered `{"kind": "none"}` and passed over; so is any kind other
   than `character`.
3. **Checking**, in code and by a second model:
   - there are exactly five clues, each different;
   - each is 15 to 200 characters and has "I", "my" or "me" in it;
   - none mentions an article, a page, an actor or an episode;
   - none uses a word of the name (three letters or more), nor another form of one: a word that
     begins with the same five letters, or, for a name of one word, a word with the name inside;
   - the fact is in the text word for word (case, white space and curly quotes aside);
   - the checking model (`cluster.model.fast`) is given the text and the clues, not the name,
     and must answer with the character.

   A refused try is told to the next one; after three the article is passed over. Nothing checks
   that the clues really go from hard to easy: that is the writing model's judgement.
4. **Saving** (`RiddleBuilder`): three articles at a time (`WHOAMI_THREADS`), until the file holds
   `whoami.riddles` (100). The file is saved after every batch of 12 articles, and a later run
   keeps the riddles already in it. To have a riddle written again, delete it from the file.

The models are asked directly on their node through the router's gateway (`OllamaChat`:
`/ollama/ultra128/api/chat`, `X-Cluster-Priority: background`), for the reasons given in
trivia-quiz's README.

The four files were written on 2026-12-21: Star Trek 100 (from its 2,000 biggest articles, since
most of the first 500 are ships, peoples and places; `WHOAMI_ARTICLES=2000`), Star Wars 96,
Marvel 100, the Arrowverse 99. About 20 minutes a world at three articles at once. Read a new file
through once: the wikis have some people under two names (add the second to `whoami.skip` and
delete its riddle).

`RiddleFilesTest` holds the files that come with the app to the rules a file can be checked for:
five different clues, no name given away, a fact, no skipped name.

## API

| Request | Answer |
|---|---|
| `GET /api/choices` | `{topics: [{id, label, emoji, characters}], levels: [{id, label, characters, choices, hint}]}` |
| `GET /api/round?topic=&level=[&seed=]` | `{topic, level, seed, items: [{clues: [...], choices: ["Spock", ...], answer, because}]}` (`answer` is the right name's place from 0); 404 `{error}` for an unknown topic or level; 503 `{error}` when the topic has fewer than 4 characters |

The answers come with the round: it is a game, and the page marks a guess without asking the
server again. The page uses relative paths (`api()` in `frontend/src/app.js`), so it also works
under a path of a reverse proxy.

## Settings

`application.properties` imports `~/ai-env/cluster/cluster.properties` (`cluster.who-am-i.port`;
for writing the riddles also `cluster.qdrant.rest-url`,
`cluster.ollama.ultra128.gateway-url`, the models and their `num_ctx`) and `~/.config/ai-secrets/`
(`qdrant.api-key`, for writing only). The rest is `whoami.*`, each explained in the file.

## Build and run

```bash
cd ~/git/ai/cluster-build
./gradlew :who-am-i:check       # Spotless, PMD, Error Prone, tests, JaCoCo and vitest 95% gates
./gradlew :who-am-i:bootJar && java -jar ../who-am-i/build/libs/who-am-i-1.0.0.jar    # http://localhost:8101
cd ../who-am-i/frontend && npm run dev                                                 # the page alone, on :5184
```

A container on `mini1` (cluster-build#56): `cluster-build/ops/container-deploy.sh who-am-i` checks, builds the image if it isn't in the registry, starts it and smoke-tests it (`smoke.sh who-am-i`); `--rollback` goes back one image, `--list` shows them. The stack is `cluster-build/ops/containers/mini1/who-am-i/compose.yml`.

## Not done

- `OllamaChat` and `Articles` are copies of Trivia Quiz's (Java Tips has a third `OllamaChat`);
  they belong in cloud-chat and app-commons.
- A wrong name can be another name for the right character when the wiki has both as articles;
  nothing checks for that.
- Typing a name instead of choosing one.

## Licence

This project is licensed under the GNU General Public License, version 3 or later (GPL-3.0-or-later). See [LICENSE](LICENSE).
