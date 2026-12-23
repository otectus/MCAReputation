package dev.otectus.mcareputation.compat;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.jar.JarOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Spec 14.2 & MR-004: the audited reflection surface, checked against the real MCA binaries Gradle
 * resolved using an MCA-hiding parent classloader so each probed JAR is genuinely validated rather
 * than vacuously resolving against the dev runtime classpath.
 */
@EnabledIfSystemProperty(named = "mcareputation.mcaJar", matches = ".+")
class McaBinaryAbiTest {

    /** The only supported root, so the audited suffixes hang off exactly one prefix. */
    private static final String ROOT = McaReflect.SUPPORTED_ROOTS.get(0);
    private static final String PROBE_JARS_PROPERTY = "mcareputation.probe.jars";

    private static Path jar() {
        Path jar = Paths.get(System.getProperty("mcareputation.mcaJar"));
        assertTrue(Files.isRegularFile(jar), () -> "mcareputation.mcaJar does not exist: " + jar);
        return jar;
    }

    /**
     * Loads MCA classes strictly from {@code jar} by hiding MCA package prefixes from the parent
     * loader while still delegating vanilla Minecraft/NeoForge types to the test game layer (MR-004).
     */
    private static URLClassLoader loader(Path jar) throws IOException {
        return new URLClassLoader(new URL[] {jar.toUri().toURL()},
                new McaHidingLoader(McaBinaryAbiTest.class.getClassLoader()));
    }

    private static List<String> auditMembers(Path targetJar, List<McaReflect.Member> members) throws Exception {
        List<String> problems = new ArrayList<>();
        try (URLClassLoader loader = loader(targetJar)) {
            for (McaReflect.Member member : members) {
                String owner = ROOT + "." + member.ownerSuffix();
                Class<?> type;
                try {
                    type = Class.forName(owner, false, loader);
                } catch (Throwable t) {
                    problems.add("class " + owner + " missing: " + t);
                    continue;
                }
                Method resolved;
                try {
                    resolved = type.getMethod(member.name(), member.params());
                } catch (Throwable t) {
                    problems.add(member.describe(ROOT) + " missing: " + t);
                    continue;
                }
                if (!Modifier.isPublic(resolved.getModifiers())) {
                    problems.add(member.describe(ROOT) + " is not public");
                }
                if (Modifier.isStatic(resolved.getModifiers()) != member.isStatic()) {
                    problems.add(member.describe(ROOT) + " is "
                            + (member.isStatic() ? "an instance method, but the table says static"
                            : "static, but the table says an instance method"));
                }
            }
        }
        return problems;
    }

    /** MR-004: Proves McaHidingLoader actually blocks parent-classpath MCA classes on an empty JAR. */
    @Test
    void emptyJarCannotResolveMcaClassesFromParentLoader(@TempDir Path dir) throws Exception {
        Path emptyJar = dir.resolve("empty.jar");
        try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(emptyJar))) {
            // intentionally empty
        }
        try (URLClassLoader isolated = loader(emptyJar)) {
            assertThrows(ClassNotFoundException.class,
                    () -> Class.forName(ROOT + ".entity.VillagerEntityMCA", false, isolated),
                    "empty JAR must not vacuously inherit MCA classes from the test parent classloader");
        }
    }

    @Test
    void everyAuditedMemberExistsInTheResolvedMcaJar() throws Exception {
        List<String> problems = auditMembers(jar(), McaReflect.AUDITED_MEMBERS);
        assertTrue(problems.isEmpty(), () -> "the audited MCA surface does not match the resolved jar; "
                + "McaReflect would report these as missing at runtime and disable the integration:\n  "
                + String.join("\n  ", problems));
    }

    /**
     * The audited-but-<b>optional</b> surface, against the pinned 7.8.5 jar.
     */
    @Test
    void everyAuditedOptionalMemberExistsInTheResolvedMcaJarToo() throws Exception {
        List<String> problems = auditMembers(jar(), McaReflect.AUDITED_OPTIONAL_MEMBERS);
        assertTrue(problems.isEmpty(), () -> "the audited-but-optional MCA surface does not match the "
                + "pinned jar; villager interpretation or 7.8.5 merge/corruption checks would degrade:\n  "
                + String.join("\n  ", problems));
    }

    /**
     * MR-004: Probes every MCA release listed in {@code mca_probe_versions} (including 7.7.x, 7.8.4,
     * and 7.8.5) in its own isolated MCA-hiding classloader.
     */
    @Test
    void everyProbedMcaJarSatisfiesTheRequiredSurface() throws Exception {
        List<Path> jars = probeJars();
        Assumptions.assumeFalse(jars.isEmpty(),
                "No probe MCA jars supplied (" + PROBE_JARS_PROPERTY + "); run via Gradle.");
        for (Path probeJar : jars) {
            List<String> requiredProblems = auditMembers(probeJar, McaReflect.AUDITED_MEMBERS);
            assertTrue(requiredProblems.isEmpty(), () -> probeJar.getFileName()
                    + " failed required MCA ABI audit:\n  " + String.join("\n  ", requiredProblems));
            String fileName = probeJar.getFileName().toString();
            if (fileName.contains("7.8.4") || fileName.contains("7.8.5")) {
                List<String> optProblems = auditMembers(probeJar, McaReflect.AUDITED_OPTIONAL_MEMBERS);
                assertTrue(optProblems.isEmpty(), () -> fileName
                        + " failed 7.8.4+ optional MCA ABI audit:\n  " + String.join("\n  ", optProblems));
            }
            System.out.println("[probe] " + fileName + " -> " + ROOT);
        }
    }

    /**
     * The audit is only worth anything against the jar it was performed on, so the pin is checked by
     * digest, not by file name. Skipped until {@code mca_jar_sha256} is filled in.
     */
    @Test
    void theResolvedJarIsTheOneTheSurfaceWasAuditedAgainst() throws Exception {
        String expected = System.getProperty("mcareputation.mcaJarSha256");
        if (expected == null || expected.isBlank()) {
            return;
        }
        Path jar = jar();
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        String actual = HexFormat.of().formatHex(digest.digest(Files.readAllBytes(jar)));
        assertEquals(expected.trim().toLowerCase(java.util.Locale.ROOT), actual,
                () -> "the resolved MCA jar is not the audited artifact: " + jar);
    }

    private static List<Path> probeJars() {
        List<Path> jars = new ArrayList<>();
        for (String entry : System.getProperty(PROBE_JARS_PROPERTY, "").split(File.pathSeparator)) {
            if (!entry.isBlank()) {
                Path path = Paths.get(entry.trim());
                if (Files.isRegularFile(path)) {
                    jars.add(path);
                }
            }
        }
        return jars;
    }

    /**
     * Hides all MCA package prefixes from the parent loader so probed JARs cannot vacuously satisfy
     * reflection checks from the runtime classpath's pinned MCA artifact.
     */
    private static final class McaHidingLoader extends ClassLoader {
        private McaHidingLoader(ClassLoader parent) {
            super(parent);
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            for (String root : McaReflect.SUPPORTED_ROOTS) {
                if (name.startsWith(root + '.')) {
                    throw new ClassNotFoundException(name + " is hidden from the ABI probe parent loader");
                }
            }
            if (name.startsWith("net.mca.")) {
                throw new ClassNotFoundException(name + " is hidden from the ABI probe parent loader");
            }
            return super.loadClass(name, resolve);
        }
    }
}
