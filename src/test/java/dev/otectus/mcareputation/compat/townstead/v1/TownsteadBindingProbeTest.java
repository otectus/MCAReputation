package dev.otectus.mcareputation.compat.townstead.v1;

import dev.otectus.mcareputation.McaReputation;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Replays the typed adapter against the <em>published</em> Townstead jar, not only against fakes.
 *
 * <p>The adapter compiles against a vendored api.v1 jar; this proves that jar is what was released and
 * that the release still has everything the adapter links:
 * <ul>
 *   <li>the published artifact (Forge resolves {@code maven.modrinth:townstead}; NeoForge takes it from
 *       {@code -PtownsteadPublishedJar} once one exists) has the pinned SHA-1, the pinned version, and pins
 *       exactly an MCA build this mod's binding has been verified against;</li>
 *   <li>every class in the vendored jar is byte-identical to the same entry in the published jar, and the
 *       published api.v1 package has nothing the vendored jar lacks;</li>
 *   <li>every Townstead class, method, constructor and field named in the adapter's compiled constant pools
 *       resolves, by exact descriptor, against the published classes, and every one of them lives in
 *       {@code api.v1} (never {@code api.impl}, never an internal class).</li>
 * </ul>
 *
 * <p>The published jar is opened in its own class loader whose parent hides the vendored api.v1 classes
 * from the test classpath, so nothing is accidentally checked against the copy. Where no published jar
 * exists for the loader (NeoForge, for Townstead 0.8.0), the linkage check runs against the vendored jar
 * instead and the two published-artifact checks skip. Paths and pins arrive as system properties from the
 * Gradle {@code test} task; without them (an IDE run) the tests skip.
 */
class TownsteadBindingProbeTest {

    private static final String API_PREFIX = "com/aetherianartificer/townstead/api/v1/";
    private static final String TOWNSTEAD_PREFIX = "com/aetherianartificer/";
    private static final String ADAPTER_PACKAGE = "dev/otectus/mcareputation/compat/townstead/v1/";

    private static Path published() {
        String path = System.getProperty("mcareputation.townstead.published", "");
        Assumptions.assumeFalse(path.isBlank(),
                "No published Townstead jar (mcareputation.townstead.published); run via Gradle to exercise this.");
        return Paths.get(path);
    }

    private static String property(String name) {
        String value = System.getProperty(name, "");
        Assumptions.assumeFalse(value.isBlank(), "missing " + name + "; run via Gradle");
        return value;
    }

    /**
     * A pin that must exist once a published jar has been supplied. Unlike {@link #property} this fails
     * rather than skips: a published artifact checked against no pin would pass vacuously.
     */
    private static String pin(String name) {
        String value = System.getProperty(name, "");
        assertFalse(value.isBlank(), "a published Townstead jar was supplied but " + name + " is not pinned; "
                + "record it in gradle.properties before trusting the artifact");
        return value;
    }

    /** The loader metadata a Townstead jar carries: neoforge.mods.toml for NeoForge, mods.toml for Forge. */
    private static String loaderMetadata(ZipFile zip) throws IOException {
        return zip.getEntry("META-INF/neoforge.mods.toml") != null
                ? read(zip, "META-INF/neoforge.mods.toml")
                : read(zip, "META-INF/mods.toml");
    }

    @Test
    void thePublishedArtifactMatchesItsPins() throws Exception {
        Path jar = published();
        assertEquals(pin("mcareputation.townstead.sha1"), digest("SHA-1", Files.readAllBytes(jar)),
                jar.getFileName() + " is not the published Townstead artifact the pins describe");

        String version = pin("mcareputation.townstead.version");
        String mcaPin = pin("mcareputation.townstead.mcaPin");
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            String toml = loaderMetadata(zip);
            assertTrue(toml.contains("version = \"" + version + "\""), "published metadata does not declare " + version);
            assertTrue(toml.contains("[" + mcaPin + "]"),
                    "Townstead's published metadata no longer pins MCA " + mcaPin + "; move townstead_mca_pin "
                            + "and the MCA probe fleet together");
            Properties mca = new Properties();
            mca.load(new java.io.StringReader(read(zip, "META-INF/townstead-mca.properties")));
            assertEquals(mcaPin, mca.getProperty("targetVersion"));
        }
        List<String> fleet = Arrays.asList(pin("mcareputation.probe.versions").split(","));
        assertTrue(fleet.contains(mcaPin), "Townstead's MCA pin " + mcaPin + " must be an MCA this mod's binding has "
                + "been verified against (Forge: mca_probe_versions; NeoForge: the audited mca_version), so a "
                + "combined server runs one: " + fleet);
    }

    @Test
    void theVendoredApiJarIsThePublishedApiPackageByteForByte() throws Exception {
        Path jar = published();
        Path vendored = Paths.get(pin("mcareputation.townstead.apiJar"));
        Map<String, String> publishedApi = classDigests(jar, true);
        Map<String, String> vendoredApi = classDigests(vendored, false);

        assertFalse(publishedApi.isEmpty(), "the published jar has no api.v1 classes");
        assertEquals(publishedApi.keySet(), vendoredApi.keySet(),
                "the vendored jar must carry exactly the published api.v1 package; regenerate it with extractTownsteadApi");
        for (Map.Entry<String, String> entry : vendoredApi.entrySet()) {
            assertEquals(publishedApi.get(entry.getKey()), entry.getValue(), entry.getKey() + " differs from the release");
        }
    }

    @Test
    void theAdapterLinksApiV1OnlyNeverImplOrInternals() throws Exception {
        List<Reference> references = adapterReferences();
        assertFalse(references.isEmpty(), "the adapter's compiled classes were not found");
        List<String> outsideApi = references.stream().filter(reference -> !reference.owner().startsWith(API_PREFIX))
                .map(Reference::toString).toList();
        assertEquals(List.of(), outsideApi, "the adapter may link api.v1 only, never api.impl or Townstead internals");
    }

    @Test
    void theVendoredJarNamesThePinnedSourceCommit() throws Exception {
        Path vendored = Paths.get(property("mcareputation.townstead.apiJar"));
        try (java.util.jar.JarFile jar = new java.util.jar.JarFile(vendored.toFile())) {
            assertEquals(property("mcareputation.townstead.sourceCommit"),
                    jar.getManifest().getMainAttributes().getValue("Townstead-Source-Commit"),
                    "the vendored api.v1 jar must say which Townstead commit it is");
        }
    }

    @Test
    void everyApiMemberTheAdapterLinksResolves() throws Exception {
        String publishedPath = System.getProperty("mcareputation.townstead.published", "");
        Path jar = publishedPath.isBlank()
                ? Paths.get(property("mcareputation.townstead.apiJar"))
                : Paths.get(publishedPath);
        List<Reference> references = adapterReferences();
        assertFalse(references.isEmpty(), "the adapter's compiled classes were not found");

        List<String> unresolved = new ArrayList<>();
        try (URLClassLoader loader = new URLClassLoader(new URL[] {jar.toUri().toURL()},
                new TownsteadHidingLoader(TownsteadBindingProbeTest.class.getClassLoader()))) {
            for (Reference reference : references) {
                if (!reference.owner().startsWith(API_PREFIX)) {
                    continue; // reported by theAdapterLinksApiV1OnlyNeverImplOrInternals
                }
                try {
                    if (!resolves(loader, reference)) {
                        unresolved.add(reference.toString());
                    }
                } catch (Throwable t) {
                    unresolved.add(reference + " (" + t + ")");
                }
            }
        }
        assertEquals(List.of(), unresolved, jar.getFileName() + " lacks member(s) the adapter links");
        System.out.println("[probe] Townstead api.v1: " + references.size() + " linked reference(s) resolve against "
                + jar.getFileName());
    }

    // ------------------------------------------------------------------
    // Resolution against the published classes
    // ------------------------------------------------------------------

    private static boolean resolves(ClassLoader loader, Reference reference) throws ClassNotFoundException {
        Class<?> owner = Class.forName(reference.owner().replace('/', '.'), false, loader);
        return switch (reference.kind()) {
            case CLASS -> true;
            case FIELD -> fieldExists(owner, reference.name(), reference.descriptor());
            case METHOD -> reference.name().equals("<init>")
                    ? Arrays.stream(owner.getDeclaredConstructors())
                            .anyMatch(constructor -> descriptor(constructor).equals(reference.descriptor()))
                    : methodExists(owner, reference.name(), reference.descriptor());
        };
    }

    private static boolean methodExists(Class<?> owner, String name, String descriptor) {
        Deque<Class<?>> pending = new ArrayDeque<>(List.of(owner));
        Set<Class<?>> seen = new HashSet<>();
        while (!pending.isEmpty()) {
            Class<?> type = pending.pop();
            if (!seen.add(type)) {
                continue;
            }
            for (Method method : type.getDeclaredMethods()) {
                if (method.getName().equals(name) && descriptor(method).equals(descriptor)) {
                    return true;
                }
            }
            if (type.getSuperclass() != null) {
                pending.push(type.getSuperclass());
            }
            pending.addAll(Arrays.asList(type.getInterfaces()));
        }
        return false;
    }

    private static boolean fieldExists(Class<?> owner, String name, String descriptor) {
        for (Class<?> type = owner; type != null; type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                if (field.getName().equals(name) && descriptor(field.getType()).equals(descriptor)) {
                    return true;
                }
            }
            for (Class<?> anInterface : type.getInterfaces()) {
                if (fieldExists(anInterface, name, descriptor)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static String descriptor(Method method) {
        StringBuilder out = new StringBuilder("(");
        for (Class<?> parameter : method.getParameterTypes()) {
            out.append(descriptor(parameter));
        }
        return out.append(')').append(descriptor(method.getReturnType())).toString();
    }

    private static String descriptor(Constructor<?> constructor) {
        StringBuilder out = new StringBuilder("(");
        for (Class<?> parameter : constructor.getParameterTypes()) {
            out.append(descriptor(parameter));
        }
        return out.append(")V").toString();
    }

    private static String descriptor(Class<?> type) {
        if (type.isArray()) {
            return "[" + descriptor(type.getComponentType());
        }
        if (type.isPrimitive()) {
            return switch (type.getName()) {
                case "void" -> "V";
                case "boolean" -> "Z";
                case "byte" -> "B";
                case "char" -> "C";
                case "short" -> "S";
                case "int" -> "I";
                case "long" -> "J";
                case "float" -> "F";
                case "double" -> "D";
                default -> throw new IllegalArgumentException(type.getName());
            };
        }
        return "L" + type.getName().replace('.', '/') + ";";
    }

    // ------------------------------------------------------------------
    // What the adapter links: read from its compiled constant pools
    // ------------------------------------------------------------------

    enum Kind { CLASS, METHOD, FIELD }

    record Reference(Kind kind, String owner, String name, String descriptor) implements Comparable<Reference> {
        @Override
        public int compareTo(Reference other) {
            return toString().compareTo(other.toString());
        }

        @Override
        public String toString() {
            return kind == Kind.CLASS ? owner : owner + "." + name + descriptor;
        }
    }

    private static Path compiledClasses() {
        URL marker = McaReputation.class.getResource("/dev/otectus/mcareputation/McaReputation.class");
        Assumptions.assumeTrue(marker != null && "file".equals(marker.getProtocol()),
                "compiled classes not on a file path");
        Path classFile = Paths.get(marker.getPath().replaceFirst("^/([A-Za-z]:)", "$1"));
        return classFile.getParent().getParent().getParent().getParent();
    }

    /** Every Townstead class, method and field named in the compiled adapter, de-duplicated and sorted. */
    static List<Reference> adapterReferences() throws IOException {
        Path root = compiledClasses().resolve(ADAPTER_PACKAGE);
        Set<Reference> references = new TreeSet<>();
        try (Stream<Path> files = Files.walk(root)) {
            for (Path file : files.filter(path -> path.toString().endsWith(".class")).toList()) {
                references.addAll(townsteadReferences(Files.readAllBytes(file)));
            }
        }
        return List.copyOf(references);
    }

    /**
     * A minimal class-file constant-pool reader: just enough to list the class, field and method
     * references whose owner is a Townstead type. No bytecode library is needed for that.
     */
    static Set<Reference> townsteadReferences(byte[] bytes) throws IOException {
        DataInputStream in = new DataInputStream(new java.io.ByteArrayInputStream(bytes));
        if (in.readInt() != 0xCAFEBABE) {
            throw new IOException("not a class file");
        }
        in.readUnsignedShort();
        in.readUnsignedShort();
        int count = in.readUnsignedShort();
        Object[] pool = new Object[count];
        int[][] refs = new int[count][];
        int[] tags = new int[count];
        for (int i = 1; i < count; i++) {
            int tag = in.readUnsignedByte();
            tags[i] = tag;
            switch (tag) {
                case 1 -> pool[i] = in.readUTF();
                case 3, 4 -> in.readInt();
                case 5, 6 -> {
                    in.readLong();
                    i++;
                }
                case 7, 8, 16, 19, 20 -> refs[i] = new int[] {in.readUnsignedShort()};
                case 9, 10, 11, 12, 17, 18 -> refs[i] = new int[] {in.readUnsignedShort(), in.readUnsignedShort()};
                case 15 -> refs[i] = new int[] {in.readUnsignedByte(), in.readUnsignedShort()};
                default -> throw new IOException("unknown constant pool tag " + tag);
            }
        }
        Set<Reference> out = new TreeSet<>();
        for (int i = 1; i < count; i++) {
            switch (tags[i]) {
                case 7 -> {
                    String name = (String) pool[refs[i][0]];
                    String element = name.replaceFirst("^\\[+L?", "").replaceFirst(";$", "");
                    if (element.startsWith(TOWNSTEAD_PREFIX)) {
                        out.add(new Reference(Kind.CLASS, element, "", ""));
                    }
                }
                case 9, 10, 11 -> {
                    String owner = (String) pool[refs[refs[i][0]][0]];
                    if (!owner.startsWith(TOWNSTEAD_PREFIX)) {
                        continue;
                    }
                    int[] nameAndType = refs[refs[i][1]];
                    out.add(new Reference(tags[i] == 9 ? Kind.FIELD : Kind.METHOD, owner,
                            (String) pool[nameAndType[0]], (String) pool[nameAndType[1]]));
                }
                default -> {
                }
            }
        }
        return out;
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private static Map<String, String> classDigests(Path jar, boolean apiOnly) throws Exception {
        Map<String, String> digests = new TreeMap<>();
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            for (ZipEntry entry : java.util.Collections.list(zip.entries())) {
                if (entry.isDirectory() || !entry.getName().endsWith(".class")) {
                    continue;
                }
                if (apiOnly && !entry.getName().startsWith(API_PREFIX)) {
                    continue;
                }
                try (InputStream in = zip.getInputStream(entry)) {
                    digests.put(entry.getName(), digest("SHA-256", in.readAllBytes()));
                }
            }
        }
        return digests;
    }

    private static String read(ZipFile zip, String name) throws IOException {
        ZipEntry entry = zip.getEntry(name);
        assertTrue(entry != null, "published jar has no " + name);
        try (InputStream in = zip.getInputStream(entry)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static String digest(String algorithm, byte[] bytes) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance(algorithm).digest(bytes));
    }

    /**
     * The test classpath carries the vendored api.v1 copy; this parent refuses every Townstead class so the
     * published jar is the only place one can come from, while Minecraft still resolves through it.
     */
    private static final class TownsteadHidingLoader extends ClassLoader {
        TownsteadHidingLoader(ClassLoader parent) {
            super(parent);
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (name.startsWith("com.aetherianartificer.")) {
                throw new ClassNotFoundException(name);
            }
            return super.loadClass(name, resolve);
        }

        @Override
        public URL getResource(String name) {
            return name.startsWith(TOWNSTEAD_PREFIX) ? null : super.getResource(name);
        }
    }
}
