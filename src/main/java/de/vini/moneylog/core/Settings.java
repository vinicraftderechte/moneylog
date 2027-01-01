package de.vini.moneylog.core;

import java.math.BigDecimal;

/** Alle Einstellungen der Mod. Wird als JSON gespeichert. */
public class Settings {
    /** Jeder Server hat eigene Befehle. Neue Server kommen hier dazu (plus passender Parser). */
    public enum Server {
        HUGOSMP("HugoSMP", "money log %d %s");

        public final String title;
        public final String logCommand; // %d = Seite, %s = Spieler

        Server(String title, String logCommand) {
            this.title = title;
            this.logCommand = logCommand;
        }
    }

    public enum Strength {
        WENIG(0.4f), NORMAL(0.7f), KRASS(1f);

        public final float factor;

        Strength(float factor) { this.factor = factor; }
    }

    public enum Accent {
        MINT(0xFF6FEBB8), BLAU(0xFF5FB4FF), PINK(0xFFFF7AC6), LILA(0xFFB18CFF), GOLD(0xFFFFC14A), ROT(0xFFFF6B6B);

        public final int argb;

        Accent(int argb) { this.argb = argb; }
    }

    public enum Display { BEIDES, NUR_CHAT, NUR_OVERLAY }
    public enum Position { OBEN_LINKS, OBEN_MITTE, OBEN_RECHTS, MITTE_LINKS, MITTE_RECHTS, MITTE }

    public enum MenuSize {
        KLEIN(0.6f), MITTEL(0.75f), GROSS(0.95f);

        public final float factor;

        MenuSize(float factor) { this.factor = factor; }
    }
    public enum Basis { BEKOMMEN, PLUS }
    public enum Tint {
        GRUEN(0xFF55FF55), ROT(0xFFFF5555), GELB(0xFFFFFF55), GOLD(0xFFFFAA00),
        BLAU(0xFF55AAFF), PINK(0xFFFF77DD), WEISS(0xFFFFFFFF);

        public final int argb;

        Tint(int argb) { this.argb = argb; }
    }

    public boolean enabled = true;
    public Server server = Server.HUGOSMP;
    public Display display = Display.BEIDES;
    public Position position = Position.OBEN_RECHTS;
    public int durationSeconds = 10;
    public boolean sound = true;
    public int volume = 100;               // Prozent
    public boolean shortNumbers = false;
    public boolean progress = true;
    public boolean copyButton = true;
    public boolean animations = true;
    public boolean flyIn = true;           // Zahlen fliegen rein
    public Basis basis = Basis.BEKOMMEN;
    public long[] tiers = {1_000_000L, 5_000_000L, 10_000_000L, 50_000_000L, 100_000_000L,
            500_000_000L, 1_000_000_000L, 10_000_000_000L, 50_000_000_000L, 100_000_000_000L};
    public boolean payShow = true;         // Show beim Bezahlen
    public boolean receiveShow = true;     // Show beim Bekommen
    public Accent accent = Accent.MINT;
    public boolean logEnabled = true;      // Module einzeln an und aus
    public boolean payEnabled = true;
    public boolean msgEnabled = true;
    public boolean logBackground = true;
    public boolean payBackground = false;
    public boolean msgBackground = true;
    public Position payPosition = Position.OBEN_MITTE;
    public Position msgPosition = Position.OBEN_MITTE;
    public boolean msgReceived = true;
    public boolean msgSent = true;
    public int msgSeconds = 5;
    public boolean savingsEnabled = true;  // Sparziel
    public boolean savingsBar = true;
    public Position savingsPosition = Position.OBEN_LINKS;
    public boolean debtsEnabled = true;
    public boolean donorsEnabled = true;
    public Strength strength = Strength.KRASS;
    public int textSize = 100;             // Prozent
    public java.util.List<String> favorites = new java.util.ArrayList<>();
    public int scale = 100;                // Prozent
    public int opacity = 70;               // Prozent
    public Tint colorReceived = Tint.GRUEN;
    public Tint colorSent = Tint.ROT;
    public Tint colorNet = Tint.GELB;
    public boolean showName = true;
    public boolean showReceived = true;
    public boolean showSent = true;
    public boolean showNet = true;
    public boolean showCount = false;
    public MenuSize menuSize = MenuSize.MITTEL;
    public int configVersion = 0;
    public int maxPages = 0;               // 0 = alle
    public double pageDelaySeconds = 1.5;

    /** Alles wieder wie am Anfang. */
    public void reset() {
        Settings fresh = new Settings();
        try {
            for (java.lang.reflect.Field field : Settings.class.getFields()) {
                if (!java.lang.reflect.Modifier.isStatic(field.getModifiers())) field.set(this, field.get(fresh));
            }
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
        fix();
    }

    /** Repariert fehlende oder unsinnige Werte aus der Datei. */
    public Settings fix() {
        Settings d = new Settings();
        if (server == null) server = d.server;
        if (strength == null) strength = d.strength;
        if (favorites == null) favorites = d.favorites;
        textSize = clamp(textSize, 50, 150);
        if (display == null) display = d.display;
        if (position == null) position = d.position;
        if (menuSize == null) menuSize = d.menuSize;
        // Ab 1.22 erscheint das Ergebnis einmalig in der Bildschirmmitte, danach frei wählbar
        if (configVersion < 2) {
            position = Position.MITTE;
            configVersion = 2;
        }
        if (basis == null) basis = d.basis;
        if (colorReceived == null) colorReceived = d.colorReceived;
        if (colorSent == null) colorSent = d.colorSent;
        if (colorNet == null) colorNet = d.colorNet;
        tiers = d.tiers; // feste Stufen, nicht mehr einstellbar
        if (accent == null) accent = d.accent;
        if (payPosition == null) payPosition = d.payPosition;
        if (msgPosition == null) msgPosition = d.msgPosition;
        msgSeconds = clamp(msgSeconds, 2, 30);
        if (savingsPosition == null) savingsPosition = d.savingsPosition;
        durationSeconds = clamp(durationSeconds, 3, 60);
        volume = clamp(volume, 0, 100);
        scale = clamp(scale, 50, 200);
        opacity = clamp(opacity, 0, 100);
        maxPages = Math.max(0, maxPages);
        pageDelaySeconds = Math.max(1.5, Math.min(10, pageDelaySeconds));
        return this;
    }

    /** 0 = keine Stufe, 1 bis 10 = höchste erreichte Stufe. */
    public int tier(BigDecimal amount) {
        int tier = 0;
        for (int i = 0; i < tiers.length; i++) {
            if (tiers[i] > 0 && amount.compareTo(BigDecimal.valueOf(tiers[i])) >= 0) tier = i + 1;
        }
        return tier;
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
