package dev.otectus.mcareputation.event;

import dev.otectus.mcareputation.McaReputation;
import dev.otectus.mcareputation.McaReputationConfig;
import dev.otectus.mcareputation.api.CoreIncidentExemptions;
import dev.otectus.mcareputation.api.CoreIncidentKind;
import dev.otectus.mcareputation.api.ReputationRequest;
import dev.otectus.mcareputation.api.SupersedeSpec;
import dev.otectus.mcareputation.community.CommunityKey;
import dev.otectus.mcareputation.community.CommunityMetadata;
import dev.otectus.mcareputation.community.CommunityResolver;
import dev.otectus.mcareputation.compat.CanonicalActorIds;
import dev.otectus.mcareputation.compat.McaCompat;
import dev.otectus.mcareputation.incident.BuiltinIncidents;
import dev.otectus.mcareputation.incident.IncidentRecord;
import dev.otectus.mcareputation.incident.IncidentRegistry;
import dev.otectus.mcareputation.incident.IncidentSubject;
import dev.otectus.mcareputation.incident.WitnessResolver;
import dev.otectus.mcareputation.reputation.ReputationService;
import dev.otectus.mcareputation.reputation.TitleService;
import dev.otectus.mcareputation.state.ReputationSavedData;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The core automatic detection layer (spec §20): the narrow, reliable set of MCA actions that create
 * standing without any datapack authoring.
 *
 * <p>§20.3 lists what is deliberately <em>not</em> here — trades, gifts, entering a village, curing,
 * generic mob kills, sleeping, marriage, block placement, chat. Every one of them is either farmable,
 * already owned by another system, or impossible to attribute reliably. Detecting fewer things well
 * is the design.
 *
 * <p>Everything in this class is server side. The Forge damage and death events fire on both sides;
 * each handler bails immediately on a client level, so no client ever computes standing.
 */
@Mod.EventBusSubscriber(modid = McaReputation.MOD_ID)
public final class ReputationGameplayEvents {

    private static int tickCounter;

    private ReputationGameplayEvents() {
    }

    // ------------------------------------------------------------------
    // Assault
    // ------------------------------------------------------------------

    /**
     * Records harm to a villager, and separately notes when a villager harms a <em>player</em> so the
     * self-defence window has something to consult.
     *
     * <p>Uses {@link LivingDamageEvent} rather than {@code LivingHurtEvent} or {@code LivingAttackEvent}
     * because {@code LivingDamageEvent} fires <em>after</em> armour, enchantments, resistance, and
     * absorption are applied (MR-001) — {@code minimumIncidentDamage} is meant to ignore chip or fully
     * blocked damage, and a pre-mitigation number would not do that. Runs at
     * {@link EventPriority#LOWEST} with {@code receiveCanceled = false} so any other mod that cancels
     * or zeroes the hit prevents a phantom assault.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = false)
    public static void onLivingHurt(LivingDamageEvent event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide() || !(target.level() instanceof ServerLevel level)) {
            return;
        }

        // A villager hitting a player: not an incident, but the fact the self-defence rule needs.
        if (target instanceof ServerPlayer player) {
            Entity attacker = event.getSource().getEntity();
            // Only a hit that actually cost health opens the self-defence window; a fully absorbed
            // or negated swing is not something the player needs to answer for retaliating against.
            if (attacker != null && isEffectiveHit(event.getAmount()) && McaCompat.isSocialMcaVillager(attacker)) {
                AssaultTracker.recordVillagerHitPlayer(CanonicalActorIds.of(attacker), player.getUUID(),
                        level.getServer().overworld().getGameTime());
            }
            return;
        }

        if (!McaReputationConfig.enabled() || !McaReputationConfig.coreAssaultEnabled()) {
            return;
        }
        if (!McaCompat.isLivingSocialMcaVillager(target)) {
            return;
        }
        if (!isRecordableAssault(event.getAmount(), McaReputationConfig.minimumIncidentDamage())) {
            return;
        }
        Optional<ServerPlayer> responsible = attribute(event.getSource());
        if (responsible.isEmpty()) {
            return;
        }
        if (CoreIncidentAuthorities.isClaimed(CoreIncidentKind.MCA_VILLAGER_ASSAULT)) {
            // A companion (MCA: Crime, typically) is detecting this itself and will file the same
            // incident through the API. Recording here as well would charge one punch twice.
            //
            // Checked after McaCompat.isLivingSocialMcaVillager and player attribution: the entity check
            // is a single cached Class.isInstance test, so non-MCA entities and mob-on-mob damage
            // short-circuit before consulting companion authorities.
            return;
        }
        ServerPlayer player = responsible.get();
        if (CoreIncidentExemptions.exempt(CoreIncidentKind.MCA_VILLAGER_ASSAULT, player, target,
                event.getSource(), event.getAmount())) {
            // A companion with lawful knowledge of this hit (MCA: Crime's thief combat, for one) says
            // it is no deed. Asked after attribution, so only a player's hit ever costs a provider call.
            return;
        }
        Optional<CommunityKey> community = CommunityResolver.resolve(target);
        if (community.isEmpty()) {
            // A villager with no village and none nearby has no public to be outraged (§12.2).
            return;
        }
        long gameTime = level.getServer().overworld().getGameTime();
        recordAssault(level, player, target, community.get(), event.getAmount(), gameTime);
    }

    /**
     * Whether a swing actually cost the victim health.
     *
     * <p>Split out of the handler so it can be tested without an event object. A fully absorbed or
     * negated hit is not something anybody has to answer for: it opens no self-defence window and it
     * is never a deed (MR-001).
     */
    static boolean isEffectiveHit(float appliedDamage) {
        return appliedDamage > 0.0F;
    }

    /**
     * Whether a hit on a villager is worth recording as an assault (§20.1, MR-001).
     *
     * <p>{@code appliedDamage} is post-mitigation health lost, so the threshold means what the option
     * says it means. The zero check is deliberate and independent of the threshold: with
     * {@code minimumIncidentDamage} configured to 0 a comparison alone would let a swing that cost no
     * health become a deed, which is the one thing this hook must never do.
     */
    static boolean isRecordableAssault(float appliedDamage, double minimumDamage) {
        return isEffectiveHit(appliedDamage) && appliedDamage >= minimumDamage;
    }

    private static void recordAssault(ServerLevel level, ServerPlayer player, LivingEntity victim,
                                      CommunityKey community, float damage, long gameTime) {
        MinecraftServer server = level.getServer();
        ReputationSavedData data = ReputationSavedData.get(server);
        if (!data.writable()) {
            return;
        }
        int coalesce = McaReputationConfig.assaultCoalesceTicks();
        UUID victimId = CanonicalActorIds.of(victim);

        // Coalescing: a sustained beating is one deed, not one per damage tick (§20.1). A sliding
        // window keyed on the first qualifying hit is used rather than a world-time modulus, because a
        // modulus bucket lets a player split a beating across a boundary for a second full penalty.
        Optional<IncidentRecord> ongoing = findRecentForEntity(server, player.getUUID(), community,
                BuiltinIncidents.VILLAGER_ASSAULTED, victim, victimId, gameTime, coalesce);
        if (ongoing.isPresent()) {
            IncidentRecord incident = ongoing.get();
            float accumulated = incident.context(BuiltinIncidents.CONTEXT_DAMAGE)
                    .map(ReputationGameplayEvents::parseFloat).orElse(0.0f) + damage;
            int hits = incident.context(BuiltinIncidents.CONTEXT_HITS)
                    .map(ReputationGameplayEvents::parseInt).orElse(1) + 1;
            incident.putContext(BuiltinIncidents.CONTEXT_DAMAGE, String.format(java.util.Locale.ROOT,
                    "%.1f", accumulated));
            incident.putContext(BuiltinIncidents.CONTEXT_HITS, Integer.toString(hits));
            incident.touch(gameTime);
            data.setDirty();
            return;
        }

        boolean selfDefence = AssaultTracker.villagerStruckFirst(victimId, player.getUUID(),
                gameTime, McaReputationConfig.selfDefenseWindowTicks())
                || (!victim.getUUID().equals(victimId)
                && AssaultTracker.villagerStruckFirst(victim.getUUID(), player.getUUID(),
                gameTime, McaReputationConfig.selfDefenseWindowTicks()));
        Set<UUID> witnesses = WitnessResolver.resolve(level, victim.position(), player, victim, true);

        ReputationRequest.Builder request = ReputationRequest
                .builder(server, player.getUUID(), community, BuiltinIncidents.VILLAGER_ASSAULTED,
                        BuiltinIncidents.SOURCE_CORE)
                // Exact tick, not a modulus bucket: the sliding window above is the real coalescer, so
                // a new record always starts a fresh window and this key only has to absorb the same
                // damage event firing twice in one tick. A bucket key would wrongly swallow a genuine
                // second assault as DUPLICATE if the first incident had been pruned meanwhile.
                .dedupeKey("assault:" + player.getUUID() + ":" + victimId + ":" + gameTime)
                .subject(IncidentSubject.villager(victimId,
                        McaCompat.villagerName(victim).orElse(""), "victim"))
                .witnesses(witnesses)
                .context(BuiltinIncidents.CONTEXT_DAMAGE,
                        String.format(java.util.Locale.ROOT, "%.1f", damage))
                .context(BuiltinIncidents.CONTEXT_HITS, "1")
                .gameTime(gameTime);

        if (selfDefence) {
            // Reduce rather than exempt: striking back in a village square is still a public brawl.
            int base = IncidentRegistry.getOrUnknown(BuiltinIncidents.VILLAGER_ASSAULTED).defaultDelta();
            int reduced = (int) (base * McaReputationConfig.selfDefenseMultiplier()); // truncates toward zero
            request.delta(reduced).context(BuiltinIncidents.CONTEXT_SELF_DEFENCE, "true");
        }

        ReputationService.record(request.build());
        // After the record: the community record now exists, so the cached name/centre actually land —
        // caching first against a brand-new village wrote into nothing (§12.3).
        cacheMetadata(level, player.getUUID(), community, gameTime);
    }

    // ------------------------------------------------------------------
    // Killing
    // ------------------------------------------------------------------

    /**
     * Records a villager's death at a player's hand, upgrading any assault that led up to it.
     *
     * <p>The upgrade is the whole subtlety of §20.2. An assault worth {@code -8} followed by a killing
     * worth {@code -40} must total {@code -40}, not {@code -48}: the beating and the death are one
     * event from the village's point of view. The assault's contribution is therefore folded into the
     * killing — its record stays in the ledger as chronology with zero weight, linked both ways — and
     * the killing carries the full figure.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLivingDeath(LivingDeathEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide() || !(victim.level() instanceof ServerLevel level)) {
            return;
        }
        if (!McaReputationConfig.enabled() || !McaReputationConfig.coreKillingEnabled()) {
            return;
        }
        if (!McaCompat.isSocialMcaVillager(victim)) {
            return;
        }
        Optional<ServerPlayer> responsible = attribute(event.getSource());
        if (responsible.isEmpty()) {
            return;
        }
        if (CoreIncidentAuthorities.isClaimed(CoreIncidentKind.MCA_VILLAGER_KILL)) {
            return; // as in onLivingHurt: a companion owns this deed and files it itself
        }
        ServerPlayer player = responsible.get();
        if (CoreIncidentExemptions.exempt(CoreIncidentKind.MCA_VILLAGER_KILL, player, victim,
                event.getSource(), 0.0F)) {
            return; // as in onLivingHurt: a companion says this death was lawful
        }
        Optional<CommunityKey> maybeCommunity = CommunityResolver.resolve(victim);
        if (maybeCommunity.isEmpty()) {
            return;
        }
        CommunityKey community = maybeCommunity.get();
        MinecraftServer server = level.getServer();
        long gameTime = server.overworld().getGameTime();
        UUID victimId = CanonicalActorIds.of(victim);

        Optional<IncidentRecord> precursor = findRecentForEntity(server, player.getUUID(), community,
                BuiltinIncidents.VILLAGER_ASSAULTED, victim, victimId, gameTime,
                McaReputationConfig.assaultCoalesceTicks());

        Set<UUID> priorWitnesses = precursor.map(IncidentRecord::witnesses).orElseGet(Set::of);
        Set<UUID> witnesses = WitnessResolver.resolveForDeath(level, victim.position(), player, victim,
                priorWitnesses);

        ReputationRequest.Builder request = ReputationRequest
                .builder(server, player.getUUID(), community, BuiltinIncidents.VILLAGER_KILLED,
                        BuiltinIncidents.SOURCE_CORE)
                // Terminal key of the same logical group as the assault, so a duplicated death event
                // cannot charge twice while the assault's own key stays distinct (§14.2).
                .dedupeKey("assault:" + player.getUUID() + ":" + victimId + ":killed")
                .subject(IncidentSubject.villager(victimId,
                        McaCompat.villagerName(victim).orElse(""), "victim"))
                .witnesses(witnesses)
                .gameTime(gameTime);
        precursor.ifPresent(assault -> request.context(BuiltinIncidents.CONTEXT_PRECURSOR,
                assault.id().toString()));

        // The fold, the record, the link and the rollback are all one transaction, and it lives in the
        // service: this path and any producer-owned crime path must supersede identically (§5 F05).
        if (precursor.isPresent()) {
            ReputationService.recordSuperseding(request.build(),
                    SupersedeSpec.of(precursor.get().id(), McaReputationConfig.assaultCoalesceTicks(), true));
        } else {
            ReputationService.record(request.build());
        }
        cacheMetadata(level, player.getUUID(), community, gameTime);
    }

    // ------------------------------------------------------------------
    // Attribution
    // ------------------------------------------------------------------

    /**
     * Which player, if any, is responsible for this damage (§20.1).
     *
     * <p>{@code DamageSource#getEntity} already resolves the <em>owner</em> of indirect damage — the
     * shooter of an arrow, the thrower of a potion — so the direct, projectile, and thrown-potion
     * cases need no special handling. Tamed animals are different: their owner is not the damage
     * source's entity, so they are resolved explicitly through {@link OwnableEntity} and only when
     * {@code attributeTamedDamage} is on.
     *
     * <p>Anything else — a mob, an explosion the player did not cause, environmental damage — returns
     * empty. §20.1 is explicit that unprovable attribution must fall through to "nobody", never to a
     * guess: blaming the wrong player is worse than missing a deed.
     */
    static boolean isRealPlayer(@Nullable ServerPlayer player) {
        return player != null && !(player instanceof FakePlayer);
    }

    static Optional<ServerPlayer> attribute(DamageSource source) {
        if (source == null) {
            return Optional.empty();
        }
        if (source.getEntity() instanceof ServerPlayer player && isRealPlayer(player)) {
            return Optional.of(player);
        }
        if (!McaReputationConfig.attributeTamedDamage()) {
            return Optional.empty();
        }
        Optional<ServerPlayer> viaOwner = ownerOf(source.getEntity());
        return viaOwner.isPresent() ? viaOwner : ownerOf(source.getDirectEntity());
    }

    private static Optional<ServerPlayer> ownerOf(Entity entity) {
        if (entity instanceof OwnableEntity ownable
                && ownable.getOwner() instanceof ServerPlayer owner
                && isRealPlayer(owner)) {
            return Optional.of(owner);
        }
        return Optional.empty();
    }

    // ------------------------------------------------------------------
    // Lifecycle
    // ------------------------------------------------------------------

    /**
     * Brings a returning player's decay up to date and lets the optional legacy import run.
     *
     * <p>Login is the natural moment for both: it is exactly when someone is about to look at their
     * standing, and it costs one pass over one player's ledger.
     */
    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !isRealPlayer(player)) {
            return;
        }
        MinecraftServer server = player.server;
        long gameTime = server.overworld().getGameTime();
        try {
            ReputationSavedData data = ReputationSavedData.get(server);
            data.player(player.getUUID()).ifPresent(record -> {
                record.setLastKnownName(player.getGameProfile().getName());
                for (CommunityKey key : List.copyOf(record.communityKeys())) {
                    ReputationService.reconcileMergedCommunity(server, key, gameTime);
                }
            });
            ReputationService.reconcile(server, player.getUUID(), gameTime);
            // A fallback copy has had the whole time the player was away to drift, and a grants-only
            // stream cannot repair a title that was revoked while they were offline (§6 "Title
            // synchronization"). Nothing is created for a player with no record.
            TitleService.syncTitles(server, player.getUUID());
            LegacyImportProviders.runFor(server, player, false);
        } catch (Throwable t) {
            McaReputation.LOGGER.error("[MCA: Reputation] login handling failed for {}; play continues",
                    player.getGameProfile().getName(), t);
        }
    }

    /**
     * The one periodic task this mod runs: a bounded reconciliation of <b>online players only</b>,
     * every {@code reconcileOnlineIntervalTicks} (default 1200 = one minute).
     *
     * <p>This is not a world scan and must never become one. It touches no village, no unloaded
     * player, and no entity — just the ledgers of whoever is currently connected, so an idle server
     * with nobody online does nothing at all (§34).
     */
    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !McaReputationConfig.enabled()) {
            return;
        }
        if (++tickCounter < McaReputationConfig.reconcileOnlineIntervalTicks()) {
            return;
        }
        tickCounter = 0;
        MinecraftServer server = event.getServer();
        List<ServerPlayer> online = server.getPlayerList().getPlayers();
        if (online.isEmpty()) {
            return;
        }
        long gameTime = server.overworld().getGameTime();
        AssaultTracker.sweep(gameTime, McaReputationConfig.selfDefenseWindowTicks());
        // One budgeted pass of the §19.2 profile migration, if the upgrade still owes any. It is
        // deliberately here rather than on a schedule of its own: this is already the one periodic
        // task, the pass is bounded to a handful of saved player records, and it stops asking as soon
        // as the cursor is spent. It touches no village, no entity and nobody's score.
        try {
            ReputationSavedData data = ReputationSavedData.get(server);
            if (data.isProfileMigrationPending()) {
                data.advanceProfileMigration();
            }
        } catch (Throwable t) {
            McaReputation.LOGGER.debug("[MCA: Reputation] profile migration pass failed; it stays owed", t);
        }
        for (ServerPlayer player : online) {
            if (!isRealPlayer(player)) {
                continue;
            }
            try {
                ReputationService.reconcile(server, player.getUUID(), gameTime);
            } catch (Throwable t) {
                McaReputation.LOGGER.debug("[MCA: Reputation] periodic reconcile failed for {}",
                        player.getGameProfile().getName(), t);
            }
        }
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private static Optional<IncidentRecord> findRecentForEntity(MinecraftServer server, UUID playerId,
                                                                CommunityKey community,
                                                                net.minecraft.resources.ResourceLocation type,
                                                                Entity entity, UUID canonicalId,
                                                                long gameTime, long withinTicks) {
        Optional<IncidentRecord> found = ReputationService.findRecent(server, playerId, community,
                type, canonicalId, gameTime, withinTicks);
        if (found.isEmpty() && entity != null && !entity.getUUID().equals(canonicalId)) {
            return ReputationService.findRecent(server, playerId, community,
                    type, entity.getUUID(), gameTime, withinTicks);
        }
        return found;
    }

    /** Refreshes the cached village name and centre so history stays readable if the village goes. */
    static void cacheMetadata(ServerLevel level, UUID playerId, CommunityKey community, long gameTime) {
        CommunityMetadata fresh = CommunityResolver.readMetadata(level.getServer(), community, gameTime);
        if (fresh != CommunityMetadata.EMPTY) {
            ReputationService.cacheCommunityMetadata(level.getServer(), playerId, community, fresh);
        }
    }

    private static float parseFloat(String raw) {
        try {
            return Float.parseFloat(raw);
        } catch (NumberFormatException e) {
            return 0.0f;
        }
    }

    private static int parseInt(String raw) {
        try {
            return Integer.parseInt(raw);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** Resets the periodic counter — on server stop, and between harness runs. */
    public static void resetTickCounter() {
        tickCounter = 0;
    }
}
