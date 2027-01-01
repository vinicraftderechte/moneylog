package de.vini.moneylog;

import com.mojang.blaze3d.platform.InputConstants;
import de.vini.moneylog.core.Money;
import de.vini.moneylog.core.Settings;
import de.vini.moneylog.core.Wallet;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;
import java.util.function.Function;
import java.util.function.Supplier;

/** Hauptmenü mit Kacheln. Wird auf 640x356 gezeichnet und passend skaliert. */
public class DashboardScreen extends Screen {
    private static final int W = 640;
    private static final int H = 356;
    private static final int WHITE = 0xFFF4F0F2;
    private static final int GREY = 0xFF9C929A;
    private static final int PANEL = 0x12FFFFFF;
    private static final int HOVER = 0x26FFFFFF;
    private static final int LINE = 0x22FFFFFF;
    private static final int LINE_HOVER = 0x66FFFFFF;
    private static final int ROWS = 8;
    static final String LOG = "Money Log";
    static final String PAY = "Payments";
    static final String MSG = "Messages";
    static final String SAVE = "Sparziel";
    static final String DEBTS = "Schulden";
    static final String TOP = "Top-Spender";
    private static final String CHAT = "Chat";
    private static final String GENERAL = "Allgemein";
    private static final String MONEY = "Geld";
    private static final String KEY = "Öffnungstaste";
    private static final String RESET = "Zurücksetzen";
    private static final int MAX_FAVORITES = 6;

    /** Zahl, die man auswählen oder selbst eintippen kann. */
    private record Number(double[] presets, double min, double max, String unit, DoubleSupplier get, DoubleConsumer set) {
    }

    /** Feste Auswahl. */
    private record Pick(List<String> names, List<Integer> colors, Supplier<Integer> get, Consumer<Integer> set) {
    }

    /** Genau eines von toggle, number, pick oder run ist gesetzt. */
    private record Module(String group, String title, String text, String icon, int color,
                          BooleanSupplier toggle, Runnable flip, Number number, Pick pick, Runnable run) {
    }

    private record Hit(int x, int y, int w, int h, Runnable action) {
    }

    private final Screen parent;
    private final List<Module> modules = new ArrayList<>();
    private final List<Hit> hits = new ArrayList<>();
    private String search = "";
    /** null = Übersicht mit den Spalten, sonst die offene Seite. */
    private String page;
    /** Offenes Auswahlfenster. */
    private Module editing;
    private String typed = "";
    /** Taste, die gerade neu belegt wird. */
    private KeyMapping waitingKey;
    private int activeScroll;
    // Eingabefelder der Schulden-Seite: Name, Betrag, Notiz
    private final String[] fields = {"", "", ""};
    private int focus = -1;
    private long ignoreTypingUntil;
    private long resetArmedUntil;
    private float scale = 1;
    private float left;
    private float top;
    /** Weiche Übergänge: 0 bis 1 je Kachel, Knopf oder Schalter. */
    private final java.util.Map<String, Float> fades = new java.util.HashMap<>();
    private long lastFrame;
    private float step;

    public DashboardScreen(Screen parent) {
        this(parent, null);
    }

    DashboardScreen(Screen parent, String page) {
        super(Component.literal(Brand.NAME));
        this.parent = parent;
        this.page = page;
        build();
    }

    private void build() {
        Settings s = Storage.settings();
        int blue = 0xFF62B6FF;
        int gold = 0xFFFFC14A;
        int green = 0xFF55E08A;
        int red = 0xFFFF6B6B;
        int pink = 0xFFFF86C8;
        int violet = 0xFFB59CFF;

        action(MONEY, LOG, "Verlauf", "list", gold, () -> open(LOG));
        action(MONEY, PAY, "Effekte", "coin", green, () -> open(PAY));
        action(MONEY, SAVE, "Tagesziel", "up", violet, () -> open(SAVE));
        action(MONEY, DEBTS, "Wer schuldet wem", "list", red, () -> open(DEBTS));
        action(MONEY, TOP, "Wer dir gibt", "spark", blue, () -> open(TOP));
        modules.add(new Module(SAVE, "Tagesziel", null, "coin", gold, null, null,
                new Number(new double[]{1_000_000, 10_000_000, 100_000_000, 1_000_000_000}, 0, 1e15, "$",
                        () -> Storage.wallet().goal.doubleValue(), v -> {
                    Storage.wallet().setGoal(BigDecimal.valueOf(v));
                    Storage.saveWallet();
                }), null, null));
        toggle(SAVE, "Balken zeigen", "Immer auf dem Bildschirm", "bar", green, () -> s.savingsBar, v -> s.savingsBar = v);
        pick(SAVE, "Balken-Position", "pin", red, Settings.Position.values(), () -> s.savingsPosition, v -> s.savingsPosition = v, v -> nice(v.name()));
        action(SAVE, "Heute auf 0", "Neu anfangen", "replay", red, () -> {
            Storage.wallet().today = BigDecimal.ZERO;
            Storage.wallet().goalAnnounced = false;
            Storage.saveWallet();
        });
        action(CHAT, MSG, "Nachrichten", "chat", blue, () -> open(MSG));
        toggle(MSG, "Empfangen", "Wenn dir jemand schreibt", "down", green, () -> s.msgReceived, v -> s.msgReceived = v);
        toggle(MSG, "Gesendet", "Wenn du schreibst", "up", red, () -> s.msgSent, v -> s.msgSent = v);
        toggle(MSG, "Nachricht-Hintergrund", "Kasten dahinter", "back", violet, () -> s.msgBackground, v -> s.msgBackground = v);
        pick(MSG, "Nachricht-Position", "pin", red, Settings.Position.values(), () -> s.msgPosition, v -> s.msgPosition = v, v -> nice(v.name()));
        number(MSG, "Nachricht-Dauer", "clock", gold, new double[]{3, 5, 8, 12}, 2, 30, "Sekunden", () -> s.msgSeconds, v -> s.msgSeconds = (int) v);
        toggle(PAY, "Pay-Hintergrund", "Kasten dahinter", "back", violet, () -> s.payBackground, v -> s.payBackground = v);
        pick(PAY, "Pay-Position", "pin", red, Settings.Position.values(), () -> s.payPosition, v -> s.payPosition = v, v -> nice(v.name()));
        toggle(LOG, "Hintergrund", "Kasten dahinter", "back", violet, () -> s.logBackground, v -> s.logBackground = v);
        action(LOG, "Letztes Ergebnis", "Nochmal zeigen", "replay", blue, () -> {
            onClose();
            MoneyLogClient.run("last");
        });
        action(LOG, "Verlauf", "Die letzten 10", "clock", green, () -> {
            onClose();
            MoneyLogClient.run("history");
        });
        action(LOG, "Stopp", "Abfrage abbrechen", "stop", red, () -> MoneyLogClient.run("stop"));

        pick(LOG, "Position", "pin", red, Settings.Position.values(), () -> s.position, v -> s.position = v, v -> nice(v.name()));
        number(LOG, "Dauer", "clock", gold, new double[]{5, 10, 30, 60}, 3, 60, "Sekunden", () -> s.durationSeconds, v -> s.durationSeconds = (int) v);
        number(LOG, "Größe", "size", blue, new double[]{75, 100, 125, 150}, 50, 200, "%", () -> s.scale, v -> s.scale = (int) v);
        number(LOG, "Deckkraft", "back", violet, new double[]{0, 30, 70, 100}, 0, 100, "%", () -> s.opacity, v -> s.opacity = (int) v);
        toggle(LOG, "Fortschritt", "Seitenzahl beim Laden", "bar", green, () -> s.progress, v -> s.progress = v);
        pick(LOG, "Ergebnis in", "chat", blue, Settings.Display.values(), () -> s.display, v -> s.display = v, v -> nice(v.name()));
        toggle(LOG, "Kurze Zahlen", "1,5 Mio statt 1.500.000", "hash", gold, () -> s.shortNumbers, v -> s.shortNumbers = v);
        toggle(LOG, "Kopieren-Knopf", "Im Chat kopieren", "copy", violet, () -> s.copyButton, v -> s.copyButton = v);
        number(LOG, "Seiten", "pages", blue, new double[]{0, 5, 10, 50}, 0, 9999, "(0 = alle)", () -> s.maxPages, v -> s.maxPages = (int) v);
        number(LOG, "Seiten-Pause", "pause", gold, new double[]{1.5, 2, 3, 5}, 1.5, 10, "Sekunden", () -> s.pageDelaySeconds, v -> s.pageDelaySeconds = v);
        color("Farbe Bekommen", () -> s.colorReceived, v -> s.colorReceived = v);
        color("Farbe Gezahlt", () -> s.colorSent, v -> s.colorSent = v);
        color("Farbe Plus", () -> s.colorNet, v -> s.colorNet = v);
        toggle(LOG, "Name zeigen", "Name im Ergebnis", "tag", gold, () -> s.showName, v -> s.showName = v);
        toggle(LOG, "Bekommen zeigen", "Zeile mit Einnahmen", "down", green, () -> s.showReceived, v -> s.showReceived = v);
        toggle(LOG, "Gezahlt zeigen", "Zeile mit Ausgaben", "up", red, () -> s.showSent, v -> s.showSent = v);
        toggle(LOG, "Plus zeigen", "Was übrig bleibt", "plus", gold, () -> s.showNet, v -> s.showNet = v);
        toggle(LOG, "Anzahl zeigen", "Wie viele Zahlungen", "count", blue, () -> s.showCount, v -> s.showCount = v);
        pick(LOG, "Animation nach", "spark", pink, Settings.Basis.values(), () -> s.basis, v -> s.basis = v, v -> nice(v.name()));

        toggle(PAY, "Pay-Show", "Wenn du bezahlst", "up", red, () -> s.payShow, v -> s.payShow = v);
        toggle(PAY, "Bekommen", "Wenn du Geld kriegst", "down", green, () -> s.receiveShow, v -> s.receiveShow = v);
        toggle(PAY, "Effekte", "Feuerwerk und Regen", "spark", pink, () -> s.animations, v -> s.animations = v);
        pick(PAY, "Stärke", "volume", gold, Settings.Strength.values(), () -> s.strength, v -> s.strength = v, v -> nice(v.name()));
        toggle(PAY, "Reinfliegen", "Payments und Money Log", "fly", blue, () -> s.flyIn, v -> s.flyIn = v);
        number(PAY, "Textgröße", "text", violet, new double[]{75, 100, 125, 150}, 50, 150, "%", () -> s.textSize, v -> s.textSize = (int) v);
        toggle(PAY, "Ton", "Geräusche dazu", "sound", blue, () -> s.sound, v -> s.sound = v);
        number(PAY, "Lautstärke", "volume", green, new double[]{25, 50, 75, 100}, 0, 100, "%", () -> s.volume, v -> s.volume = (int) v);

        toggle(GENERAL, "Mod an", "Alles ein oder aus", "power", green, () -> s.enabled, v -> s.enabled = v);
        pick(GENERAL, "Server", "server", blue, Settings.Server.values(), () -> s.server, v -> s.server = v, v -> v.title);
        Settings.Accent[] accents = Settings.Accent.values();
        modules.add(new Module(GENERAL, "Menüfarbe", null, "drop", violet, null, null, null,
                new Pick(java.util.Arrays.stream(accents).map(a -> nice(a.name())).toList(),
                        java.util.Arrays.stream(accents).map(a -> a.argb).toList(),
                        () -> s.accent.ordinal(), i -> s.accent = accents[i]), null));
        action(GENERAL, KEY, "", "power", gold, () -> waitingKey = MoneyLogClient.openKey);
        pick(GENERAL, "Menügröße", "size", blue, Settings.MenuSize.values(), () -> s.menuSize, v -> s.menuSize = v,
                v -> v == Settings.MenuSize.GROSS ? "Groß" : nice(v.name()));
        action(GENERAL, "Favoriten leeren", "Alle Herzen entfernen", "heart", pink, () -> s.favorites.clear());
        action(GENERAL, RESET, "Alles wie am Anfang", "replay", red, () -> {
            if (System.currentTimeMillis() < resetArmedUntil) {
                s.reset();
                resetArmedUntil = 0;
            } else {
                resetArmedUntil = System.currentTimeMillis() + 3000;
            }
        });
    }

    private void action(String group, String title, String text, String icon, int color, Runnable run) {
        modules.add(new Module(group, title, text, icon, color, null, null, null, null, run));
    }

    private void toggle(String group, String title, String text, String icon, int color, BooleanSupplier get, Consumer<Boolean> set) {
        modules.add(new Module(group, title, text, icon, color, get, () -> set.accept(!get.getAsBoolean()), null, null, null));
    }

    private void number(String group, String title, String icon, int color, double[] presets, double min, double max,
                        String unit, DoubleSupplier get, DoubleConsumer set) {
        modules.add(new Module(group, title, null, icon, color, null, null, new Number(presets, min, max, unit, get, set), null, null));
    }

    private <T extends Enum<T>> void pick(String group, String title, String icon, int color, T[] values,
                                          Supplier<T> get, Consumer<T> set, Function<T, String> name) {
        modules.add(new Module(group, title, null, icon, color, null, null, null,
                new Pick(java.util.Arrays.stream(values).map(name).toList(), null,
                        () -> get.get().ordinal(), i -> set.accept(values[i])), null));
    }

    private void color(String title, Supplier<Settings.Tint> get, Consumer<Settings.Tint> set) {
        Settings.Tint[] tints = Settings.Tint.values();
        modules.add(new Module(LOG, title, null, "drop", 0, null, null, null,
                new Pick(java.util.Arrays.stream(tints).map(t -> nice(t.name())).toList(),
                        java.util.Arrays.stream(tints).map(t -> t.argb).toList(),
                        () -> get.get().ordinal(), i -> set.accept(tints[i])), null));
    }

    private static String nice(String name) {
        String text = name.replace("UE", "Ü").replace('_', ' ').toLowerCase(Locale.GERMANY);
        return Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }

    private static String format(double value) {
        return value == Math.rint(value) ? String.valueOf((long) value) : String.valueOf(value).replace('.', ',');
    }

    private int accent() {
        return Storage.settings().accent.argb;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        // Auf ganze (oder halbe) Bildschirmpixel einrasten, damit Schrift und Ecken scharf bleiben
        float gui = (float) minecraft.getWindow().getGuiScale();
        float fit = Math.min(width * gui / W, height * gui / H);
        float k = (float) Math.floor(fit * Storage.settings().menuSize.factor * 2) / 2f;
        if (k < 1) k = Math.min(1, fit);
        Ui.k = k;
        scale = k / gui;
        left = Math.round((width * gui - W * k) / 2) / gui;
        top = Math.round((height * gui - H * k) / 2) / gui;
        long now = System.currentTimeMillis();
        step = Math.min(1f, (now - lastFrame) / 90f);
        lastFrame = now;
        int mx = (int) ((mouseX - left) / scale);
        int my = (int) ((mouseY - top) / scale);
        hits.clear();
        g.pose().pushMatrix();
        g.pose().translate(left, top);
        g.pose().scale(scale, scale);

        Ui.panel(g, 0, 0, W, H, 14, 0xDC241719, 0x38FFFFFF);
        // Unter einem offenen Fenster darf nichts aufleuchten
        boolean blocked = editing != null || waitingKey != null;
        int hx = blocked ? -1 : mx;
        int hy = blocked ? -1 : my;
        header(g, hx, hy);
        if (page == null && search.isEmpty()) overview(g, hx, hy);
        else grid(g, hx, hy);
        footer(g, hx, hy);
        if (editing != null) popup(g, mx, my);
        if (waitingKey != null) keyPrompt(g);
        g.pose().popMatrix();
    }

    private void header(GuiGraphicsExtractor g, int mx, int my) {
        Settings s = Storage.settings();
        int accent = accent();
        Ui.logo(g, 12, 3);
        int x = 12 + Ui.LOGO_WIDTH + 8;
        Ui.panel(g, x, 9, font.width(Brand.VERSION) + 12, 16, 6, 0xFFFFC14A, 0xFFFFD780);
        g.text(font, Brand.VERSION, x + 6, 13, 0xFF241400, false);
        x += font.width(Brand.VERSION) + 18;
        Ui.panel(g, x, 9, font.width(s.server.title) + 22, 16, 8, PANEL, LINE);
        Ui.round(g, x + 7, 15, 4, 4, 2, 0xFF4CE08A);
        g.text(font, s.server.title, x + 15, 13, WHITE, false);

        Ui.panel(g, 300, 8, 306, 18, 7, search.isEmpty() ? PANEL : HOVER, search.isEmpty() ? LINE : Ui.alpha(accent, 0xA0));
        Ui.icon(g, "search", 308, 12, 10, search.isEmpty() ? GREY : accent);
        g.text(font, search.isEmpty() ? "Suchen ... (einfach lostippen)" : search + "_", 323, 13, search.isEmpty() ? GREY : WHITE, false);
        squareButton(g, mx, my, 612, 8, "gear", () -> open(GENERAL));
    }

    /** Läuft weich auf 1 (an) oder 0 (aus) zu. */
    private float fade(String key, boolean on) {
        float target = on ? 1 : 0;
        float value = fades.getOrDefault(key, target);
        value = value < target ? Math.min(target, value + step) : Math.max(target, value - step);
        fades.put(key, value);
        return value;
    }

    private void squareButton(GuiGraphicsExtractor g, int mx, int my, int x, int y, String icon, Runnable action) {
        float hover = fade("sq" + x + ":" + y, over(mx, my, x, y, 18, 18));
        Ui.panel(g, x, y, 18, 18, 7, Ui.mix(PANEL, HOVER, hover), Ui.mix(LINE, LINE_HOVER, hover));
        Ui.icon(g, icon, x + 4, y + 4, 10, WHITE);
        hits.add(new Hit(x, y, 18, 18, action));
    }

    private void overview(GuiGraphicsExtractor g, int mx, int my) {
        Ui.panel(g, 8, 34, 624, 79, 10, 0x12FFC14A, 0x70FFC14A);
        Ui.icon(g, "heart", 16, 38, 9, 0xFFFF6688);
        g.text(font, "Favoriten", 29, 39, 0xFFFFC14A, false);
        List<Module> favorites = favorites();
        for (int i = 0; i < favorites.size(); i++) {
            tile(g, mx, my, favorites.get(i), 14 + i % 3 * 205, 50 + i / 3 * 31, 201);
        }
        if (favorites.isEmpty()) {
            g.centeredText(font, "Klick auf das Herz an einer Kachel, dann erscheint sie hier.", W / 2, 70, GREY);
        }

        String[] heads = {MONEY, CHAT, "Kommt noch", "Kommt noch", "Aktiv"};
        String[] icons = {"coin", "chat", "soon", "soon", "power"};
        int[] colors = {0xFFFFC14A, 0xFF62B6FF, GREY, GREY, 0xFF55E08A};
        for (int c = 0; c < 5; c++) {
            int cx = 8 + c * 126;
            Ui.panel(g, cx, 118, 120, 208, 10, 0x0AFFFFFF, LINE);
            Ui.icon(g, icons[c], cx + 8, 124, 10, colors[c]);
            g.text(font, heads[c], cx + 22, 125, colors[c] == GREY ? GREY : WHITE, false);
        }
        int money = 0;
        int chat = 0;
        List<Module> active = new ArrayList<>();
        for (Module module : modules) {
            if (module.group().equals(MONEY)) tile(g, mx, my, module, 12, 138 + money++ * 32, 112);
            if (module.group().equals(CHAT)) tile(g, mx, my, module, 138, 138 + chat++ * 32, 112);
            if (isModule(module) && enabled(module.title())) active.add(module);
        }
        int visible = 5;
        activeScroll = Math.max(0, Math.min(activeScroll, active.size() - visible));
        for (int i = activeScroll; i < Math.min(active.size(), activeScroll + visible); i++) {
            Module module = active.get(i);
            card(g, mx, my, 516, 138 + (i - activeScroll) * 32, 112, module.title(), "Läuft", module.icon(), module.color(),
                    () -> open(module.title()));
        }
        if (active.isEmpty()) g.text(font, "Alles aus", 522, 145, GREY, false);
        if (active.size() > visible) g.text(font, "scrollen ▼", 522, 313, GREY, false);
    }

    private static boolean isModule(Module module) {
        return module.group().equals(MONEY) || module.group().equals(CHAT);
    }

    private static boolean enabled(String module) {
        Settings s = Storage.settings();
        return switch (module) {
            case LOG -> s.logEnabled;
            case PAY -> s.payEnabled;
            case MSG -> s.msgEnabled;
            case SAVE -> s.savingsEnabled;
            case DEBTS -> s.debtsEnabled;
            default -> s.donorsEnabled;
        };
    }

    private static void flipEnabled(String module) {
        Settings s = Storage.settings();
        switch (module) {
            case LOG -> s.logEnabled = !s.logEnabled;
            case PAY -> s.payEnabled = !s.payEnabled;
            case MSG -> s.msgEnabled = !s.msgEnabled;
            case SAVE -> s.savingsEnabled = !s.savingsEnabled;
            case DEBTS -> s.debtsEnabled = !s.debtsEnabled;
            default -> s.donorsEnabled = !s.donorsEnabled;
        }
    }

    /** Kopf einer Modul-Seite: eigene Taste und An/Aus. */
    private void moduleHeader(GuiGraphicsExtractor g, int mx, int my) {
        KeyMapping key = MoneyLogClient.moduleKeys.get(page);
        String label = key.isUnbound() ? "Taste" : "Taste: " + key.getTranslatedKeyMessage().getString();
        int w = font.width(label) + 16;
        button(g, mx, my, 566 - w, 37, w, label, false, () -> waitingKey = key);
        boolean on = enabled(page);
        g.text(font, on ? "An" : "Aus", 576, 41, on ? 0xFF55E08A : 0xFFFF6B6B, false);
        float slide = fade("module" + page, on);
        Ui.round(g, 598, 38, 28, 14, 7, Ui.mix(0x38FFFFFF, 0xFF3ECF6A, slide));
        Ui.round(g, 600 + Math.round(14 * slide), 40, 10, 10, 5, 0xFFFFFFFF);
        String module = page;
        hits.add(new Hit(572, 36, 56, 18, () -> flipEnabled(module)));
    }

    /** Gespeicherte Kacheln in der Reihenfolge, in der sie angeklickt wurden. */
    private List<Module> favorites() {
        List<Module> result = new ArrayList<>();
        for (String title : Storage.settings().favorites) {
            for (Module module : modules) {
                if (module.title().equals(title) && !module.group().equals(GENERAL) && result.size() < MAX_FAVORITES) {
                    result.add(module);
                }
            }
        }
        return result;
    }

    /** Kachel ohne Herz, für die Liste der laufenden Module. */
    private void card(GuiGraphicsExtractor g, int mx, int my, int x, int y, int w, String title, String text,
                      String icon, int color, Runnable action) {
        float hover = fade("card" + x + ":" + y, over(mx, my, x, y, w, 29));
        Ui.panel(g, x, y, w, 29, 8, Ui.mix(PANEL, HOVER, hover), Ui.mix(LINE, LINE_HOVER, hover));
        iconBox(g, x + 5, y + 5, icon, color);
        g.text(font, title, x + 29, y + 5, WHITE, false);
        g.text(font, text, x + 29, y + 17, 0xFF55E08A, false);
        hits.add(new Hit(x, y, w, 29, action));
    }

    private void iconBox(GuiGraphicsExtractor g, int x, int y, String icon, int color) {
        Ui.panel(g, x, y, 19, 19, 6, Ui.alpha(color, 0x22), Ui.alpha(color, 0x50));
        Ui.icon(g, icon, x + 4, y + 4, 11, color);
    }

    /** Einträge einer Seite: erst untereinander, dann in der nächsten Spalte. */
    private void grid(GuiGraphicsExtractor g, int mx, int my) {
        String wanted = search.toLowerCase(Locale.GERMANY);
        String title = !wanted.isEmpty() ? "Suche" : page.equals(GENERAL) ? "Einstellungen"
                : (page.equals(MSG) ? CHAT : MONEY) + "  >  " + page;
        Ui.panel(g, 8, 31, 624, 295, 10, 0x0AFFFFFF, LINE);
        button(g, mx, my, 14, 37, 70, "< Zurück", true, () -> open(null));
        g.text(font, title, 94, 41, WHITE, false);
        if (wanted.isEmpty() && !page.equals(GENERAL)) moduleHeader(g, mx, my);
        if (wanted.isEmpty()) {
            if (page.equals(SAVE)) savingsList(g);
            if (page.equals(DEBTS)) debtPage(g, mx, my);
            if (page.equals(TOP)) donorList(g, mx, my);
        }
        int index = 0;
        for (Module module : modules) {
            boolean show = !wanted.isEmpty()
                    ? module.title().toLowerCase(Locale.GERMANY).contains(wanted)
                    : module.group().equals(page);
            if (isModule(module) && wanted.isEmpty()) show = false;
            if (!show || index >= ROWS * 3) continue;
            tile(g, mx, my, module, 14 + index / ROWS * 205, 60 + index % ROWS * 33, 201);
            index++;
        }
    }

    private static String money(double value) {
        return Money.format(BigDecimal.valueOf(value), true);
    }

    private void savingsList(GuiGraphicsExtractor g) {
        Wallet wallet = Storage.wallet();
        g.text(font, "Heute bekommen: " + Savings.money(wallet.today), 226, 64, 0xFFFFC14A, false);
        g.text(font, "Letzte Tage", 226, 82, WHITE, false);
        if (wallet.days.isEmpty()) g.text(font, "Noch kein Tag abgeschlossen.", 226, 98, GREY, false);
        for (int i = 0; i < Math.min(11, wallet.days.size()); i++) {
            Wallet.Day day = wallet.days.get(i);
            int y = 96 + i * 20;
            boolean reached = day.goal.signum() > 0 && day.income.compareTo(day.goal) >= 0;
            Ui.panel(g, 222, y, 402, 17, 6, PANEL, LINE);
            g.text(font, Savings.date(day.date), 230, y + 5, GREY, false);
            g.text(font, Savings.money(day.income), 330, y + 5, reached ? 0xFF55E08A : WHITE, false);
            if (day.goal.signum() > 0) {
                g.text(font, reached ? "Ziel geschafft" : "Ziel " + Savings.money(day.goal), 470, y + 5, GREY, false);
            }
        }
    }

    private void debtPage(GuiGraphicsExtractor g, int mx, int my) {
        int[] xs = {16, 124, 212};
        int[] widths = {102, 82, 178};
        String[] hints = {"Name", "Betrag (5m)", "Notiz"};
        for (int i = 0; i < 3; i++) {
            int field = i;
            Ui.panel(g, xs[i], 60, widths[i], 18, 6, 0x50000000, focus == i ? accent() : LINE);
            String shown = fields[i].isEmpty() && focus != i ? hints[i] : fields[i] + (focus == i ? "_" : "");
            g.text(font, font.plainSubstrByWidth(shown, widths[i] - 10), xs[i] + 6, 65, fields[i].isEmpty() ? GREY : WHITE, false);
            hits.add(new Hit(xs[i], 60, widths[i], 18, () -> focus = field));
        }
        button(g, mx, my, 398, 61, 108, "Schuldet mir", true, () -> addDebt(false));
        button(g, mx, my, 512, 61, 108, "Ich schulde", false, () -> addDebt(true));
        debtColumn(g, mx, my, 16, "Schuldet mir", false, 0xFF55E08A);
        debtColumn(g, mx, my, 322, "Ich schulde", true, 0xFFFF6B6B);
    }

    private void debtColumn(GuiGraphicsExtractor g, int mx, int my, int x, String title, boolean iOwe, int color) {
        List<Wallet.Debt> list = Storage.wallet().debts.stream().filter(d -> d.iOwe == iOwe).toList();
        BigDecimal sum = list.stream().map(d -> d.amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        g.text(font, title + ": " + Savings.money(sum), x + 2, 86, color, false);
        for (int i = 0; i < Math.min(7, list.size()); i++) {
            Wallet.Debt debt = list.get(i);
            int y = 98 + i * 31;
            Ui.panel(g, x, y, 298, 28, 7, PANEL, LINE);
            g.text(font, debt.player, x + 8, y + 5, WHITE, false);
            g.text(font, font.plainSubstrByWidth(debt.note, 250), x + 8, y + 16, GREY, false);
            String amount = Savings.money(debt.amount);
            g.text(font, amount, x + 272 - font.width(amount), y + 5, color, false);
            squareButton(g, mx, my, x + 276, y + 5, "stop", () -> {
                Storage.wallet().debts.remove(debt);
                Storage.saveWallet();
            });
        }
        if (list.isEmpty()) g.text(font, "Nichts offen.", x + 2, 102, GREY, false);
        if (list.size() > 7) g.text(font, "+ " + (list.size() - 7) + " weitere", x + 2, 315, GREY, false);
    }

    private void addDebt(boolean iOwe) {
        BigDecimal amount = Money.parse(fields[1]);
        if (!fields[0].matches("\\.?[A-Za-z0-9_]{3,16}") || amount == null || amount.signum() <= 0) {
            focus = fields[0].length() < 3 ? 0 : 1;
            return;
        }
        Storage.wallet().addDebt(fields[0], amount, fields[2], iOwe);
        Storage.saveWallet();
        fields[0] = fields[1] = fields[2] = "";
    }

    private void donorList(GuiGraphicsExtractor g, int mx, int my) {
        var top = Storage.wallet().topDonors(10);
        if (top.isEmpty()) {
            g.centeredText(font, "Noch hat dir niemand etwas gezahlt.", W / 2, 150, GREY);
            return;
        }
        BigDecimal best = top.get(0).getValue();
        for (int i = 0; i < top.size(); i++) {
            var entry = top.get(i);
            int y = 60 + i * 24;
            Ui.panel(g, 16, y, 608, 21, 7, PANEL, LINE);
            int color = i == 0 ? 0xFFFFC14A : i == 1 ? 0xFFD8D8E0 : i == 2 ? 0xFFD08A50 : GREY;
            g.text(font, (i + 1) + ".", 24, y + 7, color, false);
            g.text(font, entry.getKey(), 44, y + 7, WHITE, false);
            float part = entry.getValue().divide(best, 4, RoundingMode.DOWN).floatValue();
            Ui.round(g, 180, y + 8, Math.max(6, Math.round(340 * part)), 5, 3, i < 3 ? color : accent());
            String amount = Savings.money(entry.getValue());
            g.text(font, amount, 616 - font.width(amount), y + 7, 0xFF55E08A, false);
        }
        button(g, mx, my, 524, 305, 100, "Liste leeren", false, () -> {
            Storage.wallet().donors.clear();
            Storage.saveWallet();
        });
    }

    private void tile(GuiGraphicsExtractor g, int mx, int my, Module module, int x, int y, int w) {
        List<String> favorites = Storage.settings().favorites;
        boolean on = module.toggle() == null || module.toggle().getAsBoolean();
        float hover = fade("tile" + x + ":" + y, over(mx, my, x, y, w, 29));
        Ui.panel(g, x, y, w, 29, 8, Ui.mix(PANEL, HOVER, hover), Ui.mix(LINE, LINE_HOVER, hover));

        int color = module.color();
        String value = module.text();
        int valueColor = GREY;
        boolean hearted = !module.group().equals(GENERAL);
        if (isModule(module)) {
            boolean active = enabled(module.title());
            value = active ? "An" : "Aus";
            valueColor = active ? 0xFF55E08A : 0xFFFF6B6B;
        } else if (module.title().equals(KEY)) {
            value = MoneyLogClient.openKey.getTranslatedKeyMessage().getString();
            valueColor = accent();
        } else if (module.title().equals(RESET) && System.currentTimeMillis() < resetArmedUntil) {
            value = "Nochmal klicken!";
            valueColor = 0xFFFF6B6B;
        } else if (module.number() != null) {
            value = module.number().unit().equals("$") ? money(module.number().get().getAsDouble())
                    : format(module.number().get().getAsDouble()) + " " + module.number().unit();
            valueColor = accent();
        } else if (module.pick() != null) {
            int i = module.pick().get().get();
            value = module.pick().names().get(i);
            valueColor = accent();
            if (module.pick().colors() != null) {
                valueColor = module.pick().colors().get(i);
                if (color == 0) color = valueColor;
            }
        }
        iconBox(g, x + 5, y + 5, module.icon(), on ? color : GREY);
        g.text(font, module.title(), x + 29, y + 5, on ? WHITE : GREY, false);
        int room = w - 29 - (module.toggle() != null ? 44 : hearted ? 15 : 4);
        g.text(font, font.plainSubstrByWidth(value, room), x + 29, y + 17, valueColor, false);

        if (module.toggle() != null) {
            // Schalter, der Knopf gleitet
            float slide = fade("switch" + module.title(), on);
            Ui.round(g, x + w - 42, y + 9, 22, 11, 6, Ui.mix(0x38FFFFFF, accent(), slide));
            Ui.round(g, x + w - 41 + Math.round(11 * slide), y + 10, 9, 9, 5, 0xFFFFFFFF);
        }
        if (hearted) {
            boolean favorite = favorites.contains(module.title());
            Ui.icon(g, favorite ? "heart" : "heartline", x + w - 14, y + 10, 9, favorite ? 0xFFFF6688 : GREY);
            // Herz zuerst eintragen, damit es vor der Kachel gewinnt
            hits.add(new Hit(x + w - 17, y, 17, 29, () -> {
                if (!favorites.remove(module.title()) && favorites().size() < MAX_FAVORITES) favorites.add(module.title());
            }));
        }
        hits.add(new Hit(x, y, w, 29, () -> click(module)));
    }

    private void click(Module module) {
        if (module.toggle() != null) module.flip().run();
        else if (module.run() != null) module.run().run();
        else {
            editing = module;
            typed = "";
        }
    }

    private void popup(GuiGraphicsExtractor g, int mx, int my) {
        hits.clear();
        Number number = editing.number();
        Pick pick = editing.pick();
        int count = number != null ? 0 : pick.names().size();
        int ph = number != null ? 112 : 46 + (count + 1) / 2 * 20;
        int px = 180;
        int py = (H - ph) / 2;
        g.fill(0, 0, W, H, 0x90000000);
        Ui.panel(g, px, py, 280, ph, 12, 0xFF2C1F24, 0x50FFFFFF);
        g.text(font, editing.title(), px + 12, py + 11, WHITE, false);
        squareButton(g, mx, my, px + 256, py + 6, "stop", () -> editing = null);

        if (number != null) {
            double current = number.get().getAsDouble();
            for (int i = 0; i < number.presets().length; i++) {
                double preset = number.presets()[i];
                button(g, mx, my, px + 12 + i * 65, py + 30, 61, number.unit().equals("$") ? money(preset) : format(preset), preset == current, () -> {
                    number.set().accept(preset);
                    editing = null;
                });
            }
            String hint = number.unit().equals("$") ? "Selbst eintippen, z. B. 5m oder 1,5b:"
                    : "Selbst eintippen (" + format(number.min()) + " bis " + format(number.max()) + "):";
            g.text(font, hint, px + 12, py + 53, GREY, false);
            Ui.round(g, px + 12, py + 66, 190, 18, 7, 0x60000000);
            String shown = !typed.isEmpty() ? typed + "_" : number.unit().equals("$") ? money(current) : format(current);
            g.text(font, shown, px + 19, py + 71, typed.isEmpty() ? GREY : WHITE, false);
            button(g, mx, my, px + 208, py + 67, 60, "OK", true, this::applyTyped);
            g.text(font, "Enter = OK  ·  Esc = zu", px + 12, py + 94, GREY, false);
        } else {
            for (int i = 0; i < count; i++) {
                int index = i;
                int bx = px + 12 + (i % 2) * 130;
                int by = py + 32 + (i / 2) * 20;
                boolean selected = pick.get().get() == i;
                Runnable choose = () -> {
                    pick.set().accept(index);
                    editing = null;
                };
                button(g, mx, my, bx, by, 126, pick.names().get(i), selected, choose);
                if (pick.colors() != null) {
                    int c = pick.colors().get(i);
                    Ui.round(g, bx + 5, by + 4, 8, 8, 4, c);
                }
            }
        }
    }

    private void applyTyped() {
        Number number = editing.number();
        if (number != null && !typed.isEmpty()) {
            try {
                BigDecimal parsed = number.unit().equals("$") ? Money.parse(typed) : null;
                if (number.unit().equals("$") && parsed == null) return;
                double value = parsed != null ? parsed.doubleValue() : Double.parseDouble(typed.replace(',', '.'));
                number.set().accept(Math.max(number.min(), Math.min(number.max(), value)));
            } catch (NumberFormatException ignored) {
                return; // unfertige Eingabe stehen lassen
            }
        }
        editing = null;
    }

    private void footer(GuiGraphicsExtractor g, int mx, int my) {
        Settings s = Storage.settings();
        Settings.MenuSize[] sizes = Settings.MenuSize.values();
        button(g, mx, my, 10, 334, 150, "Öffnungstaste: " + MoneyLogClient.openKey.getTranslatedKeyMessage().getString(),
                false, () -> waitingKey = MoneyLogClient.openKey);
        button(g, mx, my, 166, 334, 90, "Größe: " + (s.menuSize == Settings.MenuSize.GROSS ? "Groß" : nice(s.menuSize.name())),
                false, () -> s.menuSize = sizes[(s.menuSize.ordinal() + 1) % sizes.length]);
        g.text(font, "Herz = Favorit (höchstens 6)", 268, 338, GREY, false);
    }

    private void keyPrompt(GuiGraphicsExtractor g) {
        hits.clear();
        g.fill(0, 0, W, H, 0x90000000);
        Ui.panel(g, 170, 150, 300, 56, 12, 0xFF2C1F24, 0x50FFFFFF);
        g.centeredText(font, "Drücke eine beliebige Taste zum Öffnen", W / 2, 164, WHITE);
        g.centeredText(font, "Esc = abbrechen  ·  Rücktaste = keine Taste", W / 2, 186, GREY);
    }

    private void button(GuiGraphicsExtractor g, int mx, int my, int x, int y, int w, String label, boolean filled, Runnable action) {
        float hover = fade("btn" + x + ":" + y, over(mx, my, x, y, w, 16));
        int accent = accent();
        int fill = filled ? Ui.mix(accent, 0xFFFFFFFF, 0.3f * hover) : Ui.mix(PANEL, HOVER, hover);
        Ui.panel(g, x, y, w, 16, 7, fill, filled ? fill : Ui.mix(LINE, LINE_HOVER, hover));
        g.text(font, label, x + (w - font.width(label)) / 2, y + 4, filled ? 0xFF14080C : WHITE, false);
        hits.add(new Hit(x, y, w, 16, action));
    }

    private void open(String next) {
        focus = -1;
        page = next;
        search = "";
    }

    private static boolean over(int mx, int my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        int mx = (int) Math.floor((event.x() - left) / scale);
        int my = (int) Math.floor((event.y() - top) / scale);
        if (waitingKey != null) {
            waitingKey = null;
            return true;
        }
        focus = -1;
        for (Hit hit : List.copyOf(hits)) {
            if (over(mx, my, hit.x(), hit.y(), hit.w(), hit.h())) {
                hit.action().run();
                Storage.save();
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (waitingKey != null) {
            if (event.key() != InputConstants.KEY_ESCAPE) {
                waitingKey.setKey(event.key() == InputConstants.KEY_BACKSPACE ? InputConstants.UNKNOWN : InputConstants.getKey(event));
                KeyMapping.resetMapping();
                minecraft.options.save();
                ignoreTypingUntil = System.currentTimeMillis() + 150;
            }
            waitingKey = null;
            return true;
        }
        if (editing != null) {
            if (event.key() == InputConstants.KEY_ESCAPE) editing = null;
            else if (event.key() == InputConstants.KEY_RETURN) {
                applyTyped();
                Storage.save();
            } else if (event.key() == InputConstants.KEY_BACKSPACE && !typed.isEmpty()) {
                typed = typed.substring(0, typed.length() - 1);
            }
            return true;
        }
        if (focus >= 0) {
            if (event.key() == InputConstants.KEY_ESCAPE) focus = -1;
            else if (event.key() == InputConstants.KEY_TAB) focus = (focus + 1) % 3;
            else if (event.key() == InputConstants.KEY_RETURN) focus = focus < 2 ? focus + 1 : -1;
            else if (event.key() == InputConstants.KEY_BACKSPACE && !fields[focus].isEmpty()) {
                fields[focus] = fields[focus].substring(0, fields[focus].length() - 1);
            }
            return true;
        }
        if (event.key() == InputConstants.KEY_ESCAPE && (page != null || !search.isEmpty())) {
            open(null);
            return true;
        }
        if (event.key() == InputConstants.KEY_BACKSPACE && search.isEmpty() && page != null) {
            open(null);
            return true;
        }
        if (event.key() == InputConstants.KEY_BACKSPACE && !search.isEmpty()) {
            search = search.substring(0, search.length() - 1);
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        activeScroll -= (int) Math.signum(scrollY);
        return true;
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (waitingKey != null || System.currentTimeMillis() <= ignoreTypingUntil) return true;
        String c = event.codepointAsString();
        if (editing != null) {
            boolean isMoney = editing.number() != null && editing.number().unit().equals("$");
            if (editing.number() != null && typed.length() < (isMoney ? 14 : 6)
                    && c.matches(isMoney ? "[0-9.,kKmMbBrRdDiIoO]" : "[0-9.,]")) typed += c;
        } else if (focus >= 0) {
            boolean fits = focus == 0 ? c.matches("[A-Za-z0-9_.]") && fields[0].length() < 17
                    : focus == 1 ? c.matches("[0-9.,kKmMbB]") && fields[1].length() < 14 : fields[2].length() < 40;
            if (fits) fields[focus] += c;
        } else if (search.length() < 24) {
            search += c;
        }
        return true;
    }

    @Override
    public void onClose() {
        Storage.save();
        minecraft.setScreenAndShow(parent);
    }
}
