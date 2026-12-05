package dev.otectus.mcareputation;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Spec §36.1 group 13 and §36.5: the core jar must load with no companion mod present.
 *
 * <p>"Optional integration" is only true if the JVM starts with the optional jar absent (Appendix D).
 * The strongest cheap check is that no compiled class in this mod so much as <em>names</em> a
 * companion type — if none does, no classloader can be asked for one. This is a source-and-bytecode
 * assertion rather than a runtime one precisely because the runtime failure it guards against would
 * only show up on somebody else's machine.
 */
class OptionalClassloadTest {

    private static final List<String> FORBIDDEN_PACKAGES = List.of(
            "dev/otectus/mcaquests/",
            "dev/otectus/mcaconversations/",
            "dev/architectury/",
            "me/shedaniel/",
            "dev/ftb/mods/",
            // MCA itself, under every package root it has ever shipped. MCA moves its base
            // package between releases, so this mod resolves it by name at runtime and no
            // compiled class may name an MCA type. 0.2.0 crashed servers because McaCompat did.
            // These are slash-form (constant-pool internal form); McaReflect's probe table is
            // dot-form, so it does not trip this check. Do not "tidy" either form into the other.
            // "net/mca/" also catches "forge/net/mca/", and likewise for the conczin root.
            "net/mca/",
            "net/conczin/mca/");

    private static Path compiledClasses() {
        URL marker = OptionalClassloadTest.class.getResource("/dev/otectus/mcareputation/McaReputation.class");
        assertNotNull(marker, "compiled classes not found on the test classpath");
        Path classFile = Paths.get(marker.getPath().replaceFirst("^/([A-Za-z]:)", "$1"));
        return classFile.getParent().getParent().getParent().getParent(); // .../classes/java/main
    }

    @Test
    void noCompiledClassReferencesACompanionMod() throws IOException {
        List<String> offenders = new ArrayList<>();
        try (Stream<Path> files = Files.walk(compiledClasses())) {
            for (Path file : files.filter(path -> path.toString().endsWith(".class")).toList()) {
                byte[] bytes = Files.readAllBytes(file);
                // The constant pool stores type names in internal form; a plain byte-level scan is
                // sufficient and needs no ASM dependency.
                String content = new String(bytes, StandardCharsets.ISO_8859_1);
                for (String forbidden : FORBIDDEN_PACKAGES) {
                    if (content.contains(forbidden)) {
                        offenders.add(file.getFileName() + " references " + forbidden);
                    }
                }
            }
        }
        assertTrue(offenders.isEmpty(), () -> "MCA: Reputation must not name any optional mod:\n  "
                + String.join("\n  ", offenders));
    }

    /**
     * §11, restated for a mod whose dependency renames its own packages: <b>nothing</b> may import
     * an MCA type, not even {@code compat}.
     *
     * <p>0.2.0 allowed {@code compat} to import {@code forge.net.mca.*} on the reasoning that one
     * quarantined package meant one place to fix. That was not enough. MCA renamed its base package
     * to {@code net.conczin.mca} in 7.7.1, and because the import bound the binary to one root at
     * compile time, "one place to fix" still meant a server-killing {@code NoClassDefFoundError} for
     * anyone who updated MCA before this mod. MCA is now resolved by name in {@code McaReflect}, so
     * an import of any MCA root is a regression to that bug.
     */
    @Test
    void noSourceFileImportsMca() throws IOException {
        Path sourceRoot = Paths.get("src/main/java/dev/otectus/mcareputation");
        if (!Files.isDirectory(sourceRoot)) {
            return; // running from a packaged artifact rather than the source tree
        }
        List<String> offenders = new ArrayList<>();
        try (Stream<Path> files = Files.walk(sourceRoot)) {
            for (Path file : files.filter(path -> path.toString().endsWith(".java")).toList()) {
                String source = Files.readString(file, StandardCharsets.UTF_8);
                for (String line : source.lines().toList()) {
                    String trimmed = line.strip();
                    if (trimmed.startsWith("import ")
                            && (trimmed.contains("net.mca.") || trimmed.contains("net.conczin.mca."))) {
                        offenders.add(sourceRoot.relativize(file) + ": " + trimmed);
                    }
                }
            }
        }
        assertTrue(offenders.isEmpty(), () -> "MCA must be resolved by name, never imported:\n  "
                + String.join("\n  ", offenders));
    }

    /**
     * The runtime probe must keep covering both MCA generations in the wild.
     *
     * <p>Asserted against the source rather than the field so the check needs no classloading: a
     * tidy-up that drops either root would silently strip support for half the installed base —
     * {@code forge.net.mca} is MCA 7.6 through 7.7.0, {@code forge.net.conczin.mca} is 7.7.1+.
     */
    @Test
    void mcaReflectStillProbesBothKnownPackageRoots() throws IOException {
        Path resolver = Paths.get("src/main/java/dev/otectus/mcareputation/compat/McaReflect.java");
        if (!Files.isReadable(resolver)) {
            return; // running from a packaged artifact rather than the source tree
        }
        String source = Files.readString(resolver, StandardCharsets.UTF_8);
        assertTrue(source.contains("\"forge.net.conczin.mca\""),
                "the MCA 7.7.1+ package root must stay in SUPPORTED_ROOTS");
        assertTrue(source.contains("\"forge.net.mca\""),
                "the MCA 7.6-7.7.0 package root must stay in SUPPORTED_ROOTS");
    }

    /** §36.5: a dedicated server must never be handed a client class by mod initialisation. */
    @Test
    void serverSideClassesDoNotReferenceTheClientPackage() throws IOException {
        Path sourceRoot = Paths.get("src/main/java/dev/otectus/mcareputation");
        if (!Files.isDirectory(sourceRoot)) {
            return;
        }
        List<String> offenders = new ArrayList<>();
        try (Stream<Path> files = Files.walk(sourceRoot)) {
            for (Path file : files.filter(path -> path.toString().endsWith(".java")).toList()) {
                String normalized = file.toString().replace('\\', '/');
                if (normalized.contains("/client/")) {
                    continue;
                }
                String source = Files.readString(file, StandardCharsets.UTF_8);
                boolean namesClientPackage = source.contains("mcareputation.client.");
                boolean guarded = source.contains("DistExecutor");
                if (namesClientPackage && !guarded) {
                    offenders.add(sourceRoot.relativize(file).toString());
                }
            }
        }
        assertTrue(offenders.isEmpty(), () -> "unguarded client references outside the client package:\n  "
                + String.join("\n  ", offenders));
    }

    /** Townstead's api.v1 package root, in constant-pool form. */
    private static final String TOWNSTEAD = "com/aetherianartificer/";

    /** The one package allowed to name a Townstead type: the typed adapter, loaded by name. */
    private static final String TOWNSTEAD_ADAPTER = "dev/otectus/mcareputation/compat/townstead/v1/";

    /**
     * Townstead is optional, so its types stay inside {@code compat/townstead/v1}: that package is loaded by
     * name only after Townstead is known to be installed. A Townstead type anywhere else — a static field,
     * a packet, a public signature, the bridge itself — would make that class unloadable without Townstead.
     */
    @Test
    void onlyTheTownsteadAdapterNamesATownsteadType() throws IOException {
        Path classes = compiledClasses();
        List<String> offenders = new ArrayList<>();
        int adapterClasses = 0;
        try (Stream<Path> files = Files.walk(classes)) {
            for (Path file : files.filter(path -> path.toString().endsWith(".class")).toList()) {
                String relative = classes.relativize(file).toString().replace('\\', '/');
                String content = new String(Files.readAllBytes(file), StandardCharsets.ISO_8859_1);
                if (relative.startsWith(TOWNSTEAD_ADAPTER)) {
                    adapterClasses++;
                    continue;
                }
                if (content.contains(TOWNSTEAD)) {
                    offenders.add(relative);
                }
            }
        }
        assertTrue(adapterClasses > 0, "the Townstead adapter was not compiled; this check would pass vacuously");
        assertTrue(offenders.isEmpty(), () -> "Townstead types outside compat/townstead/v1:\n  "
                + String.join("\n  ", offenders));
    }

    /**
     * The Townstead adapter runs on dedicated servers, so neither it nor its common half may name a
     * Minecraft client class; a client-only probe would belong in the client package.
     */
    @Test
    void theTownsteadAdapterNamesNoClientClass() throws IOException {
        Path root = compiledClasses().resolve("dev/otectus/mcareputation/compat/townstead");
        List<String> offenders = new ArrayList<>();
        try (Stream<Path> files = Files.walk(root)) {
            for (Path file : files.filter(path -> path.toString().endsWith(".class")).toList()) {
                String content = new String(Files.readAllBytes(file), StandardCharsets.ISO_8859_1);
                if (content.contains("net/minecraft/client/") || content.contains("mcareputation/client/")
                        || content.contains("townstead/api/v1/client/")) {
                    offenders.add(root.relativize(file).toString());
                }
            }
        }
        assertTrue(offenders.isEmpty(), () -> "client classes named by the Townstead adapter:\n  "
                + String.join("\n  ", offenders));
    }

    /**
     * Townstead consumes this mod, so it is ordered BEFORE and never AFTER: if Townstead ever declares
     * this mod AFTER on its side, the pair still forms no cycle. Optional, never a launch requirement.
     */
    @Test
    void modsTomlDeclaresTownsteadOptionalAndBefore() throws IOException {
        try (InputStream in = getClass().getResourceAsStream("/META-INF/mods.toml")) {
            assertNotNull(in, "mods.toml missing from the built resources");
            String toml = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            int start = toml.indexOf("modId=\"townstead\"");
            assertTrue(start >= 0, "townstead dependency entry missing");
            String block = toml.substring(start, Math.min(toml.length(), start + 200));
            assertTrue(block.contains("mandatory=false"), "Townstead must stay optional");
            assertTrue(block.contains("ordering=\"BEFORE\""), "Townstead consumes this mod; order it BEFORE");
            assertTrue(!block.contains("${"), "the Townstead range must be expanded from gradle.properties");
        }
    }

    @Test
    void modsTomlDeclaresBothCompanionsAsOptional() throws IOException {
        try (InputStream in = getClass().getResourceAsStream("/META-INF/mods.toml")) {
            assertNotNull(in, "mods.toml missing from the built resources");
            String toml = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            assertTrue(toml.contains("modId=\"mcaquests\""), "mcaquests dependency entry missing");
            assertTrue(toml.contains("modId=\"mcaconversations\""), "mcaconversations dependency entry missing");
            assertTrue(toml.contains("modId=\"mcacorpses\""), "mcacorpses dependency entry missing");
            assertTrue(toml.contains("modId=\"mcamobcompat\""), "mcamobcompat dependency entry missing");
            assertTrue(toml.contains("modId=\"runicskills\""), "runicskills dependency entry missing");
            assertTrue(toml.contains("modId=\"mca\""), "the mandatory MCA dependency is missing");
            // Exactly one mandatory=true block per hard dependency: forge, minecraft, mca.
            long mandatory = toml.lines().filter(line -> line.trim().equals("mandatory=true")).count();
            assertTrue(mandatory == 3, "expected exactly 3 mandatory dependencies, found " + mandatory);
            assertTrue(toml.contains("# NOTE: Architectury is deliberately"),
                    "the Architectury omission should stay documented, not silently dropped");
            assertTrue(toml.lines().noneMatch(line -> line.trim().startsWith("modId=\"architectury\"")),
                    "Architectury must not be declared: MCA 7.7 dropped it and this mod never used it");
            assertTrue(toml.lines().noneMatch(line -> line.trim().startsWith("[[mixins]]")),
                    "this mod ships no mixins");
        }
    }
}
