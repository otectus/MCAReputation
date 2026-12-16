package dev.otectus.mcareputation.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.otectus.mcareputation.TestPaths;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Every shipped translation carries exactly {@code en_us}'s keys, with the same format arguments.
 *
 * <p>{@link LangParityTest} ties {@code en_us} to the code. This ties the other locales to {@code en_us}: a
 * key missing from one falls back to English mid-screen, a surplus key is dead text, and a translation
 * that drops or adds an argument renders a stray {@code %s} or loses the building's name. The Townstead
 * strings 0.6.2 added are included like every other key. The locale set is pinned too, so a translation
 * cannot silently stop shipping (the Forge branch ships the same three).
 */
class LocaleParityTest {

    /** Minecraft's own argument syntax, from {@code TranslatableContents}: {@code %s}, {@code %2$s}, {@code %%}. */
    private static final Pattern ARGUMENT = Pattern.compile("%(?:(\\d+)\\$)?([A-Za-z%])");

    private static final Set<String> LOCALES = Set.of("en_us.json", "es_es.json", "zh_cn.json");

    private static Path langDirectory() {
        return TestPaths.mainResources().resolve("assets/mcareputation/lang");
    }

    private static Map<String, String> load(Path file) throws IOException {
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            JsonObject object = JsonParser.parseReader(reader).getAsJsonObject();
            Map<String, String> values = new TreeMap<>();
            for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
                values.put(entry.getKey(), entry.getValue().getAsString());
            }
            return values;
        }
    }

    private static List<Path> translations() throws IOException {
        try (Stream<Path> files = Files.list(langDirectory())) {
            return files.filter(path -> path.toString().endsWith(".json"))
                    .filter(path -> !path.getFileName().toString().equals("en_us.json"))
                    .sorted().toList();
        }
    }

    /** The argument indices a string consumes; implicit {@code %s} take the next index, as Minecraft's do. */
    static Set<Integer> arguments(String value) {
        Set<Integer> indices = new TreeSet<>();
        int implicit = 0;
        Matcher matcher = ARGUMENT.matcher(value);
        while (matcher.find()) {
            if ("%".equals(matcher.group(2))) {
                continue;
            }
            indices.add(matcher.group(1) != null ? Integer.parseInt(matcher.group(1)) : ++implicit);
        }
        return indices;
    }

    @Test
    void theShippedLocalesAreExactlyTheExpectedOnes() throws IOException {
        Set<String> shipped = new TreeSet<>();
        try (Stream<Path> files = Files.list(langDirectory())) {
            files.filter(path -> path.toString().endsWith(".json"))
                    .forEach(path -> shipped.add(path.getFileName().toString()));
        }
        assertEquals(new TreeSet<>(LOCALES), shipped,
                "the shipped locales changed; update this list (and the Forge branch) deliberately");
    }

    @Test
    void everyTranslationHasExactlyTheEnglishKeys() throws IOException {
        Set<String> english = load(langDirectory().resolve("en_us.json")).keySet();
        for (Path translation : translations()) {
            Set<String> keys = load(translation).keySet();
            Set<String> missing = new TreeSet<>(english);
            missing.removeAll(keys);
            Set<String> surplus = new TreeSet<>(keys);
            surplus.removeAll(english);
            assertTrue(missing.isEmpty() && surplus.isEmpty(), () -> translation.getFileName()
                    + " is out of step with en_us: missing " + missing + ", surplus " + surplus);
        }
    }

    @Test
    void everyTranslationTakesTheSameArgumentsAsItsEnglish() throws IOException {
        Map<String, String> english = load(langDirectory().resolve("en_us.json"));
        for (Path translation : translations()) {
            Map<String, String> values = load(translation);
            List<String> mismatched = new ArrayList<>();
            for (Map.Entry<String, String> entry : english.entrySet()) {
                String translated = values.get(entry.getKey());
                if (translated != null && !arguments(entry.getValue()).equals(arguments(translated))) {
                    mismatched.add(entry.getKey() + " " + arguments(entry.getValue()) + " vs " + arguments(translated));
                }
                if (translated != null) {
                    assertTrue(!translated.isBlank(), translation.getFileName() + " leaves " + entry.getKey() + " blank");
                }
            }
            assertTrue(mismatched.isEmpty(), () -> translation.getFileName()
                    + " changes the arguments of: " + mismatched);
        }
    }

    @Test
    void positionalAndImplicitArgumentsAreCountedTheWayMinecraftCountsThem() {
        assertEquals(Set.of(1, 2), arguments("%s and %s"));
        assertEquals(Set.of(1, 2), arguments("%2$s 中的 %1$s"));
        assertEquals(Set.of(1), arguments("100%% of %s"));
        assertEquals(Set.of(), arguments("no arguments"));
    }
}
