package dev.otectus.mcareputation.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

/**
 * Stoneborn nine-sliced icon button displaying a 32x32 chevron sprite for community/page paging.
 */
final class SpriteButton extends Button {

    private final boolean pointsLeft;

    private SpriteButton(int x, int y, int width, int height, Component narration,
                         boolean pointsLeft, OnPress onPress) {
        super(x, y, width, height, narration, onPress, DEFAULT_NARRATION);
        this.pointsLeft = pointsLeft;
        setTooltip(Tooltip.create(narration));
    }

    static SpriteButton arrow(int x, int y, int width, int height, Component narration,
                              boolean pointsLeft, OnPress onPress) {
        return new SpriteButton(x, y, width, height, narration, pointsLeft, onPress);
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.setColor(1.0F, 1.0F, 1.0F, this.alpha);
        try {
            GuiTextures.button(graphics, getX(), getY(), getWidth(), getHeight(),
                    this.active, isHoveredOrFocused());
            float arrowAlpha = this.active ? this.alpha : this.alpha * 0.45F;
            graphics.setColor(1.0F, 1.0F, 1.0F, arrowAlpha);
            GuiTextures.arrow(graphics,
                    getX() + (getWidth() - GuiTextures.ARROW_SIZE) / 2,
                    getY() + (getHeight() - GuiTextures.ARROW_SIZE) / 2,
                    pointsLeft);
        } finally {
            graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
            RenderSystem.disableBlend();
        }
    }
}
