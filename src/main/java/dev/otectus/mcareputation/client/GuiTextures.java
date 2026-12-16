package dev.otectus.mcareputation.client;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.otectus.mcareputation.McaReputation;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;

/**
 * Sprite sheet atlas and Stoneborn UV map for MCAReputation ({@code textures/gui/cinematic/reputation.png}).
 */
final class GuiTextures {

    private static final ResourceLocation SHEET =
            McaReputation.id("textures/gui/cinematic/reputation.png");
    private static final int SHEET_SIZE = 256;

    enum Icon {
        LAUREL(0),
        CHEVRON_LEFT(32),
        CHEVRON_RIGHT(64),
        LEDGER(96),
        MEDALLION(128),
        QUILL(160);

        final int u;

        Icon(int u) {
            this.u = u;
        }
    }

    private static final int ICON_V = 192;
    private static final int ICON_CELL = 32;

    /** Outer walnut/bronze frame: 48x48 at (0,0), corner=10. */
    private static final int PANEL_U = 0;
    private static final int PANEL_V = 0;
    private static final int PANEL_SIZE = 48;
    private static final int PANEL_CORNER = 10;

    /** Parchment ledger well: 48x48 at (56,0), corner=8. */
    private static final int WELL_U = 56;
    private static final int WELL_V = 0;
    private static final int WELL_SIZE = 48;
    private static final int WELL_CORNER = 8;

    /** Top banner plaque: 128x24 at (112,0), side slice=20. */
    private static final int BANNER_U = 112;
    private static final int BANNER_V = 0;
    private static final int BANNER_W = 128;
    private static final int BANNER_H = 24;
    private static final int BANNER_SIDE = 20;

    /** Stoneborn buttons: 96x24 each, corner=5. */
    private static final int BUTTON_U = 0;
    private static final int BUTTON_IDLE_V = 56;
    private static final int BUTTON_HOVER_V = 84;
    private static final int BUTTON_DISABLED_V = 112;
    private static final int BUTTON_W = 96;
    private static final int BUTTON_H = 24;
    private static final int BUTTON_CORNER = 5;

    /** Ornate tier toast plaque: 160x32 at (96,144). */
    private static final int TOAST_U = 96;
    private static final int TOAST_V = 144;
    static final int TOAST_W = 160;
    static final int TOAST_H = 32;

    /** Progress track: 16x7 at (0,144), fill: 16x5 at (24,144). */
    private static final int TRACK_U = 0;
    private static final int TRACK_V = 144;
    private static final int TRACK_WIDTH = 16;
    private static final int TRACK_CAP = 3;

    private static final int FILL_U = 24;
    private static final int FILL_V = 144;
    private static final int FILL_WIDTH = 16;
    private static final int FILL_CAP = 2;

    /** Scroller groove: 14x24 at (0,160), thumb: 12x24 at (16,160). */
    private static final int GROOVE_U = 0;
    private static final int GROOVE_V = 160;
    private static final int GROOVE_HEIGHT = 24;
    private static final int GROOVE_CAP = 4;

    private static final int THUMB_U = 16;
    private static final int THUMB_V = 160;
    private static final int THUMB_HEIGHT = 24;
    private static final int THUMB_CAP = 4;

    /** Engraved separator rule: 24x3 at (40,144). */
    private static final int RULE_U = 40;
    private static final int RULE_V = 144;
    private static final int RULE_WIDTH = 24;
    private static final int RULE_CAP = 4;

    static final int PROGRESS_HEIGHT = 7;
    static final int GROOVE_WIDTH = 14;
    static final int THUMB_WIDTH = 12;
    static final int RULE_HEIGHT = 3;
    static final int ARROW_SIZE = 10;

    private GuiTextures() {
    }

    static void backdropDim(GuiGraphics graphics, int width, int height) {
        graphics.fillGradient(0, 0, width, height, 0xB80B0907, 0xCC080605);
    }

    static void panel(GuiGraphics graphics, int x, int y, int width, int height) {
        blend();
        graphics.blitNineSliced(SHEET, x, y, width, height, PANEL_CORNER,
                PANEL_SIZE, PANEL_SIZE, PANEL_U, PANEL_V);
    }

    static void well(GuiGraphics graphics, int x, int y, int width, int height) {
        blend();
        graphics.blitNineSliced(SHEET, x, y, width, height, WELL_CORNER,
                WELL_SIZE, WELL_SIZE, WELL_U, WELL_V);
    }

    static void titleBanner(GuiGraphics graphics, Font font, int centerX, int bannerY,
                            int maxBannerWidth, Component title, @Nullable Icon leadingIcon) {
        int iconRoom = leadingIcon != null ? 16 : 0;
        int bannerW = Math.min(maxBannerWidth, Math.max(118, Math.min(220, font.width(title) + 58 + iconRoom)));
        int x = centerX - bannerW / 2;
        int side = Math.min(BANNER_SIDE, bannerW / 3);
        int midW = Math.max(4, bannerW - 2 * side);

        blend();
        graphics.blit(SHEET, x, bannerY, side, BANNER_H,
                (float) BANNER_U, (float) BANNER_V, BANNER_SIDE, BANNER_H, SHEET_SIZE, SHEET_SIZE);
        graphics.blit(SHEET, x + side, bannerY, midW, BANNER_H,
                (float) (BANNER_U + BANNER_SIDE), (float) BANNER_V,
                BANNER_W - 2 * BANNER_SIDE, BANNER_H, SHEET_SIZE, SHEET_SIZE);
        graphics.blit(SHEET, x + side + midW, bannerY, side, BANNER_H,
                (float) (BANNER_U + BANNER_W - BANNER_SIDE), (float) BANNER_V,
                BANNER_SIDE, BANNER_H, SHEET_SIZE, SHEET_SIZE);

        int maxTextW = Math.max(24, bannerW - 44 - iconRoom);
        int titleW = font.width(title);
        float scale = titleW > maxTextW ? Math.max(0.55F, (float) maxTextW / (float) titleW) : 1.0F;
        int drawnTextW = Math.round(titleW * scale);
        int contentW = (leadingIcon != null ? 15 : 0) + drawnTextW;
        int startX = centerX - contentW / 2;

        if (leadingIcon != null) {
            icon(graphics, leadingIcon, startX, bannerY + 6, 12);
            startX += 15;
        }
        if (scale < 0.999F) {
            graphics.pose().pushPose();
            graphics.pose().translate(startX, bannerY + 8.0F, 0.0F);
            graphics.pose().scale(scale, scale, 1.0F);
            graphics.drawString(font, title, 0, 0, GuiPalette.TITLE_GOLD, true);
            graphics.pose().popPose();
        } else {
            graphics.drawString(font, title, startX, bannerY + 8, GuiPalette.TITLE_GOLD, true);
        }
    }

    static void button(GuiGraphics graphics, int x, int y, int width, int height,
                       boolean active, boolean hoveredOrFocused) {
        int v = !active ? BUTTON_DISABLED_V : (hoveredOrFocused ? BUTTON_HOVER_V : BUTTON_IDLE_V);
        blend();
        graphics.blitNineSliced(SHEET, x, y, width, height, BUTTON_CORNER,
                BUTTON_W, BUTTON_H, BUTTON_U, v);
    }

    static void toast(GuiGraphics graphics, int x, int y) {
        blend();
        graphics.blit(SHEET, x, y, TOAST_U, TOAST_V, TOAST_W, TOAST_H);
    }

    static void progressTrack(GuiGraphics graphics, int x, int y, int width) {
        blend();
        graphics.blitNineSliced(SHEET, x, y, width, PROGRESS_HEIGHT, TRACK_CAP, 0, TRACK_CAP, 0,
                TRACK_WIDTH, PROGRESS_HEIGHT, TRACK_U, TRACK_V);
    }

    static void progressFill(GuiGraphics graphics, int x, int y, int width) {
        if (width <= 0) {
            return;
        }
        blend();
        graphics.blitNineSliced(SHEET, x, y, width, PROGRESS_HEIGHT - 2, FILL_CAP, 0, FILL_CAP, 0,
                FILL_WIDTH, PROGRESS_HEIGHT - 2, FILL_U, FILL_V);
    }

    static void scrollGroove(GuiGraphics graphics, int x, int y, int height) {
        blend();
        graphics.blitNineSliced(SHEET, x, y, GROOVE_WIDTH, height, 0, GROOVE_CAP, 0, GROOVE_CAP,
                GROOVE_WIDTH, GROOVE_HEIGHT, GROOVE_U, GROOVE_V);
    }

    static void scrollThumb(GuiGraphics graphics, int x, int y, int height) {
        blend();
        graphics.blitNineSliced(SHEET, x, y, THUMB_WIDTH, height, 0, THUMB_CAP, 0, THUMB_CAP,
                THUMB_WIDTH, THUMB_HEIGHT, THUMB_U, THUMB_V);
    }

    static void separator(GuiGraphics graphics, int x, int y, int width) {
        blend();
        graphics.blitNineSliced(SHEET, x, y, width, RULE_HEIGHT, RULE_CAP, 0, RULE_CAP, 0,
                RULE_WIDTH, RULE_HEIGHT, RULE_U, RULE_V);
    }

    static void arrow(GuiGraphics graphics, int x, int y, boolean pointsLeft) {
        icon(graphics, pointsLeft ? Icon.CHEVRON_LEFT : Icon.CHEVRON_RIGHT, x, y, ARROW_SIZE);
    }

    static void icon(GuiGraphics graphics, Icon icon, int x, int y, int size) {
        blend();
        graphics.blit(SHEET, x, y, size, size,
                (float) icon.u, (float) ICON_V, ICON_CELL, ICON_CELL, SHEET_SIZE, SHEET_SIZE);
    }

    private static void blend() {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
    }
}
