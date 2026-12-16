package dev.otectus.mcareputation.client;

/**
 * Palette for MCAReputation's Stoneborn brown/bronze/gold standing screen and parchment well.
 *
 * <p>Parchment ink values stay strictly aligned with Stoneborn's shader whitelist
 * ({@code TEXT_MUTED = 0xFF68513A}) so secondary captions never wash out to low-contrast pink
 * under Stoneborn's GUI text shader.
 */
final class GuiPalette {

    // --- Dark walnut & bronze panel text (shadowed, WCAG >= 4.5:1 against #1B1410) ---
    static final int TITLE_GOLD = 0xFFE3DFD4;
    static final int PANEL_TEXT = 0xFFE3DFD4;
    static final int PANEL_MUTED = 0xFFBDBAB1;

    // --- Stoneborn button labels ---
    static final int BUTTON_TEXT = 0xFFE3DFD4;
    static final int BUTTON_TEXT_HOVER = 0xFFF7F4E9;
    static final int BUTTON_TEXT_DISABLED = 0xFFA8AAAB;

    // --- Parchment ledger well (unshadowed, Stoneborn shader safe) ---
    static final int TEXT = 0xFF302D29;
    static final int TEXT_MUTED = 0xFF68513A;

    // --- Surface reference colors for contrast tests ---
    static final int WALNUT_SURFACE = 0xFF242629;
    static final int PARCHMENT_SURFACE = 0xFFD6CDBA;

    private GuiPalette() {
    }

    static double contrastRatio(int fgArgb, int bgArgb) {
        double l1 = relativeLuminance(fgArgb);
        double l2 = relativeLuminance(bgArgb);
        double lighter = Math.max(l1, l2);
        double darker = Math.min(l1, l2);
        return (lighter + 0.05D) / (darker + 0.05D);
    }

    private static double relativeLuminance(int argb) {
        double r = linearize(((argb >>> 16) & 0xFF) / 255.0D);
        double g = linearize(((argb >>> 8) & 0xFF) / 255.0D);
        double b = linearize((argb & 0xFF) / 255.0D);
        return 0.2126D * r + 0.7152D * g + 0.0722D * b;
    }

    private static double linearize(double srgb) {
        return srgb <= 0.03928D ? srgb / 12.92D : Math.pow((srgb + 0.055D) / 1.055D, 2.4D);
    }
}
