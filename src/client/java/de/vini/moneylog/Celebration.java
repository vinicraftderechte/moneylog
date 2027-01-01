package de.vini.moneylog;

import de.vini.moneylog.core.Direction;
import de.vini.moneylog.core.Money;
import de.vini.moneylog.core.PayMessages;
import de.vini.moneylog.core.Settings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

import java.math.BigDecimal;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Random;

/** Shows über den ganzen Bildschirm: Effekte und Text ohne Hintergrund. */
public final class Celebration {
    private static final String[] PAID = {"Kleine Spende", "Ehrenmann!", "Richtig stabil!", "Spendierhosen an!",
            "Großzügig wie ein König!", "Legende am Payen!", "Halber Milliardär-Move!", "KRASSER EHRENMANN!",
            "UNFASSBAR! Ehren-Gott!", "DER SERVER BEBT!", "EWIGE LEGENDE!!!"};
    private static final String[] GOT = {"Taschengeld", "Cha-Ching!", "Die Kasse klingelt!", "Fette Beute!",
            "Du bist reich!", "Geldspeicher voll!", "Halbe Milliarde!", "MILLIARDÄR!",
            "DAGOBERT IST NEIDISCH!", "DU BESITZT DEN SERVER!", "GELD-GOTT!!!"};

    private record Show(String headline, String phrase, int color, int tier, long length) {
    }

    private static final Deque<Show> queue = new ArrayDeque<>();
    private static Show current;
    private static long startedAt;

    /** Beim Bezahlen oder Bekommen. */
    public static void payment(PayMessages.Payment p) {
        Settings s = Storage.settings();
        boolean paid = p.direction() == Direction.SENT;
        if (!s.enabled || (paid ? !s.payShow : !s.receiveShow)) return;
        int tier = s.tier(p.amount());
        String headline = shortMoney(p.amount()) + (paid ? " an " + p.player() + " gepayt" : " von " + p.player() + " bekommen");
        add(new Show(headline, (paid ? PAID : GOT)[tier], paid ? s.colorSent.argb : s.colorReceived.argb, tier, length(tier)));
    }

    /** Nur die Effekte hinter dem MoneyLog-Ergebnis. */
    public static void effectsOnly(int tier) {
        if (tier > 0) add(new Show(null, null, 0, tier, length(tier)));
    }

    public static String phrase(int tier) {
        return tier == 0 ? "Fertig" : GOT[tier];
    }

    private static long length(int tier) {
        return tier == 0 ? 2500 : 3500 + tier * 450L;
    }

    private static String shortMoney(BigDecimal amount) {
        String text = Money.format(amount, true);
        return text.replace(" Mrd", "B").replace(" Mio", "M");
    }

    private static void add(Show show) {
        if (queue.size() < 5) queue.add(show);
    }

    public static void render(GuiGraphicsExtractor g) {
        long now = System.currentTimeMillis();
        if (current != null && now - startedAt > current.length()) current = null;
        if (current == null) {
            current = queue.poll();
            if (current == null) return;
            startedAt = now;
            sound(current.tier());
        }
        long age = now - startedAt;
        Settings s = Storage.settings();
        if (s.animations) effects(g, current.tier(), age, current.length(), s.strength.factor);
        if (current.headline() != null) texts(g, current, age, s);
    }

    private static void sound(int tier) {
        Settings s = Storage.settings();
        if (!s.sound || s.volume <= 0) return;
        float volume = s.volume / 100f;
        play(tier >= 7 ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE : tier >= 3 ? SoundEvents.PLAYER_LEVELUP
                : SoundEvents.NOTE_BLOCK_PLING.value(), 1f, volume);
        if (tier >= 5) play(SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 1f, volume);
        if (tier >= 8) play(SoundEvents.FIREWORK_ROCKET_TWINKLE, 1f, volume);
    }

    private static void play(SoundEvent sound, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
    }

    private static void texts(GuiGraphicsExtractor g, Show show, long age, Settings s) {
        Font font = Minecraft.getInstance().font;
        float base = (1.6f + show.tier() * 0.14f) * s.textSize / 100f;
        int y = g.guiHeight() / 4;
        int color = show.tier() >= 7 ? rainbow(age) : show.color();
        line(g, font, show.headline(), y, base, color, s.flyIn ? age : 10_000, show.length() - age, -1);
        line(g, font, show.phrase(), y + (int) (12 * base) + 4, base * 0.8f, show.tier() >= 7 ? rainbow(age + 500) : 0xFFFFD700,
                s.flyIn ? age - 300 : 10_000, show.length() - age, 1);
    }

    /** side -1 fliegt von links rein, +1 von rechts; am Ende fliegt der Text wieder raus. */
    private static void line(GuiGraphicsExtractor g, Font font, String text, int y, float scale, int color,
                             long age, long left, int side) {
        if (age <= 0) return;
        int screen = g.guiWidth();
        float textWidth = font.width(text);
        scale = Math.min(scale, (screen - 10) / Math.max(1f, textWidth));
        float x = (screen - textWidth * scale) / 2 + side * screen * offset(age, left);
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scale, scale);
        g.text(font, text, 0, 0, color);
        g.pose().popMatrix();
    }

    /**
     * Gemeinsames Reinfliegen für Payments und Money Log: 0 heißt am Platz, 1 eine Bildschirmbreite daneben.
     * Am Anfang schießt es kurz drüber hinaus, am Ende fliegt es wieder raus.
     */
    static float offset(long age, long left) {
        float in = Math.min(1f, Math.max(0, age) / 500f) - 1;
        float eased = 1 + 2.70158f * in * in * in + 1.70158f * in * in;
        float result = 1 - eased;
        if (left < 350) result -= 1 - left / 350f;
        return result;
    }

    static int rainbow(long age) {
        return 0xFF000000 | java.awt.Color.HSBtoRGB(Math.floorMod(age, 1500L) / 1500f, 0.8f, 1f);
    }

    /** Jede Stufe bringt etwas dazu. */
    private static void effects(GuiGraphicsExtractor g, int tier, long age, long length, float strength) {
        if (tier <= 0) return;
        int w = g.guiWidth();
        int h = g.guiHeight();
        Font font = Minecraft.getInstance().font;
        int extra = (int) (tier * strength * 10);
        falling(g, font, "✦", 20 + extra, age, w, h, 0xFFFFFF55, 1);
        if (tier >= 2) confetti(g, 30 + extra * 2, age, w, h);
        if (tier >= 3) falling(g, font, "$", 20 + extra, age, w, h, 0xFF55FF55, 2);
        if (tier >= 4) fireworks(g, (int) (tier * strength), age, w, h);
        if (tier >= 5) rings(g, age, w / 2, h / 4, tier >= 9 ? 4 : 2);
        if (tier >= 6) border(g, age, w, h, tier >= 8 ? rainbow(age) : 0xFFFFD700);
        if (tier >= 7 && age < 600) g.fill(0, 0, w, h, (int) (110 * strength * (1 - age / 600f)) << 24 | 0xFFFFFF);
        if (tier >= 8) falling(g, font, "◆", 25 + extra / 2, age, w, h, 0xFF55FFFF, 5);
        if (tier >= 9) rays(g, age, w, h);
        if (tier >= 10) falling(g, font, "★", 60, age * 2 % Math.max(1, length), w, h, rainbow(age), 9);
    }

    private static void falling(GuiGraphicsExtractor g, Font font, String symbol, int amount, long age,
                                int w, int h, int color, int seed) {
        Random random = new Random(seed);
        for (int i = 0; i < amount; i++) {
            int x = random.nextInt(Math.max(1, w));
            float speed = 0.07f + random.nextFloat() * 0.12f;
            int y = (int) (age * speed) - random.nextInt(Math.max(1, h / 2));
            if (y > 0 && y < h) g.text(font, symbol, x, y, color);
        }
    }

    private static void confetti(GuiGraphicsExtractor g, int amount, long age, int w, int h) {
        int[] colors = {0xFFFFAA00, 0xFFFFD700, 0xFFFF55FF, 0xFF55FFFF, 0xFF55FF55};
        Random random = new Random(3);
        for (int i = 0; i < amount; i++) {
            int x = random.nextInt(Math.max(1, w)) + (int) (Math.sin(age / 250.0 + i) * 8);
            float speed = 0.06f + random.nextFloat() * 0.12f;
            int y = (int) (age * speed) - random.nextInt(Math.max(1, h / 2));
            if (y > 0 && y < h) g.fill(x, y, x + 3, y + 5, colors[i % colors.length]);
        }
    }

    private static void fireworks(GuiGraphicsExtractor g, int bursts, long age, int w, int h) {
        int[] colors = {0xFFFF5555, 0xFF55FFFF, 0xFFFF55FF, 0xFF55FF55, 0xFFFFFF55};
        for (int burst = 0; burst < bursts * 2; burst++) {
            long t = age - burst * 280L;
            if (t < 0 || t > 1200) continue;
            Random random = new Random(burst * 31L + 7);
            int cx = w / 10 + random.nextInt(Math.max(1, w * 4 / 5));
            int cy = h / 10 + random.nextInt(Math.max(1, h * 3 / 5));
            double radius = Math.sqrt(t / 1200.0) * 70;
            for (int i = 0; i < 32; i++) {
                double angle = Math.PI * 2 * i / 32;
                int x = cx + (int) (Math.cos(angle) * radius);
                int y = cy + (int) (Math.sin(angle) * radius + t * t / 90000.0);
                g.fill(x, y, x + 2, y + 2, colors[burst % colors.length]);
            }
        }
    }

    private static void rings(GuiGraphicsExtractor g, long age, int cx, int cy, int count) {
        for (int ring = 0; ring < count; ring++) {
            long t = age - ring * 250L;
            if (t < 0 || t > 900) continue;
            double radius = t * 0.45;
            int color = (int) (255 * (1 - t / 900.0)) << 24 | 0xFFD700;
            for (int i = 0; i < 90; i++) {
                double angle = Math.PI * 2 * i / 90;
                int x = cx + (int) (Math.cos(angle) * radius);
                int y = cy + (int) (Math.sin(angle) * radius);
                g.fill(x, y, x + 2, y + 2, color);
            }
        }
    }

    private static void border(GuiGraphicsExtractor g, long age, int w, int h, int color) {
        int pulse = (int) (50 + 40 * Math.sin(age / 150.0));
        for (int i = 0; i < 6; i++) {
            int c = (pulse * (6 - i) / 6) << 24 | (color & 0xFFFFFF);
            g.fill(i * 2, i * 2, w - i * 2, i * 2 + 2, c);
            g.fill(i * 2, h - i * 2 - 2, w - i * 2, h - i * 2, c);
            g.fill(i * 2, i * 2 + 2, i * 2 + 2, h - i * 2 - 2, c);
            g.fill(w - i * 2 - 2, i * 2 + 2, w - i * 2, h - i * 2 - 2, c);
        }
    }

    private static void rays(GuiGraphicsExtractor g, long age, int w, int h) {
        for (int i = 0; i < 24; i++) {
            double angle = Math.PI * 2 * i / 24 + age / 1400.0;
            for (int d = 60; d < w / 2; d += 9) {
                int x = w / 2 + (int) (Math.cos(angle) * d);
                int y = h / 4 + (int) (Math.sin(angle) * d);
                if (y >= 0 && y < h) g.fill(x, y, x + 2, y + 2, 0x55FFD700);
            }
        }
    }

    private Celebration() {
    }
}
