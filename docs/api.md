# API

Every request needs `X-Alexa-Key`, the key of the calling application, and `X-Alexa-User`, the id of the user that
application has authenticated. Never put the key in a web page: the website's own backend calls Alexa.

| Request | Purpose |
| --- | --- |
| `POST /api/v1/agent/ask` | `{"message": "...", "conversationId": null}`. Questions and pasted server logs |
| `POST /api/v1/discord/ask` | Used by the Discord bot for a slash command. Answers 202 and edits the Discord reply later |
| `POST /api/v1/discord/message` | A message of the support channel. Answers 202, then replies in Discord if the message needs support |
| `GET /api/v1/status` | Public |

An answer to `/api/v1/agent/ask` looks like this. Send `conversationId` back to continue the same conversation.

```json
{"message": "...", "conversationId": "uuid", "sources": ["Guide > Kits"]}
```

For `/api/v1/discord/ask`, send what the bot received from Discord:

```json
{"application": "<app id>", "token": "<interaction token>", "channel": "<channel id>", "question": "...", "attachment": null}
```

For `/api/v1/discord/message`, forward the raw `MESSAGE_CREATE` gateway event and the bot's own token (used only to
send the reply and never stored):

```json
{"token": "<bot token>", "event": { "...": "the gateway payload's \"d\" object, or the whole dispatch" }}
```

401 unknown key, 400 missing user or message, 429 hourly limit, 503 busy (see `Retry-After`), 502 the model failed.

Conversations live in memory: 12 turns each, 1000 conversations, gone after a restart.

## Settings

| Variable | Default | |
| --- | --- | --- |
| `ALEXA_API_KEYS` | required | `website=<key>,discord=<key>`, at least 24 characters each |
| `ALEXA_PROVIDER` | `ollama` | `ollama` or `openai` |
| `ALEXA_OPENAI_READS_SOURCE` | false | Send matching source code to OpenAI when the documentation lacks the answer |
| `ALEXA_CHAT_MODEL` | `qwen3:8b` | Any Ollama model that supports tools |
| `OPENAI_API_KEY` | | Required for `openai` |
| `ALEXA_OPENAI_MODEL` | `gpt-5.1-mini` | |
| `ALEXA_OPENAI_EFFORT` | `low` | `none`, `low`, `medium`, `high`: reasoning before each answer |
| `ALEXA_REQUESTS_PER_HOUR` | 40 | Per user |
| `ALEXA_PARALLEL` | 1 | Questions at the same time, raise it with `OLLAMA_NUM_PARALLEL` |
| `ALEXA_CONTEXT` | 12288 | Ollama only: model context in tokens |
| `ALEXA_MODEL_TIMEOUT` | 5m | Per model call |
| `ALEXA_THINKING` | false | Ollama only: slower, for reasoning models |
| `ALEXA_KNOWLEDGE_BUNDLE`, `ALEXA_CODE_BUNDLE` | `data/...` | File paths |
| `OLLAMA_BASE_URL` | `http://localhost:11434` | |
