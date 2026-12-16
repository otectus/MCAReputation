package dev.otectus.mcareputation.compat.townstead;

import dev.otectus.mcareputation.McaReputation;
import dev.otectus.mcareputation.api.DeliveryOutcome;
import dev.otectus.mcareputation.api.ReputationRequest;
import dev.otectus.mcareputation.api.ReputationResult;
import dev.otectus.mcareputation.api.ResolutionResult;
import dev.otectus.mcareputation.community.CommunityKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;

import org.jetbrains.annotations.Nullable;
import java.util.ArrayDeque;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * What Townstead asked this mod to do this session, as the API gate saw it ({@code debug townstead}).
 *
 * <p>Townstead 0.8.0 files its three deeds through {@code McaReputationApi.record} once, logs the answer
 * at DEBUG and keeps no queue, so a deed that was refused or failed leaves no trace anywhere else. This
 * is the one place an operator can see it: counts per outcome, the last accepted deed and the last
 * refusal, and a short tail of recent samples.
 *
 * <p>Observation only. Nothing here changes an answer, retries anything or holds a refused deed for
 * later: a deed refused while {@code enableTownsteadIntegration} is off is counted as
 * {@link Outcome#SUPPRESSED} and gone, which is what the switch promises. Bounded by construction (fixed
 * counters, {@link #MAX_SAMPLES} samples) and cleared when the server stops, so a second world in the
 * same JVM starts from nothing. Requests from any other namespace cost one string comparison.
 */
public final class TownsteadIntake {

    /** How many recent samples {@link #snapshot()} keeps. */
    public static final int MAX_SAMPLES = 8;

    /** One write's outcome, in the terms an operator debugs in. */
    public enum Outcome {
        /** Recorded, or resolved, and moved standing (possibly by zero at the clamp). */
        APPLIED,
        /** Accepted without a public incident: unwitnessed, or kept as private history. */
        ACCEPTED_NO_PUBLIC,
        /** A replay of an operation already answered; the first answer stands and nothing moved. */
        DUPLICATE,
        /** Refused because {@code enableTownsteadIntegration} is off. Nothing is kept to replay. */
        SUPPRESSED,
        /** Refused because the mod is disabled or the store is read-only. Retryable for the producer. */
        DISABLED,
        /** Refused for want of ledger room. Retryable for the producer. */
        CAPACITY,
        /** A persisted terminal rejection: malformed, unknown type, no community. Retrying cannot help. */
        INVALID,
        /**
         * A failure contained inside this mod before anything was stored ({@code REFUSED_INVALID} with
         * {@code Reason.ERROR} and no receipt). Not a verdict on the deed; the same operation could be
         * retried, which Townstead 0.8.0 does not do.
         */
        FAILED
    }

    /** One observed write. {@code kind} is {@code deed} or {@code resolution}. */
    public record Sample(String kind, ResourceLocation source, Optional<ResourceLocation> type,
                         Optional<CommunityKey> community, Outcome outcome, String reason, int appliedDelta,
                         long gameTime) {
    }

    /** An immutable copy of everything observed so far. */
    public record Snapshot(Map<Outcome, Long> deeds, Map<Outcome, Long> resolutions,
                           Optional<Sample> lastAccepted, Optional<Sample> lastRefused, List<Sample> recent) {

        public long deedTotal() {
            return deeds.values().stream().mapToLong(Long::longValue).sum();
        }

        public long resolutionTotal() {
            return resolutions.values().stream().mapToLong(Long::longValue).sum();
        }
    }

    private static final EnumMap<Outcome, Long> DEEDS = new EnumMap<>(Outcome.class);
    private static final EnumMap<Outcome, Long> RESOLUTIONS = new EnumMap<>(Outcome.class);
    private static final ArrayDeque<Sample> RECENT = new ArrayDeque<>();
    private static Sample lastAccepted;
    private static Sample lastRefused;

    private TownsteadIntake() {
    }

    /** Whether a write attributed to this source is Townstead's. */
    public static boolean isTownstead(@Nullable ResourceLocation source) {
        return source != null && McaReputation.TOWNSTEAD_MOD_ID.equals(source.getNamespace());
    }

    /**
     * Observes one deed answered with a plain result ({@code record}, {@code recordSuperseding}) and
     * hands the result back unchanged.
     *
     * @param suppressed whether the integration switch refused it before the service was asked
     */
    public static ReputationResult deed(@Nullable ReputationRequest request, ReputationResult result,
                                        boolean suppressed) {
        if (request == null || result == null || !isTownstead(request.source())) {
            return result;
        }
        try {
            observe(DEEDS, sample("deed", request, classify(result.reason(), suppressed),
                    result.reason().name(), result.appliedDelta()));
        } catch (Throwable t) {
            McaReputation.LOGGER.debug("[MCA: Reputation] Townstead intake observation failed", t);
        }
        return result;
    }

    /** Observes one keyed delivery and hands the outcome back unchanged. */
    public static DeliveryOutcome delivery(@Nullable ReputationRequest request, DeliveryOutcome outcome,
                                           boolean suppressed) {
        if (request == null || outcome == null || !isTownstead(request.source())) {
            return outcome;
        }
        try {
            ReputationResult result = outcome.result();
            observe(DEEDS, sample("deed", request, classify(outcome, suppressed),
                    outcome.outcome().name() + (result == null ? "" : "/" + result.reason().name()),
                    result == null ? 0 : result.appliedDelta()));
        } catch (Throwable t) {
            McaReputation.LOGGER.debug("[MCA: Reputation] Townstead intake observation failed", t);
        }
        return outcome;
    }

    /** Observes one resolution and hands the result back unchanged. */
    public static ResolutionResult resolution(@Nullable MinecraftServer server, @Nullable ResourceLocation source,
                                              @Nullable CommunityKey community, ResolutionResult result,
                                              boolean suppressed) {
        if (result == null || !isTownstead(source)) {
            return result;
        }
        try {
            observe(RESOLUTIONS, new Sample("resolution", source, Optional.empty(), Optional.ofNullable(community),
                    classify(result.reason(), suppressed), result.reason().name(), result.scoreDelta(),
                    gameTime(server)));
        } catch (Throwable t) {
            McaReputation.LOGGER.debug("[MCA: Reputation] Townstead intake observation failed", t);
        }
        return result;
    }

    /** A plain deed result, by reason. A gate refusal is {@link Outcome#SUPPRESSED} whatever it says. */
    static Outcome classify(ReputationResult.Reason reason, boolean suppressed) {
        if (suppressed) {
            return Outcome.SUPPRESSED;
        }
        return switch (reason) {
            case APPLIED -> Outcome.APPLIED;
            case DUPLICATE -> Outcome.DUPLICATE;
            case UNWITNESSED -> Outcome.ACCEPTED_NO_PUBLIC;
            case DISABLED -> Outcome.DISABLED;
            case CAPACITY -> Outcome.CAPACITY;
            case INVALID, UNKNOWN_INCIDENT, NO_COMMUNITY -> Outcome.INVALID;
            case ERROR -> Outcome.FAILED;
        };
    }

    /**
     * A keyed delivery, by its full outcome rather than the outer enum alone: {@code REFUSED_INVALID}
     * with {@code Reason.ERROR} and no stored receipt is a contained failure, not a rejection.
     */
    static Outcome classify(DeliveryOutcome outcome, boolean suppressed) {
        if (suppressed) {
            return Outcome.SUPPRESSED;
        }
        return switch (outcome.outcome()) {
            case APPLIED -> Outcome.APPLIED;
            case DUPLICATE -> Outcome.DUPLICATE;
            case ACCEPTED_NO_PUBLIC_INCIDENT -> Outcome.ACCEPTED_NO_PUBLIC;
            case REFUSED_DISABLED -> Outcome.DISABLED;
            case REFUSED_CAPACITY -> Outcome.CAPACITY;
            case REFUSED_INVALID -> outcome.result() != null
                    && outcome.result().reason() == ReputationResult.Reason.ERROR
                    && outcome.receipt().isEmpty() ? Outcome.FAILED : Outcome.INVALID;
        };
    }

    /** A resolution: {@code NOT_STRONGER} is the idempotent replay of a status already reached. */
    static Outcome classify(ResolutionResult.Reason reason, boolean suppressed) {
        if (suppressed) {
            return Outcome.SUPPRESSED;
        }
        return switch (reason) {
            case APPLIED -> Outcome.APPLIED;
            case NOT_STRONGER -> Outcome.DUPLICATE;
            case DISABLED -> Outcome.DISABLED;
            case NOT_FOUND, INVALID -> Outcome.INVALID;
            case ERROR -> Outcome.FAILED;
        };
    }

    /** Whether an outcome counts as the producer's write having landed. */
    static boolean accepted(Outcome outcome) {
        return outcome == Outcome.APPLIED || outcome == Outcome.ACCEPTED_NO_PUBLIC;
    }

    public static synchronized Snapshot snapshot() {
        return new Snapshot(Map.copyOf(DEEDS), Map.copyOf(RESOLUTIONS), Optional.ofNullable(lastAccepted),
                Optional.ofNullable(lastRefused), List.copyOf(RECENT));
    }

    /** Forgets everything; the server is stopping and the next world starts clean. */
    public static synchronized void clear() {
        DEEDS.clear();
        RESOLUTIONS.clear();
        RECENT.clear();
        lastAccepted = null;
        lastRefused = null;
    }

    private static Sample sample(String kind, ReputationRequest request, Outcome outcome, String reason,
                                 int appliedDelta) {
        return new Sample(kind, request.source(), Optional.ofNullable(request.incidentType()),
                Optional.ofNullable(request.community()), outcome, reason, appliedDelta, gameTime(request.server()));
    }

    private static synchronized void observe(EnumMap<Outcome, Long> counts, Sample sample) {
        counts.merge(sample.outcome(), 1L, Long::sum);
        if (accepted(sample.outcome())) {
            lastAccepted = sample;
        } else if (sample.outcome() != Outcome.DUPLICATE) {
            lastRefused = sample;
        }
        RECENT.addLast(sample);
        while (RECENT.size() > MAX_SAMPLES) {
            RECENT.removeFirst();
        }
    }

    private static long gameTime(@Nullable MinecraftServer server) {
        try {
            return server == null || server.overworld() == null ? -1L : server.overworld().getGameTime();
        } catch (Throwable t) {
            return -1L;
        }
    }
}
