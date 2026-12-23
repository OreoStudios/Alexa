# Alexa Discord bot

Native OWLang (LLVM) on OWCord. Alexa lives in one support channel: people just write there, no command needed.
She shows a "ask me anything in my channel!" custom status, replies to questions and problems about OEssentials,
replies with just 👋 when someone names her with nothing else to go on (no language barrier that way), and stays
silent for small talk, for bots, and when someone replies to another person.

| Variable | |
| --- | --- |
| `DISCORD_BOT_TOKEN` | From the Discord developer portal |
| `ALEXA_URL` | Alexa's `https://` address, OWLang's HTTP client accepts nothing else |
| `ALEXA_KEY` | The `discord` key of `ALEXA_API_KEYS` |
| `DISCORD_CHANNEL_ID` | The support channel. Empty turns the bot off (it joins the Gateway with no intents and reads nothing) |

## Support channel

Every message in the channel is sent to Alexa and its model, also the ones it does not answer, so tell your users.
Each one counts towards the hourly limit. People can attach a log (`logs/latest.log`). Anybody can go on with a
conversation by replying to one of Alexa's messages. After a restart she only knows the message that was replied to,
so a log has to be attached again.

- Turn on **Message Content Intent** under Bot in the developer portal, otherwise Discord closes the connection.
- The bot needs View Channel, Send Messages, Attach Files and Read Message History there.
- The bot passes its token to Alexa with each message, because Alexa writes the reply. Alexa does not store or log it.

```sh
docker build -t alexa-bot discord-bot                                   # compiles and runs the offline tests
docker compose -f compose.ai.yaml --profile discord up -d --build       # next to Alexa
```

Invite it with just the `bot` scope. No slash commands are registered, so `applications.commands` is not needed.
