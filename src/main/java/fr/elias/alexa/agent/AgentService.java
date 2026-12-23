package fr.elias.alexa.agent;

import fr.elias.alexa.diagnostics.LogReader;
import fr.elias.alexa.knowledge.KnowledgeBase;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.Pattern;
import org.slf4j.*;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.*;
import org.springframework.ai.converter.BeanOutputConverter;
import org.springframework.ai.model.ModelOptionsUtils;
import org.springframework.ai.tool.execution.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.stereotype.Service;

/** One question: plan it, then answer it from the knowledge base. */
@Service
@Profile("ai")
class AgentService {
    private static final Logger LOG = LoggerFactory.getLogger(AgentService.class);
    private static final int MAX_HISTORY = 6, MAX_REMEMBERED = 4000, WAIT_SECONDS = 60, MAX_ANSWER = 1500;

    private static final String MISSING = "NOT_IN_DOCS";

    record Reply(String message, UUID conversationId, List<String> sources) {}
    /** @param direct  an explicit reply to one of Alexa's messages
     *  @param earlier that message, for when the conversation is no longer remembered */
    record Incoming(String text, boolean direct, String earlier) {
        Incoming(String text) {
            this(text, false, null);
        }
    }
    record Plan(String language, String topic, String question, List<String> keywords) {}

    /** Closed lists and short words: an open-ended schema lets small models ramble until the answer is cut off. */
    private static final String PLAN_SCHEMA = """
            {"type": "object", "required": ["language", "topic", "question", "keywords"], "properties": {
              "language": {"type": "string", "enum": ["English", "French", "Spanish", "Portuguese", "German", "Italian", "Dutch",
                "Polish", "Russian", "Turkish", "Arabic", "Chinese", "Japanese", "Korean", "Other"]},
              "topic": {"type": "string", "enum": ["oessentials", "unrelated", "chat"]},
              "question": {"type": "string", "maxLength": 200},
              "keywords": {"type": "array", "minItems": 2, "maxItems": 8, "items": {"type": "string", "maxLength": 30}}}}
            """;

    /** Fixed sentences: a refusal costs no second model call, and no clever message can talk it round. */
    private static final Map<String, String> ONLY_OESSENTIALS = Map.of(
            "French", "Je réponds seulement aux questions sur OEssentials : commandes, configuration, permissions et erreurs du serveur.",
            "Spanish", "Solo respondo preguntas sobre OEssentials: comandos, configuración, permisos y errores del servidor.",
            "German", "Ich beantworte nur Fragen zu OEssentials: Befehle, Konfiguration, Rechte und Serverfehler.");
    static final String ONLY_OESSENTIALS_ENGLISH = "I only help with OEssentials: commands, configuration, permissions and server errors.";

    /** Small talk that is still worth a reply: someone named her with nothing else to go on.
     *  An emoji needs no translation, so the model is not asked to pick a language here. */
    private static final Pattern NAMED = Pattern.compile("(?i)\\balexa\\b");
    static final String NAMED_GREETING = "👋";

    static final class BusyException extends RuntimeException {}

    private final ChatClient client;
    private final ChatClient planner;
    private final ModelProvider models;
    private final CodeReader codeReader;
    private final BeanOutputConverter<Plan> plans = new BeanOutputConverter<>(Plan.class);
    private final KnowledgeBase knowledge;
    private final Semaphore slots;
    private final ConversationMemory memory = new ConversationMemory();

    AgentService(ChatClient.Builder builder, ModelProvider models, KnowledgeBase knowledge, @Value("${alexa.agent.parallel}") int parallel) {
        this.models = models;
        this.client = builder.clone().defaultSystem(AlexaPersonality.SYSTEM.formatted(knowledge.version())).defaultOptions(models.text(MAX_ANSWER)).build();
        this.planner = builder.clone().defaultSystem(AlexaPersonality.PLANNER).defaultOptions(
                models.json("plan", ModelOptionsUtils.jsonToMap(PLAN_SCHEMA), 300)).build();
        this.codeReader = new CodeReader(builder, models, knowledge);
        this.knowledge = knowledge;
        this.slots = new Semaphore(parallel, true);
    }

    Reply ask(UUID owner, UUID conversation, String question) throws InterruptedException {
        return chat(owner, conversation, new Incoming(question), null).orElseThrow();
    }

    /** Empty when the message is small talk. accepted runs before the slow part; null answers every message. */
    Optional<Reply> chat(UUID owner, UUID conversation, Incoming incoming, Runnable accepted) throws InterruptedException {
        var session = new ConversationMemory.Session(owner, conversation == null ? UUID.randomUUID() : conversation);
        if (!slots.tryAcquire(WAIT_SECONDS, TimeUnit.SECONDS)) throw new BusyException();
        try {
            String question = incoming.text();
            var history = memory.history(session);
            if (history.isEmpty() && incoming.earlier() != null && !incoming.earlier().isBlank())
                history = List.of(new ConversationMemory.Turn("(earlier message)", cut(incoming.earlier())));
            boolean log = LogReader.isLog(question);
            Plan plan = plan(log ? describe(question) : question, history);
            boolean named = !log && "chat".equals(plan.topic()) && NAMED.matcher(question).find();
            if (accepted != null) {
                if (!log && "chat".equals(plan.topic()) && !named) return Optional.empty();
                accepted.run();
            }
            // Not remembered: small talk must not become the context of the next message.
            if (named) return Optional.of(new Reply(NAMED_GREETING, session.conversation(), List.of()));
            if (!log && ("unrelated".equals(plan.topic()) || "chat".equals(plan.topic()))) {
                String refusal = plan.language() == null ? ONLY_OESSENTIALS_ENGLISH : ONLY_OESSENTIALS.getOrDefault(plan.language(), ONLY_OESSENTIALS_ENGLISH);
                return Optional.of(new Reply(refusal, session.conversation(), List.of()));
            }
            Set<String> sources = new LinkedHashSet<>();
            String answer = answer(question, log, plan, history, sources);
            memory.append(session, new ConversationMemory.Turn(cut(question), cut(answer)));
            return Optional.of(new Reply(answer, session.conversation(), List.copyOf(sources)));
        } finally {
            slots.release();
        }
    }

    /** Without a plan the question is still answered, only with a weaker search. */
    private Plan plan(String question, List<ConversationMemory.Turn> history) {
        String context = "";
        if (!history.isEmpty()) {
            var last = history.getLast();
            context = "PREVIOUS MESSAGE\n" + cut(last.question()) + "\n\nAlexa ANSWERED\n" + last.answer() + "\n\n";
        }
        try {
            Plan plan = plans.convert(planner.prompt().messages(new UserMessage(context + "MESSAGE\n" + question)).call().content());
            if (plan != null) return new Plan("Other".equals(plan.language()) ? null : plan.language(), plan.topic(), plan.question(),
                    Objects.requireNonNullElse(plan.keywords(), List.of()));
        } catch (RuntimeException e) {
            LOG.warn("No plan for this question: {}", e.getMessage());
        }
        return new Plan(null, null, null, List.of());
    }

    private String answer(String question, boolean log, Plan plan, List<ConversationMemory.Turn> history, Set<String> sources) {
        String words = log ? String.join("\n", LogReader.problems(question)) : question;
        List<String> queries = new ArrayList<>();
        // The documentation is in English: the words of a French question would only match by accident.
        if (log || plan.keywords().isEmpty() || "English".equals(plan.language())) queries.add(words);
        if (!plan.keywords().isEmpty()) queries.add(String.join(" ", plan.keywords()));
        String found = "KNOWLEDGE\n" + AgentTools.format(knowledge.search(words, queries, models.passages()), sources);
        String asked = "USER MESSAGE\n" + (log ? describe(question) : question);
        boolean readable = knowledge.hasCode() && plan.question() != null && !plan.question().isBlank();
        if (readable) {
            String answer = say(history, found + asked + replyIn(plan) + "\n(If the KNOWLEDGE does not contain the exact answer, reply only "
                    + MISSING + ".)", sources);
            if (!answer.contains(MISSING)) return answer;
            // The documentation is quicker and easier to read right, so the code only fills its gaps.
            var facts = codeReader.facts(plan.question(), plan.keywords());
            if (!facts.isEmpty()) {
                sources.add("OEssentials source code");
                found += "[Read from the source code]\n- " + String.join("\n- ", facts) + "\n\n";
            }
        }
        return say(history, found + asked + replyIn(plan), sources);
    }

    private String say(List<ConversationMemory.Turn> history, String prompt, Set<String> sources) {
        var messages = messages(history);
        messages.add(new UserMessage(prompt));
        var request = client.prompt().messages(messages);
        if (models.tools()) request = request.tools(new AgentTools(knowledge, sources));
        return orElse(request.call().content(),
                "I could not find an answer. Please try to describe the problem in other words.");
    }

    private static String replyIn(Plan plan) {
        return "\n\n(Write your reply in " + (plan.language() == null ? "the language of the user message" : plan.language()) + ".)";
    }

    /** What the user wrote around a pasted log, then the lines that matter. */
    private static String describe(String log) {
        String words = String.join(" ", log.lines().filter(l -> !l.isBlank() && !l.matches("\\s*(\\[|at |\\.\\.\\. |Caused by|[\\w.$]+(Exception|Error)).*")).limit(5).toList());
        var problems = LogReader.problems(log);
        return cut(words) + "\nServer log, relevant lines:\n" + (problems.isEmpty() ? "(no warnings or errors)" : String.join("\n", problems));
    }

    private static List<Message> messages(List<ConversationMemory.Turn> history) {
        List<Message> messages = new ArrayList<>();
        for (var turn : history.subList(Math.max(0, history.size() - MAX_HISTORY), history.size())) {
            messages.add(new UserMessage(turn.question()));
            messages.add(new AssistantMessage(turn.answer()));
        }
        return messages;
    }

    private static String orElse(String answer, String fallback) {
        return answer == null || answer.isBlank() ? fallback : answer.strip();
    }

    private static String cut(String text) {
        return text.length() <= MAX_REMEMBERED ? text : text.substring(0, MAX_REMEMBERED);
    }

    @Configuration
    @Profile("ai")
    static class Tools {
        /** Bad arguments go back to the model to correct. A runaway loop ends the request. */
        @Bean ToolExecutionExceptionProcessor toolErrors() {
            return DefaultToolExecutionExceptionProcessor.builder().rethrowExceptions(List.of(AgentTools.RunawayException.class)).build();
        }
    }
}
