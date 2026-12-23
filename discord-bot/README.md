# Alexa Discord bot

`/ask question [log]`, native OWLang (LLVM) on OWCord. The bot shows "thinking", passes the question to Alexa, and
Alexa writes the answer into that reply. Each user has one conversation per channel.

| Variable | |
| --- | --- |
| `DISCORD_BOT_TOKEN` | From the Discord developer portal |
| `ALEXA_URL` | Alexa's `https://` address, OWLang's HTTP client accepts nothing else |
| `ALEXA_KEY` | The `discord` key of `ALEXA_API_KEYS` |
| `DISCORD_GUILD_ID` | Optional. Registers the command in one server only, for testing |
| `DISCORD_CHANNEL_ID` | Optional. Also answers normal messages in this one channel |

## Support channel

With `DISCORD_CHANNEL_ID` set, people just write in that channel. Alexa replies to questions and problems about
OEssentials, and stays silent for small talk, for bots, and when someone replies to another person. Requests that
have nothing to do with OEssentials get one fixed sentence. Every message in the channel is sent to Alexa and its
model, also the ones it does not answer, so tell your users. Each one counts towards the hourly limit.

People can attach a log (`logs/latest.log`). Anybody can go on with a conversation by replying to one of Alexa's
messages. After a restart it only knows the message that was replied to, so a log has to be attached again.

- Turn on **Message Content Intent** under Bot in the developer portal, otherwise Discord closes the connection.
- The bot needs View Channel, Send Messages, Attach Files and Read Message History there.
- The bot passes its token to Alexa with each message, because Alexa writes the reply. Alexa does not store or log it.

```sh
docker build -t alexa-bot discord-bot                                   # compiles and runs the offline tests
docker compose -f compose.ai.yaml --profile discord up -d --build       # next to Alexa
```

Invite it with the scopes `bot` and `applications.commands`. Without a support channel it needs no intents and
cannot read messages. Registering `/ask` leaves the application's other commands alone.
