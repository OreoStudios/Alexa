# Knowledge

Alexa never reads the OEssentials checkout at runtime. Instead, on the machine that holds a private OEssentials
checkout, run the `index` profile to write `data/knowledge.jsonl.gz` (and, if you point it at the Java sources,
`data/code.jsonl.gz`), then copy those two files to wherever Alexa runs.

```sh
mvn verify
scripts/index.sh /path/to/OEssentials
```

`scripts/index.sh` publishes:
- `docs/` — the Markdown guides in the OEssentials repository
- `src/main/resources/config/` — the default configuration files server owners can already read
- `plugin.yml`, `config.yml`, `settings.yml`, `config/lang/lang_en.yml`

And, from `src/main/java`, extracts facts only (never the code itself) via `SourceFacts`: configuration keys with
their defaults, accepted command/case values, enum values, permissions (`oreo.*`), and user-facing messages. Code
under any `webpanel`, `redis`, `sync`, `proxy` or `discord` package, or anything about licensing, is skipped entirely
— that is for the Oreo Studios team, not something Alexa should reconstruct from source.

A second, private bundle (`code.jsonl.gz`) holds the Java source itself, chunked by method. It is only ever read by
the **code reader**, a model call that never sees the user's message, and only short facts that pass `CodeGuard` (no
syntax, no internal names, no near-verbatim comments) make it back to the answering model. Leave this file out to run
Alexa on documentation alone.

Re-index for every OEssentials release — an old bundle is ignored once its version no longer matches.
