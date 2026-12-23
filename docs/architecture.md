# Architecture

```
website backend ─┐                       ┌─ knowledge    search in the bundle
Discord bot ─────┼─ security ─ agent ────┼─ diagnostics  log problems, addresses masked
test page ───────┘   key, user, limit    └─ Ollama or OpenAI
```

| Module | Job |
| --- | --- |
| `agent` | Plans a question, answers it, remembers conversations, serves the API and the Discord endpoints |
| `knowledge` | The bundle and hybrid search |
| `ingestion` | Builds the bundle (`index` profile) |
| `diagnostics` | Finds the lines that matter in a server log |
| `security` | API keys, users, hourly limits |

`ApplicationModules.verify()` checks the module boundaries in the tests.

Alexa does not build or change anything on a server: unlike ZYRA (CustomiZer's equivalent assistant), OEssentials has
no generated content to assemble, so there is no `generation` module. Alexa only answers from the documentation, the
plugin's own configuration defaults, and (optionally) facts read from its source code.
