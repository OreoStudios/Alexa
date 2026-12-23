package fr.elias.alexa.ingestion;

import java.nio.file.*;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class SourceFactsTest {
    private static final String JAVA = """
            /** Secret design notes. */
            final class KitManager {
                enum Mode { FAST(1), SLOW(2); }
                void load(Section s) { // private remark
                    double proprietaryFormula = s.getDouble("kit.cooldown", 0.5) * 42;
                    boolean on = s.getBoolean("enabled");
                    switch (kind) { case "starter", "vip" -> run(); }
                    if (!player.hasPermission("oreo.kits.use")) throw new IllegalArgumentException("Kit cooldown must be 0 to 3");
                }
            }
            """;

    @Test void keepsFactsAndNeverCode() {
        String text = SourceFacts.extract("fr/elias/oessentials/kits/internal/KitManager.java", JAVA).stream()
                .map(p -> p.reference() + p.title() + p.text()).collect(Collectors.joining());
        for (String fact : List.of("kit.cooldown (number, default 0.5)", "enabled (true/false)", "starter", "vip",
                "mode: FAST, SLOW", "Kit cooldown must be 0 to 3", "kits: kit manager", "oreo.kits.use"))
            assertTrue(text.contains(fact), fact + " missing in " + text);
        for (String secret : List.of("proprietaryFormula", "42", "Secret design", "private remark", "void", "KitManager", "getDouble"))
            assertFalse(text.contains(secret), secret);
    }

    @Test void skipsWebPanelDiscordAndLicensingCode() {
        for (String path : List.of("fr/elias/oessentials/webpanel/api/Checkout.java", "fr/elias/oessentials/util/LicenseCheck.java",
                "fr/elias/oessentials/discord/Link.java"))
            assertTrue(SourceFacts.extract(path, JAVA).isEmpty(), path);
    }

    @Test void indexesPublishedFilesAndSourceFactsWithoutCredentials(@TempDir Path root) throws Exception {
        Path docs = Files.createDirectories(root.resolve("docs")), source = Files.createDirectories(root.resolve("src/fr/elias/oessentials/kits/internal"));
        Files.writeString(docs.resolve("guide.md"), "# Guide\nintro\n## Kits\nSet the cooldown.\n```yaml\n# not a heading\n```\n## Keys\ntoken: ghp_" + "a1".repeat(15));
        Files.writeString(source.resolve("KitManager.java"), JAVA);
        Path single = Files.writeString(root.resolve("plugin.yml"), "commands: {kit: {}}");
        var passages = BundleBuilder.collect(List.of(docs, single), List.of(root.resolve("src")), "1");
        String text = passages.stream().map(p -> p.title() + "\n" + p.text()).collect(Collectors.joining("\n"));
        assertTrue(text.contains("Guide > Kits") && text.contains("# not a heading") && text.contains("commands: {kit: {}}"), text);
        assertTrue(text.contains("kit.cooldown"));
        for (String forbidden : List.of("ghp_", "proprietaryFormula")) assertFalse(text.contains(forbidden), forbidden);
    }

    @Test void longTextIsSplitWithoutLoss() {
        String line = "word ".repeat(1000);
        var parts = DocumentChunker.split("a.yml", line + "\nend: true");
        assertTrue(parts.size() > 2 && parts.stream().allMatch(p -> p.text().length() <= DocumentChunker.TARGET + 1));
        assertTrue(parts.getLast().text().endsWith("end: true"));
    }
}
