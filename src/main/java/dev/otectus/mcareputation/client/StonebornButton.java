package dev.otectus.mcareputation.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

/**
 * Ornate Stoneborn nine-sliced button with optional 32x32 leading icon and auto-fitted label.
 */
final class StonebornButton extends Button {

    @Nullable
    private final GuiTextures.Icon icon;

    private StonebornButton(int x, int y, int width, int height, Component message,
                            @Nullable GuiTextures.Icon icon, @Nullable Tooltip tooltip, OnPress onPress) {
        super(x, y, width, height, message, onPress, DEFAULT_NARRATION);
        this.icon = icon;
        if (tooltip != null) {
            setTooltip(tooltip);
        }
    }

    static StonebornButton plain(int x, int y, int width, int height, Component message, OnPress onPress) {
        return new StonebornButton(x, y, width, height, message, null, null, onPress);
    }

    static StonebornButton withIcon(int x, int y, int width, int height, Component message,
                                    GuiTextures.Icon icon, @Nullable Tooltip tooltip, OnPress onPress) {
        return new StonebornButton(x, y, width, height, message, icon, tooltip, onPress);
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        graphics.setColor(1.0F, 1.0F, 1.0F, this.alpha);
        try {
            GuiTextures.button(graphics, getX(), getY(), getWidth(), getHeight(),
                    this.active, isHoveredOrFocused());
            renderContent(graphics, font);
        } finally {
            graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
            RenderSystem.disableBlend();
        }
    }

    private void renderContent(GuiGraphics graphics, Font font) {
        Component label = getMessage();
        int textCol = !this.active
                ? GuiPalette.BUTTON_TEXT_DISABLED
                : (isHoveredOrFocused() ? GuiPalette.BUTTON_TEXT_HOVER : GuiPalette.BUTTON_TEXT);

        int rawTextW = font.width(label);
        boolean drawIcon = this.icon != null && getWidth() >= rawTextW + 18;
        int iconSize = 10;
        int iconGap = drawIcon ? 3 : 0;
        int availTextW = Math.max(8, getWidth() - 8 - (drawIcon ? iconSize + iconGap : 0));
        float scale = rawTextW > availTextW ? Math.max(0.55F, (float) availTextW / (float) rawTextW) : 1.0F;
        int drawnTextW = Math.round(rawTextW * scale);
        int totalW = (drawIcon ? iconSize + iconGap : 0) + drawnTextW;
        int startX = getX() + Math.max(4, (getWidth() - totalW) / 2);

        if (drawIcon) {
            GuiTextures.icon(graphics, this.icon, startX, getY() + (getHeight() - iconSize) / 2, iconSize);
            startX += iconSize + iconGap;
        }
        int textY = getY() + (getHeight() - Math.round(8 * scale)) / 2;
        if (scale < 0.999F) {
            graphics.pose().pushPose();
            graphics.pose().translate(startX, (float) textY, 0.0F);
            graphics.pose().scale(scale, scale, 1.0F);
            graphics.drawString(font, label, 0, 0, textCol, true);
            graphics.pose().popPose();
        } else {
            graphics.drawString(font, label, startX, textY, textCol, true);
        }
    }
}
