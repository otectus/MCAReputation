package dev.otectus.mcareputation.client;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.otectus.mcareputation.McaReputationConfig;
import dev.otectus.mcareputation.api.VillagerOpinion;
import dev.otectus.mcareputation.incident.IncidentVisibility;
import dev.otectus.mcareputation.network.ReputationNetwork;
import dev.otectus.mcareputation.network.SnapshotPaging;
import dev.otectus.mcareputation.reputation.ReputationMath;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import org.jetbrains.annotations.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The standalone standing screen (spec §28.2).
 *
 * <p>This is the guaranteed path to a player's standing: it works with no MCA: Quests and no MCA:
 * Conversations installed, reached from the Standing button on MCA's interaction screen or from the
 * keybind. Quests' Journal links here rather than drawing its own version, so the two can never
 * disagree.
 *
 * <p>Everything drawn comes from {@link ClientReputationData}, which is server-supplied. With no
 * snapshot the screen says so; it never invents a number to fill the space (§35.1).
 *
 * <p>The detailed community and the community list are <b>not the same set</b>. The server may detail
 * a village the player has no record for -- the one they are standing in, or the villager they just
 * looked at -- and the list carries only communities with a record. {@link SelectorMath} owns both
 * consequences: whether the selector has anywhere to go, and where a cycle lands from a selection
 * that is not in the list.
 *
 * <h2>Presentation</h2>
 *
 * <p>§28.2 asks for MCA's visual language rather than a visually unrelated menu, so the frame, the
 * ledger's well, the progress bar and the scroller are all drawn from {@link GuiTextures} in
 * vanilla's container idiom, and the text uses vanilla's two label colours (see {@link GuiPalette}).
 * The player reaches this screen one click from MCA's own interaction screen; it should look like
 * the same game.
 *
 * <h2>Small GUI scales</h2>
 *
 * <p>§28.2 requires no clipping, wrapped text, a scrolling list, reachable buttons, and at most one
 * nested modal at small sizes. The layout is therefore computed from the actual screen dimensions
 * rather than from constants: the panel shrinks to fit, deed text wraps to the panel width, and the
 * list is scissored and scrollable so its content never escapes its box.
 *
 * <h2>Laid out once, drawn many times</h2>
 *
 * <p>The header lines and the deed rows are wrapped in {@link #init()} and stored, not re-measured
 * on every frame. That is not only cheaper: it is the only way the drawn height and the height the
 * scrollbar is scaled against cannot drift apart, which they previously could, because measuring
 * and drawing were two separate walks over the same data.
 */
public final class ReputationScreen extends Screen {

    private static final int MAX_PANEL_WIDTH = 300;
    private static final int MIN_PANEL_WIDTH = 160;
    private static final int PADDING = 8;
    private static final int LINE = 10;

    /** Vanilla's container-title inset, so the village name sits where a chest's label does. */
    private static final int HEADER_TOP = 6;
    private static final int NAME_GAP = LINE + 2;
    private static final int TIER_GAP = LINE + 3;
    /** The progress track, its caption, and a little air below. */
    private static final int PROGRESS_GAP = GuiTextures.PROGRESS_HEIGHT + 1 + LINE + 2;
    /** Rule, ledger label, and the gaps around them, between the header and the well. */
    private static final int LABEL_BLOCK = GuiTextures.RULE_HEIGHT + 3 + LINE + 2;

    /** Height reserved at the foot of the panel for the button strip. */
    private static final int FOOTER_HEIGHT = 26;
    private static final int BUTTON_HEIGHT = 18;
    private static final int ARROW_WIDTH = 20;
    private static final int ARROW_GAP = 2;
    /** The page arrows are narrower than the village arrows: they share one footer row. */
    private static final int PAGE_ARROW_WIDTH = 12;
    /** Air between the two arrow pairs, and between the arrows and the footer label. */
    private static final int FOOTER_GAP = 6;

    /**
     * The scroller channel, reserved beside the ledger whether or not it overflows.
     *
     * <p>Reserving it conditionally would be circular — the wrap width would depend on the wrap —
     * and the measured and drawn heights would disagree for exactly the lists that sit on the
     * boundary. Vanilla reserves it unconditionally for the same reason.
     */
    private static final int SCROLL_CHANNEL = GuiTextures.GROOVE_WIDTH;

    /** The smallest well that can still show one line of text without clipping it (§28.2). */
    private static final int MIN_WELL_HEIGHT = LINE + 6;

    /** A laid-out header line; a {@code null} text is where the progress bar goes. */
    private record HeaderLine(@Nullable FormattedCharSequence text, int colour, int height) {
    }

    /** A laid-out deed: its wrapped description, and the one meta line beneath it. */
    private record DeedLine(List<FormattedCharSequence> body, FormattedCharSequence meta) {
        int height() {
            return body.size() * LINE + LINE;
        }
    }

    @Nullable
    private final Screen parent;

    private final List<HeaderLine> headerLines = new ArrayList<>();
    private final List<DeedLine> deedLines = new ArrayList<>();

    /**
     * The profile block, laid out at the top of the scrollable well rather than in the header.
     *
     * <p>§18.1 asks for one compact expansion and for secondary explanations to move into scrollable
     * content "before they crowd out the existing screen". The header therefore keeps only the two
     * lines a player reads at a glance — how well known they are, and what for — and everything
     * else lives here, where it competes with the deed list for scroll rather than with the deed list
     * for the panel. At a punishing GUI scale the well shrinks and this scrolls; the header lines do
     * not, which is why only two of them are allowed up there.
     */
    private final List<FormattedCharSequence> profileNotes = new ArrayList<>();
    private final List<DeedLine> profileRows = new ArrayList<>();

    /**
     * The "nothing here yet" ledger message, laid out rather than measured at draw time.
     *
     * <p>It used to be wrapped inside {@code renderDeeds} and given the whole well, on the reasoning
     * that an empty list reserves no scroller. With a profile block above it the well can now scroll
     * while the ledger is empty, so the message is laid out with everything else and at the same width
     * — which is also the only way the drawn height and the scrolled height stay the same number.
     */
    private final List<FormattedCharSequence> emptyLedgerLines = new ArrayList<>();

    @Nullable
    private FormattedCharSequence truncationNote;

    private int panelLeft;
    private int panelTop;
    private int panelWidth;
    private int panelHeight;
    private int headerTop;
    private int headerBottom;
    private int wellLeft;
    private int wellRight;
    private int wellTop;
    private int wellBottom;
    private boolean hasWell;
    private int listTop;
    private int listBottom;
    private int deedLeft;
    private int deedWidth;
    private int grooveX;
    private double scroll;
    private int contentHeight;
    private int selectedCommunityIndex;
    private int footerTextLeft;
    private int footerTextRight;
    /**
     * True from the moment the player asks for another village or another page until the reply lands.
     *
     * <p>The villager's opinion belongs to the community it was sent with. While a different one is
     * being asked for, the cached opinion describes the previous selection, so it is not drawn —
     * "selecting another community clears the contextual opinion" (§5 F16 row 4).
     *
     * <p>0.6.0's profile panes are selection-scoped for exactly the same reason and are suppressed by
     * the same flag. §18.2 puts it plainly: a profile query error must not show the previous
     * villager's or village's answer. {@link SnapshotIdentity} is the other half of this — it rejects
     * a late reply outright, while this covers the interval before any reply has landed.
     */
    private boolean selectionStale;
    private boolean requestedOnce;
    private boolean draggingScroll;
    private double dragOffset;

    /**
     * Opening the screen collapses the profile expansion (§18.1 asks for one compact expansion,
     * not a dossier).
     *
     * <p>The reset lives here rather than in {@link #init()} because the constructor runs exactly
     * once per open, while {@code init()} re-runs on every {@code rebuildWidgets()} — a page turn,
     * a snapshot refresh, the toggle itself — and on a window resize, all of which must keep a pane
     * the player just opened. The expansion state is held in {@link ClientReputationData} for that
     * same reason, so those rebuilds do not lose it.
     */
    public ReputationScreen(@Nullable Screen parent) {
        super(Component.translatable("mcareputation.screen.title"));
        this.parent = parent;
        ClientReputationData.collapseProfile();
    }

    @Override
    protected void init() {
        int bannerAllowance = height >= 232 ? 14 : 0;
        panelWidth = Math.max(MIN_PANEL_WIDTH, Math.min(MAX_PANEL_WIDTH, width - 2 * PADDING));
        panelHeight = Math.min(height - 2 * PADDING - bannerAllowance, 212);
        panelLeft = (width - panelWidth) / 2;
        panelTop = (height - panelHeight) / 2 + bannerAllowance / 2;
        headerTop = panelTop >= 14 ? 16 : HEADER_TOP;

        Optional<ReputationNetwork.SelectedDetail> detail = ClientReputationData.selected();
        syncSelectedIndex();

        int textWidth = panelWidth - 2 * PADDING;
        headerLines.clear();
        detail.ifPresent(selected -> layoutHeader(selected, textWidth));
        headerBottom = panelTop + headerTop;
        for (HeaderLine line : headerLines) {
            headerBottom += line.height();
        }

        wellLeft = panelLeft + 6;
        wellRight = panelLeft + panelWidth - 6;
        wellBottom = panelTop + panelHeight - FOOTER_HEIGHT;
        // The well takes what is left below the header, but never so little that a line of text
        // would be clipped: at punishing GUI scales it climbs into the header instead (§28.2).
        wellTop = Math.max(panelTop + headerTop,
                Math.min(headerBottom + LABEL_BLOCK, wellBottom - MIN_WELL_HEIGHT));
        hasWell = wellBottom - wellTop >= MIN_WELL_HEIGHT;
        listTop = wellTop + 2;
        listBottom = wellBottom - 2;
        grooveX = wellRight - 1 - SCROLL_CHANNEL;
        deedLeft = wellLeft + 3;
        deedWidth = Math.max(1, grooveX - 3 - deedLeft);

        // Content is measured here — not lazily during render — so a wheel event that arrives before
        // the first paint clamps against the real height, and stale scroll is clamped on refresh.
        deedLines.clear();
        profileNotes.clear();
        profileRows.clear();
        emptyLedgerLines.clear();
        truncationNote = null;
        layoutProfile();
        detail.ifPresent(this::layoutDeeds);
        contentHeight = 0;
        contentHeight += profileNotes.size() * LINE;
        for (DeedLine row : profileRows) {
            contentHeight += row.height() + 3;
        }
        if (!profileNotes.isEmpty() || !profileRows.isEmpty()) {
            contentHeight += 3; // the gap between the profile block and the ledger
        }
        for (DeedLine deed : deedLines) {
            contentHeight += deed.height() + 3;
        }
        contentHeight += emptyLedgerLines.size() * LINE;
        if (truncationNote != null) {
            contentHeight += LINE + 3;
        }
        scroll = ScrollMath.clampScroll(scroll, contentHeight, listBottom - listTop);

        List<ReputationNetwork.CommunitySummary> communities = ClientReputationData.communities();
        int arrowY = panelTop + panelHeight - 22;
        int cursorX = panelLeft + PADDING;
        if (canCycleCommunities()) {
            addRenderableWidget(SpriteButton.arrow(cursorX, arrowY,
                    ARROW_WIDTH, BUTTON_HEIGHT,
                    Component.translatable("mcareputation.screen.previous_community"), true,
                    button -> cycleCommunity(-1)));
            addRenderableWidget(SpriteButton.arrow(cursorX + ARROW_WIDTH + ARROW_GAP,
                    arrowY, ARROW_WIDTH, BUTTON_HEIGHT,
                    Component.translatable("mcareputation.screen.next_community"), false,
                    button -> cycleCommunity(1)));
            cursorX += 2 * ARROW_WIDTH + ARROW_GAP + FOOTER_GAP;
        }
        // The page arrows appear only when there is a second page, in the same row and in the same
        // order as the village arrows, so tab order runs left to right across the footer.
        if (canTurnPages()) {
            addRenderableWidget(SpriteButton.arrow(cursorX, arrowY,
                    PAGE_ARROW_WIDTH, BUTTON_HEIGHT,
                    Component.translatable("mcareputation.screen.previous_page"), true,
                    button -> turnPage(-1)));
            addRenderableWidget(SpriteButton.arrow(cursorX + PAGE_ARROW_WIDTH + ARROW_GAP,
                    arrowY, PAGE_ARROW_WIDTH, BUTTON_HEIGHT,
                    Component.translatable("mcareputation.screen.next_page"), false,
                    button -> turnPage(1)));
            cursorX += 2 * PAGE_ARROW_WIDTH + ARROW_GAP + FOOTER_GAP;
        }
        footerTextLeft = cursorX;

        int closeWidth = Math.min(80, panelWidth / 3);
        int closeLeft = panelLeft + panelWidth - PADDING - closeWidth;
        footerTextRight = closeLeft - 4;

        // The one expansion §18.1 allows, as a real button rather than a clickable line: a button is
        // reachable by keyboard and read by a narrator, and both are §28.2 requirements. It is drawn
        // only when there is something behind it and room for it; at a punishing GUI scale the arrows
        // and Done win, and no control at all beats one drawn over another.
        if (!selectionStale && ProfilePresentation.hasDetails(ClientReputationData.profile())) {
            Component label = ProfilePresentation.detailsToggle(ClientReputationData.profileExpanded());
            int toggleWidth = Math.min(100, font.width(label) + 22);
            if (footerTextRight - cursorX >= toggleWidth + FOOTER_GAP) {
                addRenderableWidget(StonebornButton.withIcon(cursorX, arrowY, toggleWidth, BUTTON_HEIGHT,
                        label, GuiTextures.Icon.QUILL, null, button -> toggleDetails()));
                cursorX += toggleWidth + FOOTER_GAP;
                footerTextLeft = cursorX;
            }
        }
        addRenderableWidget(StonebornButton.plain(closeLeft, panelTop + panelHeight - 22, closeWidth,
                BUTTON_HEIGHT, CommonComponentsCompat.done(), button -> onClose()));

        // Once per screen open, not once per rebuild: an empty reply rebuilds the widgets, and asking
        // again from every rebuild turned "you have no standing anywhere" into an endless poll. Only
        // when nothing at all is cached: a server-pushed open for a village the player has no record
        // with arrives as a selection and an empty list, and an unnamed request would replace that
        // selection with the unprompted one.
        if (!requestedOnce && communities.isEmpty() && detail.isEmpty()
                && !ClientReputationData.awaitingSnapshot()) {
            requestedOnce = true;
            ClientReputationData.request(0, Optional.empty());
        }
    }

    @Override
    public void tick() {
        // Flushes any request parked behind the client-side cooldown (see RequestThrottle).
        ClientReputationData.tickRequests();
    }

    /**
     * Keeps the selector index pointing at whatever the server actually sent as selected, or at
     * {@link SelectorMath#NOT_IN_LIST} when the selection is a community the player has no record for.
     *
     * <p>That case is real and used to be silently rounded to index {@code 0}: the server details the
     * village you are standing in even when you are a stranger there, and that community is not one of
     * the summaries. Pretending it was the first summary made the arrows skip an entry and made
     * {@link #canCycleCommunities()} answer the wrong question.
     */
    private void syncSelectedIndex() {
        Optional<ReputationNetwork.SelectedDetail> detail = ClientReputationData.selected();
        List<ReputationNetwork.CommunitySummary> communities = ClientReputationData.communities();
        selectedCommunityIndex = SelectorMath.NOT_IN_LIST;
        if (detail.isPresent()) {
            for (int i = 0; i < communities.size(); i++) {
                if (communities.get(i).key().equals(detail.get().key())) {
                    selectedCommunityIndex = i;
                    return;
                }
            }
        }
    }

    /** True when there is somewhere else to go — including back from an off-list selection. */
    private boolean canCycleCommunities() {
        return SelectorMath.canCycle(ClientReputationData.communities().size(),
                selectedCommunityIndex != SelectorMath.NOT_IN_LIST);
    }

    /** True when the player's communities fill more than one page of the summary list. */
    private boolean canTurnPages() {
        return SnapshotPaging.hasMultiplePages(ClientReputationData.pageCount());
    }

    private void cycleCommunity(int direction) {
        List<ReputationNetwork.CommunitySummary> communities = ClientReputationData.communities();
        if (communities.isEmpty()) {
            return;
        }
        selectedCommunityIndex =
                SelectorMath.nextIndex(communities.size(), selectedCommunityIndex, direction);
        scroll = 0;
        selectionStale = true;
        ClientReputationData.requestSelected(communities.get(selectedCommunityIndex).key());
    }

    /**
     * Asks for another page of the community list.
     *
     * <p>The selection is deliberately untouched: the reply carries the same selected community's
     * detail whichever page it lists, so a page turn moves the list under the selection rather than
     * moving the selection (DIAGNOSIS.md §2 hop 7b).
     */
    private void turnPage(int direction) {
        int next = SnapshotPaging.nextPage(ClientReputationData.page(),
                ClientReputationData.pageCount(), direction);
        if (next == ClientReputationData.page()) {
            return;
        }
        selectionStale = true;
        ClientReputationData.requestPage(next);
    }

    /**
     * Opens or closes the profile details expansion.
     *
     * <p>No request goes out: the details arrived with the snapshot already, bounded to eight entries
     * (§18.3). Expanding is a layout change, and §18.3's "do not poll every player or villager
     * continuously" rules out asking the server for something it has already sent.
     */
    private void toggleDetails() {
        ClientReputationData.toggleProfileExpanded();
        scroll = 0;
        rebuildWidgets();
    }

    /** Called when a fresh snapshot lands, so the layout follows the new content. */
    void onDataRefreshed() {
        selectionStale = false;
        syncSelectedIndex();
        rebuildWidgets();
    }

    // ---------------------------------------------------------------- layout

    /** Wraps the header once, in the order it is drawn. {@link #renderHeader} walks this list. */
    private void layoutHeader(ReputationNetwork.SelectedDetail detail, int textWidth) {
        Component communityName = detail.name().isEmpty()
                ? Component.translatable("mcareputation.community.unnamed", detail.key().villageId())
                : Component.literal(detail.name());
        headerLines.add(new HeaderLine(
                communityName.copy().withStyle(ChatFormatting.BOLD).getVisualOrderText(),
                GuiPalette.TITLE_GOLD, NAME_GAP));

        // The dimension only earns a line when it is not the overworld, where it would be noise.
        String dimension = detail.key().dimension().toString();
        if (!"minecraft:overworld".equals(dimension)) {
            headerLines.add(new HeaderLine(Component.literal(dimension).getVisualOrderText(),
                    GuiPalette.PANEL_MUTED, LINE));
        }

        Component tierLine = McaReputationConfig.showExactScore()
                ? Component.translatable("mcareputation.screen.tier_with_score", detail.tierName(),
                        detail.score())
                : Component.translatable("mcareputation.screen.tier", detail.tierName());
        headerLines.add(new HeaderLine(tierLine.getVisualOrderText(), GuiPalette.PANEL_TEXT, TIER_GAP));

        // The tier's authored description — one quiet line of what this standing means here.
        if (detail.tierDescription().isPresent()) {
            List<FormattedCharSequence> description =
                    font.split(detail.tierDescription().get(), textWidth);
            headerLines.add(new HeaderLine(description.isEmpty() ? null : description.get(0),
                    GuiPalette.PANEL_MUTED, LINE));
        }

        // What the one villager the player is looking at makes of them, when the server sent it --
        // and which village that view is about, so it cannot be read as a general opinion.
        boolean showOpinion = McaReputationConfig.showVillagerOpinion() && !selectionStale;
        opinionLine(detail.opinion(), showOpinion).ifPresent(line -> {
            headerLines.add(new HeaderLine(line.getVisualOrderText(), GuiPalette.PANEL_MUTED, LINE));
            relationshipLine(detail.opinion(), showOpinion, communityName).ifPresent(relationship ->
                    headerLines.add(new HeaderLine(relationship.getVisualOrderText(),
                            GuiPalette.PANEL_MUTED, LINE)));
        });

        // The two lines §18.1 puts in the concise default: how well known the player is here, and
        // what for. Both are suppressed while another selection is being fetched, because they
        // describe the village the last reply was about (§18.2).
        if (!selectionStale) {
            Optional<ReputationNetwork.ProfileSummary> profile = detail.profile();
            if (ProfilePresentation.drawable(profile)) {
                ProfilePresentation.recognitionLine(profile.get(),
                                McaReputationConfig.showRecognition(),
                                McaReputationConfig.showExactProfileValues())
                        .ifPresent(line -> headerLines.add(new HeaderLine(
                                line.getVisualOrderText(), GuiPalette.PANEL_TEXT, LINE)));
                ProfilePresentation.knownForLine(profile.get(), McaReputationConfig.showKnownFor())
                        .ifPresent(line -> {
                            List<FormattedCharSequence> wrapped = font.split(line, textWidth);
                            if (!wrapped.isEmpty()) {
                                headerLines.add(new HeaderLine(wrapped.get(0), GuiPalette.PANEL_TEXT, LINE));
                            }
                        });
            }
        }

        headerLines.add(new HeaderLine(null, 0, PROGRESS_GAP));

        if (!detail.titles().isEmpty() || !ClientReputationData.globalTitles().isEmpty()) {
            Component titles = titleLine(detail.titles(), ClientReputationData.globalTitles());
            List<FormattedCharSequence> lines = font.split(titles, textWidth);
            for (int i = 0; i < Math.min(2, lines.size()); i++) {
                headerLines.add(new HeaderLine(lines.get(i), GuiPalette.PANEL_TEXT, LINE));
            }
        }
    }

    /**
     * The villager's own view of the player, or nothing at all.
     *
     * <p>Pure and static so the two ways it disappears — the player turned it off, or the server sent
     * no opinion because the screen was not opened from a villager — are checkable without a screen.
     * A villager who has heard nothing still gets a line: "nobody here knows you" is an answer.
     */
    static Optional<Component> opinionLine(Optional<ReputationNetwork.OpinionSummary> opinion,
                                           boolean show) {
        if (!show || opinion.isEmpty()) {
            return Optional.empty();
        }
        ReputationNetwork.OpinionSummary summary = opinion.get();
        if (summary.basis() == VillagerOpinion.OpinionBasis.NONE) {
            return Optional.of(Component.translatable("mcareputation.screen.opinion.none",
                    summary.villagerName()));
        }
        return Optional.of(Component.translatable("mcareputation.screen.opinion", summary.villagerName(),
                summary.tierName(), Component.translatable(summary.basis().translationKey())));
    }

    /**
     * Which community the opinion above is an opinion about.
     *
     * <p>A villager's view is of the player's standing in <em>one</em> village, and the screen can be
     * showing another one's detail. Naming the community turns an unqualified sentence into a
     * checkable one; the line disappears with the opinion it belongs to.
     */
    static Optional<Component> relationshipLine(Optional<ReputationNetwork.OpinionSummary> opinion,
                                                boolean show, Component communityName) {
        if (!show || opinion.isEmpty()
                || opinion.get().basis() == VillagerOpinion.OpinionBasis.NONE) {
            return Optional.empty();
        }
        return Optional.of(Component.translatable("mcareputation.screen.opinion.relationship",
                opinion.get().villagerName(), communityName));
    }

    /** Titles arrive from the server already resolved (§27.3); the client only joins them. */
    private Component titleLine(List<Component> villageTitles, List<Component> globalTitles) {
        var builder = Component.translatable("mcareputation.screen.titles").copy()
                .append(Component.literal(" "));
        List<Component> all = new ArrayList<>(villageTitles);
        globalTitles.forEach(title -> {
            if (!all.contains(title)) {
                all.add(title);
            }
        });
        for (int i = 0; i < all.size(); i++) {
            if (i > 0) {
                builder.append(Component.literal(", "));
            }
            builder.append(all.get(i));
        }
        return builder;
    }

    /**
     * Wraps the profile block once: the honest state line, what the villager in front of the player
     * knows them for, and — when the expansion is open — one row per facet.
     *
     * <p>Nothing here is drawn when the selection is being refetched or when the feature is switched
     * off. Everything that is drawn came from the server in the same reply as the standing beside it,
     * so the two cannot describe different moments.
     */
    private void layoutProfile() {
        Optional<ReputationNetwork.SelectedDetail> selected = ClientReputationData.selected();
        if (selected.isEmpty() || selectionStale) {
            return;
        }
        Optional<ReputationNetwork.ProfileSummary> profile = selected.get().profile();
        if (!ProfilePresentation.drawable(profile)) {
            return;
        }
        int width = Math.max(1, wellRight - 3 - deedLeft);
        ProfilePresentation.stateLine(profile.get())
                .ifPresent(line -> note(line, width));

        boolean showObserver = McaReputationConfig.showObserverProfile();
        Optional<ReputationNetwork.VillagerProfileSummary> observer = selected.get().villagerProfile();
        ProfilePresentation.observerLine(observer, showObserver).ifPresent(line -> note(line, width));
        ProfilePresentation.observerKnowledgeLine(observer, showObserver)
                .ifPresent(line -> note(line, width));
        ProfilePresentation.observerAdjustmentLine(observer, showObserver,
                        McaReputationConfig.showExactProfileValues())
                .ifPresent(line -> note(line, width));

        if (!ClientReputationData.profileExpanded()) {
            return;
        }
        boolean showExact = McaReputationConfig.showExactProfileValues();
        for (ReputationNetwork.FacetSummary facet : profile.get().details()) {
            profileRows.add(new DeedLine(font.split(ProfilePresentation.facetLine(facet), deedWidth),
                    ProfilePresentation.facetMeta(facet, showExact).getVisualOrderText()));
        }
    }

    /** One wrapped note line in the profile block; every wrapped line counts toward the scroll. */
    private void note(Component line, int width) {
        profileNotes.addAll(font.split(line, width));
    }

    /** Wraps the ledger once. {@link #renderDeeds} walks this list at the same row heights. */
    private void layoutDeeds(ReputationNetwork.SelectedDetail detail) {
        for (ReputationNetwork.IncidentSummary incident : detail.incidents()) {
            deedLines.add(new DeedLine(font.split(incident.display(), deedWidth),
                    metaLine(incident).getVisualOrderText()));
        }
        if (detail.incidents().size() < detail.totalIncidents()) {
            // §27.3 bounds the packet; the player must be able to tell "that's all" from "that's
            // all that fits" — a silently truncated ledger reads as a shorter life than they led.
            truncationNote = Component.translatable("mcareputation.screen.deeds_truncated",
                    detail.incidents().size(), detail.totalIncidents()).getVisualOrderText();
        }
        if (deedLines.isEmpty() && truncationNote == null) {
            emptyLedgerLines.addAll(font.split(
                    Component.translatable("mcareputation.screen.no_deeds"), deedWidth));
        }
    }

    /** The meta line carries sign and words, never colour alone (§28.4). */
    static Component metaLine(ReputationNetwork.IncidentSummary incident) {
        Component meta = Component.translatable("mcareputation.age." + ageBucket(incident.ageTicks()));
        // Who this deed was ever known to. A private record that counts for nothing must not read
        // like something the whole village saw (§5 F16 row 2).
        meta = appendMeta(meta, Component.translatable(visibilityKey(incident.visibility())));
        if (!"active".equals(incident.status())) {
            meta = appendMeta(meta, Component.translatable("mcareputation.status." + incident.status()));
        }
        if (McaReputationConfig.showIncidentDeltas()
                && (incident.contribution() != 0 || incident.baseDelta() != 0)) {
            meta = appendMeta(meta, contributionText(incident));
        }
        if (incident.pinned()) {
            meta = appendMeta(meta, Component.translatable("mcareputation.screen.pinned"));
        }
        return meta;
    }

    private static Component appendMeta(Component meta, Component part) {
        return meta.copy().append(Component.literal(" · ")).append(part);
    }

    /**
     * What this deed counts for, and what it counted for when it happened.
     *
     * <p>Equal figures print once. When they differ the original is shown beside the current one with
     * the reason it moved, so a deed that was made right, was replaced by a later one, or has simply
     * faded is never presented as the fresh full penalty it no longer is (§5 F16 row 1).
     */
    static Component contributionText(ReputationNetwork.IncidentSummary incident) {
        if (incident.contribution() == incident.baseDelta()) {
            return Component.literal(signed(incident.contribution()));
        }
        Component changed = Component.translatable("mcareputation.screen.contribution_changed",
                signed(incident.baseDelta()), signed(incident.contribution()));
        return settlementKey(incident)
                .<Component>map(key -> changed.copy().append(Component.literal(" "))
                        .append(Component.translatable(key)))
                .orElse(changed);
    }

    /** Shared with {@link ProfilePresentation}: one rendering of a signed figure, not two. */
    static String signed(int value) {
        return value > 0 ? "+" + value : Integer.toString(value);
    }

    /** Why the current contribution is not the original one, in one word. */
    static Optional<String> settlementKey(ReputationNetwork.IncidentSummary incident) {
        if (incident.superseded()) {
            return Optional.of("mcareputation.incident.superseded");
        }
        if (!"active".equals(incident.status())) {
            return Optional.of("mcareputation.screen.resolved");
        }
        return incident.decays() ? Optional.of("mcareputation.screen.faded") : Optional.empty();
    }

    /**
     * The plain audience word: private, witnessed, or the whole village.
     *
     * <p>Spelled out rather than concatenated from the enum name, so {@code LangParityTest} can see
     * all three keys in both directions instead of having to trust a prefix.
     */
    static String visibilityKey(IncidentVisibility visibility) {
        return switch (visibility.effective()) {
            case PRIVATE -> "mcareputation.screen.visibility.private";
            case WITNESSED -> "mcareputation.screen.visibility.witnessed";
            default -> "mcareputation.screen.visibility.village";
        };
    }

    /** Coarse age buckets keep the list readable and avoid pretending to a precision nobody needs. */
    private static String ageBucket(long ageTicks) {
        long days = ageTicks / 24000L;
        if (days <= 0) {
            return "today";
        }
        if (days == 1) {
            return "yesterday";
        }
        return days < 7 ? "days" : "long_ago";
    }

    // ---------------------------------------------------------------- render

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // Screen.render() in 1.21.1 runs renderBackground() (and its blur pass) before drawing
        // widgets, which would blur over the panel drawn below. Draw our dimmed backdrop and
        // widgets directly instead of via super.render().
        GuiTextures.backdropDim(graphics, width, height);
        GuiTextures.panel(graphics, panelLeft, panelTop, panelWidth, panelHeight);
        if (panelTop >= 14) {
            GuiTextures.titleBanner(graphics, font, panelLeft + panelWidth / 2, panelTop - 10,
                    panelWidth - 28, title, GuiTextures.Icon.LAUREL);
        }
        RenderSystem.disableBlend();

        Optional<ReputationNetwork.SelectedDetail> detail = ClientReputationData.selected();
        if (detail.isEmpty()) {
            renderEmptyState(graphics);
            renderWidgets(graphics, mouseX, mouseY, partialTick);
            return;
        }
        renderHeader(graphics, detail.get());
        renderDeeds(graphics);
        renderFooter(graphics);
        renderWidgets(graphics, mouseX, mouseY, partialTick);
    }

    /** The widget half of {@link net.minecraft.client.gui.screens.Screen#render}, without its background pass. */
    private void renderWidgets(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        for (Renderable renderable : renderables) {
            renderable.render(graphics, mouseX, mouseY, partialTick);
        }
    }

    private void renderEmptyState(GuiGraphics graphics) {
        Component message = ClientReputationData.awaitingSnapshot()
                ? Component.translatable("mcareputation.screen.loading")
                : Component.translatable("mcareputation.screen.no_community");
        int textWidth = panelWidth - 2 * PADDING;
        List<FormattedCharSequence> lines = font.split(message, textWidth);
        int y = panelTop + panelHeight / 2 - (lines.size() * LINE) / 2;
        for (FormattedCharSequence line : lines) {
            graphics.drawString(font, line, panelLeft + PADDING, y, GuiPalette.PANEL_MUTED, true);
            y += LINE;
        }
    }

    private void renderHeader(GuiGraphics graphics, ReputationNetwork.SelectedDetail detail) {
        int x = panelLeft + PADDING;
        int y = panelTop + headerTop;
        for (HeaderLine line : headerLines) {
            if (line.text() == null) {
                renderProgress(graphics, detail, x, y, panelWidth - 2 * PADDING);
            } else {
                graphics.drawString(font, line.text(), x, y, line.colour(), true);
            }
            y += line.height();
        }
    }

    private void renderProgress(GuiGraphics graphics, ReputationNetwork.SelectedDetail detail,
                                int x, int y, int barWidth) {
        boolean atTop = detail.nextTierId().isEmpty();
        float progress = atTop ? 1.0f
                : ReputationMath.progress(detail.score(), detail.tierThreshold(), detail.nextThreshold());
        GuiTextures.progressTrack(graphics, x, y, barWidth);
        GuiTextures.progressFill(graphics, x + 1, y + 1, Math.round((barWidth - 2) * progress));

        Component caption;
        if (atTop) {
            caption = Component.translatable("mcareputation.screen.progress_max");
        } else if (McaReputationConfig.showExactScore()) {
            caption = Component.translatable("mcareputation.screen.progress",
                    Math.max(0, detail.nextThreshold() - detail.score()),
                    detail.nextTierName().orElse(Component.empty()));
        } else {
            caption = Component.translatable("mcareputation.screen.progress_vague",
                    detail.nextTierName().orElse(Component.empty()));
        }
        graphics.drawString(font, caption, x, y + GuiTextures.PROGRESS_HEIGHT + 1,
                GuiPalette.PANEL_MUTED, true);
    }

    private void renderDeeds(GuiGraphics graphics) {
        // Hung off the well rather than the header, so they travel with it — and dropped outright
        // when the well has had to climb into the space they would occupy. A ledger with no heading
        // is a smaller loss at a punishing GUI scale than a heading written over the tier line.
        if (wellTop - LABEL_BLOCK >= headerBottom) {
            GuiTextures.separator(graphics, panelLeft + PADDING, wellTop - LABEL_BLOCK,
                    panelWidth - 2 * PADDING);
            GuiTextures.icon(graphics, GuiTextures.Icon.LEDGER, panelLeft + PADDING, wellTop - LINE - 2, 10);
            graphics.drawString(font, Component.translatable("mcareputation.screen.deeds"),
                    panelLeft + PADDING + 13, wellTop - LINE - 1, GuiPalette.TITLE_GOLD, true);
        }

        if (!hasWell) {
            return;
        }
        GuiTextures.well(graphics, wellLeft, wellTop, wellRight - wellLeft, wellBottom - wellTop);

        // Scissor to the list box so a long ledger can never draw over the header or the buttons,
        // however small the GUI scale is. Everything scrollable is drawn inside it, in the order it
        // was laid out: the profile block, then the ledger — measured height and drawn height are the
        // same walk over the same lists.
        graphics.enableScissor(wellLeft + 1, listTop, wellRight - 1, listBottom);
        int y = listTop - (int) scroll;
        for (FormattedCharSequence note : profileNotes) {
            graphics.drawString(font, note, deedLeft, y, GuiPalette.TEXT_MUTED, false);
            y += LINE;
        }
        for (DeedLine row : profileRows) {
            y = renderRow(graphics, row, y);
        }
        if (!profileNotes.isEmpty() || !profileRows.isEmpty()) {
            y += 3;
        }
        for (DeedLine deed : deedLines) {
            y = renderRow(graphics, deed, y);
        }
        for (FormattedCharSequence line : emptyLedgerLines) {
            graphics.drawString(font, line, deedLeft, y, GuiPalette.TEXT_MUTED, false);
            y += LINE;
        }
        if (truncationNote != null) {
            graphics.drawString(font, truncationNote, deedLeft, y, GuiPalette.TEXT_MUTED, false);
        }
        graphics.disableScissor();

        renderScrollbar(graphics);
    }

    /** One body-plus-meta row, drawn at the height {@link DeedLine#height()} reserved for it. */
    private int renderRow(GuiGraphics graphics, DeedLine row, int y) {
        int used = 0;
        for (FormattedCharSequence line : row.body()) {
            graphics.drawString(font, line, deedLeft, y + used, GuiPalette.TEXT, false);
            used += LINE;
        }
        graphics.drawString(font, row.meta(), deedLeft + 4, y + used, GuiPalette.TEXT_MUTED, false);
        return y + row.height() + 3;
    }

    /**
     * The channel is drawn whenever there is a well, the scroller only when there is somewhere to
     * scroll — which is also what tells the player at a glance that the ledger is complete.
     */
    private void renderScrollbar(GuiGraphics graphics) {
        int trackHeight = listBottom - listTop;
        GuiTextures.scrollGroove(graphics, grooveX, listTop, trackHeight);
        if (contentHeight <= trackHeight) {
            return;
        }
        GuiTextures.scrollThumb(graphics, grooveX + 1,
                listTop + ScrollMath.thumbY(scroll, contentHeight, trackHeight),
                ScrollMath.thumbHeight(contentHeight, trackHeight));
    }

    private void renderFooter(GuiGraphics graphics) {
        List<ReputationNetwork.CommunitySummary> communities = ClientReputationData.communities();
        Component label;
        if (canTurnPages()) {
            // With more than one page the position within the page means little on its own, so the
            // page and the true community count travel with it rather than a silently short list.
            label = Component.translatable("mcareputation.screen.page",
                    ClientReputationData.page() + 1, ClientReputationData.pageCount(),
                    ClientReputationData.totalCommunities());
        } else if (communities.size() > 1 && selectedCommunityIndex != SelectorMath.NOT_IN_LIST) {
            label = Component.translatable("mcareputation.screen.community_index",
                    selectedCommunityIndex + 1, communities.size());
        } else {
            return;
        }
        // Clear of the arrows and of the Done button, measured from their bounds rather than guessed:
        // at a punishing GUI scale there may be no room at all, and no label beats a clipped one.
        int available = footerTextRight - footerTextLeft;
        if (available < LINE) {
            return;
        }
        List<FormattedCharSequence> lines = font.split(label, available);
        if (lines.isEmpty()) {
            return;
        }
        graphics.drawString(font, lines.get(0), footerTextLeft, panelTop + panelHeight - 17,
                GuiPalette.PANEL_MUTED, true);
    }

    // ----------------------------------------------------------------- input

    /**
     * 1.21.1 splits the single scroll delta into horizontal and vertical components. This list only
     * scrolls vertically, so {@code deltaY} is the one that matters and {@code deltaX} is ignored -
     * a horizontal wheel or trackpad swipe must not move the deeds list.
     */
    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double deltaX, double deltaY) {
        if (hasWell && mouseX >= wellLeft && mouseX <= grooveX + SCROLL_CHANNEL
                && mouseY >= listTop && mouseY <= listBottom) {
            scroll = ScrollMath.clampScroll(scroll - deltaY * LINE * 2, contentHeight,
                    listBottom - listTop);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, deltaX, deltaY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int trackHeight = listBottom - listTop;
        if (button == 0 && hasWell && contentHeight > trackHeight
                && mouseX >= grooveX && mouseX < grooveX + SCROLL_CHANNEL
                && mouseY >= listTop && mouseY < listBottom) {
            int thumbHeight = ScrollMath.thumbHeight(contentHeight, trackHeight);
            int thumbTop = listTop + ScrollMath.thumbY(scroll, contentHeight, trackHeight);
            if (mouseY < thumbTop || mouseY >= thumbTop + thumbHeight) {
                // A click on the bare channel takes the scroller to the pointer, as vanilla does.
                scroll = ScrollMath.scrollForThumbTop(mouseY - listTop - thumbHeight / 2.0,
                        contentHeight, trackHeight);
                thumbTop = listTop + ScrollMath.thumbY(scroll, contentHeight, trackHeight);
            }
            dragOffset = mouseY - thumbTop;
            draggingScroll = true;
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (draggingScroll) {
            scroll = ScrollMath.scrollForThumbTop(mouseY - dragOffset - listTop, contentHeight,
                    listBottom - listTop);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0) {
            draggingScroll = false;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public void onClose() {
        // Returning to whatever opened this — MCA's interaction screen, the Journal, or nothing —
        // rather than always closing to the world (§28.2).
        minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** Isolates the one vanilla component name that has moved between versions. */
    private static final class CommonComponentsCompat {
        static Component done() {
            return net.minecraft.network.chat.CommonComponents.GUI_DONE;
        }
    }
}
