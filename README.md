# Alexa

The OEssentials support agent by Oreo Studios. It answers questions about commands, configuration and permissions,
and reads pasted server logs to find what went wrong. It runs on your own machine with Ollama for free, or with a
paid OpenAI model if you choose that.

- **Answers** come from the OEssentials documentation, its default configuration files, and the commands/permissions
  of one exact release.
- **Clients**: an HTTP API for a website, a Discord bot that answers in its support channel, and a test page at `/`.

Java 21, Spring Boot, Spring Modulith, Spring AI. The Discord bot is native OWLang on OWCord.

Never commit the private OEssentials checkout, the knowledge bundle, credentials, or customer data.

## Run it

```sh
mvn verify
scripts/index.sh /path/to/OEssentials   # writes data/knowledge.jsonl.gz and data/code.jsonl.gz
ollama pull qwen3:8b
ALEXA_API_KEYS=website=$(openssl rand -hex 24) java -jar target/alexa-0.1.0-SNAPSHOT.jar --spring.profiles.active=ai
```

Then open http://localhost:8080 and paste the key. Search works by keywords out of the box. For search by meaning,
run `ollama pull bge-m3` before indexing.

To use OpenAI, put `ALEXA_PROVIDER=openai` and `OPENAI_API_KEY=...` in a file named `.env` next to `pom.xml` (Git
ignores it). See [deployment](docs/deployment.md#openai).

## Documentation

[API](docs/api.md) · [Knowledge](docs/knowledge.md) · [Architecture](docs/architecture.md) · [Deployment](docs/deployment.md) ·
[Discord bot](discord-bot/README.md)
