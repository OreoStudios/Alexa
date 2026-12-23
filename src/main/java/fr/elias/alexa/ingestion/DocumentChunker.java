package fr.elias.alexa.ingestion;

import fr.elias.alexa.knowledge.Passage;
import java.util.*;
import java.util.regex.Pattern;

/** Splits published documents along their headings, so a passage keeps the context a reader would have. */
final class DocumentChunker {
    static final int TARGET = 1800;
    private static final Pattern HEADING = Pattern.compile("^#{1,4}\\s+(.+)$");

    static List<Passage> split(String path, String content) {
        String lower = path.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".md")) return markdown(path, content);
        List<Passage> result = new ArrayList<>();
        emit(result, path, path, content);
        return result;
    }

    private static List<Passage> markdown(String path, String content) {
        List<Passage> result = new ArrayList<>();
        String document = null, section = "";
        var body = new StringBuilder();
        boolean fenced = false;
        for (String line : content.split("\\R")) {
            if (line.startsWith("```")) fenced = !fenced;
            var heading = HEADING.matcher(line);
            if (!fenced && heading.matches()) {
                emit(result, path, title(document, section, path), body.toString());
                body.setLength(0);
                if (document == null) document = heading.group(1);
                else section = heading.group(1);
            } else body.append(line).append('\n');
        }
        emit(result, path, title(document, section, path), body.toString());
        return result;
    }

    private static String title(String document, String section, String path) {
        String base = document == null ? path : document;
        return section.isEmpty() ? base : base + " > " + section;
    }

    private static void emit(List<Passage> result, String path, String title, String body) {
        var part = new StringBuilder();
        for (String line : body.strip().split("\\R")) {
            for (int start = 0; start == 0 || start < line.length(); start += TARGET) {
                String piece = line.substring(start, Math.min(line.length(), start + TARGET));
                if (part.length() + piece.length() > TARGET) {
                    add(result, path, title, part);
                    part.setLength(0);
                }
                part.append(piece).append('\n');
            }
        }
        add(result, path, title, part);
    }

    private static void add(List<Passage> result, String path, String title, StringBuilder text) {
        if (!text.toString().isBlank() && !title.matches("(?i).* > (table of )?contents")) result.add(new Passage(path + "#" + (result.size() + 1), title, text.toString().stripTrailing(), null));
    }

    private DocumentChunker() {}
}
