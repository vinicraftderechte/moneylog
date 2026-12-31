package de.vini.moneylog;

import de.vini.moneylog.core.Money;
import de.vini.moneylog.core.Settings;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;

import java.util.ArrayList;
import java.util.List;

/** Zeichnet das Overlay und die Geld-Animationen. */
public final class ResultOverlay {
    private static final long FLY_MS = 450;       // Flugzeit einer Zeile
    private static final long FLY_DELAY_MS = 250; // Abstand zwischen den Zeilen
    private static final long DONE = Long.MAX_VALUE;

    private static ResultData result;
    private static long shownAt;
    private static int tier;
    private static String progressText;

    private record Row(String text, int color) {
    }

    public static void register() {
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("hugosmp_moneylog", "overlay"),
                (graphics, deltaTracker) -> render(graphics));
    }

    public static void progress(String text) {
        progressText = text;
    }

    public static void show(ResultData data) {
        Settings s = Storage.settings();
        result = data;
        shownAt = System.currentTimeMillis();
        tier = s.tier(s.basis == Settings.Basis.PLUS ? data.net() : data.received());
        Celebration.effectsOnly(tier);
        if (tier == 0 && s.sound) {
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(), 1f, s.volume / 100f));
        }
    }

    private static void render(GuiGraphicsExtractor graphics) {
        Settings s = Storage.settings();
        Font font = Minecraft.getInstance().font;
        Celebration.render(graphics);
        if (progressText != null && s.progress) {
            panel(graphics, font, s, List.of(new Row(progressText, 0xFFFFFFFF)), DONE);
            return;
        }
        if (result == null) return;
        long age = System.currentTimeMillis() - shownAt;
        if (age > s.durationSeconds * 1000L) {
            result = null;
            return;
        }
        if (s.display != Settings.Display.NUR_CHAT) panel(graphics, font, s, rows(s, age), s.flyIn ? age : DONE);
    }

    private static List<Row> rows(Settings s, long age) {
        List<Row> rows = new ArrayList<>();
        int titleColor = s.animations && tier >= 7 ? Celebration.rainbow(age) : 0xFFFFAA00;
        rows.add(new Row(Celebration.phrase(s.animations ? tier : 0), titleColor));
        if (s.showName) rows.add(new Row(result.player(), 0xFFFFFFFF));
        if (s.showReceived) rows.add(new Row("Bekommen: " + Money.format(result.received(), s.shortNumbers), s.colorReceived.argb));
        if (s.showSent) rows.add(new Row("Gezahlt: " + Money.format(result.sent(), s.shortNumbers), s.colorSent.argb));
        if (s.showNet) {
            String label = result.net().signum() < 0 ? "Minus: " : "Plus: ";
            rows.add(new Row(label + Money.format(result.net().abs(), s.shortNumbers), s.colorNet.argb));
        }
        if (s.showCount) rows.add(new Row(result.count() + " Zahlungen", 0xFFAAAAAA));
        if (result.warning() != null) rows.add(new Row("Unvollständig! Siehe Chat", 0xFFFF5555));
        return rows;
    }

    private static void panel(GuiGraphicsExtractor graphics, Font font, Settings s, List<Row> rows, long age) {
        int width = 0;
        for (Row row : rows) width = Math.max(width, font.width(row.text()));
        width += 10;
        int height = rows.size() * 11 + 8;
        float scale = s.scale / 100f;
        int screenWidth = graphics.guiWidth();
        int screenHeight = graphics.guiHeight();
        boolean center = s.position == Settings.Position.MITTE;
        float x = switch (s.position) {
            case OBEN_LINKS, MITTE_LINKS -> 4;
            case OBEN_MITTE, MITTE -> (screenWidth - width * scale) / 2;
            default -> screenWidth - width * scale - 4;
        };
        float y = switch (s.position) {
            case MITTE_LINKS, MITTE_RECHTS, MITTE -> (screenHeight - height * scale) / 2;
            default -> 4;
        };
        graphics.pose().pushMatrix();
        graphics.pose().translate(x, y);
        graphics.pose().scale(scale, scale);
        graphics.fill(0, 0, width, height, (s.opacity * 255 / 100) << 24);
        graphics.fill(0, 0, 2, height, 0xFF7DF0BE);
        // Zeilen fliegen von der näheren Bildschirmseite herein
        boolean fromLeft = s.position == Settings.Position.OBEN_LINKS || s.position == Settings.Position.MITTE_LINKS;
        float distance = fromLeft ? -(x / scale + width) : (screenWidth - x) / scale;
        int rowY = 5;
        int index = 0;
        for (Row row : rows) {
            long t = age == DONE ? FLY_MS : age - index * FLY_DELAY_MS;
            if (t > 0) {
                float progress = Math.min(1f, t / (float) FLY_MS);
                float rest = (1 - progress) * (1 - progress) * (1 - progress); // bremst am Ende ab
                if (center) {
                    // von unten in die Mitte schweben
                    graphics.text(font, row.text(), (width - font.width(row.text())) / 2, rowY + Math.round(60 * rest), row.color());
                } else {
                    graphics.text(font, row.text(), 5 + Math.round(distance * rest), rowY, row.color());
                }
            }
            rowY += 11;
            index++;
        }
        graphics.pose().popMatrix();
    }

    private ResultOverlay() {
    }
}
