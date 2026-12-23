package fr.elias.alexa.ingestion;

import fr.elias.alexa.knowledge.Passage;
import java.util.*;
import java.util.regex.*;

/**
 * Turns proprietary Java into publishable facts: configuration keys with their defaults, accepted
 * values and the messages a server owner sees. No statement, comment, signature or path leaves this
 * class, so nothing the model is given can reproduce the source.
 */
final class SourceFacts {
    /** Build tooling, tests and anything handling web panel or Discord credentials says nothing a server owner needs. */
    private static final Pattern EXCLUDED = Pattern.compile(
            "(?i)(^|/)(test|webpanel|redis|sync|proxy|discord)(/|$)|licen[cs]e|licensing|antitamper|obfuscation");
    private static final Pattern SETTING = Pattern.compile(
            "\\.(?:get|is|opt)(String|Int|Boolean|Double|Long|StringList|List|ConfigurationSection)\\(\\s*\"([A-Za-z0-9_.-]{2,80})\"\\s*(?:,\\s*(\"[^\"\\\\]{0,80}\"|-?[0-9.]+[dDfFlL]?|true|false))?\\s*\\)");
    private static final Pattern CASES = Pattern.compile("\\bcase\\s+((?:\"[a-zA-Z0-9_-]{2,40}\"\\s*,?\\s*)+)(?:->|:)");
    private static final Pattern VALUES = Pattern.compile("\\b(?:Set|List)\\.of\\(\\s*((?:\"[a-zA-Z0-9_-]{2,40}\"\\s*,\\s*)+\"[a-zA-Z0-9_-]{2,40}\")\\s*\\)");
    private static final Pattern ENUM = Pattern.compile("\\benum\\s+(\\w+)[^{]*\\{\\s*((?:[A-Z][A-Z0-9_]*\\s*(?:\\([^;{}]*?\\))?\\s*,?\\s*)+)");
    private static final Pattern MESSAGE = Pattern.compile(
            "(?:warning|severe|problem|problems\\.add|Exception|sendMessage)\\((?:[^\"\\n;]{0,40})\"([^\"\\\\\\n]{15,200})\"");
    private static final Pattern PERMISSION = Pattern.compile("\"(oreo(?:\\.[a-z0-9_-]+){1,6})\"");
    private static final Pattern QUOTED = Pattern.compile("\"([^\"]+)\"");
    private static final Pattern CONSTANT = Pattern.compile("(?:^|,)\\s*([A-Z][A-Z0-9_]*)");

    static boolean excluded(String path) {
        return EXCLUDED.matcher(path).find();
    }

    static List<Passage> extract(String path, String java) {
        if (excluded(path)) return List.of();
        String code = java.replaceAll("(?s)/\\*.*?\\*/", "").replaceAll("(?m)(^|\\s)//.*$", "");
        Set<String> settings = new TreeSet<>(), values = new TreeSet<>(), messages = new LinkedHashSet<>(), permissions = new TreeSet<>();
        SETTING.matcher(code).results().forEach(m -> settings.add(m.group(2) + " (" + type(m.group(1))
                + (m.group(3) == null ? "" : ", default " + m.group(3).replace("\"\"", "empty")) + ")"));
        for (Pattern pattern : List.of(CASES, VALUES))
            pattern.matcher(code).results().forEach(m -> QUOTED.matcher(m.group(1)).results().forEach(q -> values.add(q.group(1))));
        ENUM.matcher(code).results().forEach(m -> {
            String names = String.join(", ", CONSTANT.matcher(m.group(2).replaceAll("\\([^)]*\\)", "")).results()
                    .map(c -> c.group(1)).toList());
            if (!names.isEmpty()) values.add(words(m.group(1)) + ": " + names);
        });
        MESSAGE.matcher(code).results().forEach(m -> messages.add(m.group(1).strip()));
        PERMISSION.matcher(code).results().forEach(m -> permissions.add(m.group(1)));

        String topic = topic(path);
        List<Passage> result = new ArrayList<>();
        section(result, topic, "Configuration keys OEssentials reads for " + topic, settings);
        section(result, topic, "Values and names OEssentials recognises for " + topic, values);
        section(result, topic, "Messages OEssentials can show or log for " + topic, messages);
        section(result, topic, "Permissions OEssentials checks for " + topic, permissions);
        return result;
    }

    private static void section(List<Passage> result, String topic, String title, Collection<String> facts) {
        var text = new StringBuilder();
        for (String fact : facts) {
            if (text.length() + fact.length() > DocumentChunker.TARGET) {
                add(result, topic, title, text);
                text.setLength(0);
            }
            text.append("- ").append(fact).append('\n');
        }
        add(result, topic, title, text);
    }

    private static void add(List<Passage> result, String topic, String title, StringBuilder text) {
        if (!text.isEmpty()) result.add(new Passage("plugin behaviour: " + topic + " #" + (result.size() + 1), title, text.toString(), null));
    }

    private static String type(String getter) {
        return switch (getter) {
            case "Int", "Long" -> "whole number";
            case "Double" -> "number";
            case "Boolean" -> "true/false";
            case "StringList", "List" -> "list";
            case "ConfigurationSection" -> "section";
            default -> "text";
        };
    }

    /** {@code .../oessentials/kits/KitManager.java} becomes "kits: kit manager". */
    private static String topic(String path) {
        String[] parts = path.split("/");
        String file = words(parts[parts.length - 1].replaceFirst("\\.java$", ""));
        for (int i = 0; i < parts.length - 2; i++)
            if (parts[i].equalsIgnoreCase("oessentials")) return parts[i + 1] + ": " + file;
        return file;
    }

    private static String words(String name) {
        return name.replaceAll("(?<=[a-z0-9])(?=[A-Z])", " ").toLowerCase(Locale.ROOT);
    }

    private SourceFacts() {}
}
