package fr.elias.alexa.agent;

import com.fasterxml.jackson.databind.*;
import com.sun.net.httpserver.HttpServer;
import fr.elias.alexa.knowledge.*;
import java.net.InetSocketAddress;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.retry.support.RetryTemplate;
import org.springframework.web.client.RestClient;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Runs against a local stand-in and checks what would really be sent to OpenAI. */
class OpenAiProviderTest {
    private static final ObjectMapper JSON = new ObjectMapper();
    private final List<JsonNode> requests = new CopyOnWriteArrayList<>();
    private final List<String> keys = new CopyOnWriteArrayList<>();
    private final Deque<String> answers = new ConcurrentLinkedDeque<>();
    private final KnowledgeBase knowledge = mock(KnowledgeBase.class);
    private HttpServer server;
    private AgentService service;

    @BeforeEach void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            requests.add(JSON.readTree(exchange.getRequestBody()));
            keys.add(exchange.getRequestHeaders().getFirst("Authorization"));
            byte[] body = JSON.writeValueAsBytes(Map.of("id", "1", "object", "chat.completion", "created", 1, "model", "m", "choices",
                    List.of(Map.of("index", 0, "finish_reason", "stop", "message", Map.of("role", "assistant", "content", answers.pop())))));
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        when(knowledge.version()).thenReturn("1");
        when(knowledge.search(any(), any(), anyInt())).thenReturn(List.of(new Passage("g#1", "Kits", "kit.cooldown: 0 to 3", null)));
        var provider = new OpenAiProvider("low");
        var model = provider.openAiChatModel(" test-key ", "some-model", "http://127.0.0.1:" + server.getAddress().getPort(),
                RestClient.builder(), new RetryTemplate());
        service = new AgentService(ChatClient.builder(model), provider, knowledge, 1);
    }

    @AfterEach void stop() {
        server.stop(0);
    }

    @Test void sendsOnlyWhatCurrentModelsAccept() throws Exception {
        answers.addAll(List.of("{\"language\":\"English\",\"topic\":\"oessentials\",\"question\":\"Kit cooldown?\",\"keywords\":[\"kit\",\"cooldown\"]}", "0 to 3"));
        assertEquals("0 to 3", service.ask(UUID.randomUUID(), null, "kit cooldown?").message());
        verify(knowledge).search("kit cooldown?", List.of("kit cooldown?", "kit cooldown"), 12);
        assertEquals(2, requests.size());
        assertEquals("Bearer test-key", keys.getFirst());
        for (JsonNode request : requests) {
            assertEquals("some-model", request.path("model").asText());
            assertEquals("low", request.path("reasoning_effort").asText());
            assertFalse(request.path("store").asBoolean(true));
            for (String refused : List.of("temperature", "max_tokens", "tools", "tool_choice")) assertFalse(request.hasNonNull(refused), refused + " in " + request);
            assertTrue(request.path("max_completion_tokens").asInt() > 4000);
        }
        assertTrue(requests.getFirst().at("/response_format/json_schema/strict").asBoolean());
        assertStrict(requests.getFirst().at("/response_format/json_schema/schema"));
    }

    @Test void needsAKey() {
        assertThrows(IllegalStateException.class, () -> new OpenAiProvider("low").openAiChatModel(" ", "m", "http://localhost", RestClient.builder(), new RetryTemplate()));
    }

    private static void assertStrict(JsonNode schema) {
        assertFalse(schema.has("format") || schema.has("$schema"), schema.toString());
        if (schema.has("properties")) {
            Set<String> names = new HashSet<>(), required = new HashSet<>();
            schema.path("properties").fieldNames().forEachRemaining(names::add);
            schema.path("required").forEach(n -> required.add(n.asText()));
            assertEquals(names, required);
            assertFalse(schema.path("additionalProperties").asBoolean(true));
            schema.path("properties").forEach(OpenAiProviderTest::assertStrict);
        }
        if (schema.has("items")) assertStrict(schema.path("items"));
    }
}
