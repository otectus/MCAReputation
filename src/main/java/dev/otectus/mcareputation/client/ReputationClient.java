package dev.otectus.mcareputation.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.otectus.mcareputation.McaReputation;
import dev.otectus.mcareputation.McaReputationConfig;
import dev.otectus.mcareputation.compat.McaScreenCompat;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * Client entry points (spec §28.1): the Standing button on MCA's interaction screen, and the keybind.
 *
 * <p>Both are optional conveniences layered on a server-authoritative screen. Neither can produce
 * information the server did not send, and neither is required — a player with the button switched off
 * and the keybind unbound can still be shown the screen by another mod's link, or by an
 * {@code OpenScreenS2C} push from a validated server-side interaction (§29.7).
 *
 * <p>The keybind ships <b>unbound</b> on purpose. A default key in a modpack with dozens of mods is a
 * conflict waiting to happen, and this screen is reachable without it.
 *
 * <p>This class subscribes to the FORGE bus for gameplay handlers. The keybind's MOD-bus registration
 * is in {@link ReputationClientRegistration} so each class declares exactly one bus.
 */
@Mod.EventBusSubscriber(modid = McaReputation.MOD_ID, value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ReputationClient {

    /**
     * The entity the local player most recently right-clicked.
     *
     * <p>This is how the Standing button knows which villager — and therefore which village — the
     * player is looking at, without reading MCA's private screen field. It is a hint the client sends
     * and the server validates (existence, dimension, MCA villager, ≤ 12 blocks) before honouring, so
     * a wrong or stale value costs at most an unhelpful button press (§27.2).
     */
    private static int lastInteractedEntityId;
    private static long lastInteractedAtTick;

    /** 1-tick deduplication state shared by {@code EntityInteractSpecific} and {@code EntityInteract}. */
    private static UUID lastDedupPlayerId;
    private static int lastDedupEntityId;
    private static InteractionHand lastDedupHand;
    private static long lastDedupTick = Long.MIN_VALUE;
    private static final long DEDUP_WINDOW_TICKS = 1L;

    /** After this long the hint is considered stale and is not sent. */
    private static final long HINT_LIFETIME_TICKS = 200L;

    /** Vertical spacing between stacked corner overlay buttons (XM-010). */
    static final int STACK_GAP_Y = 2;

    private static long clientTick;

    private ReputationClient() {
    }

    // ------------------------------------------------------------------
    // Keybind
    // ------------------------------------------------------------------

    public static final KeyMapping OPEN_REPUTATION = new KeyMapping(
            "key.mcareputation.open",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            InputConstants.UNKNOWN.getValue(), // unbound by default (§28.1)
            "key.categories.mcareputation");

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        clientTick++;
        ClientReputationData.flushChanges();
        while (OPEN_REPUTATION.consumeClick()) {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.player == null || minecraft.screen != null) {
                continue;
            }
            // Opens the known-community index, letting the server preselect wherever the player is.
            ClientReputationData.request(0, Optional.empty());
            minecraft.setScreen(new ReputationScreen(null));
        }
    }

    // ------------------------------------------------------------------
    // Interaction hint
    // ------------------------------------------------------------------

    @SubscribeEvent
    public static void onEntityInteractSpecific(PlayerInteractEvent.EntityInteractSpecific event) {
        if (!event.getEntity().level().isClientSide()) {
            return;
        }
        Entity target = event.getTarget();
        if (target != null) {
            recordInteractionHint(event.getEntity().getUUID(), target.getId(), event.getHand(), clientTick);
        }
    }

    @SubscribeEvent
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (!event.getEntity().level().isClientSide()) {
            return;
        }
        Entity target = event.getTarget();
        if (target != null) {
            recordInteractionHint(event.getEntity().getUUID(), target.getId(), event.getHand(), clientTick);
        }
    }

    /**
     * Records the clicked entity hint once per {@code (player, entity, hand)} click across
     * {@code EntityInteractSpecific} and {@code EntityInteract} within a 1-tick deduplication window.
     *
     * @return true when this click updated the hint; false when suppressed as a duplicate half
     */
    static boolean recordInteractionHint(UUID playerId, int entityId, InteractionHand hand, long tick) {
        if (entityId <= 0) {
            return false;
        }
        long elapsed = tick - lastDedupTick;
        if (elapsed >= 0L && elapsed <= DEDUP_WINDOW_TICKS
                && entityId == lastDedupEntityId
                && hand == lastDedupHand
                && (playerId == null ? lastDedupPlayerId == null : playerId.equals(lastDedupPlayerId))) {
            return false;
        }
        lastDedupPlayerId = playerId;
        lastDedupEntityId = entityId;
        lastDedupHand = hand;
        lastDedupTick = tick;
        lastInteractedEntityId = entityId;
        lastInteractedAtTick = tick;
        return true;
    }

    static int contextEntityIdForTest(long nowTick) {
        return nowTick - lastInteractedAtTick <= HINT_LIFETIME_TICKS ? lastInteractedEntityId : 0;
    }

    static void clearInteractionHint() {
        lastInteractedEntityId = 0;
        lastInteractedAtTick = 0L;
        lastDedupPlayerId = null;
        lastDedupEntityId = 0;
        lastDedupHand = null;
        lastDedupTick = Long.MIN_VALUE;
    }

    private static int contextEntityId() {
        return clientTick - lastInteractedAtTick <= HINT_LIFETIME_TICKS ? lastInteractedEntityId : 0;
    }

    // ------------------------------------------------------------------
    // Standing button on MCA's interaction screen
    // ------------------------------------------------------------------

    /**
     * Adds the Standing button to MCA's villager interaction screen.
     *
     * <p>Uses Forge's screen-init event rather than a mixin, so there is no MCA-internal signature to
     * drift against (§11). MCA's {@code InteractScreen} chains {@code super.render} and
     * {@code super.mouseClicked}, so a vanilla widget added this way renders and responds normally.
     *
     * <p>The button is placed in the corner {@code reputationButtonCorner} names (bottom-left by default since
     * 0.6.3: MCA draws the villager's information in the top-left, which covered it), 4 px from the edges, and its
     * width is clamped to the available space, so it stays reachable at small GUI scales instead of running off the edge.
     */
    @SubscribeEvent
    public static void onScreenInit(ScreenEvent.Init.Post event) {
        if (!McaReputationConfig.showReputationButton()) {
            return;
        }
        Screen screen = event.getScreen();
        if (!McaScreenCompat.isVillagerInteractScreen(screen)) {
            return;
        }
        int buttonWidth = Math.min(70, Math.max(48, screen.width / 6));
        int buttonHeight = 18;
        int margin = 4;
        McaReputationConfig.ButtonCorner corner = McaReputationConfig.reputationButtonCorner();
        int[] at = resolveButtonPosition(corner, screen.width, screen.height,
                buttonWidth, buttonHeight, margin, occupiedWidgetRects(screen, null));
        Button standing = StonebornButton.withIcon(at[0], at[1], buttonWidth, buttonHeight,
                Component.translatable("mcareputation.button.standing"),
                GuiTextures.Icon.LAUREL,
                net.minecraft.client.gui.components.Tooltip.create(
                        Component.translatable("mcareputation.button.standing.tooltip")),
                button -> openFromInteraction(screen));
        event.addListener(standing);
        STANDING_BUTTONS.put(screen, new ButtonLayoutState(standing, screen.children().size(),
                screen.width, screen.height, corner));
    }

    /**
     * Resolves a non-overlapping position near the preferred corner by stacking vertically along the
     * edge ({@code y -= h + 2} upward from bottom corners up to {@code screenHeight / 2}, or downward
     * from top corners), then shifting horizontally ({@code x += w + margin}) before trying the
     * remaining corners (XM-010).
     */
    static int[] resolveButtonPosition(McaReputationConfig.ButtonCorner preferred,
                                       int screenWidth, int screenHeight,
                                       int buttonWidth, int buttonHeight, int margin,
                                       List<int[]> occupiedRects) {
        int[] base = preferred.place(screenWidth, screenHeight, buttonWidth, buttonHeight, margin);
        if (occupiedRects == null || occupiedRects.isEmpty()) {
            return base;
        }
        int stepY = buttonHeight + STACK_GAP_Y;
        int stepX = buttonWidth + margin;
        boolean top = preferred == McaReputationConfig.ButtonCorner.TOP_LEFT
                || preferred == McaReputationConfig.ButtonCorner.TOP_RIGHT;
        boolean left = preferred == McaReputationConfig.ButtonCorner.TOP_LEFT
                || preferred == McaReputationConfig.ButtonCorner.BOTTOM_LEFT;
        int dirY = top ? 1 : -1;
        int dirX = left ? 1 : -1;
        int halfY = screenHeight / 2;

        // Primary vertical stack along the preferred corner edge up to screenHeight / 2.
        for (int y = base[1]; withinVerticalHalf(y, buttonHeight, top, halfY, margin, screenHeight);
             y += dirY * stepY) {
            if (fits(base[0], y, buttonWidth, buttonHeight, screenWidth, screenHeight)
                    && !overlapsAny(base[0], y, buttonWidth, buttonHeight, occupiedRects)) {
                return new int[] {base[0], y};
            }
        }
        // Horizontal shift along the preferred edge if the corner vertical column is crowded.
        for (int col = 1; col <= 2; col++) {
            int x = base[0] + col * dirX * stepX;
            if (!fits(x, base[1], buttonWidth, buttonHeight, screenWidth, screenHeight)) {
                break;
            }
            if (!overlapsAny(x, base[1], buttonWidth, buttonHeight, occupiedRects)) {
                return new int[] {x, base[1]};
            }
        }
        for (McaReputationConfig.ButtonCorner corner : McaReputationConfig.ButtonCorner.values()) {
            if (corner == preferred) {
                continue;
            }
            int[] candidate = corner.place(screenWidth, screenHeight, buttonWidth, buttonHeight, margin);
            if (!overlapsAny(candidate[0], candidate[1], buttonWidth, buttonHeight, occupiedRects)) {
                return candidate;
            }
        }
        return base;
    }

    private static boolean withinVerticalHalf(int y, int buttonHeight, boolean top,
                                              int halfY, int margin, int screenHeight) {
        if (top) {
            return y >= margin && y + buttonHeight <= Math.max(halfY, margin + buttonHeight);
        }
        return y <= screenHeight - margin - buttonHeight && y >= Math.min(halfY, screenHeight - margin - buttonHeight);
    }

    private static boolean fits(int x, int y, int width, int height, int screenWidth, int screenHeight) {
        return x >= 0 && y >= 0 && x + width <= screenWidth && y + height <= screenHeight;
    }

    private static boolean overlapsAny(int x, int y, int width, int height, List<int[]> occupiedRects) {
        for (int[] rect : occupiedRects) {
            if (rect == null || rect.length < 4 || rect[2] <= 0 || rect[3] <= 0) {
                continue;
            }
            if (x < rect[0] + rect[2] && x + width > rect[0]
                    && y < rect[1] + rect[3] && y + height > rect[1]) {
                return true;
            }
        }
        return false;
    }

    private static List<int[]> occupiedWidgetRects(Screen screen, Button exclude) {
        List<int[]> rects = new ArrayList<>();
        for (GuiEventListener child : screen.children()) {
            if (child instanceof AbstractWidget widget && widget != exclude && widget.visible) {
                rects.add(new int[] {widget.getX(), widget.getY(), widget.getWidth(), widget.getHeight()});
            }
        }
        return rects;
    }

    /** Cached layout fingerprint per screen so steady-state rendering allocates nothing (XM-010). */
    static final class ButtonLayoutState {
        final Button button;
        int lastWidgetCount;
        int lastScreenWidth;
        int lastScreenHeight;
        McaReputationConfig.ButtonCorner lastCorner;

        ButtonLayoutState(Button button, int widgetCount, int screenWidth, int screenHeight,
                          McaReputationConfig.ButtonCorner corner) {
            this.button = button;
            this.lastWidgetCount = widgetCount;
            this.lastScreenWidth = screenWidth;
            this.lastScreenHeight = screenHeight;
            this.lastCorner = corner;
        }

        boolean needsRelayout(boolean present, int widgetCount, int screenWidth, int screenHeight,
                              McaReputationConfig.ButtonCorner corner) {
            return !present
                    || widgetCount != lastWidgetCount
                    || screenWidth != lastScreenWidth
                    || screenHeight != lastScreenHeight
                    || corner != lastCorner;
        }

        void markUpdated(int widgetCount, int screenWidth, int screenHeight,
                         McaReputationConfig.ButtonCorner corner) {
            this.lastWidgetCount = widgetCount;
            this.lastScreenWidth = screenWidth;
            this.lastScreenHeight = screenHeight;
            this.lastCorner = corner;
        }
    }

    /**
     * The Standing button placed on each interaction screen, so a widget rebuild or late sibling
     * button injection (e.g. MCA: Crime's Prison button) can be noticed without per-frame allocation.
     *
     * <p>Weak on the screen: a closed screen takes its entry with it, and a resize re-runs
     * {@link #onScreenInit} and replaces the entry.
     */
    private static final Map<Screen, ButtonLayoutState> STANDING_BUTTONS = new WeakHashMap<>();

    /** Vanilla's {@code Screen#addRenderableWidget}, resolved once by SRG name; null once it failed. */
    private static Method addRenderableWidget;
    private static boolean addRenderableWidgetUnavailable;

    /**
     * Keeps the Standing button present and collision-free when MCA rebuilds its widget list or a
     * sibling mod injects a bottom-left button (such as MCA: Crime's Prison button) after our
     * {@code ScreenEvent.Init.Post} listener ran (XM-010).
     *
     * <p>Steady-state rendering performs only a map lookup, membership check, and integer/enum
     * comparison — zero per-frame allocations until the widget list count, dimensions, or corner
     * configuration actually changes.
     */
    @SubscribeEvent
    public static void onScreenRender(ScreenEvent.Render.Pre event) {
        Screen screen = event.getScreen();
        ButtonLayoutState state = STANDING_BUTTONS.get(screen);
        if (state == null || !McaReputationConfig.showReputationButton()) {
            return;
        }
        Button standing = state.button;
        boolean present = screen.children().contains(standing);
        int widgetCount = screen.children().size();
        McaReputationConfig.ButtonCorner corner = McaReputationConfig.reputationButtonCorner();
        if (!state.needsRelayout(present, widgetCount, screen.width, screen.height, corner)) {
            return;
        }
        if (!present && addRenderableWidgetUnavailable) {
            return;
        }
        try {
            int[] at = resolveButtonPosition(corner, screen.width, screen.height,
                    standing.getWidth(), standing.getHeight(), 4,
                    occupiedWidgetRects(screen, standing));
            standing.setX(at[0]);
            standing.setY(at[1]);
            if (!present) {
                if (addRenderableWidget == null) {
                    addRenderableWidget = ObfuscationReflectionHelper.findMethod(Screen.class, "m_142416_",
                            GuiEventListener.class);
                }
                addRenderableWidget.invoke(screen, standing);
            }
            state.markUpdated(screen.children().size(), screen.width, screen.height, corner);
        } catch (Throwable t) {
            addRenderableWidgetUnavailable = true;
            McaReputation.LOGGER.warn("[MCA: Reputation] could not re-add the Standing button after a screen "
                    + "rebuild; it will be missing until the villager screen is reopened", t);
        }
    }

    private static void openFromInteraction(Screen parent) {
        int entityId = McaScreenCompat.villagerEntityId(parent).orElseGet(ReputationClient::contextEntityId);
        ClientReputationData.request(entityId, Optional.empty());
        Minecraft.getInstance().setScreen(new ReputationScreen(parent));
    }

    // ------------------------------------------------------------------
    // Session hygiene
    // ------------------------------------------------------------------

    @SubscribeEvent
    public static void onLoggedOut(net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut event) {
        // A cached snapshot from one world must never be shown in another.
        ClientReputationData.clear();
        clearInteractionHint();
    }
}
