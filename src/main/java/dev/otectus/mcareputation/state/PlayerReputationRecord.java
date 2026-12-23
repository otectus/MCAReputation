package dev.otectus.mcareputation.state;

import dev.otectus.mcareputation.McaReputation;
import dev.otectus.mcareputation.community.CommunityKey;
import dev.otectus.mcareputation.community.CommunityMetadata;
import dev.otectus.mcareputation.incident.IncidentRecord;
import dev.otectus.mcareputation.reputation.ReputationBounds;
import dev.otectus.mcareputation.reputation.ReputationPolicy;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.UUID;

/**
 * Everything the server remembers about one player's public life (spec §13.3).
 *
 * <p>The per-player keying is the single most important structural difference from the system this
 * replaces. MCA: Quests stores reputation per <em>village</em>, world-shared, so on a multiplayer
 * server every player reads the same number even though the UI calls it "your standing". Here the
 * player is the outer key and the community the inner one, which is what makes §41's acceptance test —
 * "player A's deed never changes player B's score" — true by construction rather than by care.
 *
 * <h2>The dedupe index</h2>
 *
 * <p>{@link #dedupeIndex} is a <b>cache, never a source of truth</b>. It is rebuilt from the stored
 * incidents on load (§14.2) and bounded, so a corrupt or truncated index can cost at most a duplicate
 * rejection lookup, never a duplicate award: {@link #findByDedupeKey} falls back to scanning the
 * community's own ledger when the index misses.
 */
public final class PlayerReputationRecord {

    private final UUID playerId;
    private final Map<CommunityKey, CommunityReputationRecord> communities = new LinkedHashMap<>();
    private final Set<ResourceLocation> globalTitles = new LinkedHashSet<>();
    private final Map<String, String> migrationMarkers = new LinkedHashMap<>();

    /** {@code "<community>|<dedupeKey>"} → incident id. Rebuilt on load; bounded; advisory only. */
    private final Map<String, UUID> dedupeIndex = new LinkedHashMap<>();

    /**
     * Delivery receipts (§5 F03, DD6). Unlike {@link #dedupeIndex} these are a <b>source of truth</b>:
     * they are the only record of a delivery that produced no incident, so they are saved and loaded
     * rather than rebuilt.
     */
    private final OperationReceipts receipts = new OperationReceipts();

    private String lastKnownName = "";

    /**
     * How many times this player's title set has changed (§6 "Title synchronization"). Persisted, or a
     * mirror that caches by revision would see it restart at zero after a reload and ignore the state
     * it is being sent.
     */
    private long titleRevision;
    @Nullable
    private java.util.function.BiConsumer<CommunityKey, CommunityMetadata> metadataSink;

    public PlayerReputationRecord(UUID playerId) {
        this.playerId = playerId;
    }

    void attachMetadataSink(@Nullable java.util.function.BiConsumer<CommunityKey, CommunityMetadata> sink) {
        this.metadataSink = sink;
        for (CommunityReputationRecord record : communities.values()) {
            record.attachMetadataSink(sink);
        }
    }

    public UUID playerId() {
        return playerId;
    }

    /**
     * Diagnostic only (§13.3). Never used for identity, matching, or display to other players — a
     * name can change, a UUID cannot, and this exists purely so an administrator reading a save or a
     * log can tell whose record they are looking at.
     */
    public String lastKnownName() {
        return lastKnownName;
    }

    public void setLastKnownName(String name) {
        if (name != null && !name.isBlank()) {
            this.lastKnownName = name.length() <= 64 ? name : name.substring(0, 64);
        }
    }

    public long titleRevision() {
        return titleRevision;
    }

    /** @return the new revision. Called by the title service after a grant or revocation. */
    public long bumpTitleRevision() {
        return ++titleRevision;
    }

    public boolean isEmpty() {
        return communities.values().stream().allMatch(CommunityReputationRecord::isEmpty)
                && globalTitles.isEmpty() && migrationMarkers.isEmpty() && receipts.isEmpty();
    }

    // --- communities --------------------------------------------------------

    public Optional<CommunityReputationRecord> community(CommunityKey key) {
        return Optional.ofNullable(communities.get(key));
    }

    /**
     * The record for this community, creating it if absent. Creation is what makes a community
     * "known" to the player, so this is called on write paths and on explicit metadata caching, but
     * <em>not</em> on a plain score query — reading a stranger's standing must not populate the save
     * with an empty record for every village the player walks past.
     */
    public CommunityReputationRecord getOrCreate(CommunityKey key) {
        CommunityReputationRecord existing = communities.get(key);
        if (existing != null) {
            return existing;
        }
        if (communities.size() >= ReputationBounds.MAX_COMMUNITIES_PER_PLAYER) {
            evictLeastInteresting();
        }
        CommunityReputationRecord created = new CommunityReputationRecord(key);
        created.attachMetadataSink(metadataSink);
        communities.put(key, created);
        return created;
    }

    /** Removes a community record after it has been consolidated into a surviving village (MR-003). */
    public Optional<CommunityReputationRecord> removeCommunity(CommunityKey key) {
        if (key == null) {
            return Optional.empty();
        }
        CommunityReputationRecord removed = communities.remove(key);
        if (removed != null) {
            rebuildDedupeIndex();
        }
        return Optional.ofNullable(removed);
    }

    /**
     * Whether a community record can be admitted without exceeding the per-player community budget:
     * either the player is under the cap, or something empty can make room. When this is false the
     * write is refused (§5 F09, D5) rather than the cap being quietly exceeded.
     */
    public boolean canAdmitCommunity(CommunityKey key) {
        if (key != null && communities.containsKey(key)) {
            return true;
        }
        if (communities.size() < ReputationBounds.MAX_COMMUNITIES_PER_PLAYER) {
            return true;
        }
        return communities.values().stream().anyMatch(CommunityReputationRecord::isEmpty);
    }

    /**
     * Drops the oldest empty community record to make room. Only genuinely empty records are eligible,
     * so hitting the cap can never cost a player standing; if none are empty nothing is evicted and
     * the caller's own admission check is what refuses the write.
     *
     * @return true when a record was evicted
     */
    private boolean evictLeastInteresting() {
        for (Map.Entry<CommunityKey, CommunityReputationRecord> entry : communities.entrySet()) {
            if (entry.getValue().isEmpty()) {
                communities.remove(entry.getKey());
                return true;
            }
        }
        McaReputation.LOGGER.warn(
                "[MCA: Reputation] player {} tracks {} communities, above the cap of {}; none are empty so "
                        + "nothing was evicted",
                playerId, communities.size(), ReputationBounds.MAX_COMMUNITIES_PER_PLAYER);
        return false;
    }

    public Collection<CommunityReputationRecord> communities() {
        return Collections.unmodifiableCollection(communities.values());
    }

    public Set<CommunityKey> communityKeys() {
        return Collections.unmodifiableSet(communities.keySet());
    }

    /** Known communities ordered for display: best standing first, then by key for stability. */
    public List<CommunityReputationRecord> communitiesByStanding() {
        List<CommunityReputationRecord> ordered = new ArrayList<>(communities.values());
        ordered.sort(CommunityReputationRecord.BY_STANDING);
        return ordered;
    }

    // --- global titles ------------------------------------------------------

    public Set<ResourceLocation> globalTitles() {
        return Collections.unmodifiableSet(globalTitles);
    }

    public boolean hasGlobalTitle(ResourceLocation title) {
        return globalTitles.contains(title);
    }

    /** @return true when newly added. */
    public boolean grantGlobalTitle(ResourceLocation title) {
        if (title == null || globalTitles.size() >= ReputationBounds.MAX_TITLES) {
            return false;
        }
        return globalTitles.add(title);
    }

    public boolean revokeGlobalTitle(ResourceLocation title) {
        return globalTitles.remove(title);
    }

    // --- migration markers --------------------------------------------------

    /**
     * Records that a one-time import from another system has completed for this player. §32.2 hangs
     * the entire "never repeat or add legacy values again" guarantee on this marker, which is why it
     * is written only <em>after</em> the canonical save has successfully mutated.
     */
    public void markMigrated(String sourceId, String version) {
        if (sourceId != null && !sourceId.isBlank()) {
            migrationMarkers.put(sourceId, version == null ? "1" : version);
        }
    }

    public boolean hasMigrated(String sourceId) {
        return migrationMarkers.containsKey(sourceId);
    }

    public Optional<String> migrationVersion(String sourceId) {
        return Optional.ofNullable(migrationMarkers.get(sourceId));
    }

    public Map<String, String> migrationMarkers() {
        return Collections.unmodifiableMap(migrationMarkers);
    }

    // --- dedupe -------------------------------------------------------------

    private static String dedupeIndexKey(CommunityKey community, String dedupeKey) {
        return community.asString() + "|" + dedupeKey;
    }

    /**
     * The incident already recorded under this dedupe key for this community, if any.
     *
     * <p>Consults the index first, then falls back to scanning the community's ledger. The fallback is
     * what makes the guarantee hold across a save/load cycle even if the index were somehow lost: the
     * records themselves carry their dedupe keys, so they remain the authority.
     */
    public Optional<IncidentRecord> findByDedupeKey(CommunityKey community, String dedupeKey) {
        if (community == null || dedupeKey == null || dedupeKey.isBlank()) {
            return Optional.empty();
        }
        CommunityReputationRecord record = communities.get(community);
        if (record == null) {
            return Optional.empty();
        }
        UUID indexed = dedupeIndex.get(dedupeIndexKey(community, dedupeKey));
        if (indexed != null) {
            Optional<IncidentRecord> hit = record.incident(indexed);
            if (hit.isPresent()) {
                return hit;
            }
            dedupeIndex.remove(dedupeIndexKey(community, dedupeKey)); // stale entry, e.g. after pruning
        }
        return record.incidents().stream()
                .filter(incident -> incident.dedupeKey().map(dedupeKey::equals).orElse(false))
                .findFirst();
    }

    public void indexDedupe(IncidentRecord incident) {
        incident.dedupeKey().ifPresent(key -> {
            if (dedupeIndex.size() >= ReputationBounds.MAX_DEDUPE_INDEX_PER_PLAYER) {
                // Oldest-first eviction; the ledger fallback keeps correctness regardless.
                java.util.Iterator<String> it = dedupeIndex.keySet().iterator();
                if (it.hasNext()) {
                    it.next();
                    it.remove();
                }
            }
            dedupeIndex.put(dedupeIndexKey(incident.community(), key), incident.id());
        });
    }

    /** Rebuilds the whole index from the stored records (§14.2). Called after every load. */
    public void rebuildDedupeIndex() {
        dedupeIndex.clear();
        for (CommunityReputationRecord community : communities.values()) {
            for (IncidentRecord incident : community.incidents()) {
                indexDedupe(incident);
            }
        }
    }

    // --- receipts -----------------------------------------------------------

    /** The receipt for one producer's operation, exactly. */
    public Optional<OperationReceipt> findReceipt(String namespace, CommunityKey community,
                                                  String operationKey) {
        return receipts.find(namespace, community, operationKey);
    }

    /**
     * The receipt for an operation key produced before namespaces existed: matched within the
     * community, whoever filed it. Consulted only after the exact lookup misses.
     */
    public Optional<OperationReceipt> findLegacyReceipt(CommunityKey community, String operationKey) {
        return receipts.findAnyNamespace(community, operationKey);
    }

    public void recordReceipt(OperationReceipt receipt) {
        receipts.put(receipt);
    }

    /** Remaps receipts filed under an absorbed community onto its surviving village (MR-003). */
    public int remapReceipts(CommunityKey from, CommunityKey into) {
        return receipts.remapCommunity(from, into);
    }

    public int receiptCount() {
        return receipts.size();
    }

    public Collection<OperationReceipt> receipts() {
        return receipts.all();
    }

    /** The oldest occurrence still answerable, or empty while nothing has been forgotten. */
    public OptionalLong receiptFloor() {
        return receipts.floor();
    }

    /**
     * Applies both receipt budgets: the retention horizon and the count ceiling. A receipt whose
     * incident is still in the ledger is kept while the count is under budget, so the two indexes can
     * never give different answers about the same operation.
     *
     * @return how many receipts were evicted
     */
    public int pruneReceipts(long now, long retentionTicks) {
        return receipts.prune(now, retentionTicks, receipt -> receipt.incidentId()
                .flatMap(id -> community(receipt.community()).flatMap(record -> record.incident(id)))
                .isPresent());
    }

    // --- repeat credit ------------------------------------------------------

    /**
     * The credit window for a {@code player_global} policy: one allowance shared across every
     * community this player has a record in (§10.2's scope).
     *
     * <p>Deliberately <b>stricter than exact</b>. The counters are stored per community, so a global
     * allowance is read as the sum of them and the operation still consumes in its own community's
     * tracker. A player who has rescued once in three villages therefore reads as occurrence four
     * globally, never as occurrence two: a global scope that resolved more generously than a
     * per-community one would make declaring it an exploit rather than a restriction. The alternative
     * — a second parallel set of global counters — would be a second growing structure with its own
     * capacity story for a scope no shipped policy uses.
     */
    public CreditWindowTrackers.CreditWindow peekGlobalCreditWindow(ResourceLocation group,
                                                                    Optional<String> subjectKey,
                                                                    boolean subjectRequired,
                                                                    long acceptanceTime) {
        if (communities.isEmpty()) {
            return CreditWindowTrackers.firstWindow(subjectKey, subjectRequired);
        }
        long groupOrdinal = 0L;
        long subjectOrdinal = 0L;
        boolean sawSubject = false;
        boolean overflow = false;
        for (CommunityReputationRecord community : communities.values()) {
            CreditWindowTrackers.CreditWindow window = community.peekCreditWindow(group, subjectKey,
                    subjectRequired, acceptanceTime);
            groupOrdinal += window.groupOrdinal();
            if (window.subjectOrdinal().isPresent()) {
                sawSubject = true;
                subjectOrdinal += window.subjectOrdinal().getAsInt();
            }
            overflow |= window.capacityOverflow();
        }
        int boundedGroup = (int) Math.min(groupOrdinal, CreditWindowTrackers.MAX_OCCURRENCES);
        java.util.OptionalInt boundedSubject = sawSubject
                ? java.util.OptionalInt.of((int) Math.min(subjectOrdinal,
                        CreditWindowTrackers.MAX_OCCURRENCES))
                : java.util.OptionalInt.empty();
        return new CreditWindowTrackers.CreditWindow(boundedGroup, boundedSubject, overflow);
    }

    // --- cross-community bounds ---------------------------------------------

    public int totalIncidentCount() {
        int total = 0;
        for (CommunityReputationRecord community : communities.values()) {
            total += community.incidentCount();
        }
        return total;
    }

    /**
     * Whether any community holds something that could be dropped. When this is false and the player
     * is at the whole-player cap, the next deed is refused with {@code Reason.CAPACITY} rather than the
     * cap being exceeded (§5 F09, D5).
     */
    public boolean hasEvictableIncident(AdmissionPreflight preflight) {
        for (CommunityReputationRecord community : communities.values()) {
            if (community.hasEvictableIncident(preflight)) {
                return true;
            }
        }
        return false;
    }

    /** The whole-player sweep at the default receipt horizon, for a caller with no policy snapshot. */
    public int enforcePlayerIncidentCap(int maxPerPlayer, long gameTime, int minScore, int maxScore) {
        return enforcePlayerIncidentCap(minScore, maxScore, new AdmissionPreflight(Integer.MAX_VALUE,
                maxPerPlayer, ReputationPolicy.DEFAULT_RECEIPT_RETENTION_TICKS, gameTime,
                ReputationPolicy.DEFAULT_PROTECT_PROFILE_EVIDENCE));
    }

    /**
     * Enforces the whole-player incident cap (§13.5) by pruning the fullest community first, using the
     * same priority order and the same never-drop-live-evidence guarantee as the per-community pass.
     * Iterating fullest-first means a player who is deeply involved in one village does not lose the
     * only two incidents they have somewhere else.
     *
     * <p>Takes the operation's own {@link AdmissionPreflight}, so the sweep uses the configured
     * receipt horizon the refusal was decided against. It used to pass the <em>default</em> horizon
     * down to the per-community pass: on any server that had tuned the setting, the preflight and the
     * sweep disagreed about which records were evictable, and the cap was exceeded with a warning that
     * named no actionable cause.
     *
     * @return how many incidents were pruned; {@code 0} means the store did not change
     */
    public int enforcePlayerIncidentCap(int minScore, int maxScore, AdmissionPreflight preflight) {
        int maxPerPlayer = preflight.maxIncidentsPerPlayer();
        int total = totalIncidentCount();
        if (total <= maxPerPlayer) {
            return 0;
        }
        int prunedTotal = 0;
        List<CommunityReputationRecord> fullestFirst = new ArrayList<>(communities.values());
        fullestFirst.sort(java.util.Comparator.comparingInt(CommunityReputationRecord::incidentCount).reversed());
        for (CommunityReputationRecord community : fullestFirst) {
            if (total <= maxPerPlayer) {
                break;
            }
            int target = Math.max(1, community.incidentCount() - (total - maxPerPlayer));
            // The same rules at a tighter per-community cap: the whole-player sweep must not be able
            // to prune what the per-community refusal would have protected, profile evidence included.
            List<IncidentRecord> removed = community.prune(minScore, maxScore,
                    preflight.withCommunityCap(target));
            total -= removed.size();
            prunedTotal += removed.size();
            // A community that yields nothing (everything pinned) must not end the sweep: the
            // next-fullest community may still have prunable history, and skipping it would leave the
            // whole player permanently over cap because of one stubborn village.
            // (The unprunable community has already logged its own warning.)
        }
        if (prunedTotal > 0) {
            rebuildDedupeIndex();
        }
        return prunedTotal;
    }

    // --- persistence --------------------------------------------------------

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        if (!lastKnownName.isEmpty()) {
            tag.putString("name", lastKnownName);
        }
        ListTag communityList = new ListTag();
        communities.values().forEach(community -> communityList.add(community.save()));
        tag.put("communities", communityList);

        if (!globalTitles.isEmpty()) {
            ListTag titleList = new ListTag();
            globalTitles.forEach(title -> titleList.add(StringTag.valueOf(title.toString())));
            tag.put("globalTitles", titleList);
        }
        // Format 2, written only when non-zero, so a store with no title history is byte-identical
        // to what format 1 produced.
        if (titleRevision != 0L) {
            tag.putLong("titleRevision", titleRevision);
        }
        if (!migrationMarkers.isEmpty()) {
            CompoundTag markers = new CompoundTag();
            migrationMarkers.forEach(markers::putString);
            tag.put("migrations", markers);
        }
        // Format 2. Written only when non-empty, so a store that has seen no keyed delivery is
        // byte-identical to what format 1 produced.
        if (!receipts.isEmpty()) {
            tag.put("receipts", receipts.save());
        }
        return tag;
    }

    /** Per-entry guarded (§13.6): one bad community never costs the player their other villages. */
    public static PlayerReputationRecord load(UUID playerId, CompoundTag tag, int minScore, int maxScore) {
        PlayerReputationRecord record = new PlayerReputationRecord(playerId);
        record.setLastKnownName(tag.getString("name"));

        ListTag communityList = tag.getList("communities", Tag.TAG_COMPOUND);
        for (int i = 0; i < communityList.size(); i++) {
            try {
                CommunityReputationRecord.load(communityList.getCompound(i), minScore, maxScore)
                        .ifPresent(community -> record.communities.put(community.key(), community));
            } catch (Throwable t) {
                McaReputation.LOGGER.debug("[MCA: Reputation] skipping community that threw while loading for {}",
                        playerId, t);
            }
        }

        ListTag titleList = tag.getList("globalTitles", Tag.TAG_STRING);
        for (int i = 0; i < titleList.size() && record.globalTitles.size() < ReputationBounds.MAX_TITLES; i++) {
            ResourceLocation title = ResourceLocation.tryParse(titleList.getString(i));
            if (title != null) {
                record.globalTitles.add(title);
            }
        }

        record.titleRevision = Math.max(0L, tag.getLong("titleRevision"));

        CompoundTag markers = tag.getCompound("migrations");
        for (String key : markers.getAllKeys()) {
            record.migrationMarkers.put(key, markers.getString(key));
        }

        ListTag receiptList = tag.getList("receipts", Tag.TAG_COMPOUND);
        for (int i = 0; i < receiptList.size(); i++) {
            OperationReceipt.load(receiptList.getCompound(i), playerId)
                    .ifPresent(record.receipts::put);
        }

        record.rebuildDedupeIndex();
        return record;
    }

    /** Diagnostic snapshot for {@code /mcareputation debug}. */
    public Map<String, Integer> scoreByCommunity() {
        Map<String, Integer> out = new HashMap<>();
        communities.forEach((key, record) -> out.put(key.asString(), record.score()));
        return out;
    }
}
