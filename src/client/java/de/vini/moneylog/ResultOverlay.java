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

    /** Eine Zeile der Karte: Symbol, Beschriftung links, Wert rechts. */
    private record Row(String icon, String label, String value, int color) {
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
            card(graphics, font, s, "Lade ...", progressText, s.accent.argb, List.of(), DONE, -1);
            return;
        }
        if (result == null) return;
        long age = System.currentTimeMillis() - shownAt;
        long total = s.durationSeconds * 1000L;
        if (age > total) {
            result = null;
            return;
        }
        if (s.display == Settings.Display.NUR_CHAT) return;
        int titleColor = s.animations && tier >= 7 ? Celebration.rainbow(age) : 0xFFFFC14A;
        String name = s.showName ? result.player() : "Money Log";
        card(graphics, font, s, Celebration.phrase(s.animations ? tier : 0), name, titleColor,
                rows(s), s.flyIn ? age : DONE, 1 - age / (float) total);
    }

    private static List<Row> rows(Settings s) {
        List<Row> rows = new ArrayList<>();
        if (s.showReceived) rows.add(new Row("down", "Bekommen", Money.format(result.received(), s.shortNumbers), s.colorReceived.argb));
        if (s.showSent) rows.add(new Row("up", "Gezahlt", Money.format(result.sent(), s.shortNumbers), s.colorSent.argb));
        if (s.showNet) {
            String label = result.net().signum() < 0 ? "Minus" : "Plus";
            rows.add(new Row("plus", label, Money.format(result.net().abs(), s.shortNumbers), s.colorNet.argb));
        }
        if (s.showCount) rows.add(new Row("count", "Zahlungen", String.valueOf(result.count()), 0xFFB8B0B6));
        if (result.warning() != null) rows.add(new Row("stop", "Unvollständig", "Siehe Chat", 0xFFFF5555));
        return rows;
    }

    /** rest ist die übrige Anzeigezeit von 1 bis 0, kleiner als 0 heißt ohne Zeitbalken. */
    private static void card(GuiGraphicsExtractor g, Font font, Settings s, String title, String sub, int titleColor,
                             List<Row> rows, long age, float rest) {
        int width = Math.max(170, 44 + Math.max(font.width(title), font.width(sub)));
        for (Row row : rows) width = Math.max(width, 56 + font.width(row.label()) + font.width(row.value()));
        int height = 36 + rows.size() * 20 + (rows.isEmpty() ? 0 : 6);

        float gui = (float) Minecraft.getInstance().getWindow().getGuiScale();
        float k = Math.max(1, Math.round(gui * s.scale / 100f * 2) / 2f);
        float scale = k / gui;
        int screenWidth = g.guiWidth();
        int screenHeight = g.guiHeight();
        boolean center = s.position == Settings.Position.MITTE;
        boolean fromLeft = s.position == Settings.Position.OBEN_LINKS || s.position == Settings.Position.MITTE_LINKS;
        float x = switch (s.position) {
            case OBEN_LINKS, MITTE_LINKS -> 6;
            case OBEN_MITTE, MITTE -> (screenWidth - width * scale) / 2;
            default -> screenWidth - width * scale - 6;
        };
        float y = switch (s.position) {
            case MITTE_LINKS, MITTE_RECHTS, MITTE -> (screenHeight - height * scale) / 2;
            default -> 6;
        };
        // Die ganze Karte gleitet herein und bremst am Ende ab
        float enter = age == DONE ? 1 : Math.min(1f, age / (float) FLY_MS);
        float missing = (1 - enter) * (1 - enter) * (1 - enter);
        if (center || s.position == Settings.Position.OBEN_MITTE) y += missing * (center ? 50 : -(height * scale + y));
        else x += missing * (fromLeft ? -(width * scale + 8) : width * scale + 8);

        Ui.k = k;
        g.pose().pushMatrix();
        g.pose().translate(Math.round(x * gui) / gui, Math.round(y * gui) / gui);
        g.pose().scale(scale, scale);
        int alpha = s.opacity * 255 / 100;
        Ui.panel(g, 0, 0, width, height, 10, Ui.alpha(0x241719, alpha), 0x50FFFFFF);
        Ui.panel(g, 8, 8, 22, 22, 7, Ui.alpha(titleColor, 0x26), Ui.alpha(titleColor, 0x70));
        Ui.icon(g, "coin", 13, 13, 12, titleColor);
        g.text(font, title, 37, 10, titleColor, false);
        g.text(font, sub, 37, 21, 0xFFF4F0F2, false);
        int rowY = 35;
        int index = 0;
        for (Row row : rows) {
            // Zeilen kommen nacheinander
            long t = age == DONE ? FLY_MS : age - 150 - index * FLY_DELAY_MS;
            if (t > 0) {
                float progress = Math.min(1f, t / (float) FLY_MS);
                int shift = Math.round(14 * (1 - progress) * (1 - progress));
                Ui.panel(g, 6, rowY + shift, width - 12, 18, 6, 0x14FFFFFF, 0x1CFFFFFF);
                Ui.icon(g, row.icon(), 12, rowY + shift + 4, 10, row.color());
                g.text(font, row.label(), 27, rowY + shift + 5, 0xFFB8B0B6, false);
                g.text(font, row.value(), width - 12 - font.width(row.value()), rowY + shift + 5, row.color(), false);
            }
            rowY += 20;
            index++;
        }
        if (rest >= 0) {
            int bar = Math.round((width - 20) * rest);
            if (bar > 0) g.fill(10, height - 3, 10 + bar, height - 2, s.accent.argb);
        }
        g.pose().popMatrix();
    }

    private ResultOverlay() {
    }
}
