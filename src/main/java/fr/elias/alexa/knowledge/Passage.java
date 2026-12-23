package fr.elias.alexa.knowledge;

import java.util.Objects;

/** One searchable, server-owner-safe piece of OEssentials knowledge. The vector is null without an embedding model. */
public record Passage(String reference, String title, String text, float[] vector) {
    public static final int MAX_TEXT = 4000;

    public Passage {
        Objects.requireNonNull(reference);
        Objects.requireNonNull(title);
        Objects.requireNonNull(text);
        if (reference.isBlank() || text.isBlank() || text.length() > MAX_TEXT)
            throw new IllegalArgumentException("Invalid passage " + reference);
    }

    public Passage withVector(float[] value) {
        return new Passage(reference, title, text, value);
    }
}
