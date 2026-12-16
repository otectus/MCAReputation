package dev.otectus.mcareputation.client;

import dev.otectus.mcareputation.TestPaths;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies WCAG text contrast, Stoneborn shader safety, 256x256 sheet integrity, and 0 blue pixels.
 */
class StonebornGuiThemeTest {

    @Test
    void darkAndParchmentTextColorsMeetWcagContrastAndShaderSafety() {
        assertTrue(GuiPalette.contrastRatio(GuiPalette.TITLE_GOLD, GuiPalette.WALNUT_SURFACE) >= 4.5D);
        assertTrue(GuiPalette.contrastRatio(GuiPalette.PANEL_TEXT, GuiPalette.WALNUT_SURFACE) >= 4.5D);
        assertTrue(GuiPalette.contrastRatio(GuiPalette.PANEL_MUTED, GuiPalette.WALNUT_SURFACE) >= 4.5D);
        assertTrue(GuiPalette.contrastRatio(GuiPalette.BUTTON_TEXT, GuiPalette.WALNUT_SURFACE) >= 4.5D);
        assertTrue(GuiPalette.contrastRatio(GuiPalette.BUTTON_TEXT_HOVER, GuiPalette.WALNUT_SURFACE) >= 4.5D);
        assertTrue(GuiPalette.contrastRatio(GuiPalette.BUTTON_TEXT_DISABLED, GuiPalette.WALNUT_SURFACE) >= 4.5D);

        assertTrue(GuiPalette.contrastRatio(GuiPalette.TEXT, GuiPalette.PARCHMENT_SURFACE) >= 4.5D);
        assertTrue(GuiPalette.contrastRatio(GuiPalette.TEXT_MUTED, GuiPalette.PARCHMENT_SURFACE) >= 4.5D);

        // Stoneborn GUI shader whitelists 0x68513A explicitly and ignores max-channel > 170
        assertEquals(0xFF68513A, GuiPalette.TEXT_MUTED);
        int disabled = GuiPalette.BUTTON_TEXT_DISABLED;
        int maxChan = Math.max((disabled >>> 16) & 0xFF, Math.max((disabled >>> 8) & 0xFF, disabled & 0xFF));
        assertTrue(maxChan > 170, "disabled text max channel must stay above Stoneborn 170 cutoff");
    }

    @Test
    void stonebornAtlasExistsAt256x256WithZeroBluePixelsAndValidIcons() throws IOException {
        Path resources = TestPaths.mainResources();
        Path cinematic = resources.resolve("assets/mcareputation/textures/gui/cinematic/reputation.png");
        Path fallback = resources.resolve("assets/mcareputation/textures/gui/reputation.png");
        for (Path p : new Path[] {cinematic, fallback}) {
            assertTrue(Files.isRegularFile(p), "Missing atlas: " + p);
            BufferedImage img = ImageIO.read(p.toFile());
            assertNotNull(img);
            assertEquals(256, img.getWidth());
            assertEquals(256, img.getHeight());
            for (int y = 0; y < img.getHeight(); y++) {
                for (int x = 0; x < img.getWidth(); x++) {
                    int argb = img.getRGB(x, y);
                    int a = (argb >>> 24) & 0xFF;
                    int r = (argb >>> 16) & 0xFF;
                    int g = (argb >>> 8) & 0xFF;
                    int b = argb & 0xFF;
                    boolean blueDominant = a > 16 && b > r + 10 && b > g + 6;
                    if (blueDominant) {
                        org.junit.jupiter.api.Assertions.fail(p.getFileName() + " blue pixel at " + x + "," + y);
                    }
                }
            }
            for (GuiTextures.Icon icon : GuiTextures.Icon.values()) {
                int nonTransparent = 0;
                for (int ly = 0; ly < 32; ly++) {
                    for (int lx = 0; lx < 32; lx++) {
                        int a = (img.getRGB(icon.u + lx, 192 + ly) >>> 24) & 0xFF;
                        if (a > 0) {
                            nonTransparent++;
                            assertTrue(lx > 0 && lx < 31 && ly > 0 && ly < 31,
                                    "Icon " + icon.name() + " touches 32x32 cell border at " + lx + "," + ly);
                        }
                    }
                }
                assertTrue(nonTransparent > 40, "Icon " + icon.name() + " looks empty");
            }
        }
        assertFalse(Files.exists(resources.resolve("assets/mcareputation/textures/gui/sprites/reputation")),
                "legacy vanilla container GUI sprites are superseded by the 0.7.0 Stoneborn atlas");
    }
}
