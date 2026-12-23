package fr.elias.alexa.agent;

import com.fasterxml.jackson.databind.JsonNode;
import fr.elias.alexa.security.Caller;
import jakarta.annotation.PreDestroy;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.Future;
import org.slf4j.*;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/**
 * The bot acknowledges /ask at once, or passes on a message of its support channel, and hands it over. Alexa then fills in the reply
 * itself, because an answer can take longer than the bot's HTTP client waits.
 */
@RestController
@Profile("ai")
@RequestMapping("/api/v1/discord")
class DiscordController {
    private static final Logger LOG = LoggerFactory.getLogger(DiscordController.class);
    private final AgentService agent;
    private final DiscordReplies replies;
    private static final int MAX_TOPICS = 5000;
    /** Which conversation a message of Alexa belongs to, so that anybody in the channel can go on with it by replying. */
    private record Topic(String channel, UUID owner, UUID conversation) {}
    private final Map<String, Topic> topics = Collections.synchronizedMap(new LinkedHashMap<>() {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Topic> eldest) {
            return size() > MAX_TOPICS;
        }
    });
    private final ExecutorService background = Executors.newVirtualThreadPerTaskExecutor();

    DiscordController(AgentService agent, DiscordReplies replies) {
        this.agent = agent;
        this.replies = replies;
    }

    /** @param token the interaction's own token: it can only edit this one reply and expires after 15 minutes */
    record Interaction(@NotNull @Pattern(regexp = "\\d{5,25}") String application, @NotNull @Pattern(regexp = "[A-Za-z0-9_.-]{20,400}") String token,
                       @NotNull @Pattern(regexp = "\\d{5,25}") String channel, @NotBlank @Size(max = 6000) String question,
                       @Size(max = 1000) String attachment) {}

    @PostMapping("/ask")
    @ResponseStatus(HttpStatus.ACCEPTED)
    void ask(@RequestAttribute(Caller.ATTRIBUTE) Caller caller, @Valid @RequestBody Interaction interaction) {
        background.execute(() -> answer(caller.owner(), interaction));
    }

    /** @param token the bot's own token, only used for the replies to this one message and never stored
     *  @param event the MESSAGE_CREATE event as Discord sent it */
    record ChatMessage(@NotNull @Pattern(regexp = "[A-Za-z0-9_.-]{20,400}") String token, @NotNull JsonNode event) {}

    @PostMapping("/message")
    @ResponseStatus(HttpStatus.ACCEPTED)
    void message(@RequestAttribute(Caller.ATTRIBUTE) Caller caller, @Valid @RequestBody ChatMessage chat) {
        DiscordMessage.of(chat.event().path("d")).ifPresent(message -> background.execute(() -> answer(caller.owner(), message, chat.token())));
    }

    void answer(UUID owner, Interaction interaction) {
        respond(topic(owner, interaction.channel()), interaction.question(), interaction.attachment(), false, null,
                DiscordReplies.Target.interaction(interaction.application(), interaction.token()), null);
    }

    void answer(UUID owner, DiscordMessage message, String bot) {
        var target = DiscordReplies.Target.message(message.channel(), message.id(), bot);
        var typing = new CompletableFuture<Future<?>>();
        try {
            var known = message.repliedTo() == null ? null : topics.get(message.repliedTo());
            var topic = known != null && known.channel().equals(message.channel()) ? known : topic(owner, message.channel());
            respond(topic, message.text(), message.attachment(), message.repliedTo() != null,
                    // Without the conversation, for example after a restart, the message itself is all there is to go on.
                    known == null ? message.repliedText() : null, target, () -> typing.complete(background.submit(() -> type(target))));
        } finally {
            if (typing.isDone()) typing.join().cancel(true);
        }
    }

    /** @param accepted null for a command, which always gets an answer. In a chat it runs once the message turns out to need one. */
    private void respond(Topic topic, String question, String attachment, boolean direct, String earlier,
                         DiscordReplies.Target target, Runnable accepted) {
        try {
            if (attachment != null && !attachment.isBlank()) question += "\n" + replies.attachment(attachment);
            var reply = agent.chat(topic.owner(), topic.conversation(), new AgentService.Incoming(question, direct, earlier), accepted).orElse(null);
            if (reply == null) return;
            for (String id : replies.send(target, reply.message())) topics.put(id, topic);
        } catch (Exception e) {
            if (e instanceof InterruptedException) Thread.currentThread().interrupt();
            LOG.error("Could not answer a Discord question: {}", DiscordReplies.reason(e));
            apologise(target, e instanceof AgentService.BusyException ? "I am busy right now, please ask again in a minute."
                    : e instanceof DiscordReplies.AttachmentException ? e.getMessage() : "I could not answer right now, please try again later.");
        }
    }

    /** One conversation per user and channel, so a follow-up question works without replying to anything. */
    private static Topic topic(UUID owner, String channel) {
        return new Topic(channel, owner, UUID.nameUUIDFromBytes(channel.getBytes(StandardCharsets.UTF_8)));
    }

    private void type(DiscordReplies.Target target) {
        try {
            while (true) {
                replies.typing(target);
                Thread.sleep(8000);
            }
        } catch (InterruptedException | RuntimeException e) {
            // Only decoration: the answer itself reports real problems.
        }
    }

    private void apologise(DiscordReplies.Target target, String text) {
        try {
            replies.send(target, text);
        } catch (RuntimeException e) {
            LOG.error("Discord refused the reply: {}", DiscordReplies.reason(e));
        }
    }

    @PreDestroy void stop() {
        background.shutdownNow();
    }
}
