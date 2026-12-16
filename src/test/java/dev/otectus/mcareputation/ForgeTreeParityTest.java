package dev.otectus.mcareputation;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Properties;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The 0.6.2 Townstead work, compared line for line with the Forge 1.20.1 tree this branch mirrors.
 *
 * <p>The family rule is that this tree mirrors every change made on Forge ({@code docs/PORT_PARITY.md}).
 * For the Townstead work that is checked rather than trusted: every adapter class, {@code IncidentDisplay},
 * the Townstead tests, all three locales, the config switch, the diagnostic command, the API gate's intake
 * calls, the metadata entry, the shared version pins and the shape of {@code docs/TOWNSTEAD.md} must match
 * the Forge tree after exactly the platform substitutions listed below, and nothing else.
 *
 * <p>Runs where the Forge tree sits beside this one ({@code ../../MCAReputation}; build.gradle passes the
 * path when it exists, {@code -PforgeTree} overrides it). A clone of this branch on its own skips the whole
 * class: there is nothing to compare against.
 */
class ForgeTreeParityTest {

    private static final String PROPERTY = "mcareputation.forgeTree";
    private static final String PACKAGE = "dev/otectus/mcareputation/";

    /**
     * Forge spelling to NeoForge spelling: the complete list of tolerated differences in shared main code.
     * Each is a 1.21 or NeoForge API change, recorded in PORT_PARITY.md's loader adaptations.
     */
    private static final List<String[]> MAIN_SUBSTITUTIONS = List.of(
            new String[] {"new net.minecraft.resources.ResourceLocation(",
                    "net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("},
            new String[] {"new ResourceLocation(", "ResourceLocation.fromNamespaceAndPath("},
            new String[] {"ResourceLocation.tryBuild(", "ResourceLocation.fromNamespaceAndPath("},
            new String[] {"import net.minecraftforge.fml.ModList;", "import net.neoforged.fml.ModList;"},
            new String[] {"import javax.annotation.Nullable;", "import org.jetbrains.annotations.Nullable;"});

    /** The tests add one: 1.21 replaced {@code LiteralContents} with {@code PlainTextContents}. */
    private static final List<String[]> TEST_SUBSTITUTIONS = Stream.concat(MAIN_SUBSTITUTIONS.stream(),
            Stream.<String[]>of(new String[] {"LiteralContents", "PlainTextContents"})).toList();

    /**
     * The binding probe locates the compiled classes differently: ModDevGradle runs tests from
     * build/minecraft-junit, so this branch asks {@link TestPaths}. That one method, and the import only the
     * Forge version needs, are the probe's only tolerated difference.
     */
    private static final Pattern COMPILED_CLASSES = Pattern.compile(
            "(?s)(    /\\*\\* ModDevGradle runs tests[^\\n]*\\n)?    private static Path compiledClasses\\(\\) \\{.*?\\n    }\\n");

    /** The diagnostic's loader line names the loader it runs on; everything else in it is shared. */
    private static final Pattern LOADER_DESCRIPTION = Pattern.compile(
            "(?s)    /\\*\\* \"[A-Za-z]+ [0-9.]+ on Minecraft [0-9.]+\", from the running loader\\. \\*/\\n"
                    + "    private static String loaderDescription\\(\\) \\{.*?\\n    }\\n");

    private static Path forgeTree() {
        String configured = System.getProperty(PROPERTY, "");
        Assumptions.assumeFalse(configured.isBlank(),
                "the Forge tree is not beside this one (" + PROPERTY + "); nothing to compare against");
        Path root = Paths.get(configured);
        Assumptions.assumeTrue(Files.isDirectory(root.resolve("src/main/java/" + PACKAGE)),
                "no Forge source tree at " + root);
        return root;
    }

    private static Path neoTree() {
        return TestPaths.projectRoot();
    }

    private static String read(Path file) throws IOException {
        return Files.readString(file, StandardCharsets.UTF_8);
    }

    private static String substitute(String text, List<String[]> substitutions) {
        for (String[] substitution : substitutions) {
            text = text.replace(substitution[0], substitution[1]);
        }
        return text;
    }

    /** Relative paths of every {@code .java} file under {@code root/sub}, sorted. */
    private static TreeSet<String> javaFiles(Path root, String sub) throws IOException {
        Path base = root.resolve(sub);
        TreeSet<String> files = new TreeSet<>();
        try (Stream<Path> walk = Files.walk(base)) {
            walk.filter(path -> path.toString().endsWith(".java"))
                    .forEach(path -> files.add(base.relativize(path).toString().replace('\\', '/')));
        }
        return files;
    }

    private static String between(String text, String start, String end, String what) {
        int from = text.indexOf(start);
        assertTrue(from >= 0, () -> what + ": start marker not found: " + start);
        int to = text.indexOf(end, from + start.length());
        assertTrue(to >= 0, () -> what + ": end marker not found: " + end);
        return text.substring(from, to);
    }

    private static List<String> linesContaining(String text, String needle) {
        return text.lines().filter(line -> line.contains(needle)).map(String::strip).toList();
    }

    // ------------------------------------------------------------------
    // Code
    // ------------------------------------------------------------------

    @Test
    void everyTownsteadAdapterClassMatchesForge() throws IOException {
        Path forge = forgeTree().resolve("src/main/java/" + PACKAGE);
        Path neo = neoTree().resolve("src/main/java/" + PACKAGE);
        TreeSet<String> forgeFiles = javaFiles(forge, "compat/townstead");
        assertFalse(forgeFiles.isEmpty(), "the Forge tree has no compat/townstead; this check would pass vacuously");
        assertEquals(forgeFiles, javaFiles(neo, "compat/townstead"),
                "compat/townstead must hold the same classes on both branches");
        for (String file : forgeFiles) {
            assertEquals(substitute(read(forge.resolve("compat/townstead/" + file)), MAIN_SUBSTITUTIONS),
                    read(neo.resolve("compat/townstead/" + file)),
                    "compat/townstead/" + file + " differs from Forge beyond the listed platform substitutions");
        }
        assertEquals(substitute(read(forge.resolve("incident/IncidentDisplay.java")), MAIN_SUBSTITUTIONS),
                read(neo.resolve("incident/IncidentDisplay.java")),
                "IncidentDisplay carries the Townstead presentation rule and must match Forge");
    }

    @Test
    void theTownsteadTestsMatchForge() throws IOException {
        Path forge = forgeTree().resolve("src/test/java/" + PACKAGE);
        Path neo = neoTree().resolve("src/test/java/" + PACKAGE);
        TreeSet<String> forgeFiles = javaFiles(forge, "compat/townstead");
        assertFalse(forgeFiles.isEmpty(), "the Forge tree has no Townstead tests; this check would pass vacuously");
        assertEquals(forgeFiles, javaFiles(neo, "compat/townstead"),
                "every Forge Townstead test must exist here, and nothing else");
        for (String file : forgeFiles) {
            String forgeSource = substitute(read(forge.resolve("compat/townstead/" + file)), TEST_SUBSTITUTIONS)
                    .replace("import dev.otectus.mcareputation.McaReputation;\n", "");
            String neoSource = read(neo.resolve("compat/townstead/" + file));
            assertEquals(COMPILED_CLASSES.matcher(forgeSource).replaceAll("<compiledClasses>\n"),
                    COMPILED_CLASSES.matcher(neoSource).replaceAll("<compiledClasses>\n"),
                    "compat/townstead/" + file + " differs from Forge beyond the listed platform substitutions");
        }
    }

    @Test
    void theTownsteadSwitchMatchesForge() throws IOException {
        String forge = read(forgeTree().resolve("src/main/java/" + PACKAGE + "McaReputationConfig.java"));
        String neo = read(neoTree().resolve("src/main/java/" + PACKAGE + "McaReputationConfig.java"));
        assertEquals(between(forge, "            enableTownsteadIntegration = builder",
                        "            standingJournalMaxEntries = builder", "Forge spec"),
                between(neo, "            enableTownsteadIntegration = builder",
                        "            standingJournalMaxEntries = builder", "NeoForge spec"),
                "the switch's key, default and comment must match Forge: it is the same file on a server");
        String accessor = "    public static boolean townsteadIntegrationEnabled() {";
        assertEquals(between(forge, accessor, "\n    }\n", "Forge accessor"),
                between(neo, accessor, "\n    }\n", "NeoForge accessor"));
        assertEquals(linesContaining(forge, "townsteadIntegration"), linesContaining(neo, "townsteadIntegration"),
                "the test override and its reset must match Forge");
    }

    @Test
    void theTownsteadDiagnosticMatchesForge() throws IOException {
        String forge = read(forgeTree().resolve("src/main/java/" + PACKAGE + "command/ReputationCommand.java"));
        String neo = read(neoTree().resolve("src/main/java/" + PACKAGE + "command/ReputationCommand.java"));
        String start = "    /**\n     * How many known communities {@code debug townstead}";
        String end = "    private static int debugCommunity(";
        String forgeBlock = LOADER_DESCRIPTION.matcher(between(forge, start, end, "Forge")).replaceAll("<loader>\n");
        String neoBlock = LOADER_DESCRIPTION.matcher(between(neo, start, end, "NeoForge")).replaceAll("<loader>\n");
        assertTrue(forgeBlock.contains("<loader>") && neoBlock.contains("<loader>"),
                "the loader line moved; update LOADER_DESCRIPTION rather than loosening this check");
        assertEquals(forgeBlock, neoBlock, "debug townstead must print the same thing on both branches");
        assertEquals(linesContaining(forge, "literal(\"townstead\")"), linesContaining(neo, "literal(\"townstead\")"));
        assertEquals(linesContaining(forge, "import dev.otectus.mcareputation.compat.townstead."),
                linesContaining(neo, "import dev.otectus.mcareputation.compat.townstead."));
    }

    @Test
    void theApiGateSendsTheSameWritesThroughTheIntakeTally() throws IOException {
        String forge = read(forgeTree().resolve("src/main/java/" + PACKAGE + "api/McaReputationApi.java"));
        String neo = read(neoTree().resolve("src/main/java/" + PACKAGE + "api/McaReputationApi.java"));
        List<String> forgeCalls = linesContaining(forge, "TownsteadIntake");
        assertFalse(forgeCalls.isEmpty(), "the Forge gate has no intake calls; this check would pass vacuously");
        assertEquals(forgeCalls, linesContaining(neo, "TownsteadIntake"),
                "every gated write path must report to the intake tally exactly as on Forge");
        assertEquals(linesContaining(forge, "TOWNSTEAD_MOD_ID"), linesContaining(neo, "TOWNSTEAD_MOD_ID"));
        String constant = read(forgeTree().resolve("src/main/java/" + PACKAGE + "McaReputation.java"));
        String neoConstant = read(neoTree().resolve("src/main/java/" + PACKAGE + "McaReputation.java"));
        assertEquals(linesContaining(constant, "TOWNSTEAD_MOD_ID"), linesContaining(neoConstant, "TOWNSTEAD_MOD_ID"));
        String lifecycle = read(forgeTree().resolve("src/main/java/" + PACKAGE + "McaReputationMod.java"));
        String neoLifecycle = read(neoTree().resolve("src/main/java/" + PACKAGE + "McaReputationMod.java"));
        assertEquals(linesContaining(lifecycle, "TownsteadBridge"), linesContaining(neoLifecycle, "TownsteadBridge"),
                "the adapter must attach and detach at the same lifecycle points");
    }

    // ------------------------------------------------------------------
    // Resources, metadata and versions
    // ------------------------------------------------------------------

    @Test
    void everyLocaleMatchesForge() throws IOException {
        Path forge = forgeTree().resolve("src/main/resources/assets/mcareputation/lang");
        Path neo = neoTree().resolve("src/main/resources/assets/mcareputation/lang");
        TreeSet<String> forgeLocales = jsonFiles(forge);
        assertEquals(forgeLocales, jsonFiles(neo), "this branch must ship every locale the Forge branch ships");
        for (String locale : forgeLocales) {
            assertEquals(parse(forge.resolve(locale)), parse(neo.resolve(locale)),
                    locale + " differs from Forge; the strings are the same strings on both branches");
        }
    }

    @Test
    void theMetadataEntryMatchesForge() throws IOException {
        String forge = read(forgeTree().resolve("src/main/resources/META-INF/mods.toml"));
        String neo = read(neoTree().resolve("src/main/resources/META-INF/neoforge.mods.toml"));
        String forgeBlock = dependencyBlock(forge);
        String neoBlock = dependencyBlock(neo);
        assertTrue(forgeBlock.contains("mandatory=false") && neoBlock.contains("type=\"optional\""),
                "Townstead is optional on both branches (mandatory=false is NeoForge's type=\"optional\")");
        for (String field : List.of("versionRange", "ordering", "side")) {
            assertEquals(field(forgeBlock, field), field(neoBlock, field), "townstead " + field);
        }
    }

    @Test
    void theSharedVersionsMatchForge() throws IOException {
        Properties forge = properties(forgeTree().resolve("gradle.properties"));
        Properties neo = properties(neoTree().resolve("gradle.properties"));
        for (String key : List.of("mod_version", "townstead_source_commit", "townstead_version_range")) {
            assertEquals(forge.getProperty(key), neo.getProperty(key), key + " must match the Forge branch");
        }
        assertEquals(withoutMinecraft(forge.getProperty("townstead_version")),
                withoutMinecraft(neo.getProperty("townstead_version")),
                "both branches target the same Townstead release, built for their own Minecraft");
    }

    @Test
    void theTownsteadDocumentKeepsForgesSections() throws IOException {
        List<String> forge = read(forgeTree().resolve("docs/TOWNSTEAD.md")).lines()
                .filter(line -> line.startsWith("## ")).toList();
        assertFalse(forge.isEmpty(), "Forge's docs/TOWNSTEAD.md has no sections");
        assertEquals(forge, read(neoTree().resolve("docs/TOWNSTEAD.md")).lines()
                .filter(line -> line.startsWith("## ")).toList(),
                "docs/TOWNSTEAD.md must cover the same ground, section for section");
    }

    @Test
    void companionFallbackProfilesMatchesForge() throws IOException {
        String rel = "src/main/java/" + PACKAGE + "data/CompanionFallbackProfiles.java";
        assertEquals(substitute(read(forgeTree().resolve(rel)), MAIN_SUBSTITUTIONS),
                read(neoTree().resolve(rel)),
                "CompanionFallbackProfiles differs from Forge beyond the listed platform substitutions");
    }

    @Test
    void companionConstantsAndOptionalDependenciesMatchForge() throws IOException {
        String forgeConstants = read(forgeTree().resolve("src/main/java/" + PACKAGE + "McaReputation.java"));
        String neoConstants = read(neoTree().resolve("src/main/java/" + PACKAGE + "McaReputation.java"));
        assertEquals(modIdConstants(forgeConstants), modIdConstants(neoConstants),
                "McaReputation companion mod id constants must match Forge");

        String forgeToml = read(forgeTree().resolve("src/main/resources/META-INF/mods.toml"));
        String neoToml = read(neoTree().resolve("src/main/resources/META-INF/neoforge.mods.toml"));
        assertEquals(optionalDependencyIds(forgeToml, "mandatory=false"),
                optionalDependencyIds(neoToml, "type=\"optional\""),
                "optional companion mod dependencies must match Forge");
    }

    private static TreeSet<String> modIdConstants(String source) {
        TreeSet<String> ids = new TreeSet<>();
        Matcher matcher = Pattern.compile("MOD_ID\\s*=\\s*\"([^\"]+)\"").matcher(source);
        while (matcher.find()) {
            ids.add(matcher.group(1));
        }
        return ids;
    }

    private static TreeSet<String> optionalDependencyIds(String toml, String optionalMarker) {
        TreeSet<String> ids = new TreeSet<>();
        for (String section : toml.split("\\[\\[dependencies\\.")) {
            if (section.contains(optionalMarker)) {
                Matcher matcher = Pattern.compile("modId=\"([^\"]+)\"").matcher(section);
                if (matcher.find()) {
                    ids.add(matcher.group(1));
                }
            }
        }
        return ids;
    }

    private static TreeSet<String> jsonFiles(Path directory) throws IOException {
        TreeSet<String> files = new TreeSet<>();
        try (Stream<Path> list = Files.list(directory)) {
            list.filter(path -> path.toString().endsWith(".json"))
                    .forEach(path -> files.add(path.getFileName().toString()));
        }
        return files;
    }

    private static JsonObject parse(Path file) throws IOException {
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    private static String dependencyBlock(String toml) {
        int at = toml.indexOf("modId=\"townstead\"");
        assertTrue(at >= 0, "no townstead dependency entry");
        int next = toml.indexOf("[[", at);
        return toml.substring(at, next < 0 ? toml.length() : next);
    }

    private static String field(String block, String name) {
        Matcher matcher = Pattern.compile(name + "=\"([^\"]*)\"").matcher(block);
        assertTrue(matcher.find(), "townstead entry has no " + name);
        return matcher.group(1);
    }

    private static Properties properties(Path file) throws IOException {
        Properties properties = new Properties();
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.ISO_8859_1)) {
            properties.load(reader);
        }
        return properties;
    }

    private static String withoutMinecraft(String version) {
        return version == null ? null : version.replaceFirst("\\+1\\.2\\d(\\.\\d+)?$", "");
    }
}
