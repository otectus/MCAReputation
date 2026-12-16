package dev.otectus.mcareputation.compat.townstead;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * What the installed Townstead lets this mod do, probed rather than inferred from its version.
 *
 * <p>The {@link State} says whether there is anything to bind at all; each {@link TownsteadCapability}
 * then answers separately with a reason, so an operator reads "settings: needs API revision 2 (found
 * 1)" instead of a bare "integration active" that only meant a class was present.
 *
 * @param modVersion  Townstead's own version string, when installed
 * @param apiVersion  {@code api.v1}'s breaking-change generation, when bound
 * @param apiRevision {@code api.v1}'s additive-change counter, when bound
 * @param reason      why the state is not {@link State#BOUND}, when it is not
 */
public record TownsteadCapabilities(State state, Optional<String> modVersion, OptionalInt apiVersion,
                                    OptionalInt apiRevision, Map<TownsteadCapability, Availability> capabilities,
                                    Optional<String> reason) {

    /** Whether Townstead is present and, if so, whether its public API could be bound. */
    public enum State {
        /** Townstead is not installed. Nothing is attempted. */
        ABSENT,
        /** Installed, but without a usable {@code api.v1} (Townstead 0.7.x, or an unknown API generation). */
        UNSUPPORTED,
        /** Installed with {@code api.v1}, but binding it failed unexpectedly. */
        FAILED,
        /** {@code api.v1} is bound; see each capability. */
        BOUND
    }

    /** One capability's answer. {@code detail} is operator-facing English, like the rest of the debug output. */
    public record Availability(boolean usable, String detail) {

        public static Availability usable(String detail) {
            return new Availability(true, detail);
        }

        public static Availability unavailable(String detail) {
            return new Availability(false, detail);
        }
    }

    /** The one capability no Townstead 0.8.x can offer, stated the same way everywhere. */
    static final Availability NO_DIALOGUE_HOOK = Availability.unavailable(
            "api.v1 has no dialogue action or speaker hook; use the Open Standing key or /mcareputation");

    public TownsteadCapabilities {
        modVersion = modVersion == null ? Optional.empty() : modVersion;
        apiVersion = apiVersion == null ? OptionalInt.empty() : apiVersion;
        apiRevision = apiRevision == null ? OptionalInt.empty() : apiRevision;
        reason = reason == null ? Optional.empty() : reason;
        EnumMap<TownsteadCapability, Availability> complete = new EnumMap<>(TownsteadCapability.class);
        String fallback = reason.orElse(state == State.ABSENT ? "Townstead is not installed" : "not probed");
        for (TownsteadCapability capability : TownsteadCapability.values()) {
            Availability given = capabilities == null ? null : capabilities.get(capability);
            complete.put(capability, given != null ? given
                    : capability == TownsteadCapability.CLIENT_UI && state != State.ABSENT ? NO_DIALOGUE_HOOK
                    : Availability.unavailable(fallback));
        }
        capabilities = Map.copyOf(complete);
    }

    /** Townstead is not installed. */
    public static TownsteadCapabilities absent() {
        return new TownsteadCapabilities(State.ABSENT, Optional.empty(), OptionalInt.empty(), OptionalInt.empty(),
                Map.of(), Optional.empty());
    }

    /** Installed, but there is no {@code api.v1} this build can use. */
    public static TownsteadCapabilities unsupported(Optional<String> modVersion, String reason) {
        return new TownsteadCapabilities(State.UNSUPPORTED, modVersion, OptionalInt.empty(), OptionalInt.empty(),
                Map.of(), Optional.of(reason));
    }

    /** Installed with {@code api.v1}, but the binding itself failed. */
    public static TownsteadCapabilities failed(Optional<String> modVersion, String reason) {
        return new TownsteadCapabilities(State.FAILED, modVersion, OptionalInt.empty(), OptionalInt.empty(),
                Map.of(), Optional.of(reason));
    }

    public boolean installed() {
        return state != State.ABSENT;
    }

    public boolean bound() {
        return state == State.BOUND;
    }

    public boolean usable(TownsteadCapability capability) {
        return capabilities.get(capability).usable();
    }

    public Availability availability(TownsteadCapability capability) {
        return capabilities.get(capability);
    }

    /** The same answers with one capability replaced, for what is only known after a world starts. */
    public TownsteadCapabilities with(TownsteadCapability capability, Availability availability) {
        EnumMap<TownsteadCapability, Availability> copy = new EnumMap<>(capabilities);
        copy.put(capability, availability);
        return new TownsteadCapabilities(state, modVersion, apiVersion, apiRevision, copy, reason);
    }

    /** Capabilities in declaration order that answer {@code usable}. */
    public List<TownsteadCapability> matching(boolean usable) {
        return java.util.Arrays.stream(TownsteadCapability.values())
                .filter(capability -> capabilities.get(capability).usable() == usable)
                .toList();
    }

    /** One line for the server log: what is bound and what is not, and why not. */
    public String summary() {
        String version = modVersion.map(v -> "Townstead " + v).orElse("Townstead");
        return switch (state) {
            case ABSENT -> "Townstead is not installed";
            case UNSUPPORTED, FAILED -> version + ": " + state.name().toLowerCase(java.util.Locale.ROOT)
                    + " (" + reason.orElse("no reason recorded") + ")";
            case BOUND -> version + ": api.v1 version " + apiVersion.orElse(-1) + " revision "
                    + apiRevision.orElse(-1) + "; usable: " + labels(matching(true)) + "; unavailable: "
                    + matching(false).stream()
                            .map(capability -> capability.label() + " (" + capabilities.get(capability).detail() + ")")
                            .reduce((a, b) -> a + ", " + b).orElse("none");
        };
    }

    private static String labels(List<TownsteadCapability> capabilities) {
        return capabilities.isEmpty() ? "none"
                : String.join(", ", capabilities.stream().map(TownsteadCapability::label).toList());
    }
}
