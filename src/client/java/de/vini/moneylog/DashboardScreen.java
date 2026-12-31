package de.vini.moneylog;

import com.mojang.blaze3d.platform.InputConstants;
import de.vini.moneylog.core.Settings;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Hauptmenü mit Kacheln. Wird auf 640x356 gezeichnet und passend skaliert. */
public class DashboardScreen extends Screen {
    private static final int W = 640;
    private static final int H = 356;
    private static final int MINT = 0xFF7DF0BE;
    private static final int GOLD = 0xFFFFB830;
    private static final int GREY = 0xFF9A9AA6;
    private static final String LOG = "Money Log";
    private static final String PAY = "Payments";
    private static final String GENERAL = "Allgemein";

    /** dir ist +1 (Linksklick) oder -1 (Rechtsklick). */
    private record Module(String group, String title, Item icon, Supplier<String> value, BooleanSupplier on, Consumer<Integer> click,
                          Supplier<Settings.Tint> tint) {
    }

    private record Hit(int x, int y, int w, int h, Consumer<Integer> action) {
    }

    private final Screen parent;
    private final List<Module> modules = new ArrayList<>();
    private final List<Hit> hits = new ArrayList<>();
    private String search = "";
    /** null = Übersicht mit den Spalten, sonst die offene Seite. */
    private String page;
    private boolean waitingForKey;
    private long ignoreTypingUntil;
    private float scale = 1;
    private int left;
    private int top;

    public DashboardScreen(Screen parent) {
        super(Component.literal(Brand.NAME));
        this.parent = parent;
        build();
    }

    private void build() {
        Settings s = Storage.settings();
        toggle(PAY, "Pay-Show", Items.GOLD_INGOT, () -> s.payShow, v -> s.payShow = v);
        toggle(PAY, "Bekommen", Items.EMERALD, () -> s.receiveShow, v -> s.receiveShow = v);
        choice(LOG, "Position", Items.MAP, Settings.Position.values(), () -> s.position, v -> s.position = v, v -> nice(v.name()));
        choice(LOG, "Dauer", Items.CLOCK, new Integer[]{5, 10, 30, 60}, () -> s.durationSeconds, v -> s.durationSeconds = v, v -> v + " Sekunden");
        choice(LOG, "Größe", Items.SPYGLASS, new Integer[]{50, 75, 100, 125, 150, 200}, () -> s.scale, v -> s.scale = v, v -> v + " %");
        choice(LOG, "Hintergrund", Items.PAINTING, new Integer[]{0, 30, 50, 70, 90, 100}, () -> s.opacity, v -> s.opacity = v, v -> v + " %");
        toggle(LOG, "Fortschritt", Items.COMPASS, () -> s.progress, v -> s.progress = v);
        toggle(PAY, "Effekte", Items.FIREWORK_ROCKET, () -> s.animations, v -> s.animations = v);
        choice(PAY, "Stärke", Items.TNT, Settings.Strength.values(), () -> s.strength, v -> s.strength = v, v -> nice(v.name()));
        toggle(PAY, "Reinfliegen", Items.ELYTRA, () -> s.flyIn, v -> s.flyIn = v);
        choice(PAY, "Textgröße", Items.NAME_TAG, new Integer[]{50, 75, 100, 125, 150}, () -> s.textSize, v -> s.textSize = v, v -> v + " %");
        toggle(PAY, "Kleine Beträge", Items.GOLD_NUGGET, () -> s.smallAmounts, v -> s.smallAmounts = v);
        action(PAY, "Geld-Stufen", Items.GOLD_BLOCK, () -> "Ab wann was kommt", this::tierScreen);
        choice(LOG, "Ergebnis in", Items.OAK_SIGN, Settings.Display.values(), () -> s.display, v -> s.display = v, v -> nice(v.name()));
        toggle(LOG, "Kurze Zahlen", Items.PAPER, () -> s.shortNumbers, v -> s.shortNumbers = v);
        toggle(LOG, "Kopieren-Knopf", Items.WRITABLE_BOOK, () -> s.copyButton, v -> s.copyButton = v);
        toggle(PAY, "Ton", Items.NOTE_BLOCK, () -> s.sound, v -> s.sound = v);
        choice(PAY, "Lautstärke", Items.JUKEBOX, new Integer[]{0, 25, 50, 75, 100}, () -> s.volume, v -> s.volume = v, v -> v + " %");
        toggle(GENERAL, "Mod an", Items.LEVER, () -> s.enabled, v -> s.enabled = v);
        choice(GENERAL, "Server", Items.ENDER_PEARL, Settings.Server.values(), () -> s.server, v -> s.server = v, v -> v.title);
        choice(LOG, "Seiten", Items.BOOK, new Integer[]{0, 1, 5, 10, 50, 100}, () -> s.maxPages, v -> s.maxPages = v, v -> v == 0 ? "Alle" : "Höchstens " + v);
        choice(LOG, "Seiten-Pause", Items.REPEATER, new Double[]{1.5, 2.0, 3.0, 5.0}, () -> s.pageDelaySeconds, v -> s.pageDelaySeconds = v, v -> v + " Sekunden");
        color("Farbe Bekommen", Items.EMERALD, () -> s.colorReceived, v -> s.colorReceived = v);
        color("Farbe Gezahlt", Items.REDSTONE, () -> s.colorSent, v -> s.colorSent = v);
        color("Farbe Plus", Items.GOLD_INGOT, () -> s.colorNet, v -> s.colorNet = v);
        toggle(LOG, "Name zeigen", Items.NAME_TAG, () -> s.showName, v -> s.showName = v);
        toggle(LOG, "Bekommen zeigen", Items.EMERALD, () -> s.showReceived, v -> s.showReceived = v);
        toggle(LOG, "Gezahlt zeigen", Items.REDSTONE, () -> s.showSent, v -> s.showSent = v);
        toggle(LOG, "Plus zeigen", Items.NETHER_STAR, () -> s.showNet, v -> s.showNet = v);
        toggle(LOG, "Anzahl zeigen", Items.PAPER, () -> s.showCount, v -> s.showCount = v);
        choice(LOG, "Animation nach", Items.COMPASS, Settings.Basis.values(), () -> s.basis, v -> s.basis = v, v -> nice(v.name()));
    }

    private void color(String title, Item icon, Supplier<Settings.Tint> get, Consumer<Settings.Tint> set) {
        Settings.Tint[] values = Settings.Tint.values();
        modules.add(new Module(LOG, title, icon, () -> nice(get.get().name()), () -> true,
                dir -> set.accept(values[Math.floorMod(get.get().ordinal() + dir, values.length)]), get));
    }

    private <T> void choice(String group, String title, Item icon, T[] values, Supplier<T> get, Consumer<T> set, java.util.function.Function<T, String> name) {
        modules.add(new Module(group, title, icon, () -> name.apply(get.get()), () -> true, dir -> {
            int index = java.util.Arrays.asList(values).indexOf(get.get());
            set.accept(values[Math.floorMod(index + dir, values.length)]);
        }, null));
    }

    private void toggle(String group, String title, Item icon, BooleanSupplier get, Consumer<Boolean> set) {
        modules.add(new Module(group, title, icon, () -> get.getAsBoolean() ? "An" : "Aus", get, dir -> set.accept(!get.getAsBoolean()), null));
    }

    private void action(String group, String title, Item icon, Supplier<String> value, Runnable run) {
        modules.add(new Module(group, title, icon, value, () -> true, dir -> run.run(), null));
    }

    private static String nice(String name) {
        String text = name.replace("UE", "Ü").replace('_', ' ').toLowerCase(Locale.GERMANY);
        return Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }

    private void tierScreen() {
        Storage.save();
        minecraft.setScreenAndShow(new SettingsScreen(this));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        scale = Math.min(width / (float) W, height / (float) H) * Storage.settings().menuSize.factor;
        left = (int) ((width - W * scale) / 2);
        top = (int) ((height - H * scale) / 2);
        int mx = (int) ((mouseX - left) / scale);
        int my = (int) ((mouseY - top) / scale);
        hits.clear();
        g.pose().pushMatrix();
        g.pose().translate(left, top);
        g.pose().scale(scale, scale);

        box(g, 0, 0, W, H, 0xEE1C1418, 0xFF4A3A42);
        header(g, mx, my);
        if (page == null && search.isEmpty()) {
            favorites(g, mx, my);
            logBox(g, mx, my);
            columns(g, mx, my);
        } else {
            grid(g, mx, my);
        }
        footer(g, mx, my);
        if (waitingForKey) keyPrompt(g);
        g.pose().popMatrix();
    }

    private void header(GuiGraphicsExtractor g, int mx, int my) {
        Settings s = Storage.settings();
        String badge = Brand.NAME + " " + Brand.VERSION;
        int bw = font.width(badge) + 12;
        box(g, 10, 9, bw, 16, GOLD, GOLD);
        g.text(font, badge, 16, 13, 0xFF201400);
        box(g, 16 + bw, 9, font.width(s.server.title) + 22, 16, 0x30FFFFFF, 0x50FFFFFF);
        g.fill(23 + bw, 15, 27 + bw, 19, 0xFF4CE08A);
        g.text(font, s.server.title, 32 + bw, 13, 0xFFFFFFFF);
        box(g, 250, 9, 346, 16, 0x30FFFFFF, 0x50FFFFFF);
        g.text(font, search.isEmpty() ? "Suchen ... (einfach lostippen)" : search + "_", 258, 13, search.isEmpty() ? GREY : 0xFFFFFFFF);
        button(g, mx, my, 604, 9, 26, "⚙", false, d -> open(GENERAL));
    }

    private void favorites(GuiGraphicsExtractor g, int mx, int my) {
        List<String> favorites = Storage.settings().favorites;
        g.text(font, "Favoriten", 14, 35, GOLD);
        int x = 84;
        for (Module module : modules) {
            if (!favorites.contains(module.title())) continue;
            int w = font.width(module.title()) + 14;
            if (x + w > W - 10) break;
            button(g, mx, my, x, 31, w, module.title(), false, module.click());
            x += w + 4;
        }
        if (x == 84) g.text(font, "+ Herz auf einer Kachel", 88, 35, GREY);
    }

    private void logBox(GuiGraphicsExtractor g, int mx, int my) {
        box(g, 8, 50, 624, 62, 0x20FFFFFF, 0x40FFFFFF);
        g.text(font, "Money Log", 16, 56, 0xFFFFFFFF);
        row(g, mx, my, 14, 72, 200, "Letztes Ergebnis", "Nochmal zeigen", Items.CLOCK, d -> {
            onClose();
            MoneyLogClient.run("last");
        });
        row(g, mx, my, 220, 72, 200, "Verlauf", "Die letzten 10", Items.BOOK, d -> {
            onClose();
            MoneyLogClient.run("history");
        });
        row(g, mx, my, 426, 72, 200, "Stopp", "Abfrage abbrechen", Items.BARRIER, d -> MoneyLogClient.run("stop"));
    }

    private void row(GuiGraphicsExtractor g, int mx, int my, int x, int y, int w, String title, String text, Item icon, Consumer<Integer> action) {
        box(g, x, y, w, 32, over(mx, my, x, y, w, 32) ? 0x50FFFFFF : 0x30000000, 0x30FFFFFF);
        icon(g, icon, x + 6, y + 8);
        g.text(font, title, x + 28, y + 6, 0xFFFFFFFF);
        small(g, text, x + 28, y + 19, GREY);
        hits.add(new Hit(x, y, w, 32, action));
    }

    private void open(String next) {
        page = next;
        search = "";
    }

    private void columns(GuiGraphicsExtractor g, int mx, int my) {
        for (int c = 0; c < 5; c++) {
            int x = 8 + c * 126;
            box(g, x, 118, 120, 208, 0x20FFFFFF, 0x30FFFFFF);
            g.text(font, c == 0 ? "Geld" : "Kommt noch", x + 8, 124, c == 0 ? 0xFFFFFFFF : GREY);
        }
        row(g, mx, my, 12, 138, 112, LOG, "Verlauf auswerten", Items.WRITABLE_BOOK, d -> open(LOG));
        row(g, mx, my, 12, 174, 112, PAY, "Zahl-Animationen", Items.GOLD_INGOT, d -> open(PAY));
    }

    /** Kacheln einer Seite (oder Suchtreffer) als Raster. */
    private void grid(GuiGraphicsExtractor g, int mx, int my) {
        String wanted = search.toLowerCase(Locale.GERMANY);
        String title = !wanted.isEmpty() ? "Suche" : page.equals(GENERAL) ? page : "Geld > " + page;
        box(g, 8, 31, 624, 295, 0x20FFFFFF, 0x30FFFFFF);
        button(g, mx, my, 14, 36, 70, "< Zurück", true, d -> open(null));
        g.text(font, title, 94, 40, 0xFFFFFFFF);
        int index = 0;
        for (Module module : modules) {
            boolean show = !wanted.isEmpty()
                    ? module.title().toLowerCase(Locale.GERMANY).contains(wanted)
                    : module.group().equals(page);
            if (!show) continue;
            tile(g, mx, my, module, 12 + index % 5 * 123, 58 + index / 5 * 26);
            index++;
        }
    }

    private void tile(GuiGraphicsExtractor g, int mx, int my, Module module, int x, int y) {
        List<String> favorites = Storage.settings().favorites;
        boolean on = module.on().getAsBoolean();
        box(g, x, y, 120, 23, over(mx, my, x, y, 120, 23) ? 0x50FFFFFF : 0x30000000, 0x30FFFFFF);
        icon(g, module.icon(), x + 3, y + 4);
        small(g, module.title(), x + 23, y + 4, on ? 0xFFFFFFFF : GREY);
        int valueColor = module.tint() != null ? module.tint().get().argb : on ? MINT : GREY;
        small(g, module.value().get(), x + 23, y + 14, valueColor);
        boolean favorite = favorites.contains(module.title());
        g.text(font, favorite ? "♥" : "♡", x + 109, y + 8, favorite ? 0xFFFF6688 : GREY);
        // Herz zuerst eintragen, damit es vor der Kachel gewinnt
        hits.add(new Hit(x + 106, y, 14, 23, d -> {
            if (!favorites.remove(module.title())) favorites.add(module.title());
        }));
        hits.add(new Hit(x, y, 106, 23, module.click()));
    }

    private void footer(GuiGraphicsExtractor g, int mx, int my) {
        Settings s = Storage.settings();
        button(g, mx, my, 10, 334, 150, "Öffnungstaste: " + MoneyLogClient.openKey.getTranslatedKeyMessage().getString(),
                false, d -> waitingForKey = true);
        button(g, mx, my, 166, 334, 90, "Größe: " + (s.menuSize == Settings.MenuSize.GROSS ? "Groß" : nice(s.menuSize.name())),
                false, d -> s.menuSize = Settings.MenuSize.values()[
                        Math.floorMod(s.menuSize.ordinal() + d, Settings.MenuSize.values().length)]);
    }

    private void keyPrompt(GuiGraphicsExtractor g) {
        g.fill(0, 0, W, H, 0xC0000000);
        box(g, 170, 150, 300, 56, 0xFF241A20, MINT);
        g.centeredText(font, "Drücke eine beliebige Taste zum Öffnen", W / 2, 164, 0xFFFFFFFF);
        g.centeredText(font, "Esc = abbrechen", W / 2, 186, GREY);
    }

    private void button(GuiGraphicsExtractor g, int mx, int my, int x, int y, int w, String label, boolean filled, Consumer<Integer> action) {
        boolean hover = over(mx, my, x, y, w, 16);
        int fill = filled ? (hover ? 0xFFA5FFD6 : MINT) : (hover ? 0x60FFFFFF : 0x30FFFFFF);
        box(g, x, y, w, 16, fill, filled ? fill : 0x50FFFFFF);
        g.text(font, label, x + (w - font.width(label)) / 2, y + 4, filled ? 0xFF06281A : 0xFFFFFFFF, false);
        hits.add(new Hit(x, y, w, 16, action));
    }

    private void small(GuiGraphicsExtractor g, String text, int x, int y, int color) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(0.8f, 0.8f);
        g.text(font, font.plainSubstrByWidth(text, 94 * (text.length() > 40 ? 4 : 1)), 0, 0, color);
        g.pose().popMatrix();
    }

    /** Items gibt es erst in einer Welt, sonst nur ein Platzhalter. */
    private void icon(GuiGraphicsExtractor g, Item item, int x, int y) {
        if (minecraft.level == null) g.fill(x + 3, y + 3, x + 13, y + 13, GOLD);
        else g.item(new ItemStack(item), x, y);
    }

    private static void box(GuiGraphicsExtractor g, int x, int y, int w, int h, int fill, int border) {
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, fill);
        g.fill(x + 2, y, x + w - 2, y + 1, border);
        g.fill(x + 2, y + h - 1, x + w - 2, y + h, border);
        g.fill(x, y + 2, x + 1, y + h - 2, border);
        g.fill(x + w - 1, y + 2, x + w, y + h - 2, border);
    }

    private static boolean over(int mx, int my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        int mx = (int) ((event.x() - left) / scale);
        int my = (int) ((event.y() - top) / scale);
        if (waitingForKey) {
            waitingForKey = false;
            return true;
        }
        for (Hit hit : List.copyOf(hits)) {
            if (over(mx, my, hit.x(), hit.y(), hit.w(), hit.h())) {
                hit.action().accept(event.button() == 1 ? -1 : 1);
                Storage.save();
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (waitingForKey) {
            waitingForKey = false;
            if (event.key() != InputConstants.KEY_ESCAPE) {
                MoneyLogClient.openKey.setKey(InputConstants.getKey(event));
                KeyMapping.resetMapping();
                minecraft.options.save();
                ignoreTypingUntil = System.currentTimeMillis() + 150;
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
    public boolean charTyped(CharacterEvent event) {
        if (!waitingForKey && System.currentTimeMillis() > ignoreTypingUntil && search.length() < 24) search += event.codepointAsString();
        return true;
    }

    @Override
    public void onClose() {
        Storage.save();
        minecraft.setScreenAndShow(parent);
    }
}
