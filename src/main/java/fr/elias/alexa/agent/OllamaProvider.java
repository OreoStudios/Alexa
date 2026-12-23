package fr.elias.alexa.agent;

import java.util.Map;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("ai")
@ConditionalOnProperty(name = "alexa.model.provider", havingValue = "ollama")
class OllamaProvider implements ModelProvider {
    private final boolean thinking;

    OllamaProvider(@Value("${alexa.agent.thinking}") boolean thinking) {
        this.thinking = thinking;
    }

    @Override public ChatOptions text(int maxTokens) {
        return thinking ? OllamaChatOptions.builder().enableThinking().build()
                : OllamaChatOptions.builder().disableThinking().numPredict(maxTokens).build();
    }

    @Override public ChatOptions json(String name, Map<String, Object> schema, int maxTokens) {
        return OllamaChatOptions.builder().disableThinking().temperature(0.0).numPredict(maxTokens).format(schema).build();
    }

    @Override public boolean tools() {
        return true;
    }
}
