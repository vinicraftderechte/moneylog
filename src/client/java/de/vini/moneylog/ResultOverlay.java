package de.vini.moneylog;

import de.vini.moneylog.core.Money;
import de.vini.moneylog.core.Settings;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Zeichnet das Overlay und die Geld-Animationen. */
public final class ResultOverlay {
    private static final String[] TITLES = {"Fertig", "Herzlichen Glückwunsch!", "WOW, richtig viel Geld!",
            "FEUERWERK! Mega!", "GELDREGEN!", "MILLIARDÄR!!!"};
    private static final long ANIMATION_MS = 6000;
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
        if (s.sound) playSound(s.animations ? tier : 0, s.volume / 100f);
    }

    private static void playSound(int level, float volume) {
        if (volume <= 0) return;
        SoundEvent sound = switch (level) {
            case 1 -> SoundEvents.PLAYER_LEVELUP;
            case 2 -> SoundEvents.PLAYER_LEVELUP;
            case 3 -> SoundEvents.FIREWORK_ROCKET_LARGE_BLAST;
            case 4 -> SoundEvents.FIREWORK_ROCKET_TWINKLE;
            case 5 -> SoundEvents.UI_TOAST_CHALLENGE_COMPLETE;
            default -> SoundEvents.NOTE_BLOCK_PLING.value();
        };
        float pitch = level == 2 ? 1.4f : 1.0f;
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
    }

    private static void render(GuiGraphicsExtractor graphics) {
        Settings s = Storage.settings();
        Font font = Minecraft.getInstance().font;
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
        if (s.animations && tier > 0 && age < ANIMATION_MS) animate(graphics, font, age);
        if (s.display != Settings.Display.NUR_CHAT) panel(graphics, font, s, rows(s, age), s.flyIn ? age : DONE);
    }

    private static List<Row> rows(Settings s, long age) {
        List<Row> rows = new ArrayList<>();
        int titleColor = s.animations && tier == 5 ? rainbow(age) : 0xFFFFAA00;
        rows.add(new Row(s.animations ? TITLES[tier] : TITLES[0], titleColor));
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
        float x = switch (s.position) {
            case OBEN_LINKS, MITTE_LINKS -> 4;
            case OBEN_MITTE -> (screenWidth - width * scale) / 2;
            default -> screenWidth - width * scale - 4;
        };
        float y = switch (s.position) {
            case MITTE_LINKS, MITTE_RECHTS -> (screenHeight - height * scale) / 2;
            default -> 4;
        };
        graphics.pose().pushMatrix();
        graphics.pose().translate(x, y);
        graphics.pose().scale(scale, scale);
        graphics.fill(0, 0, width, height, (s.opacity * 255 / 100) << 24);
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
                graphics.text(font, row.text(), 5 + Math.round(distance * rest), rowY, row.color());
            }
            rowY += 11;
            index++;
        }
        graphics.pose().popMatrix();
    }

    private static int rainbow(long age) {
        return 0xFF000000 | java.awt.Color.HSBtoRGB((age % 1500) / 1500f, 0.8f, 1f);
    }

    private static void animate(GuiGraphicsExtractor graphics, Font font, long age) {
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        if (tier == 1 || tier == 5) falling(graphics, font, "✦", 40, age, width, height, 0xFFFFFF55, 1);
        if (tier == 2 || tier == 5) confetti(graphics, age, width, height);
        if (tier == 3 || tier == 5) fireworks(graphics, age, width, height);
        if (tier == 4 || tier == 5) falling(graphics, font, "$", 90, age, width, height, 0xFF55FF55, 2);
    }

    private static void falling(GuiGraphicsExtractor graphics, Font font, String symbol, int amount, long age,
                                int width, int height, int color, int seed) {
        Random random = new Random(seed);
        for (int i = 0; i < amount; i++) {
            int x = random.nextInt(Math.max(1, width));
            float speed = 0.06f + random.nextFloat() * 0.08f;
            int y = (int) (age * speed) - random.nextInt(Math.max(1, height));
            if (y > 0 && y < height) graphics.text(font, symbol, x, y, color);
        }
    }

    private static void confetti(GuiGraphicsExtractor graphics, long age, int width, int height) {
        int[] colors = {0xFFFFAA00, 0xFFFFD700, 0xFFFFFF55, 0xFFFFFFFF};
        Random random = new Random(3);
        for (int i = 0; i < 120; i++) {
            int x = random.nextInt(Math.max(1, width)) + (int) (Math.sin(age / 300.0 + i) * 6);
            float speed = 0.05f + random.nextFloat() * 0.09f;
            int y = (int) (age * speed) - random.nextInt(Math.max(1, height));
            if (y > 0 && y < height) graphics.fill(x, y, x + 3, y + 5, colors[i % colors.length]);
        }
    }

    private static void fireworks(GuiGraphicsExtractor graphics, long age, int width, int height) {
        int[] colors = {0xFFFF5555, 0xFF55FFFF, 0xFFFF55FF, 0xFF55FF55, 0xFFFFFF55};
        for (int burst = 0; burst < 8; burst++) {
            long t = age - burst * 600L;
            if (t < 0 || t > 1200) continue;
            Random random = new Random(burst * 31L + 7);
            int cx = width / 8 + random.nextInt(Math.max(1, width * 3 / 4));
            int cy = height / 8 + random.nextInt(Math.max(1, height / 2));
            double radius = Math.sqrt(t / 1200.0) * 60;
            for (int i = 0; i < 24; i++) {
                double angle = Math.PI * 2 * i / 24;
                int x = cx + (int) (Math.cos(angle) * radius);
                int y = cy + (int) (Math.sin(angle) * radius + t * t / 90000.0);
                graphics.fill(x, y, x + 2, y + 2, colors[burst % colors.length]);
            }
        }
    }

    private ResultOverlay() {
    }
}
