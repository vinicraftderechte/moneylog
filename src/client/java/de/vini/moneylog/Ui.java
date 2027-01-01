package de.vini.moneylog;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.Map;

/**
 * Zeichenhelfer. Ecken und Symbole sind vorbereitete Bilder, die genau auf Bildschirmpixel gelegt werden.
 * Das sieht scharf aus und kostet kaum Leistung.
 */
final class Ui {
    /** Bildschirmpixel pro Menü-Einheit, setzt das Menü vor dem Zeichnen. */
    static float k = 2;

    private static final Map<String, Identifier> IDS = new HashMap<>();

    private Ui() {
    }

    private static Identifier id(String path) {
        return IDS.computeIfAbsent(path,
                p -> Identifier.fromNamespaceAndPath("hugosmp_moneylog", "textures/gui/" + p + ".png"));
    }

    /** Abgerundete Fläche ohne Rand. */
    static void round(GuiGraphicsExtractor g, int x, int y, int w, int h, int radius, int color) {
        int px = Math.round(x * k);
        int py = Math.round(y * k);
        int pw = Math.round((x + w) * k) - px;
        int ph = Math.round((y + h) * k) - py;
        int r = Math.max(1, Math.min(72, Math.min(Math.round(radius * k), Math.min(pw, ph) / 2)));
        g.pose().pushMatrix();
        g.pose().scale(1 / k, 1 / k);
        g.fill(px + r, py, px + pw - r, py + ph, color);
        g.fill(px, py + r, px + r, py + ph - r, color);
        g.fill(px + pw - r, py + r, px + pw, py + ph - r, color);
        Identifier circle = id("circle/" + r);
        corner(g, circle, px, py, 0, 0, r, color);
        corner(g, circle, px + pw - r, py, r, 0, r, color);
        corner(g, circle, px, py + ph - r, 0, r, r, color);
        corner(g, circle, px + pw - r, py + ph - r, r, r, r, color);
        g.pose().popMatrix();
    }

    /** Feiner Rand um eine runde Fläche. */
    static void outline(GuiGraphicsExtractor g, int x, int y, int w, int h, int radius, int color) {
        int px = Math.round(x * k);
        int py = Math.round(y * k);
        int pw = Math.round((x + w) * k) - px;
        int ph = Math.round((y + h) * k) - py;
        int r = Math.max(1, Math.min(72, Math.min(Math.round(radius * k), Math.min(pw, ph) / 2)));
        int t = k < 2.5f ? 1 : 2;
        g.pose().pushMatrix();
        g.pose().scale(1 / k, 1 / k);
        g.fill(px + r, py, px + pw - r, py + t, color);
        g.fill(px + r, py + ph - t, px + pw - r, py + ph, color);
        g.fill(px, py + r, px + t, py + ph - r, color);
        g.fill(px + pw - t, py + r, px + pw, py + ph - r, color);
        Identifier ring = id("circle/ring" + t + "_" + r);
        corner(g, ring, px, py, 0, 0, r, color);
        corner(g, ring, px + pw - r, py, r, 0, r, color);
        corner(g, ring, px, py + ph - r, 0, r, r, color);
        corner(g, ring, px + pw - r, py + ph - r, r, r, r, color);
        g.pose().popMatrix();
    }

    /** Fläche mit Rand. */
    static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h, int radius, int fill, int border) {
        round(g, x, y, w, h, radius, fill);
        outline(g, x, y, w, h, radius, border);
    }

    private static void corner(GuiGraphicsExtractor g, Identifier circle, int x, int y, int u, int v, int r, int color) {
        g.blit(RenderPipelines.GUI_TEXTURED, circle, x, y, u, v, r, r, r, r, r * 2, r * 2, color);
    }

    /** Symbol, size Menü-Einheiten groß. */
    static void icon(GuiGraphicsExtractor g, String name, int x, int y, int size, int color) {
        int px = Math.max(12, Math.min(72, Math.round(size * k / 6f) * 6));
        g.pose().pushMatrix();
        g.pose().scale(1 / k, 1 / k);
        int left = Math.round((x + size / 2f) * k - px / 2f);
        int top = Math.round((y + size / 2f) * k - px / 2f);
        g.blit(RenderPipelines.GUI_TEXTURED, id("icon/" + name + "_" + px), left, top, 0, 0, px, px, px, px, px, px, color);
        g.pose().popMatrix();
    }

    static final int LOGO_WIDTH = 91;
    static final int LOGO_HEIGHT = 28;

    /** Das bunte Logo, für jede Pixelgröße liegt ein passendes Bild bereit. */
    static void logo(GuiGraphicsExtractor g, int x, int y) {
        int half = Math.max(2, Math.min(12, Math.round(k * 2)));
        int w = Math.round(LOGO_WIDTH * half / 2f);
        int h = Math.round(LOGO_HEIGHT * half / 2f);
        g.pose().pushMatrix();
        g.pose().scale(1 / k, 1 / k);
        g.blit(RenderPipelines.GUI_TEXTURED, id("logo/" + half), Math.round(x * k), Math.round(y * k), 0, 0, w, h, w, h, w, h, 0xFFFFFFFF);
        g.pose().popMatrix();
    }

    static int mix(int a, int b, float t) {
        int result = 0;
        for (int shift = 0; shift <= 24; shift += 8) {
            int from = (a >>> shift) & 0xFF;
            int to = (b >>> shift) & 0xFF;
            result |= Math.round(from + (to - from) * t) << shift;
        }
        return result;
    }

    static int alpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (alpha << 24);
    }
}
