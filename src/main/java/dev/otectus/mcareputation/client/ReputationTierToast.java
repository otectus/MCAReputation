package dev.otectus.mcareputation.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastComponent;
import net.minecraft.network.chat.Component;

/**
 * Ornate Stoneborn toast shown the first time a player reaches a new best standing with a village (§17.3, §28.3).
 */
public final class ReputationTierToast implements Toast {

    private static final long DISPLAY_TIME_MS = 5000L;
    private static final int BODY_MAX_WIDTH = GuiTextures.TOAST_W - 36;

    private final Component communityName;
    private final Component tierName;

    public ReputationTierToast(Component communityName, Component tierName) {
        this.communityName = communityName;
        this.tierName = tierName;
    }

    @Override
    public Visibility render(GuiGraphics graphics, ToastComponent toasts, long timeSinceLastVisible) {
        GuiTextures.toast(graphics, 0, 0);
        GuiTextures.icon(graphics, GuiTextures.Icon.MEDALLION, 6, 6, 20);
        RenderSystem.disableBlend();

        Font font = toasts.getMinecraft().font;
        graphics.drawString(font,
                Component.translatable("mcareputation.toast.title"),
                30, 6, GuiPalette.TITLE_GOLD, true);

        Component body = Component.translatable("mcareputation.toast.body", tierName, communityName);
        int bodyW = font.width(body);
        if (bodyW > BODY_MAX_WIDTH && bodyW > 0) {
            float scale = Math.max(0.55F, (float) BODY_MAX_WIDTH / (float) bodyW);
            graphics.pose().pushPose();
            graphics.pose().translate(30.0F, 18.0F, 0.0F);
            graphics.pose().scale(scale, scale, 1.0F);
            graphics.drawString(font, body, 0, 0, GuiPalette.PANEL_TEXT, true);
            graphics.pose().popPose();
        } else {
            graphics.drawString(font, body, 30, 18, GuiPalette.PANEL_TEXT, true);
        }
        return timeSinceLastVisible >= DISPLAY_TIME_MS ? Visibility.HIDE : Visibility.SHOW;
    }

    @Override
    public Object getToken() {
        return communityName.getString();
    }
}
