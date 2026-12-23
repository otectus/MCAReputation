package dev.otectus.mcareputation.command;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.serialization.JsonOps;
import dev.otectus.mcareputation.McaReputation;
import dev.otectus.mcareputation.McaReputationConfig;
import dev.otectus.mcareputation.api.CoreIncidentExemptions;
import dev.otectus.mcareputation.api.CoreIncidentKind;
import dev.otectus.mcareputation.api.ImportResult;
import dev.otectus.mcareputation.api.McaReputationApi;
import dev.otectus.mcareputation.api.profile.FacetValue;
import dev.otectus.mcareputation.api.profile.ProfileCapabilities;
import dev.otectus.mcareputation.api.profile.ProfileQueryResult;
import dev.otectus.mcareputation.api.profile.ProfileSnapshot;
import dev.otectus.mcareputation.api.ReputationIncidentView;
import dev.otectus.mcareputation.api.ReputationRequest;
import dev.otectus.mcareputation.api.ReputationResult;
import dev.otectus.mcareputation.api.ReputationSnapshot;
import dev.otectus.mcareputation.api.ResolutionResult;
import dev.otectus.mcareputation.community.CommunityKey;
import dev.otectus.mcareputation.credit.CreditDecision;
import dev.otectus.mcareputation.credit.CreditPolicy;
import dev.otectus.mcareputation.event.CoreIncidentAuthorities;
import dev.otectus.mcareputation.community.CommunityResolver;
import dev.otectus.mcareputation.data.ReputationContentValidator;
import dev.otectus.mcareputation.data.ReputationReloadListener;
import dev.otectus.mcareputation.event.LegacyImportProviders;
import dev.otectus.mcareputation.incident.BuiltinIncidents;
import dev.otectus.mcareputation.incident.IncidentRecord;
import dev.otectus.mcareputation.incident.IncidentRegistry;
import dev.otectus.mcareputation.compat.McaReflect;
import dev.otectus.mcareputation.compat.townstead.TownsteadBinding;
import dev.otectus.mcareputation.compat.townstead.TownsteadBridge;
import dev.otectus.mcareputation.compat.townstead.TownsteadCapabilities;
import dev.otectus.mcareputation.compat.townstead.TownsteadCapability;
import dev.otectus.mcareputation.compat.townstead.TownsteadIntake;
import dev.otectus.mcareputation.compat.townstead.TownsteadObservations;
import dev.otectus.mcareputation.compat.townstead.TownsteadVillage;
import dev.otectus.mcareputation.incident.IncidentStatus;
import dev.otectus.mcareputation.profile.IncidentProfileEvidence;
import dev.otectus.mcareputation.profile.ProfileRegistryBundle;
import dev.otectus.mcareputation.profile.VillagerProfileResolver;
import dev.otectus.mcareputation.reputation.ReputationPolicy;
import dev.otectus.mcareputation.network.ReputationNetwork;
import dev.otectus.mcareputation.network.SnapshotSelection;
import dev.otectus.mcareputation.reputation.ReputationBounds;
import dev.otectus.mcareputation.reputation.ReputationService;
import dev.otectus.mcareputation.reputation.ReputationTier;
import dev.otectus.mcareputation.reputation.ReputationTierSet;
import dev.otectus.mcareputation.reputation.ReputationTiers;
import dev.otectus.mcareputation.reputation.TitleService;
import dev.otectus.mcareputation.reputation.Titles;
import dev.otectus.mcareputation.state.AdmissionPreflight;
import dev.otectus.mcareputation.state.CommunityReputationRecord;
import dev.otectus.mcareputation.state.CreditWindowTrackers;
import dev.otectus.mcareputation.state.PlayerReputationRecord;
import dev.otectus.mcareputation.state.OperationReceipt;
import dev.otectus.mcareputation.state.ReputationSavedData;
import dev.otectus.mcareputation.state.SaveQuarantine;
import dev.otectus.mcareputation.state.StandingOutbox;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.commands.arguments.UuidArgument;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.fml.ModList;

import javax.annotation.Nullable;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The {@code /mcareputation} command tree (spec §24).
 *
 * <h2>Permissions</h2>
 *
 * <p>Self-queries need no elevated permission — a player asking about their own standing is exactly
 * what the mod is for. Everything that reads <em>another</em> player's state or mutates anything
 * requires level 2, and every mutation writes an audit line naming the executor, the target, the
 * community, the old and new score, and the reason (§24).
 *
 * <h2>Community arguments</h2>
 *
 * <p>Spelled {@code <dimension>/<villageId>} — for example {@code minecraft:overworld/3} — or the
 * literal {@code here}, which resolves the nearest community to the executor server-side. Suggestions
 * are drawn from the communities the store already knows, so the usual case is a tab-complete rather
 * than typing a dimension by hand. A bare integer is deliberately <b>not</b> accepted: village ids are
 * per-dimension and an unqualified one is ambiguous (§12.1).
 */
public final class ReputationCommand {

    private static final SimpleCommandExceptionType NO_COMMUNITY = new SimpleCommandExceptionType(
            Component.translatable("mcareputation.command.error.no_community"));
    private static final SimpleCommandExceptionType BAD_COMMUNITY = new SimpleCommandExceptionType(
            Component.translatable("mcareputation.command.error.bad_community"));
    private static final SimpleCommandExceptionType NO_RECORD = new SimpleCommandExceptionType(
            Component.translatable("mcareputation.command.error.no_record"));
    private static final SimpleCommandExceptionType NO_INCIDENT = new SimpleCommandExceptionType(
            Component.translatable("mcareputation.command.error.no_incident"));

    private static final String HERE = "here";

    /** One export per second per world is plenty; the stamp is what keeps two exports apart. */
    private static final DateTimeFormatter EXPORT_STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private static final Gson EXPORT_GSON = new GsonBuilder().setPrettyPrinting().create();

    /** {@code top} is a scan of every record; the ceiling keeps one command off the chat log. */
    private static final int MAX_TOP_LIMIT = 50;

    /**
     * Players one {@code debug profilemigration run} may enrich. Bounded for the same reason the
     * automatic pass is (§19.3): a migration is a budgeted walk over saved records, never a sweep that
     * holds the server thread for as long as the save is big.
     */
    private static final int MAX_MIGRATION_BUDGET = 256;

    /** Suggests every community the store knows about, plus {@code here}. */
    private static final SuggestionProvider<CommandSourceStack> COMMUNITY_SUGGESTIONS =
            (context, builder) -> {
                List<String> options = new java.util.ArrayList<>();
                options.add(HERE);
                ReputationSavedData.get(context.getSource().getServer()).allKnownCommunities()
                        .forEach(key -> options.add(key.asString()));
                return SharedSuggestionProvider.suggest(options, builder);
            };

    private static final SuggestionProvider<CommandSourceStack> INCIDENT_TYPE_SUGGESTIONS =
            (context, builder) -> SharedSuggestionProvider.suggestResource(IncidentRegistry.ids(), builder);

    private static final SuggestionProvider<CommandSourceStack> TITLE_SUGGESTIONS =
            (context, builder) -> SharedSuggestionProvider.suggestResource(Titles.ids(), builder);

    private static final SuggestionProvider<CommandSourceStack> STATUS_SUGGESTIONS =
            (context, builder) -> SharedSuggestionProvider.suggest(
                    java.util.Arrays.stream(IncidentStatus.values()).map(IncidentStatus::jsonName).toList(),
                    builder);

    private static final SuggestionProvider<CommandSourceStack> LADDER_SUGGESTIONS =
            (context, builder) -> SharedSuggestionProvider.suggestResource(
                    ReputationTiers.allWithFallback().keySet(), builder);

    private ReputationCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("mcareputation")
                .executes(ReputationCommand::usage)
                .then(buildGet())
                .then(buildList())
                .then(buildHistory())
                .then(buildAdd())
                .then(buildSet())
                .then(buildIncident())
                .then(buildTitle())
                .then(buildTiers())
                .then(buildExport())
                .then(buildTop())
                .then(buildCommunity())
                .then(buildMerge())
                .then(buildValidate())
                .then(buildReload())
                .then(buildMigrate())
                .then(buildStanding())
                .then(buildDebug());
        // Register exactly once and redirect the alias to the *registered* node. Registering the same
        // builder twice merges a second copy of the tree into the dispatcher and returns an orphan
        // node — a redirect aimed at an orphan is dropped when the usable-command tree is sent, which
        // left /mcarep bare and completion-less on every client.
        var registered = dispatcher.register(root);
        dispatcher.register(Commands.literal("mcarep")
                .executes(ReputationCommand::usage)
                .redirect(registered));
    }

    private static int usage(CommandContext<CommandSourceStack> ctx) {
        ctx.getSource().sendSuccess(() -> Component.translatable("mcareputation.command.usage"), false);
        return 1;
    }

    // ------------------------------------------------------------------
    // Queries
    // ------------------------------------------------------------------

    private static LiteralArgumentBuilder<CommandSourceStack> buildGet() {
        // The community branch is registered first and the two disambiguate at parse time:
        // CommunityArgument rejects anything that is not "here" or dimension/villageId, so "Steve"
        // falls through to the player branch while "minecraft:overworld/3" (which a player-name
        // parser cannot consume) lands here. Registering the player branch first instead would
        // swallow the literal "here" for operators, since it parses as a plausible player name.
        return Commands.literal("get")
                .executes(ctx -> get(ctx, self(ctx), resolveCommunity(ctx, null)))
                .then(Commands.argument("community", CommunityArgument.community())
                        .suggests(COMMUNITY_SUGGESTIONS)
                        .executes(ctx -> get(ctx, self(ctx),
                                resolveCommunity(ctx, CommunityArgument.getCommunity(ctx, "community")))))
                .then(Commands.argument("player", EntityArgument.player())
                        .requires(source -> source.hasPermission(2))
                        .executes(ctx -> get(ctx, EntityArgument.getPlayer(ctx, "player"),
                                resolveCommunity(ctx, null)))
                        .then(Commands.argument("community", CommunityArgument.community())
                                .suggests(COMMUNITY_SUGGESTIONS)
                                .executes(ctx -> get(ctx, EntityArgument.getPlayer(ctx, "player"),
                                        resolveCommunity(ctx,
                                                CommunityArgument.getCommunity(ctx, "community"))))));
    }

    private static int get(CommandContext<CommandSourceStack> ctx, ServerPlayer target, CommunityKey community)
            throws CommandSyntaxException {
        MinecraftServer server = ctx.getSource().getServer();
        long gameTime = server.overworld().getGameTime();
        var snapshot = ReputationService.snapshot(server, target.getUUID(), community, gameTime);
        if (snapshot.isEmpty()) {
            ctx.getSource().sendSuccess(() -> Component.translatable("mcareputation.command.get.none",
                    target.getDisplayName(),
                    communityLabel(server, target.getUUID(), community, gameTime)), false);
            return 0;
        }
        var value = snapshot.get();
        ctx.getSource().sendSuccess(() -> Component.translatable("mcareputation.command.get",
                target.getDisplayName(),
                value.metadata().displayName(community),
                value.score(),
                value.tier().name(),
                value.totalIncidentCount()), false);
        return value.score();
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildList() {
        return Commands.literal("list")
                .executes(ctx -> list(ctx, self(ctx)))
                .then(Commands.argument("player", EntityArgument.player())
                        .requires(source -> source.hasPermission(2))
                        .executes(ctx -> list(ctx, EntityArgument.getPlayer(ctx, "player"))));
    }

    private static int list(CommandContext<CommandSourceStack> ctx, ServerPlayer target) {
        MinecraftServer server = ctx.getSource().getServer();
        long gameTime = server.overworld().getGameTime();
        var snapshots = ReputationService.knownCommunities(server, target.getUUID(), gameTime);
        if (snapshots.isEmpty()) {
            ctx.getSource().sendSuccess(() -> Component.translatable("mcareputation.command.list.empty",
                    target.getDisplayName()), false);
            return 0;
        }
        ctx.getSource().sendSuccess(() -> Component.translatable("mcareputation.command.list.header",
                target.getDisplayName(), snapshots.size()), false);
        snapshots.forEach(snapshot -> ctx.getSource().sendSuccess(() ->
                Component.literal(" • ")
                        .append(snapshot.metadata().displayName(snapshot.community()))
                        .append(Component.literal(" (" + snapshot.community().asString() + "): "))
                        .append(Component.literal(Integer.toString(snapshot.score())))
                        .append(Component.literal(" — "))
                        .append(snapshot.tier().name()), false));
        return snapshots.size();
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildHistory() {
        // §24: the player is optional. A player may read their own history in any community they
        // choose, with a limit — not only the defaults — so the community/limit chain hangs off the
        // self branch as well as the operator's player branch. Disambiguation is the same parse-time
        // rule as in buildGet.
        return Commands.literal("history")
                .executes(ctx -> history(ctx, self(ctx), resolveCommunity(ctx, null), 10))
                .then(Commands.argument("community", CommunityArgument.community())
                        .suggests(COMMUNITY_SUGGESTIONS)
                        .executes(ctx -> history(ctx, self(ctx),
                                resolveCommunity(ctx, CommunityArgument.getCommunity(ctx, "community")),
                                10))
                        .then(Commands.argument("limit", IntegerArgumentType.integer(1,
                                        ReputationBounds.MAX_INCIDENTS_PER_COMMUNITY))
                                .executes(ctx -> history(ctx, self(ctx),
                                        resolveCommunity(ctx,
                                                CommunityArgument.getCommunity(ctx, "community")),
                                        IntegerArgumentType.getInteger(ctx, "limit")))))
                .then(Commands.argument("player", EntityArgument.player())
                        .requires(source -> source.hasPermission(2))
                        .executes(ctx -> history(ctx, EntityArgument.getPlayer(ctx, "player"),
                                resolveCommunity(ctx, null), 10))
                        .then(Commands.argument("community", CommunityArgument.community())
                                .suggests(COMMUNITY_SUGGESTIONS)
                                .executes(ctx -> history(ctx, EntityArgument.getPlayer(ctx, "player"),
                                        resolveCommunity(ctx,
                                                CommunityArgument.getCommunity(ctx, "community")),
                                        10))
                                .then(Commands.argument("limit", IntegerArgumentType.integer(1,
                                                ReputationBounds.MAX_INCIDENTS_PER_COMMUNITY))
                                        .executes(ctx -> history(ctx, EntityArgument.getPlayer(ctx, "player"),
                                                resolveCommunity(ctx,
                                                        CommunityArgument.getCommunity(ctx, "community")),
                                                IntegerArgumentType.getInteger(ctx, "limit"))))));
    }

    private static int history(CommandContext<CommandSourceStack> ctx, ServerPlayer target,
                               CommunityKey community, int limit) {
        MinecraftServer server = ctx.getSource().getServer();
        long gameTime = server.overworld().getGameTime();
        List<ReputationIncidentView> incidents =
                ReputationService.recentIncidents(server, target.getUUID(), community, limit, gameTime);
        if (incidents.isEmpty()) {
            ctx.getSource().sendSuccess(() -> Component.translatable("mcareputation.command.history.empty",
                    target.getDisplayName(),
                    communityLabel(server, target.getUUID(), community, gameTime)), false);
            return 0;
        }
        ctx.getSource().sendSuccess(() -> Component.translatable("mcareputation.command.history.header",
                target.getDisplayName(),
                communityLabel(server, target.getUUID(), community, gameTime),
                incidents.size()), false);
        for (ReputationIncidentView view : incidents) {
            ctx.getSource().sendSuccess(() -> Component.literal(" • ")
                    .append(view.display())
                    .append(Component.literal(" [" + view.type() + " " + view.status().jsonName()
                            + " " + (view.currentContribution() >= 0 ? "+" : "")
                            + view.currentContribution()
                            + (view.pinned() ? " pinned" : "") + "] ")
                            .withStyle(ChatFormatting.DARK_GRAY))
                    .append(Component.literal(view.id().toString().substring(0, 8))
                            .withStyle(ChatFormatting.DARK_GRAY)), false);
        }
        return incidents.size();
    }

    // ------------------------------------------------------------------
    // Mutations
    // ------------------------------------------------------------------

    private static LiteralArgumentBuilder<CommandSourceStack> buildAdd() {
        return Commands.literal("add")
                .requires(source -> source.hasPermission(2))
                .then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("amount", IntegerArgumentType.integer(
                                        -ReputationBounds.ABSOLUTE_SCORE_LIMIT,
                                        ReputationBounds.ABSOLUTE_SCORE_LIMIT))
                                .executes(ctx -> adjust(ctx, false, resolveCommunity(ctx, null), ""))
                                .then(Commands.argument("community", CommunityArgument.community())
                                        .suggests(COMMUNITY_SUGGESTIONS)
                                        .executes(ctx -> adjust(ctx, false, resolveCommunity(ctx,
                                                CommunityArgument.getCommunity(ctx, "community")), ""))
                                        .then(Commands.argument("reason", StringArgumentType.greedyString())
                                                .executes(ctx -> adjust(ctx, false, resolveCommunity(ctx,
                                                                CommunityArgument.getCommunity(ctx, "community")),
                                                        StringArgumentType.getString(ctx, "reason")))))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildSet() {
        return Commands.literal("set")
                .requires(source -> source.hasPermission(2))
                .then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("amount", IntegerArgumentType.integer(
                                        -ReputationBounds.ABSOLUTE_SCORE_LIMIT,
                                        ReputationBounds.ABSOLUTE_SCORE_LIMIT))
                                .executes(ctx -> adjust(ctx, true, resolveCommunity(ctx, null), ""))
                                .then(Commands.argument("community", CommunityArgument.community())
                                        .suggests(COMMUNITY_SUGGESTIONS)
                                        .executes(ctx -> adjust(ctx, true, resolveCommunity(ctx,
                                                CommunityArgument.getCommunity(ctx, "community")), ""))
                                        .then(Commands.argument("reason", StringArgumentType.greedyString())
                                                .executes(ctx -> adjust(ctx, true, resolveCommunity(ctx,
                                                                CommunityArgument.getCommunity(ctx, "community")),
                                                        StringArgumentType.getString(ctx, "reason")))))));
    }

    private static int adjust(CommandContext<CommandSourceStack> ctx, boolean absolute,
                              CommunityKey community, String reason) throws CommandSyntaxException {
        ServerPlayer target = EntityArgument.getPlayer(ctx, "player");
        int amount = IntegerArgumentType.getInteger(ctx, "amount");
        MinecraftServer server = ctx.getSource().getServer();
        long gameTime = server.overworld().getGameTime();

        ReputationResult result = absolute
                ? ReputationService.setScore(server, target.getUUID(), community, amount,
                        BuiltinIncidents.SOURCE_COMMAND, gameTime)
                : ReputationService.addScore(server, target.getUUID(), community, amount,
                        BuiltinIncidents.SOURCE_COMMAND, gameTime);

        if (!result.applied()) {
            if (!ReputationSavedData.get(server).writable()) {
                ctx.getSource().sendFailure(Component.translatable("mcareputation.command.standing.read_only"));
            } else {
                ctx.getSource().sendFailure(Component.translatable("mcareputation.command.incident.refused",
                        Component.literal(result.reason().name().toLowerCase(java.util.Locale.ROOT))));
            }
            return 0;
        }

        // §24: every mutating command produces an audit line with executor, target, community,
        // old/new score, and reason. This is the record an administrator needs when a player asks
        // why their standing changed without them doing anything.
        McaReputation.LOGGER.info("[MCA: Reputation] AUDIT {} ran /mcareputation {} on {} in {}: {} -> {}{}",
                ctx.getSource().getTextName(), absolute ? "set" : "add",
                target.getGameProfile().getName(), community.asString(),
                result.oldScore(), result.newScore(),
                reason.isBlank() ? "" : " (reason: " + reason + ")");

        ctx.getSource().sendSuccess(() -> Component.translatable("mcareputation.command.adjust",
                target.getDisplayName(),
                communityLabel(server, target.getUUID(), community, gameTime),
                result.oldScore(), result.newScore()), true);
        return result.newScore();
    }

    // ------------------------------------------------------------------
    // Incidents
    // ------------------------------------------------------------------

    private static LiteralArgumentBuilder<CommandSourceStack> buildIncident() {
        return Commands.literal("incident")
                .then(Commands.literal("add")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.argument("type", ResourceLocationArgument.id())
                                        .suggests(INCIDENT_TYPE_SUGGESTIONS)
                                        .executes(ctx -> incidentAdd(ctx, resolveCommunity(ctx, null)))
                                        .then(Commands.argument("community", CommunityArgument.community())
                                                .suggests(COMMUNITY_SUGGESTIONS)
                                                .executes(ctx -> incidentAdd(ctx, resolveCommunity(ctx,
                                                        CommunityArgument.getCommunity(ctx, "community"))))))))
                .then(Commands.literal("list")
                        .executes(ctx -> history(ctx, self(ctx), resolveCommunity(ctx, null), 20))
                        .then(Commands.argument("community", CommunityArgument.community())
                                .suggests(COMMUNITY_SUGGESTIONS)
                                .executes(ctx -> history(ctx, self(ctx),
                                        resolveCommunity(ctx,
                                                CommunityArgument.getCommunity(ctx, "community")),
                                        20)))
                        .then(Commands.argument("player", EntityArgument.player())
                                .requires(source -> source.hasPermission(2))
                                .executes(ctx -> history(ctx, EntityArgument.getPlayer(ctx, "player"),
                                        resolveCommunity(ctx, null), 20))
                                .then(Commands.argument("community", CommunityArgument.community())
                                        .suggests(COMMUNITY_SUGGESTIONS)
                                        .executes(ctx -> history(ctx,
                                                EntityArgument.getPlayer(ctx, "player"),
                                                resolveCommunity(ctx,
                                                        CommunityArgument.getCommunity(ctx, "community")),
                                                20)))))
                .then(Commands.literal("resolve")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.argument("incident", UuidArgument.uuid())
                                        .then(Commands.argument("status", StringArgumentType.word())
                                                .suggests(STATUS_SUGGESTIONS)
                                                .executes(ReputationCommand::incidentResolve)))))
                .then(Commands.literal("pin")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.argument("incident", UuidArgument.uuid())
                                        .then(Commands.argument("pinned", BoolArgumentType.bool())
                                                .executes(ReputationCommand::incidentPin)))));
    }

    private static int incidentAdd(CommandContext<CommandSourceStack> ctx, CommunityKey community)
            throws CommandSyntaxException {
        ServerPlayer target = EntityArgument.getPlayer(ctx, "player");
        ResourceLocation type = ResourceLocationArgument.getId(ctx, "type");
        MinecraftServer server = ctx.getSource().getServer();
        long gameTime = server.overworld().getGameTime();

        ReputationResult result = ReputationService.record(ReputationRequest
                .builder(server, target.getUUID(), community, type, BuiltinIncidents.SOURCE_COMMAND)
                // A distinct key per invocation: an administrator adding the same incident twice on
                // purpose should get two records, unlike an integration replaying an outcome.
                .dedupeKey("command:" + UUID.randomUUID())
                .gameTime(gameTime)
                .build());

        McaReputation.LOGGER.info("[MCA: Reputation] AUDIT {} added incident {} to {} in {}: {} -> {}",
                ctx.getSource().getTextName(), type, target.getGameProfile().getName(),
                community.asString(), result.oldScore(), result.newScore());

        if (!result.applied()) {
            ctx.getSource().sendFailure(Component.translatable("mcareputation.command.incident.refused",
                    Component.literal(result.reason().name().toLowerCase(java.util.Locale.ROOT))));
            return 0;
        }
        ctx.getSource().sendSuccess(() -> Component.translatable("mcareputation.command.incident.added",
                Component.literal(type.toString()), target.getDisplayName(),
                result.oldScore(), result.newScore()), true);
        return 1;
    }

    private static int incidentResolve(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer target = EntityArgument.getPlayer(ctx, "player");
        UUID incidentId = UuidArgument.getUuid(ctx, "incident");
        String rawStatus = StringArgumentType.getString(ctx, "status");
        IncidentStatus status = IncidentStatus.byName(rawStatus).orElse(null);
        if (status == null) {
            ctx.getSource().sendFailure(Component.translatable("mcareputation.command.error.bad_status",
                    Component.literal(rawStatus)));
            return 0;
        }
        MinecraftServer server = ctx.getSource().getServer();
        long gameTime = server.overworld().getGameTime();

        // The incident id alone does not say which community it belongs to; find it.
        Optional<CommunityKey> owner = findIncidentCommunity(server, target.getUUID(), incidentId);
        if (owner.isEmpty()) {
            throw NO_INCIDENT.create();
        }
        ResolutionResult result = ReputationService.resolve(server, target.getUUID(), owner.get(),
                incidentId, status, BuiltinIncidents.SOURCE_COMMAND, gameTime);

        McaReputation.LOGGER.info("[MCA: Reputation] AUDIT {} resolved incident {} of {} to {}: {} -> {}",
                ctx.getSource().getTextName(), incidentId, target.getGameProfile().getName(),
                status.jsonName(), result.oldScore(), result.newScore());

        if (!result.applied()) {
            ctx.getSource().sendFailure(Component.translatable("mcareputation.command.incident.refused",
                    Component.literal(result.reason().name().toLowerCase(java.util.Locale.ROOT))));
            return 0;
        }
        ctx.getSource().sendSuccess(() -> Component.translatable("mcareputation.command.incident.resolved",
                Component.literal(status.jsonName()), target.getDisplayName(),
                result.oldScore(), result.newScore()), true);
        return 1;
    }

    private static int incidentPin(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer target = EntityArgument.getPlayer(ctx, "player");
        UUID incidentId = UuidArgument.getUuid(ctx, "incident");
        boolean pinned = BoolArgumentType.getBool(ctx, "pinned");
        MinecraftServer server = ctx.getSource().getServer();
        ReputationSavedData data = ReputationSavedData.get(server);
        if (!data.writable()) {
            ctx.getSource().sendFailure(Component.translatable("mcareputation.command.standing.read_only"));
            return 0;
        }

        Optional<CommunityKey> owner = findIncidentCommunity(server, target.getUUID(), incidentId);
        if (owner.isEmpty()) {
            throw NO_INCIDENT.create();
        }
        Optional<IncidentRecord> incident =
                ReputationService.incident(server, target.getUUID(), owner.get(), incidentId);
        if (incident.isEmpty()) {
            throw NO_INCIDENT.create();
        }
        incident.get().setPinned(pinned);
        data.setDirty();

        McaReputation.LOGGER.info("[MCA: Reputation] AUDIT {} set pinned={} on incident {} of {}",
                ctx.getSource().getTextName(), pinned, incidentId, target.getGameProfile().getName());
        ctx.getSource().sendSuccess(() -> Component.translatable("mcareputation.command.incident.pinned",
                Component.literal(incidentId.toString().substring(0, 8)), pinned), true);
        return 1;
    }

    private static Optional<CommunityKey> findIncidentCommunity(MinecraftServer server, UUID playerId,
                                                                UUID incidentId) {
        return ReputationSavedData.get(server).player(playerId)
                .flatMap(record -> record.communities().stream()
                        .filter(community -> community.incident(incidentId).isPresent())
                        .map(CommunityReputationRecord::key)
                        .findFirst());
    }

    // ------------------------------------------------------------------
    // Titles
    // ------------------------------------------------------------------

    private static LiteralArgumentBuilder<CommandSourceStack> buildTitle() {
        // The "global" literal has its own handler on purpose. Routing it through the scope-derived
        // grant would consult Titles.scopeOf, which defaults an undefined title to VILLAGE — and with
        // no community the grant silently did nothing while reporting "unchanged". Saying "global"
        // must mean global, defined title or not. The bare form resolves "here", like every other
        // community-optional subcommand.
        return Commands.literal("title")
                .then(Commands.literal("grant")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.argument("title", ResourceLocationArgument.id())
                                        .suggests(TITLE_SUGGESTIONS)
                                        .executes(ctx -> title(ctx, true, resolveCommunity(ctx, null)))
                                        .then(Commands.literal("global")
                                                .executes(ctx -> titleGlobal(ctx, true)))
                                        .then(Commands.argument("community", CommunityArgument.community())
                                                .suggests(COMMUNITY_SUGGESTIONS)
                                                .executes(ctx -> title(ctx, true, resolveCommunity(ctx,
                                                        CommunityArgument.getCommunity(ctx, "community"))))))))
                .then(Commands.literal("revoke")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.argument("title", ResourceLocationArgument.id())
                                        .suggests(TITLE_SUGGESTIONS)
                                        .executes(ctx -> title(ctx, false, resolveCommunity(ctx, null)))
                                        .then(Commands.literal("global")
                                                .executes(ctx -> titleGlobal(ctx, false)))
                                        .then(Commands.argument("community", CommunityArgument.community())
                                                .suggests(COMMUNITY_SUGGESTIONS)
                                                .executes(ctx -> title(ctx, false, resolveCommunity(ctx,
                                                        CommunityArgument.getCommunity(ctx, "community"))))))))
                .then(Commands.literal("list")
                        .executes(ctx -> titleList(ctx, self(ctx)))
                        .then(Commands.argument("player", EntityArgument.player())
                                .requires(source -> source.hasPermission(2))
                                .executes(ctx -> titleList(ctx, EntityArgument.getPlayer(ctx, "player")))));
    }

    private static int titleGlobal(CommandContext<CommandSourceStack> ctx, boolean grant)
            throws CommandSyntaxException {
        ServerPlayer target = EntityArgument.getPlayer(ctx, "player");
        ResourceLocation titleId = ResourceLocationArgument.getId(ctx, "title");
        MinecraftServer server = ctx.getSource().getServer();
        if (!ReputationSavedData.get(server).writable()) {
            ctx.getSource().sendFailure(Component.translatable("mcareputation.command.standing.read_only"));
            return 0;
        }

        boolean changed = grant
                ? TitleService.grantGlobal(server, target.getUUID(), target, titleId)
                : TitleService.revoke(server, target.getUUID(), null, titleId);

        McaReputation.LOGGER.info("[MCA: Reputation] AUDIT {} {} global title {} {} {}: {}",
                ctx.getSource().getTextName(), grant ? "granted" : "revoked", titleId,
                grant ? "to" : "from", target.getGameProfile().getName(),
                changed ? "applied" : "no change");

        ctx.getSource().sendSuccess(() -> Component.translatable(changed
                        ? (grant ? "mcareputation.command.title.granted" : "mcareputation.command.title.revoked")
                        : "mcareputation.command.title.unchanged",
                Component.literal(titleId.toString()), target.getDisplayName()), true);
        return changed ? 1 : 0;
    }

    private static int title(CommandContext<CommandSourceStack> ctx, boolean grant,
                             CommunityKey community) throws CommandSyntaxException {
        ServerPlayer target = EntityArgument.getPlayer(ctx, "player");
        ResourceLocation titleId = ResourceLocationArgument.getId(ctx, "title");
        MinecraftServer server = ctx.getSource().getServer();
        if (!ReputationSavedData.get(server).writable()) {
            ctx.getSource().sendFailure(Component.translatable("mcareputation.command.standing.read_only"));
            return 0;
        }

        boolean changed = grant
                ? TitleService.grant(server, target.getUUID(), target, community, titleId)
                : TitleService.revoke(server, target.getUUID(), community, titleId);

        McaReputation.LOGGER.info("[MCA: Reputation] AUDIT {} {} title {} {} {}: {}",
                ctx.getSource().getTextName(), grant ? "granted" : "revoked", titleId,
                grant ? "to" : "from", target.getGameProfile().getName(),
                changed ? "applied" : "no change");

        ctx.getSource().sendSuccess(() -> Component.translatable(changed
                        ? (grant ? "mcareputation.command.title.granted" : "mcareputation.command.title.revoked")
                        : "mcareputation.command.title.unchanged",
                Component.literal(titleId.toString()), target.getDisplayName()), true);
        return changed ? 1 : 0;
    }

    private static int titleList(CommandContext<CommandSourceStack> ctx, ServerPlayer target) {
        MinecraftServer server = ctx.getSource().getServer();
        Optional<PlayerReputationRecord> record = ReputationSavedData.get(server).player(target.getUUID());
        if (record.isEmpty()) {
            ctx.getSource().sendSuccess(() -> Component.translatable("mcareputation.command.title.none",
                    target.getDisplayName()), false);
            return 0;
        }
        int count = record.get().globalTitles().size();
        ctx.getSource().sendSuccess(() -> Component.translatable("mcareputation.command.title.header",
                target.getDisplayName()), false);
        record.get().globalTitles().forEach(titleId -> ctx.getSource().sendSuccess(() ->
                Component.literal(" • ").append(Titles.getOrUnknown(titleId).name())
                        .append(Component.literal(" (global)").withStyle(ChatFormatting.DARK_GRAY)), false));
        long gameTime = server.overworld().getGameTime();
        for (CommunityReputationRecord community : record.get().communities()) {
            for (ResourceLocation titleId : community.titles()) {
                ctx.getSource().sendSuccess(() -> Component.literal(" • ")
                        .append(Titles.getOrUnknown(titleId).name())
                        .append(Component.literal(" (")
                                .append(communityLabel(server, target.getUUID(), community.key(), gameTime))
                                .append(Component.literal(")"))
                                .withStyle(ChatFormatting.DARK_GRAY)), false);
            }
            count += community.titles().size();
        }
        return count;
    }

    // ------------------------------------------------------------------
    // Data and diagnostics
    // ------------------------------------------------------------------

    private static LiteralArgumentBuilder<CommandSourceStack> buildTiers() {
        return Commands.literal("tiers")
                .executes(ctx -> tiers(ctx, ReputationTiers.DEFAULT_ID))
                .then(Commands.argument("ladder", ResourceLocationArgument.id())
                        .suggests(LADDER_SUGGESTIONS)
                        .executes(ctx -> tiers(ctx, ResourceLocationArgument.getId(ctx, "ladder"))));
    }

    private static int tiers(CommandContext<CommandSourceStack> ctx, ResourceLocation ladderId) {
        ReputationTierSet ladder = ReputationTiers.getOrDefault(ladderId);
        ctx.getSource().sendSuccess(() -> Component.translatable("mcareputation.command.tiers.header",
                Component.literal(ladderId.toString()), ladder.size()), false);
        for (ReputationTier tier : ladder.tiers()) {
            ctx.getSource().sendSuccess(() -> Component.literal(" • ")
                    .append(tier.name())
                    .append(Component.literal(" ≥ " + tier.threshold()
                            + "  (trust " + (tier.trustBias() >= 0 ? "+" : "") + tier.trustBias()
                            + ", respect " + (tier.respectBias() >= 0 ? "+" : "") + tier.respectBias() + ")")
                            .withStyle(ChatFormatting.DARK_GRAY)), false);
        }
        return ladder.size();
    }

    // ------------------------------------------------------------------
    // Administration
    // ------------------------------------------------------------------

    /**
     * Writes the whole store, or one player's part of it, to a JSON file beside the world.
     *
     * <p>Permission 3: the file holds every player's ledger, which is more than the level-2 read
     * commands hand out one answer at a time. The write is synchronous on the server thread - the
     * store is bounded by the per-player and per-community incident caps, so this is a short pause
     * rather than a stall, and doing it off-thread would mean serialising a store another tick can
     * mutate underneath it.
     */
    private static LiteralArgumentBuilder<CommandSourceStack> buildExport() {
        return Commands.literal("export")
                .requires(source -> source.hasPermission(3))
                .executes(ctx -> export(ctx, null))
                .then(Commands.argument("player", EntityArgument.player())
                        .executes(ctx -> export(ctx, EntityArgument.getPlayer(ctx, "player"))));
    }

    private static int export(CommandContext<CommandSourceStack> ctx, @Nullable ServerPlayer target) {
        MinecraftServer server = ctx.getSource().getServer();
        ReputationSavedData data = ReputationSavedData.get(server);

        CompoundTag tag;
        if (target == null) {
            tag = data.save(new CompoundTag());
        } else {
            // The same shape as a whole-store export with one player in it, so a reader never needs a
            // second parser for the single-player case.
            tag = new CompoundTag();
            tag.putInt("version", ReputationSavedData.FORMAT_VERSION);
            CompoundTag players = new CompoundTag();
            data.player(target.getUUID())
                    .ifPresent(record -> players.put(target.getUUID().toString(), record.save()));
            tag.put("players", players);
        }

        Path directory = server.getWorldPath(LevelResource.ROOT).resolve(McaReputation.MOD_ID);
        Path file = directory.resolve("export-" + EXPORT_STAMP.format(LocalDateTime.now())
                + (target == null ? "" : "-" + target.getGameProfile().getName()) + ".json");
        try {
            Files.createDirectories(directory);
            Files.writeString(file, EXPORT_GSON.toJson(exportEnvelope(tag, modVersion(),
                            DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(ZonedDateTime.now()))),
                    StandardCharsets.UTF_8);
        } catch (IOException | RuntimeException e) {
            McaReputation.LOGGER.warn("[MCA: Reputation] export to {} failed", file, e);
            ctx.getSource().sendFailure(Component.translatable("mcareputation.command.export.failed",
                    Component.literal(String.valueOf(e.getMessage()))));
            return 0;
        }
        ctx.getSource().sendSuccess(() -> Component.translatable("mcareputation.command.export.written",
                Component.literal(file.toString())), true);
        return 1;
    }

    /**
     * The pure half of an export: an NBT store wrapped in the envelope that says what wrote it. Takes
     * the version and the timestamp rather than reading them, so it is exercisable without a server -
     * and so the version can only ever come from the mod container at the call site.
     */
    static JsonObject exportEnvelope(CompoundTag tag, String modVersion, String exportedAt) {
        JsonObject envelope = new JsonObject();
        envelope.addProperty("format", ReputationSavedData.FORMAT_VERSION);
        envelope.addProperty("mod_version", modVersion);
        envelope.addProperty("exported_at", exportedAt);
        envelope.add("data", NbtOps.INSTANCE.convertTo(JsonOps.INSTANCE, tag));
        return envelope;
    }

    /** Read from the loaded mod container: this jar's version lives in exactly one place. */
    private static String modVersion() {
        return ModList.get().getModContainerById(McaReputation.MOD_ID)
                .map(container -> container.getModInfo().getVersion().toString())
                .orElse("unknown");
    }

    /** Who stands highest in one village. Level 2, like every other read of another player. */
    private static LiteralArgumentBuilder<CommandSourceStack> buildTop() {
        return Commands.literal("top")
                .requires(source -> source.hasPermission(2))
                .then(Commands.argument("community", CommunityArgument.community())
                        .suggests(COMMUNITY_SUGGESTIONS)
                        .executes(ctx -> top(ctx,
                                resolveCommunity(ctx, CommunityArgument.getCommunity(ctx, "community")),
                                10))
                        .then(Commands.argument("limit", IntegerArgumentType.integer(1, MAX_TOP_LIMIT))
                                .executes(ctx -> top(ctx,
                                        resolveCommunity(ctx,
                                                CommunityArgument.getCommunity(ctx, "community")),
                                        IntegerArgumentType.getInteger(ctx, "limit")))));
    }

    private static int top(CommandContext<CommandSourceStack> ctx, CommunityKey community, int limit) {
        MinecraftServer server = ctx.getSource().getServer();
        long gameTime = server.overworld().getGameTime();
        ReputationSavedData data = ReputationSavedData.get(server);
        ReputationTierSet ladder = ReputationTiers.getDefault();

        List<Standing> ranked = new java.util.ArrayList<>();
        for (PlayerReputationRecord record : data.players()) {
            // Reconcile first, or a board could rank a player above another purely because their decay
            // had not been brought up to date yet. Through the service, so any score this moves is
            // published to mirrors and the standing outbox like every other decay step, rather than
            // silently absorbed by a leaderboard.
            ReputationService.reconcile(server, record.playerId(), gameTime);
            record.community(community).ifPresent(entry -> ranked.add(new Standing(
                    record.lastKnownName().isBlank() ? record.playerId().toString()
                            : record.lastKnownName(),
                    entry.score())));
        }
        if (ranked.isEmpty()) {
            ctx.getSource().sendSuccess(() -> Component.translatable("mcareputation.command.top.empty",
                    communityLabel(server, null, community, gameTime)), false);
            return 0;
        }
        ranked.sort(Comparator.comparingInt(Standing::score).reversed()
                .thenComparing(Standing::name));

        List<Standing> shown = ranked.subList(0, Math.min(limit, ranked.size()));
        ctx.getSource().sendSuccess(() -> Component.translatable("mcareputation.command.top.header",
                communityLabel(server, null, community, gameTime), shown.size(), ranked.size()), false);
        for (int i = 0; i < shown.size(); i++) {
            Standing standing = shown.get(i);
            int rank = i + 1;
            ctx.getSource().sendSuccess(() -> Component.translatable("mcareputation.command.top.line",
                    rank, Component.literal(standing.name()), standing.score(),
                    ladder.tierFor(standing.score()).name()), false);
        }
        return shown.size();
    }

    /** One row of the leaderboard, held only long enough to sort it. */
    private record Standing(String name, int score) {
    }

    /**
     * Per-community administration. Decay immunity is a property of the village, not of one player,
     * so switching it off freezes every ledger there at once - hence permission 3 to change it and
     * the ordinary level 2 to read it.
     */
    private static LiteralArgumentBuilder<CommandSourceStack> buildCommunity() {
        return Commands.literal("community")
                .requires(source -> source.hasPermission(2))
                .then(Commands.argument("community", CommunityArgument.community())
                        .suggests(COMMUNITY_SUGGESTIONS)
                        .then(Commands.literal("decay")
                                .then(Commands.literal("on")
                                        .requires(source -> source.hasPermission(3))
                                        .executes(ctx -> decay(ctx, Boolean.TRUE)))
                                .then(Commands.literal("off")
                                        .requires(source -> source.hasPermission(3))
                                        .executes(ctx -> decay(ctx, Boolean.FALSE)))
                                .then(Commands.literal("status")
                                        .executes(ctx -> decay(ctx, null)))));
    }

    /** {@code decayOn} null asks, true and false set. "Decay on" is the absence of immunity. */
    private static int decay(CommandContext<CommandSourceStack> ctx, @Nullable Boolean decayOn)
            throws CommandSyntaxException {
        MinecraftServer server = ctx.getSource().getServer();
        CommunityKey community = resolveCommunity(ctx, CommunityArgument.getCommunity(ctx, "community"));
        ReputationSavedData data = ReputationSavedData.get(server);
        long gameTime = server.overworld().getGameTime();
        if (decayOn == null) {
            boolean immune = data.isDecayImmune(community);
            ctx.getSource().sendSuccess(() -> Component.translatable(
                    "mcareputation.command.community.decay.status",
                    communityLabel(server, null, community, gameTime),
                    Component.literal(immune ? "off" : "on")), false);
            return immune ? 0 : 1;
        }
        if (!data.writable()) {
            ctx.getSource().sendFailure(Component.translatable("mcareputation.command.standing.read_only"));
            return 0;
        }
        data.setDecayImmune(community, !decayOn);
        McaReputation.LOGGER.info("[MCA: Reputation] AUDIT {} set decay={} in {}",
                ctx.getSource().getTextName(), decayOn ? "on" : "off", community.asString());
        ctx.getSource().sendSuccess(() -> Component.translatable(decayOn
                        ? "mcareputation.command.community.decay.on"
                        : "mcareputation.command.community.decay.off",
                communityLabel(server, null, community, gameTime)), true);
        return decayOn ? 1 : 0;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildMerge() {
        return Commands.literal("merge")
                .requires(source -> source.hasPermission(3))
                .then(Commands.argument("from", CommunityArgument.community())
                        .suggests(COMMUNITY_SUGGESTIONS)
                        .then(Commands.argument("into", CommunityArgument.community())
                                .suggests(COMMUNITY_SUGGESTIONS)
                                .executes(ctx -> mergeCommunities(ctx,
                                        CommunityArgument.getCommunity(ctx, "from"),
                                        CommunityArgument.getCommunity(ctx, "into")))));
    }

    private static int mergeCommunities(CommandContext<CommandSourceStack> ctx,
                                        String rawFrom, String rawInto) throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        MinecraftServer server = source.getServer();
        CommunityKey from = resolveCommunity(ctx, rawFrom);
        CommunityKey into = resolveCommunity(ctx, rawInto);
        if (from.equals(into)) {
            source.sendFailure(Component.literal("Source and target community are identical: " + from.asString()));
            return 0;
        }
        ReputationSavedData data = ReputationSavedData.get(server);
        if (!data.writable()) {
            source.sendFailure(Component.literal("Cannot merge communities: saved data is read-only."));
            return 0;
        }
        long gameTime = server.overworld().getGameTime();
        ReputationService.MergeSummary summary = ReputationService.mergeCommunities(server, from, into, gameTime);
        source.sendSuccess(() -> Component.literal("Merged " + from.asString() + " -> " + into.asString()
                + ": " + summary.playersMerged() + " player(s), "
                + summary.incidentsTransferred() + " incident(s), "
                + summary.titlesTransferred() + " title(s), "
                + summary.receiptsRemapped() + " receipt(s)."), true);
        return summary.playersMerged();
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildValidate() {
        return Commands.literal("validate")
                .requires(source -> source.hasPermission(2))
                .executes(ctx -> {
                    ProfileRegistryBundle profiles = ProfileRegistryBundle.current();
                    LinkedHashSet<ReputationContentValidator.Problem> combined = new LinkedHashSet<>(
                            ReputationContentValidator.validate(IncidentRegistry.all(),
                                    ReputationTiers.allWithFallback(), Titles.all()));
                    combined.addAll(ReputationContentValidator.validateProfileContent(
                                    IncidentRegistry.all(),
                                    new ReputationContentValidator.ProfileContent(profiles.facets(),
                                            profiles.recognitionLadders(), profiles.profiles(),
                                            profiles.creditPolicies()))
                            .problems());
                    combined.addAll(ReputationReloadListener.lastSanitisedProfileProblems());
                    List<ReputationContentValidator.Problem> problems = new ArrayList<>(combined);
                    if (problems.isEmpty()) {
                        ctx.getSource().sendSuccess(() -> Component.translatable(
                                "mcareputation.command.validate.ok", IncidentRegistry.size(),
                                ReputationTiers.ids().size(), Titles.ids().size()), false);
                        return 1;
                    }
                    // Errors fail the command; advice alone does not — the same partition strict
                    // reloads use, so the two can never disagree about whether a pack is "fine".
                    long errors = problems.stream()
                            .filter(ReputationContentValidator.Problem::isError).count();
                    if (errors > 0) {
                        ctx.getSource().sendFailure(Component.translatable(
                                "mcareputation.command.validate.problems", problems.size()));
                    } else {
                        ctx.getSource().sendSuccess(() -> Component.translatable(
                                "mcareputation.command.validate.warnings", problems.size()), false);
                    }
                    problems.forEach(problem -> ctx.getSource().sendSystemMessage(
                            Component.literal(" • " + problem)
                                    .withStyle(problem.isError() ? ChatFormatting.RED
                                            : ChatFormatting.YELLOW)));
                    return errors > 0 ? 0 : 1;
                });
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildReload() {
        return Commands.literal("reload")
                .requires(source -> source.hasPermission(2))
                .executes(ctx -> {
                    // Datapack registries are owned by the vanilla reload cycle, so this defers to it
                    // rather than running a second, divergent load path (§24).
                    ctx.getSource().sendSuccess(() -> Component.translatable(
                            "mcareputation.command.reload.delegating"), true);
                    ctx.getSource().getServer().getCommands()
                            .performPrefixedCommand(ctx.getSource().withPermission(4), "reload");
                    return 1;
                });
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildMigrate() {
        return Commands.literal("migrate")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("status")
                        .executes(ctx -> migrateStatus(ctx, self(ctx)))
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(ctx -> migrateStatus(ctx,
                                        EntityArgument.getPlayer(ctx, "player")))))
                .then(Commands.literal("run")
                        .then(Commands.argument("player", EntityArgument.players())
                                .executes(ctx -> migrateRun(ctx, false))
                                .then(Commands.literal("--dry-run")
                                        .executes(ctx -> migrateRun(ctx, true)))));
    }

    private static int migrateStatus(CommandContext<CommandSourceStack> ctx, ServerPlayer target) {
        MinecraftServer server = ctx.getSource().getServer();
        Optional<PlayerReputationRecord> record = ReputationSavedData.get(server).player(target.getUUID());
        List<String> providers = LegacyImportProviders.providerNames();
        ctx.getSource().sendSuccess(() -> Component.translatable("mcareputation.command.migrate.status",
                target.getDisplayName(),
                Component.literal(providers.isEmpty() ? "none" : String.join(", ", providers))), false);
        record.ifPresent(value -> value.migrationMarkers().forEach((source, version) ->
                ctx.getSource().sendSuccess(() -> Component.literal(" • " + source + " → v" + version)
                        .withStyle(ChatFormatting.GRAY), false)));
        if (record.isEmpty() || record.get().migrationMarkers().isEmpty()) {
            ctx.getSource().sendSuccess(() -> Component.literal(" • ")
                    .append(Component.translatable("mcareputation.command.migrate.none"))
                    .withStyle(ChatFormatting.GRAY), false);
        }
        return 1;
    }

    private static int migrateRun(CommandContext<CommandSourceStack> ctx, boolean dryRun)
            throws CommandSyntaxException {
        MinecraftServer server = ctx.getSource().getServer();
        int applied = 0;
        for (ServerPlayer target : EntityArgument.getPlayers(ctx, "player")) {
            List<ImportResult> results = dryRun
                    ? LegacyImportProviders.previewFor(server, target, true)
                    : LegacyImportProviders.runFor(server, target, true);
            if (results.isEmpty()) {
                ctx.getSource().sendSuccess(() -> Component.translatable(
                        "mcareputation.command.migrate.nothing", target.getDisplayName()), false);
                continue;
            }
            for (ImportResult result : results) {
                ctx.getSource().sendSuccess(() -> Component.literal(target.getGameProfile().getName()
                        + ": " + result.summary()), true);
                if (result.applied()) {
                    applied++;
                }
            }
        }
        return applied;
    }

    // ------------------------------------------------------------------
    // Standing journal
    // ------------------------------------------------------------------

    private static final SuggestionProvider<CommandSourceStack> STANDING_CONSUMER_SUGGESTIONS =
            (context, builder) -> SharedSuggestionProvider.suggestResource(
                    ReputationSavedData.get(context.getSource().getServer()).standingOutbox().consumerViews()
                            .stream().map(StandingOutbox.ConsumerView::id), builder);

    /**
     * {@code /mcareputation standing consumers [forget <id>]} (0.6.1): the standing journal's size and
     * retention bound, every consumer cursor, and the remedy for a consumer whose mod is gone for good.
     */
    private static LiteralArgumentBuilder<CommandSourceStack> buildStanding() {
        return Commands.literal("standing")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("consumers")
                        .executes(ReputationCommand::standingConsumers)
                        .then(Commands.literal("forget")
                                .requires(source -> source.hasPermission(3))
                                .then(Commands.argument("consumer", ResourceLocationArgument.id())
                                        .suggests(STANDING_CONSUMER_SUGGESTIONS)
                                        .executes(ctx -> forgetStandingConsumer(ctx,
                                                ResourceLocationArgument.getId(ctx, "consumer"))))));
    }

    private static int standingConsumers(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        StandingOutbox outbox = ReputationSavedData.get(source.getServer()).standingOutbox();
        int bound = McaReputationConfig.standingJournalMaxEntries();
        source.sendSuccess(() -> Component.translatable("mcareputation.command.standing.journal",
                outbox.retainedEntries(), outbox.tail(), outbox.trimmedThrough(), bound), false);
        List<StandingOutbox.ConsumerView> views = outbox.consumerViews();
        if (views.isEmpty()) {
            source.sendSuccess(() -> Component.translatable("mcareputation.command.standing.none"), false);
            return 0;
        }
        for (StandingOutbox.ConsumerView view : views) {
            Component state = Component.translatable(view.live()
                    ? "mcareputation.command.standing.live"
                    : "mcareputation.command.standing.dormant");
            source.sendSuccess(() -> Component.translatable("mcareputation.command.standing.consumer",
                    view.id().toString(), view.acknowledgedThrough(), view.behind(), state), false);
        }
        return views.size();
    }

    /** Drops one consumer's cursor for good; see {@code StandingOutbox.forget}. */
    private static int forgetStandingConsumer(CommandContext<CommandSourceStack> ctx, ResourceLocation id) {
        CommandSourceStack source = ctx.getSource();
        ReputationSavedData data = ReputationSavedData.get(source.getServer());
        if (!data.writable()) {
            source.sendFailure(Component.translatable("mcareputation.command.standing.read_only"));
            return 0;
        }
        boolean live = data.standingOutbox().consumerViews().stream()
                .anyMatch(view -> view.id().equals(id) && view.live());
        if (!data.standingOutbox().forget(id)) {
            source.sendFailure(Component.translatable("mcareputation.command.standing.unknown", id.toString()));
            return 0;
        }
        data.setDirty();
        source.sendSuccess(() -> Component.translatable(live
                ? "mcareputation.command.standing.forgotten_live"
                : "mcareputation.command.standing.forgotten", id.toString()), true);
        return 1;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildDebug() {
        return Commands.literal("debug")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("community").executes(ReputationCommand::debugCommunity))
                .then(Commands.literal("witnesses").executes(ReputationCommand::debugWitnesses))
                .then(Commands.literal("integrations").executes(ReputationCommand::debugIntegrations))
                .then(Commands.literal("authorities").executes(ReputationCommand::debugAuthorities))
                .then(Commands.literal("quarantine").executes(ReputationCommand::debugQuarantine))
                .then(Commands.literal("townstead").executes(ReputationCommand::debugTownstead))
                .then(Commands.literal("receipts")
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(ctx -> debugReceipts(ctx,
                                        EntityArgument.getPlayer(ctx, "player"), null))
                                .then(Commands.argument("community", CommunityArgument.community())
                                        .suggests(COMMUNITY_SUGGESTIONS)
                                        .executes(ctx -> debugReceipts(ctx,
                                                EntityArgument.getPlayer(ctx, "player"),
                                                CommunityArgument.getCommunity(ctx, "community"))))))
                .then(Commands.literal("supersede")
                        .then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.argument("community", CommunityArgument.community())
                                        .suggests(COMMUNITY_SUGGESTIONS)
                                        .executes(ctx -> debugSupersede(ctx,
                                                EntityArgument.getPlayer(ctx, "player"),
                                                CommunityArgument.getCommunity(ctx, "community"))))))
                .then(Commands.literal("profile")
                        .then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.argument("community", CommunityArgument.community())
                                        .suggests(COMMUNITY_SUGGESTIONS)
                                        .executes(ctx -> debugProfile(ctx,
                                                EntityArgument.getPlayer(ctx, "player"),
                                                CommunityArgument.getCommunity(ctx, "community"))))))
                .then(Commands.literal("credit")
                        .then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.argument("community", CommunityArgument.community())
                                        .suggests(COMMUNITY_SUGGESTIONS)
                                        .executes(ctx -> debugCredit(ctx,
                                                EntityArgument.getPlayer(ctx, "player"),
                                                CommunityArgument.getCommunity(ctx, "community"))))))
                .then(Commands.literal("profileincident")
                        .then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.argument("community", CommunityArgument.community())
                                        .suggests(COMMUNITY_SUGGESTIONS)
                                        .then(Commands.argument("incident", UuidArgument.uuid())
                                                .executes(ctx -> debugProfileIncident(ctx,
                                                        EntityArgument.getPlayer(ctx, "player"),
                                                        CommunityArgument.getCommunity(ctx, "community"),
                                                        UuidArgument.getUuid(ctx, "incident")))))))
                .then(Commands.literal("profilemigration")
                        .executes(ctx -> debugProfileMigration(ctx, 0))
                        // The one mutating diagnostic, and it is explicit about it: an operator asks
                        // for a bounded number of records to be enriched now rather than waiting for
                        // the next automatic pass. Budgeted, resumable and idempotent (§19.3).
                        .then(Commands.literal("run")
                                .then(Commands.argument("budget", IntegerArgumentType.integer(1,
                                                MAX_MIGRATION_BUDGET))
                                        .executes(ctx -> debugProfileMigration(ctx,
                                                IntegerArgumentType.getInteger(ctx, "budget"))))))
                .then(Commands.literal("standing")
                        .executes(ctx -> debugStanding(ctx, self(ctx), null))
                        .then(Commands.argument("community", CommunityArgument.community())
                                .suggests(COMMUNITY_SUGGESTIONS)
                                .executes(ctx -> debugStanding(ctx, self(ctx),
                                        CommunityArgument.getCommunity(ctx, "community"))))
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(ctx -> debugStanding(ctx,
                                        EntityArgument.getPlayer(ctx, "player"), null))
                                .then(Commands.argument("community", CommunityArgument.community())
                                        .suggests(COMMUNITY_SUGGESTIONS)
                                        .executes(ctx -> debugStanding(ctx,
                                                EntityArgument.getPlayer(ctx, "player"),
                                                CommunityArgument.getCommunity(ctx, "community"))))));
    }

    /**
     * Who is currently producing the natively detected deeds, and which companion integrations are
     * switched on. The first question an operator asks when an attack scores twice, or not at all
     * (MR-010 parity with NeoForge).
     */
    private static int debugIntegrations(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        source.sendSuccess(() -> Component.literal("api version: " + McaReputationApi.getApiVersion()), false);
        source.sendSuccess(() -> Component.literal("integrations: quests="
                + McaReputationConfig.questsIntegrationEnabled()
                + " conversations=" + McaReputationConfig.conversationsIntegrationEnabled()
                + " crime=" + McaReputationConfig.crimeIntegrationEnabled()
                + " corpses=" + McaReputationConfig.corpsesIntegrationEnabled()
                + " kingdoms=" + McaReputationConfig.kingdomsIntegrationEnabled()
                + " townstead=" + McaReputationConfig.townsteadIntegrationEnabled()), false);
        List<String> authorities = CoreIncidentAuthorities.registeredNames();
        source.sendSuccess(() -> Component.literal("core-incident authorities registered: "
                + authorities.size()), false);
        authorities.forEach(name -> source.sendSuccess(() ->
                Component.literal("  " + name).withStyle(ChatFormatting.DARK_GRAY), false));
        for (CoreIncidentKind kind : CoreIncidentKind.values()) {
            List<String> claimants = CoreIncidentAuthorities.claimantsOf(kind);
            source.sendSuccess(() -> Component.literal("  " + kind + " -> "
                    + (claimants.isEmpty() ? "native detection ON"
                            : "claimed by " + String.join(", ", claimants) + " (native detection OFF)")), false);
        }
        return authorities.size();
    }

    /**
     * Everything the standing pipeline believes about one player, in one screenful.
     *
     * <p>This exists because a player reported "no matter what I do I have 25 more to acquaintance",
     * and there was no way to tell from inside the game whether the stored number was not moving or
     * the screen was reading a different community from the one being written to. Those are opposite
     * bugs with the same symptom, and separating them took a source checkout. Every line below is one
     * of the hops between a deed and the pixels:
     *
     * <ul>
     *   <li><b>store</b> - which record this mod is reading, and whether one exists at all;</li>
     *   <li><b>score/baseline</b> - the raw stored value, before any tier or format arithmetic;</li>
     *   <li><b>tier / next / remaining</b> - all derived from that same score and printed beside it,
     *       so a frozen figure can be told from a frozen <em>lookup</em>;</li>
     *   <li><b>screen would select</b> - the community the standing screen opens on for this player
     *       when nothing in particular was asked about, and whether they have a record there. When
     *       that line names a different community from the one being written to, the score is moving
     *       and the screen is looking somewhere else;</li>
     *   <li><b>mirrors / MCA</b> - the two things outside this mod that can silently swallow a deed.</li>
     * </ul>
     */
    private static int debugStanding(CommandContext<CommandSourceStack> ctx, ServerPlayer subject,
                                     @Nullable String rawCommunity) throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        MinecraftServer server = source.getServer();
        long gameTime = server.overworld().getGameTime();
        ReputationSavedData data = ReputationSavedData.get(server);

        source.sendSuccess(() -> Component.literal("standing for " + subject.getGameProfile().getName()
                + " (" + subject.getUUID() + ")"), false);
        source.sendSuccess(() -> Component.literal(
                "  store: mcareputation SavedData (canonical; this mod has no second backend)")
                .withStyle(ChatFormatting.DARK_GRAY), false);

        List<CommunityKey> known = data.player(subject.getUUID())
                .map(record -> record.communities().stream()
                        .map(CommunityReputationRecord::key).toList())
                .orElse(List.of());
        source.sendSuccess(() -> Component.literal("  records: " + known.size() + " community/ies "
                + known.stream().map(CommunityKey::asString).limit(8).toList()), false);

        // What the screen would open on, unprompted. This is the READ key; the WRITE key is whichever
        // community the deed's villager belongs to, and the two diverging is invisible from the UI.
        Optional<CommunityKey> here = CommunityResolver.resolveAround(subject);
        boolean knowsHere = here.isPresent() && data.knows(subject.getUUID(), here.get());
        Optional<CommunityKey> best = ReputationService
                .knownCommunities(server, subject.getUUID(), gameTime).stream()
                .findFirst().map(ReputationSnapshot::community);
        Optional<CommunityKey> screen =
                SnapshotSelection.unprompted(here, knowsHere, best);
        source.sendSuccess(() -> Component.literal("  standing in: "
                + here.map(CommunityKey::asString).orElse("(no village within "
                        + McaReputationConfig.villageSearchRadius() + " blocks)")
                + (here.isPresent() ? (knowsHere ? " [has record]" : " [NO record]") : "")), false);
        source.sendSuccess(() -> Component.literal("  screen would select: "
                + screen.map(CommunityKey::asString).orElse("(nothing)")), false);

        CommunityKey community = rawCommunity != null
                ? resolveCommunity(ctx, rawCommunity)
                : screen.orElseThrow(NO_COMMUNITY::create);
        source.sendSuccess(() -> Component.literal("  inspecting: " + community.asString()), false);

        Optional<ReputationSnapshot> snapshot =
                ReputationService.snapshot(server, subject.getUUID(), community, gameTime);
        if (snapshot.isEmpty()) {
            source.sendSuccess(() -> Component.literal("  NO RECORD for this community - the screen "
                    + "shows a synthesised floor-tier detail here (score 0), which is not a stored value")
                    .withStyle(ChatFormatting.YELLOW), false);
        } else {
            ReputationSnapshot snap = snapshot.get();
            source.sendSuccess(() -> Component.literal("  score: " + snap.score()
                    + "  baseline: " + snap.baseline()
                    + "  incidents: " + snap.totalIncidentCount()
                    + "  ladder: " + snap.ladder()), false);
            source.sendSuccess(() -> Component.literal("  tier: " + snap.tierId()
                    + " (>= " + snap.tier().threshold() + ")"
                    + "  high-water: " + snap.highWaterTierId().orElse("(none)")), false);
            source.sendSuccess(() -> Component.literal("  next: "
                    + snap.nextTier().map(next -> next.id() + " (>= " + next.threshold() + ")")
                            .orElse("(top of ladder)")
                    + "  remaining: " + snap.pointsToNextTier()
                            .map(String::valueOf).orElse("(none)")), false);
        }

        // What the client was last actually sent, beside what is stored. The two disagreeing is a sync
        // or display problem; the two agreeing on a wrong number is a server problem. Only a server
        // can tell which, and a dedicated server's client cannot be asked.
        Optional<ReputationNetwork.SentSnapshot> sent = ReputationNetwork.lastSent(subject.getUUID());
        if (sent.isEmpty()) {
            source.sendSuccess(() -> Component.literal("  client last sent: (nothing this session)")
                    .withStyle(ChatFormatting.DARK_GRAY), false);
        } else {
            ReputationNetwork.SentSnapshot last = sent.get();
            source.sendSuccess(() -> Component.literal("  client last sent: "
                    + last.community().map(CommunityKey::asString).orElse("(no selection)")
                    + " score " + last.score() + " tier " + last.tierId()
                    + " (>= " + last.tierThreshold() + ")"
                    + " next " + last.nextTierId().map(next -> next + " (>= " + last.nextThreshold()
                            + ")").orElse("(top of ladder)")
                    + "  " + (gameTime - last.gameTime()) + " ticks ago, request #" + last.requestId()
                    + ", " + last.totalCommunities() + " community/ies listed"), false);
        }

        // Per incident: when it happened, when it was applied, how much decay clock it has actually
        // accumulated, and what it is worth now against what it was worth then. Occurrence and
        // application differ for a backdated delivery, and the decay clock is monotonic rather than
        // "now - created", so all three have to be printed to tell a frozen number from a frozen clock.
        data.player(subject.getUUID())
                .flatMap(record -> record.community(community))
                .ifPresent(record -> {
                    for (IncidentRecord incident : record.incidentsNewestFirst()) {
                        source.sendSuccess(() -> Component.translatable(
                                "mcareputation.command.debug.standing.incident",
                                incident.id().toString().substring(0, 8),
                                incident.type().toString(),
                                incident.createdGameTime(),
                                incident.appliedGameTime(),
                                incident.decayElapsedTicks()).withStyle(ChatFormatting.DARK_GRAY), false);
                        source.sendSuccess(() -> Component.translatable(
                                "mcareputation.command.debug.standing.incident_weight",
                                incident.currentContribution(),
                                incident.baseDelta(),
                                incident.status().jsonName(),
                                String.valueOf(incident.isSuperseded()),
                                incident.visibility().jsonName())
                                .withStyle(ChatFormatting.DARK_GRAY), false);
                    }
                });

        source.sendSuccess(() -> Component.literal("  mirrors: "
                + (ReputationService.mirrors().isEmpty() ? "(none registered)"
                        : ReputationService.mirrors().stream()
                                .map(dev.otectus.mcareputation.api.ReputationMirror::mirrorName).toList())
                + "  quests-integration: " + McaReputationConfig.questsIntegrationEnabled()
                + "  enabled: " + McaReputationConfig.enabled())
                .withStyle(ChatFormatting.DARK_GRAY), false);
        source.sendSuccess(() -> Component.literal("  MCA binding: "
                + (McaReflect.isAvailable() ? "active" : "UNAVAILABLE")
                + " (root " + McaReflect.root() + ", " + McaReflect.installedMca() + ")")
                .withStyle(McaReflect.isAvailable() ? ChatFormatting.DARK_GRAY : ChatFormatting.RED), false);
        CommunityResolver.levelOf(server, community).ifPresent(level -> {
            if (dev.otectus.mcareputation.compat.McaCompat.hasUnreadableSavedData(level)) {
                source.sendSuccess(() -> Component.literal("  MCA VillageManager: WARNING unreadable/quarantined "
                        + "mca_villages.dat in " + level.dimension().location()
                        + " (village lookups may return empty until restored)")
                        .withStyle(ChatFormatting.RED), false);
            }
        });
        return snapshot.map(ReputationSnapshot::score).orElse(0);
    }

    // ------------------------------------------------------------------
    // Profile diagnostics (§21.1)
    // ------------------------------------------------------------------

    /**
     * Everything the profile pipeline believes about one player in one community (§21.1).
     *
     * <p><b>INSPECT, always.</b> Every read below enters the reconciliation gate with
     * {@code Intent.INSPECT} through {@link McaReputationApi#inspectStoredProfile}: neither clock
     * advances, no ledger ages, no tracker retires and nothing is marked dirty. A diagnostic that
     * aged the evidence it was printing would answer a different question every time it was asked,
     * and the aging it declines to do is still owed to the next real read.
     *
     * <p>Printed in the order an operator debugs in: what the feature can do at all, then whether
     * this combination has an answer, then the two public integers with their raw and clamped forms
     * beside each other, then the evidence behind them, and last §13.4's bounded explanation — which
     * facets a neutral observer would weight, by how much, and whether the operator's cap bound the
     * result.
     */
    private static int debugProfile(CommandContext<CommandSourceStack> ctx, ServerPlayer subject,
                                    String rawCommunity) throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        MinecraftServer server = source.getServer();
        CommunityKey community = resolveCommunity(ctx, rawCommunity);
        ProfileCapabilities capabilities = McaReputationApi.profileCapabilities(server);
        ProfileQueryResult<ProfileSnapshot> result =
                McaReputationApi.inspectStoredProfile(server, subject.getUUID(), community);

        source.sendSuccess(() -> Component.translatable("mcareputation.command.debug.profile.header",
                subject.getDisplayName(), community.asString(), result.availability().name()), false);
        source.sendSuccess(() -> Component.translatable(
                "mcareputation.command.debug.profile.capabilities", capabilities.schemaVersion(),
                String.valueOf(capabilities.enabled()), String.valueOf(capabilities.contentPublished()),
                String.valueOf(capabilities.readOnly()), capabilities.coverage().name())
                .withStyle(ChatFormatting.DARK_GRAY), false);
        if (result.value().isEmpty()) {
            source.sendSuccess(() -> Component.translatable(
                    "mcareputation.command.debug.profile.unavailable", result.availability().name(),
                    result.reason().orElse("-")).withStyle(ChatFormatting.YELLOW), false);
            return 0;
        }
        ProfileSnapshot snapshot = result.value().get();
        ReputationPolicy policy = McaReputationConfig.snapshot();
        Optional<CommunityReputationRecord> record = ReputationSavedData.get(server)
                .player(subject.getUUID()).flatMap(player -> player.community(community));

        // Raw subunits beside the public integer: §8.3 quantizes and clamps on the way out, so a
        // value that looks stuck at a cap and one that is genuinely that large are indistinguishable
        // from the public number alone.
        long rawRecognition = record.map(CommunityReputationRecord::recognitionSubunits).orElse(0L);
        source.sendSuccess(() -> Component.translatable(
                "mcareputation.command.debug.profile.recognition", snapshot.recognition().value(),
                policy.recognitionCap(), rawRecognition, snapshot.recognition().evidenceCount(),
                snapshot.recognition().tierId()), false);
        source.sendSuccess(() -> Component.translatable(
                "mcareputation.command.debug.profile.revisions", snapshot.standingRevision(),
                snapshot.profileRevision(), snapshot.definitionGeneration(),
                snapshot.coverage().name()).withStyle(ChatFormatting.DARK_GRAY), false);
        source.sendSuccess(() -> Component.translatable(
                "mcareputation.command.debug.profile.dominant",
                snapshot.dominantFacets().isEmpty()
                        ? "-"
                        : snapshot.dominantFacets().stream().map(ResourceLocation::toString)
                                .collect(java.util.stream.Collectors.joining(", "))), false);
        for (FacetValue facet : snapshot.facets()) {
            source.sendSuccess(() -> Component.translatable(
                    "mcareputation.command.debug.profile.facet", facet.facet().toString(),
                    facet.value(), facet.rangeMin() + ".." + facet.rangeMax(),
                    facet.supportingEvidence(), facet.opposingEvidence(),
                    String.valueOf(facet.labelEligible())).withStyle(ChatFormatting.DARK_GRAY), false);
        }

        // Payload origins and the credit decisions frozen onto them: this is where "why is this facet
        // smaller than the deed that earned it" is answered, and the answer is never recomputed --
        // it is read from the decision the accepting transaction stored (§9.4).
        int payloads = 0;
        int suppressed = 0;
        java.util.Map<String, Integer> origins = new java.util.TreeMap<>();
        for (IncidentRecord incident : record.map(CommunityReputationRecord::incidentsNewestFirst)
                .orElse(List.of())) {
            Optional<IncidentProfileEvidence> evidence = incident.profileEvidence();
            if (evidence.isEmpty()) {
                continue;
            }
            payloads++;
            origins.merge(evidence.get().origin().jsonName(), 1, Integer::sum);
            if (evidence.get().credit().isSuppressed()) {
                suppressed++;
            }
        }
        int reportedPayloads = payloads;
        int reportedSuppressed = suppressed;
        source.sendSuccess(() -> Component.translatable(
                "mcareputation.command.debug.profile.evidence", reportedPayloads,
                origins.isEmpty() ? "-" : origins.toString(), reportedSuppressed), false);

        // §13.4's bounded explanation, computed for a neutral observer: an operator asking "what are
        // these facets worth to an opinion" has no villager in hand, and a resolved personality would
        // make the answer depend on whoever happened to be standing there.
        VillagerProfileResolver.OpinionAdjustment adjustment = VillagerProfileResolver.facetAdjustment(
                ProfileRegistryBundle.current(), snapshot.facets(),
                VillagerProfileResolver.ObserverTraits.NEUTRAL, policy.facetOpinionEnabled(),
                policy.maxFacetOpinionAdjustment());
        source.sendSuccess(() -> Component.translatable(
                "mcareputation.command.debug.profile.interpretation", adjustment.adjustment(),
                adjustment.uncapped(), policy.maxFacetOpinionAdjustment(),
                adjustment.traitBasis().name(), String.valueOf(adjustment.capped())), false);
        for (VillagerProfileResolver.Contribution contribution : adjustment.contributions()) {
            source.sendSuccess(() -> Component.translatable(
                    "mcareputation.command.debug.profile.contribution",
                    contribution.facet().toString(), contribution.value(), contribution.weightBp(),
                    String.valueOf(contribution.personalityApplied()))
                    .withStyle(ChatFormatting.DARK_GRAY), false);
        }
        return snapshot.recognition().value();
    }

    /**
     * The repeat-credit accounting for one player in one community (§10.5, §21.1).
     *
     * <p>Answers "why was that service worth less than the last one", which is otherwise invisible:
     * the decision is taken before anything is written and then frozen onto the deed. Printed are the
     * stable group and subject window identities, each saturated ordinal against its window, the
     * nominal allowance the <em>next</em> qualifying operation would draw, and whether §10.5's
     * conservative overflow decision is in force.
     *
     * <p>Reads only: {@link CommunityReputationRecord#peekCreditWindow} creates and moves nothing, so
     * asking cannot spend an allowance. Nothing here enters the reconciliation gate at all — credit
     * windows follow world time on their own monotonic contract and are not aged by a read.
     */
    private static int debugCredit(CommandContext<CommandSourceStack> ctx, ServerPlayer subject,
                                   String rawCommunity) throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        MinecraftServer server = source.getServer();
        CommunityKey community = resolveCommunity(ctx, rawCommunity);
        long gameTime = server.overworld().getGameTime();
        Optional<CommunityReputationRecord> record = ReputationSavedData.get(server)
                .player(subject.getUUID()).flatMap(player -> player.community(community));
        if (record.isEmpty()) {
            source.sendSuccess(() -> Component.translatable(
                    "mcareputation.command.debug.credit.none", subject.getDisplayName(),
                    community.asString()), false);
            return 0;
        }
        CreditWindowTrackers trackers = record.get().creditTrackers();
        source.sendSuccess(() -> Component.translatable("mcareputation.command.debug.credit.header",
                subject.getDisplayName(), community.asString(), trackers.groupCount(),
                ReputationBounds.MAX_CREDIT_GROUP_TRACKERS, trackers.subjectCount(),
                ReputationBounds.MAX_CREDIT_SUBJECT_TRACKERS,
                String.valueOf(McaReputationConfig.repeatCreditEnabled())), false);
        if (trackers.isOverflowing()) {
            source.sendSuccess(() -> Component.translatable(
                    "mcareputation.command.debug.credit.overflow", trackers.overflowSinceGameTime())
                    .withStyle(ChatFormatting.YELLOW), false);
        }
        trackers.describe().forEach((key, detail) -> source.sendSuccess(() -> Component.translatable(
                "mcareputation.command.debug.credit.tracker", key, detail)
                .withStyle(ChatFormatting.DARK_GRAY), false));

        ProfileRegistryBundle bundle = ProfileRegistryBundle.current();
        for (ResourceLocation group : trackers.trackedGroups()) {
            CreditWindowTrackers.CreditWindow window = record.get()
                    .peekCreditWindow(group, Optional.empty(), false, gameTime);
            int nextBp = bundle.creditPolicyForGroup(group)
                    .map(policy -> policy.bpForOrdinal(window.groupOrdinal()))
                    .orElse(CreditPolicy.FULL_BP);
            source.sendSuccess(() -> Component.translatable(
                    "mcareputation.command.debug.credit.next", group.toString(),
                    window.groupOrdinal(), nextBp,
                    trackers.windowEnd(group).map(String::valueOf).orElse("-"),
                    String.valueOf(window.capacityOverflow())), false);
        }
        if (trackers.isEmpty()) {
            source.sendSuccess(() -> Component.translatable(
                    "mcareputation.command.debug.credit.empty", community.asString())
                    .withStyle(ChatFormatting.DARK_GRAY), false);
        }
        return trackers.groupCount();
    }

    /**
     * One deed's frozen profile payload, channel by channel (§21.1).
     *
     * <p>Four quantities per channel, and they are four different facts: {@code authored} is what the
     * datapack said the deed was worth, {@code credited} is what repeat credit left of it at
     * acceptance, {@code current} is what it is worth at this deed's own profile clock, and the
     * settled figure is what a resolution left behind. Printing fewer of them makes a faded deed and
     * a discounted one indistinguishable.
     *
     * <p>Read from the stored record with no gate entry at all: the payload is exactly the bytes on
     * disk, which is the only useful thing a diagnostic can say about frozen evidence.
     */
    private static int debugProfileIncident(CommandContext<CommandSourceStack> ctx,
                                            ServerPlayer subject, String rawCommunity, UUID incidentId)
            throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        CommunityKey community = resolveCommunity(ctx, rawCommunity);
        Optional<IncidentRecord> maybe = ReputationSavedData.get(source.getServer())
                .player(subject.getUUID())
                .flatMap(player -> player.community(community))
                .flatMap(record -> record.incident(incidentId));
        if (maybe.isEmpty()) {
            throw NO_INCIDENT.create();
        }
        IncidentRecord incident = maybe.get();
        source.sendSuccess(() -> Component.translatable(
                "mcareputation.command.debug.profileincident.header",
                incident.id().toString().substring(0, 8), incident.type().toString(),
                incident.status().jsonName(), String.valueOf(incident.isSuperseded()),
                incident.profileElapsedTicks(), incident.lastProfileObservedGameTime()), false);
        Optional<IncidentProfileEvidence> evidence = incident.profileEvidence();
        if (evidence.isEmpty()) {
            source.sendSuccess(() -> Component.translatable(
                    "mcareputation.command.debug.profileincident.none",
                    incident.id().toString().substring(0, 8)).withStyle(ChatFormatting.YELLOW), false);
            return 0;
        }
        IncidentProfileEvidence payload = evidence.get();
        source.sendSuccess(() -> Component.translatable(
                "mcareputation.command.debug.profileincident.payload", payload.schemaVersion(),
                payload.origin().jsonName(), payload.profileId().toString(),
                Long.toHexString(payload.ruleFingerprint()), payload.contentGeneration(),
                payload.profileRevision()), false);
        for (IncidentProfileEvidence.Channel channel : payload.channels()) {
            source.sendSuccess(() -> Component.translatable(
                    "mcareputation.command.debug.profileincident.channel", channel.channelName(),
                    channel.authored(), channel.credited(), channel.current(),
                    channel.mode().jsonName()).withStyle(ChatFormatting.DARK_GRAY), false);
            source.sendSuccess(() -> Component.translatable(
                    "mcareputation.command.debug.profileincident.lifecycle", channel.lifetime(),
                    channel.decayStep(), channel.agedAt(incident.profileElapsedTicks()))
                    .withStyle(ChatFormatting.DARK_GRAY), false);
        }
        CreditDecision credit = payload.credit();
        source.sendSuccess(() -> Component.translatable(
                "mcareputation.command.debug.profileincident.credit",
                credit.group().map(ResourceLocation::toString).orElse("-"),
                credit.subjectRole().orElse("-"), credit.groupOrdinal(), credit.subjectOrdinal(),
                credit.groupBp(), credit.subjectBp(), credit.effectiveBp(),
                credit.reason().jsonName()), false);
        source.sendSuccess(() -> Component.translatable(
                "mcareputation.command.debug.profileincident.supersede",
                incident.supersededBy().map(id -> id.toString().substring(0, 8)).orElse("-"),
                incident.storyRevision(), incident.baseDelta(), incident.settledDelta(),
                incident.currentContribution()).withStyle(ChatFormatting.DARK_GRAY), false);
        return payload.channels().size();
    }

    /**
     * How far the §19 profile migration has got, and optionally advancing it (§21.1).
     *
     * <p>Coverage is the load-bearing line: {@code PARTIAL_LEGACY} stays partial for good once any
     * legacy stub or quarantined payload exists, because §19.2's enrichment is deliberately
     * conservative and "the pass finished" is not "the history is complete". An absence gate keeps
     * respecting that difference, and an operator reading this should too.
     *
     * <p>{@code run <budget>} is the one mutating branch here. It is idempotent by construction —
     * enrichment only ever upgrades an unenriched stub — so an interrupted pass simply runs again,
     * and it awards no standing, titles or rewards (§19.3).
     */
    private static int debugProfileMigration(CommandContext<CommandSourceStack> ctx, int budget) {
        CommandSourceStack source = ctx.getSource();
        ReputationSavedData data = ReputationSavedData.get(source.getServer());
        int quarantined = SaveQuarantine.profilePayloadCount();
        int enriched = 0;
        if (budget > 0) {
            if (!data.writable()) {
                source.sendFailure(Component.translatable("mcareputation.command.standing.read_only"));
                return 0;
            }
            enriched = data.advanceProfileMigration(budget);
            int applied = enriched;
            source.sendSuccess(() -> Component.translatable(
                    "mcareputation.command.debug.profilemigration.ran", budget, applied), true);
        }
        source.sendSuccess(() -> Component.translatable(
                "mcareputation.command.debug.profilemigration.header",
                data.profileMigrationState().report(quarantined)), false);
        source.sendSuccess(() -> Component.translatable(
                "mcareputation.command.debug.profilemigration.coverage",
                data.profileCoverage().jsonName(), quarantined, SaveQuarantine.size(),
                String.valueOf(data.isReadOnly()), data.loadedVersion(),
                ReputationSavedData.FORMAT_VERSION)
                .withStyle(data.isReadOnly() ? ChatFormatting.RED : ChatFormatting.DARK_GRAY), false);
        if (!data.profileMigrationState().pending()) {
            source.sendSuccess(() -> Component.translatable(
                    "mcareputation.command.debug.profilemigration.settled")
                    .withStyle(ChatFormatting.DARK_GRAY), false);
        }
        return budget > 0 ? enriched : 1;
    }

    /**
     * Receipt coverage and ledger capacity for one player (D5).
     *
     * <p>The question this answers is "why was that deed refused with CAPACITY", which is otherwise
     * invisible: the refusal happens before anything is written, so there is no record of it to look
     * at. Printed per community are the ledger size against its cap, how many of those records could
     * be evicted to make room, and the same {@code canAdmit} answer the transaction itself uses.
     */
    private static int debugReceipts(CommandContext<CommandSourceStack> ctx, ServerPlayer subject,
                                     @Nullable String rawCommunity) throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        MinecraftServer server = source.getServer();
        long gameTime = server.overworld().getGameTime();
        long horizon = McaReputationConfig.receiptRetentionTicks();
        int maxIncidents = McaReputationConfig.maxIncidentsPerCommunity();
        // The same bundle the transaction decides with, so the diagnostic cannot answer a question the
        // refusal never asked: one cap, one horizon, one evaluation time.
        AdmissionPreflight preflight = AdmissionPreflight.ofLoose(maxIncidents, gameTime, horizon);
        Optional<PlayerReputationRecord> player =
                ReputationSavedData.get(server).player(subject.getUUID());

        int receiptCount = player.map(PlayerReputationRecord::receiptCount).orElse(0);
        source.sendSuccess(() -> Component.translatable("mcareputation.command.debug.receipts.header",
                subject.getDisplayName(), receiptCount, ReputationBounds.MAX_RECEIPTS_PER_PLAYER,
                horizon,
                player.flatMap(record -> record.receiptFloor().stream().boxed().findFirst())
                        .map(String::valueOf).orElse("-")), false);

        CommunityKey only = rawCommunity == null ? null : resolveCommunity(ctx, rawCommunity);
        int reported = 0;
        for (CommunityReputationRecord record : player
                .map(PlayerReputationRecord::communities).orElse(List.of())) {
            if (only != null && !only.equals(record.key())) {
                continue;
            }
            reported++;
            int evictable = record.evictableIncidentCount(preflight);
            boolean canAdmit = record.canAdmit(preflight);
            source.sendSuccess(() -> Component.translatable(
                    "mcareputation.command.debug.receipts.community",
                    record.key().asString(), record.incidentCount(), maxIncidents, evictable,
                    String.valueOf(canAdmit))
                    .withStyle(canAdmit ? ChatFormatting.DARK_GRAY : ChatFormatting.YELLOW), false);
        }
        for (OperationReceipt receipt : player
                .map(PlayerReputationRecord::receipts).orElse(List.of())) {
            if (only != null && !only.equals(receipt.community())) {
                continue;
            }
            source.sendSuccess(() -> Component.translatable(
                    "mcareputation.command.debug.receipts.receipt",
                    receipt.producerNamespace(), receipt.operationKey(),
                    receipt.community().asString(), receipt.outcome().name(),
                    receipt.incidentId().map(id -> id.toString().substring(0, 8)).orElse("-"),
                    receipt.recordedGameTime()).withStyle(ChatFormatting.DARK_GRAY), false);
        }
        if (reported == 0) {
            source.sendSuccess(() -> Component.translatable(
                    "mcareputation.command.debug.receipts.none", subject.getDisplayName()), false);
        }
        return receiptCount;
    }

    /**
     * Every record another deed absorbed, and what absorbed it.
     *
     * <p>A superseded record is terminal and is filtered out of the ordinary ledger, so it is
     * unreachable from {@code history} and from the screen. The successor link and the story revision
     * are what a correction-telling companion keys on, which makes a missing link a silent bug.
     */
    private static int debugSupersede(CommandContext<CommandSourceStack> ctx, ServerPlayer subject,
                                      String rawCommunity) throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        CommunityKey community = resolveCommunity(ctx, rawCommunity);
        List<IncidentRecord> superseded = ReputationSavedData.get(source.getServer())
                .player(subject.getUUID())
                .flatMap(record -> record.community(community))
                .map(record -> record.incidentsNewestFirst().stream()
                        .filter(IncidentRecord::isSuperseded).toList())
                .orElse(List.of());
        source.sendSuccess(() -> Component.translatable("mcareputation.command.debug.supersede.header",
                subject.getDisplayName(), community.asString(), superseded.size()), false);
        for (IncidentRecord incident : superseded) {
            source.sendSuccess(() -> Component.translatable(
                    "mcareputation.command.debug.supersede.record",
                    incident.id().toString().substring(0, 8), incident.type().toString(),
                    incident.supersededBy().map(id -> id.toString().substring(0, 8)).orElse("-"),
                    incident.storyRevision(), incident.baseDelta())
                    .withStyle(ChatFormatting.DARK_GRAY), false);
        }
        return superseded.size();
    }

    /**
     * What the last saved-data load had to hold back, and whether the store is writable at all.
     *
     * <p>The read-only latch is the one that matters most here: a store loaded from a newer format
     * accepts every mutation and persists none of them, so standing appears to move for a session and
     * is gone on restart. That is indistinguishable from a mutation bug without this line.
     */
    private static int debugQuarantine(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        ReputationSavedData data = ReputationSavedData.get(source.getServer());
        source.sendSuccess(() -> Component.translatable("mcareputation.command.debug.quarantine.header",
                SaveQuarantine.report()), false);
        source.sendSuccess(() -> Component.translatable("mcareputation.command.debug.quarantine.format",
                data.loadedVersion(), ReputationSavedData.FORMAT_VERSION,
                String.valueOf(data.isReadOnly()))
                .withStyle(data.isReadOnly() ? ChatFormatting.RED : ChatFormatting.DARK_GRAY), false);
        return SaveQuarantine.size();
    }

    /**
     * Which mod is detecting each core deed.
     *
     * <p>The question this answers is "why have villager assaults stopped appearing in the ledger",
     * and without it the answer lives in another mod's config and is effectively unfindable. A kind
     * shown as claimed is being recorded by the named companion instead of by this mod; a kind shown
     * as unclaimed is detected here, whatever is registered.
     */
    private static int debugAuthorities(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        List<String> registered = CoreIncidentAuthorities.registeredNames();
        source.sendSuccess(() -> Component.literal(registered.isEmpty()
                ? "no core incident authorities registered; this mod detects everything itself"
                : "registered core incident authorities: " + String.join(", ", registered)), false);
        source.sendSuccess(() -> Component.translatable("mcareputation.command.debug.authority.header",
                McaReputationConfig.coreAuthorityUndeclaredKinds().name()), false);
        List<String> exemptions = CoreIncidentExemptions.registeredIds().stream()
                .map(ResourceLocation::toString)
                .toList();
        source.sendSuccess(() -> Component.translatable("mcareputation.command.debug.authority.exemptions",
                exemptions.isEmpty() ? "none" : String.join(", ", exemptions)), false);

        int claimed = 0;
        for (CoreIncidentAuthorities.AuthorityStatus status : CoreIncidentAuthorities.inspect()) {
            String kind = status.kind().name();
            if (status.claimantId().isEmpty()) {
                source.sendSuccess(() -> Component
                        .translatable("mcareputation.command.debug.authority.native", kind)
                        .withStyle(ChatFormatting.DARK_GRAY), false);
                continue;
            }
            String claimant = status.claimantId().get();
            String declared = Component.translatable(status.declared()
                    ? "mcareputation.command.debug.authority.declared"
                    : "mcareputation.command.debug.authority.legacy").getString();
            if (status.claimed()) {
                claimed++;
                source.sendSuccess(() -> Component.translatable(
                        "mcareputation.command.debug.authority.claimed",
                        kind, claimant, declared, String.valueOf(status.canDeliver())), false);
            } else {
                source.sendSuccess(() -> Component.translatable(
                        "mcareputation.command.debug.authority.suppressed",
                        kind, claimant, declared, String.valueOf(status.canDeliver()))
                        .withStyle(ChatFormatting.YELLOW), false);
            }
            status.unavailableReason().ifPresent(reason -> source.sendSuccess(() -> Component
                    .translatable("mcareputation.command.debug.authority.unavailable", reason)
                    .withStyle(ChatFormatting.DARK_GRAY), false));
        }
        return claimed;
    }

    /**
     * How many known communities {@code debug townstead} looks up in Townstead. Each is one exact-id read,
     * so the mapping summary stays a bounded sample however large the save is.
     */
    private static final int TOWNSTEAD_MAPPING_SAMPLE = 16;

    /**
     * Everything this mod knows about Townstead, in the order an operator debugs it: what is installed
     * and bound, who owns which behaviour, which switches are in effect, what Townstead actually sent and
     * how each write was answered, and what Townstead's own event feed reported meanwhile.
     *
     * <p>Built to answer "why did that building earn nothing" without a source checkout. The usual answers
     * are all here: the integration switch is off (suppressed), nobody reported the change (an upward
     * change counted under events with no matching deed), the store refused it (capacity, read-only), or a
     * contained failure that Townstead 0.8.0 does not retry. "Integration active" is never reported merely
     * because a class is present: each capability carries its own reason.
     */
    private static int debugTownstead(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        MinecraftServer server = source.getServer();
        TownsteadBinding binding = TownsteadBridge.binding();
        TownsteadCapabilities capabilities = binding.capabilities();

        source.sendSuccess(() -> Component.translatable("mcareputation.command.debug.townstead.header",
                loaderDescription(), modVersion(McaReputation.MOD_ID),
                McaReputationApi.getApiVersion()), false);
        if (!capabilities.installed()) {
            source.sendSuccess(() -> Component.translatable("mcareputation.command.debug.townstead.absent")
                    .withStyle(ChatFormatting.DARK_GRAY), false);
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("mcareputation.command.debug.townstead.state",
                capabilities.modVersion().orElse("-"), capabilities.state().name(),
                capabilities.apiVersion().isPresent() ? String.valueOf(capabilities.apiVersion().getAsInt()) : "-",
                capabilities.apiRevision().isPresent() ? String.valueOf(capabilities.apiRevision().getAsInt()) : "-")
                .withStyle(capabilities.bound() ? ChatFormatting.WHITE : ChatFormatting.YELLOW), false);
        capabilities.reason().ifPresent(reason -> source.sendSuccess(() -> Component.translatable(
                "mcareputation.command.debug.townstead.reason", reason).withStyle(ChatFormatting.YELLOW), false));
        source.sendSuccess(() -> Component.translatable("mcareputation.command.debug.townstead.owners")
                .withStyle(ChatFormatting.DARK_GRAY), false);
        source.sendSuccess(() -> Component.translatable("mcareputation.command.debug.townstead.switches",
                String.valueOf(McaReputationConfig.enabled()),
                String.valueOf(McaReputationConfig.townsteadIntegrationEnabled()),
                String.valueOf(McaReputationConfig.profilesEnabled())), false);

        for (TownsteadCapability capability : TownsteadCapability.values()) {
            TownsteadCapabilities.Availability availability = capabilities.availability(capability);
            source.sendSuccess(() -> Component.translatable(availability.usable()
                            ? "mcareputation.command.debug.townstead.capability.usable"
                            : "mcareputation.command.debug.townstead.capability.unavailable",
                    capability.label(), availability.detail())
                    .withStyle(availability.usable() ? ChatFormatting.DARK_GRAY : ChatFormatting.YELLOW), false);
        }
        java.util.Map<String, Boolean> systems = binding.systems();
        String systemList = systems.isEmpty() ? "-" : String.join(", ", systems.entrySet().stream()
                .map(entry -> entry.getKey() + (entry.getValue() ? " on" : " OFF")).toList());
        source.sendSuccess(() -> Component.translatable("mcareputation.command.debug.townstead.systems",
                systemList).withStyle(ChatFormatting.DARK_GRAY), false);

        TownsteadIntake.Snapshot intake = TownsteadIntake.snapshot();
        java.util.Map<TownsteadIntake.Outcome, Long> deeds = intake.deeds();
        source.sendSuccess(() -> Component.translatable("mcareputation.command.debug.townstead.intake",
                intake.deedTotal(), count(deeds, TownsteadIntake.Outcome.APPLIED),
                count(deeds, TownsteadIntake.Outcome.ACCEPTED_NO_PUBLIC),
                count(deeds, TownsteadIntake.Outcome.DUPLICATE), count(deeds, TownsteadIntake.Outcome.SUPPRESSED),
                count(deeds, TownsteadIntake.Outcome.DISABLED), count(deeds, TownsteadIntake.Outcome.CAPACITY),
                count(deeds, TownsteadIntake.Outcome.INVALID), count(deeds, TownsteadIntake.Outcome.FAILED),
                intake.resolutionTotal()), false);
        if (intake.lastAccepted().isPresent()) {
            TownsteadIntake.Sample last = intake.lastAccepted().get();
            source.sendSuccess(() -> Component.translatable("mcareputation.command.debug.townstead.last_accepted",
                    last.type().map(ResourceLocation::toString).orElse(last.kind()),
                    last.community().map(CommunityKey::asString).orElse("-"), last.appliedDelta(),
                    last.gameTime()).withStyle(ChatFormatting.DARK_GRAY), false);
        } else {
            source.sendSuccess(() -> Component.translatable("mcareputation.command.debug.townstead.none_accepted")
                    .withStyle(ChatFormatting.DARK_GRAY), false);
        }
        intake.lastRefused().ifPresent(last -> source.sendSuccess(() -> Component.translatable(
                "mcareputation.command.debug.townstead.last_refused",
                last.type().map(ResourceLocation::toString).orElse(last.kind()),
                last.community().map(CommunityKey::asString).orElse("-"), last.outcome().name(), last.reason(),
                last.gameTime()).withStyle(ChatFormatting.YELLOW), false));
        source.sendSuccess(() -> Component.translatable("mcareputation.command.debug.townstead.queue",
                McaReputationConfig.receiptRetentionTicks()).withStyle(ChatFormatting.DARK_GRAY), false);

        TownsteadObservations observed = binding.observations();
        source.sendSuccess(() -> Component.translatable("mcareputation.command.debug.townstead.events",
                observed.buildingsEstablished(), observed.buildingsUpgraded(), observed.buildingTierUps(),
                observed.buildingsRemoved(), observed.spiritChanges(), observed.spiritTierUps(),
                observed.settingsChanges(), binding.activeSubscriptions()), false);
        source.sendSuccess(() -> Component.translatable("mcareputation.command.debug.townstead.credit",
                observed.creditableChanges(), count(deeds, TownsteadIntake.Outcome.APPLIED)
                        + count(deeds, TownsteadIntake.Outcome.ACCEPTED_NO_PUBLIC))
                .withStyle(ChatFormatting.DARK_GRAY), false);
        observed.lastEvent().ifPresent(event -> source.sendSuccess(() -> Component.translatable(
                "mcareputation.command.debug.townstead.last_event", event, observed.lastEventGameTime())
                .withStyle(ChatFormatting.DARK_GRAY), false));

        Optional<CommunityKey> here = source.getEntity() != null
                ? CommunityResolver.resolveAround(source.getEntity())
                : Optional.empty();
        if (here.isEmpty()) {
            source.sendSuccess(() -> Component.translatable("mcareputation.command.debug.townstead.here_none")
                    .withStyle(ChatFormatting.DARK_GRAY), false);
        } else {
            Optional<TownsteadVillage> village = binding.village(server, here.get());
            source.sendSuccess(() -> village.isPresent()
                    ? Component.translatable("mcareputation.command.debug.townstead.here",
                            here.get().asString(), village.get().name(), village.get().buildingCount(),
                            village.get().residentCount(), village.get().spirit().orElse("-"))
                    : Component.translatable("mcareputation.command.debug.townstead.here_unknown",
                            here.get().asString()), false);
        }
        List<CommunityKey> known = ReputationSavedData.get(server).allKnownCommunities();
        List<CommunityKey> sample = known.stream().limit(TOWNSTEAD_MAPPING_SAMPLE).toList();
        long mapped = sample.stream().filter(key -> binding.village(server, key).isPresent()).count();
        source.sendSuccess(() -> Component.translatable("mcareputation.command.debug.townstead.mapping",
                mapped, sample.size(), known.size()).withStyle(ChatFormatting.DARK_GRAY), false);
        source.sendSuccess(() -> Component.translatable("mcareputation.command.debug.townstead.policy")
                .withStyle(ChatFormatting.DARK_GRAY), false);
        return capabilities.bound() ? 1 : 0;
    }

    private static long count(java.util.Map<TownsteadIntake.Outcome, Long> counts, TownsteadIntake.Outcome outcome) {
        return counts.getOrDefault(outcome, 0L);
    }

    /** "Forge 47.4.10 on Minecraft 1.20.1", from the running loader. */
    private static String loaderDescription() {
        return "Forge " + modVersion("forge") + " on Minecraft " + modVersion("minecraft");
    }

    private static String modVersion(String modId) {
        try {
            return ModList.get().getModContainerById(modId)
                    .map(container -> container.getModInfo().getVersion().toString())
                    .orElse("?");
        } catch (Throwable t) {
            return "?";
        }
    }

    private static int debugCommunity(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        MinecraftServer server = source.getServer();
        Optional<CommunityKey> here = source.getEntity() != null
                ? CommunityResolver.resolveAround(source.getEntity())
                : Optional.empty();
        source.sendSuccess(() -> Component.literal("here: "
                + here.map(CommunityKey::asString).orElse("(none within "
                        + McaReputationConfig.villageSearchRadius() + " blocks)")), false);
        if (source.getLevel() != null
                && dev.otectus.mcareputation.compat.McaCompat.hasUnreadableSavedData(source.getLevel())) {
            source.sendSuccess(() -> Component.literal("WARNING: MCA VillageManager reports unreadable/quarantined "
                    + "mca_villages.dat in " + source.getLevel().dimension().location()
                    + "; village lookups may return empty until restored.")
                    .withStyle(ChatFormatting.RED), false);
        }
        List<CommunityKey> known = ReputationSavedData.get(server).allKnownCommunities();
        source.sendSuccess(() -> Component.literal("known communities: " + known.size()), false);
        known.stream().limit(30).forEach(key -> source.sendSuccess(() ->
                Component.literal("  " + key.asString()).withStyle(ChatFormatting.DARK_GRAY), false));
        return known.size();
    }

    private static int debugWitnesses(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        if (!(source.getEntity() instanceof ServerPlayer player)
                || !(player.level() instanceof ServerLevel level)) {
            source.sendFailure(Component.translatable("mcareputation.command.error.player_only"));
            return 0;
        }
        var witnesses = dev.otectus.mcareputation.incident.WitnessResolver.resolve(level,
                player.position(), player, null, false);
        source.sendSuccess(() -> Component.literal("witnesses within "
                + McaReputationConfig.witnessRadius() + " blocks (line of sight "
                + (McaReputationConfig.requireWitnessLineOfSight() ? "required" : "off") + "): "
                + witnesses.size()), false);
        witnesses.forEach(uuid -> source.sendSuccess(() ->
                Component.literal("  " + uuid).withStyle(ChatFormatting.DARK_GRAY), false));
        return witnesses.size();
    }

    // ------------------------------------------------------------------
    // Argument helpers
    // ------------------------------------------------------------------

    private static ServerPlayer self(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        return ctx.getSource().getPlayerOrException();
    }

    /**
     * Resolves a community argument. {@code null} or {@code "here"} means "nearest to the executor",
     * resolved server-side; anything else must be an explicit {@code dimension/villageId}.
     *
     * <p>A bare integer is rejected on purpose. Village ids are allocated per dimension, so an
     * unqualified one names two different places in a world with a Nether village — exactly the
     * ambiguity {@link CommunityKey} exists to remove.
     */
    private static CommunityKey resolveCommunity(CommandContext<CommandSourceStack> ctx, String raw)
            throws CommandSyntaxException {
        if (raw == null || raw.isBlank() || HERE.equalsIgnoreCase(raw)) {
            if (ctx.getSource().getEntity() == null) {
                throw NO_COMMUNITY.create();
            }
            return CommunityResolver.resolveAround(ctx.getSource().getEntity())
                    .orElseThrow(NO_COMMUNITY::create);
        }
        return CommunityKey.tryParse(raw).orElseThrow(BAD_COMMUNITY::create);
    }

    /** Unused today, kept so the "no record" error has one canonical construction site. */
    static CommandSyntaxException noRecord() {
        return NO_RECORD.create();
    }

    /** Player-facing village name (§12.3): live MCA name first, cached name next, fallback last. */
    private static Component communityLabel(MinecraftServer server, @Nullable UUID playerId,
                                            CommunityKey community, long gameTime) {
        return ReputationService.communityMetadata(server, playerId, community, gameTime)
                .displayName(community);
    }
}
