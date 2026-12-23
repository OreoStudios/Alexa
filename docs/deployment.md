# Deployment

```sh
mvn verify
scripts/index.sh /path/to/OEssentials
ollama pull qwen3:8b
ALEXA_API_KEYS=website=$(openssl rand -hex 24),discord=$(openssl rand -hex 24) java -jar target/alexa-0.1.0-SNAPSHOT.jar --spring.profiles.active=ai
```

Or with Docker Compose:

```sh
cp .env.example .env   # fill in ALEXA_API_KEYS at minimum
docker compose -f compose.ai.yaml up -d --build
```

`compose.ai.yaml` mounts `./data/knowledge.jsonl.gz` and `./data/code.jsonl.gz` read-only — build them once with
`scripts/index.sh` on a machine that holds the private OEssentials checkout, then copy them next to `compose.ai.yaml`.
The container itself runs read-only with all capabilities dropped; nothing proprietary is baked into the image.

## OpenAI

Put `ALEXA_PROVIDER=openai` and `OPENAI_API_KEY=...` in `.env` next to `pom.xml` (Git ignores it), or in the
environment of the `alexa` service in `compose.ai.yaml`. Set `ALEXA_OPENAI_READS_SOURCE=true` only if you are
comfortable with matching source-code passages being sent to OpenAI when the documentation alone cannot answer.

## Discord bot

```sh
cp .env.example .env   # fill in DISCORD_BOT_TOKEN, ALEXA_URL, ALEXA_DISCORD_KEY (the discord key of ALEXA_API_KEYS)
docker compose -f compose.ai.yaml --profile discord up -d --build
```

See [discord-bot/README.md](../discord-bot/README.md) for the intents, permissions and support-channel behaviour.
