package de.vini.moneylog;

import de.vini.moneylog.core.Money;
import de.vini.moneylog.core.Settings;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/** Einstellungsmenü mit vier Bereichen. */
public class SettingsScreen extends Screen {
    private static final String[] TABS = {"Allgemein", "Overlay", "Farben & Inhalt", "Geld-Stufen"};
    private static final int W = 150;

    private final Screen parent;
    private int tab;
    private int slot;

    public SettingsScreen(Screen parent, int tab) {
        this(parent);
        this.tab = tab;
    }

    public SettingsScreen(Screen parent) {
        super(Component.literal("HugoSMP MoneyLog"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        Settings s = Storage.settings();
        slot = 0;
        for (int i = 0; i < TABS.length; i++) {
            int index = i;
            Button button = Button.builder(Component.literal(TABS[i]), b -> {
                tab = index;
                rebuildWidgets();
            }).bounds(width / 2 - 204 + i * 102, 22, 100, 20).build();
            button.active = i != tab;
            addRenderableWidget(button);
        }

        if (tab == 0) {
            toggle("Mod an", s.enabled, v -> s.enabled = v);
            choice("Server", List.of(Settings.Server.values()), s.server, v -> v.title, v -> s.server = v);
            choice("Anzeige", List.of(Settings.Display.values()), s.display, v -> text(v.name()), v -> s.display = v);
            toggle("Ton", s.sound, v -> s.sound = v);
            choice("Lautstärke", List.of(0, 25, 50, 75, 100), s.volume, v -> v + " %", v -> s.volume = v);
            toggle("Kurze Zahlen", s.shortNumbers, v -> s.shortNumbers = v);
            toggle("Kopieren-Knopf", s.copyButton, v -> s.copyButton = v);
            choice("Seiten-Pause", List.of(1.5, 2.0, 3.0, 5.0), s.pageDelaySeconds, v -> v + " s", v -> s.pageDelaySeconds = v);
            choice("Seiten", with(List.of(0, 1, 5, 10, 50, 100), s.maxPages), s.maxPages,
                    v -> v == 0 ? "Alle" : String.valueOf(v), v -> {
                        s.maxPages = v;
                        rebuildWidgets();
                    });
            input("Eigene Seitenzahl (0 = alle)", String.valueOf(s.maxPages), value -> {
                if (value.matches("\\d{1,4}")) s.maxPages = Integer.parseInt(value);
            });
        } else if (tab == 1) {
            choice("Position", List.of(Settings.Position.values()), s.position, v -> text(v.name()), v -> s.position = v);
            choice("Dauer", List.of(5, 10, 30, 60), s.durationSeconds, v -> v + " s", v -> s.durationSeconds = v);
            choice("Größe", List.of(50, 75, 100, 125, 150, 200), s.scale, v -> v + " %", v -> s.scale = v);
            choice("Hintergrund", List.of(0, 30, 50, 70, 90, 100), s.opacity, v -> v + " %", v -> s.opacity = v);
            toggle("Fortschritt zeigen", s.progress, v -> s.progress = v);
            toggle("Animationen", s.animations, v -> s.animations = v);
            toggle("Zahlen reinfliegen", s.flyIn, v -> s.flyIn = v);
            choice("Animation nach", List.of(Settings.Basis.values()), s.basis, v -> text(v.name()), v -> s.basis = v);
        } else if (tab == 2) {
            List<Settings.Tint> tints = List.of(Settings.Tint.values());
            choice("Farbe Bekommen", tints, s.colorReceived, v -> text(v.name()), v -> s.colorReceived = v);
            choice("Farbe Gezahlt", tints, s.colorSent, v -> text(v.name()), v -> s.colorSent = v);
            choice("Farbe Plus", tints, s.colorNet, v -> text(v.name()), v -> s.colorNet = v);
            toggle("Name zeigen", s.showName, v -> s.showName = v);
            toggle("Bekommen zeigen", s.showReceived, v -> s.showReceived = v);
            toggle("Gezahlt zeigen", s.showSent, v -> s.showSent = v);
            toggle("Plus zeigen", s.showNet, v -> s.showNet = v);
            toggle("Anzahl zeigen", s.showCount, v -> s.showCount = v);
        } else {
            for (int i = 0; i < s.tiers.length; i++) {
                int index = i;
                input("Stufe " + (i + 1) + " ab (z. B. 1m, 1b)", String.valueOf(s.tiers[i]), value -> {
                    BigDecimal amount = Money.parse(value);
                    if (amount != null && amount.precision() - amount.scale() <= 15) s.tiers[index] = amount.longValue();
                });
            }
        }

        int bottom = height - 28;
        addRenderableWidget(Button.builder(Component.literal("Vorschau"), b -> {
            Storage.save();
            long amount = tab == 3 ? s.tiers[s.tiers.length - 1] : s.tiers[4];
            ResultOverlay.show(new ResultData("TEST", BigDecimal.valueOf(amount), BigDecimal.valueOf(3), 2, null));
            minecraft.setScreenAndShow(null);
        }).bounds(width / 2 - 154, bottom, W, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Fertig"), b -> onClose())
                .bounds(width / 2 + 4, bottom, W, 20).build());
    }

    private static String text(String name) {
        return name.replace('_', ' ').replace("UE", "Ü");
    }

    private static List<Integer> with(List<Integer> base, int current) {
        List<Integer> values = new ArrayList<>(base);
        if (!values.contains(current)) values.add(current);
        return values;
    }

    private int nextX() {
        return width / 2 - 154 + (slot % 2) * 158;
    }

    private int nextY() {
        return 50 + (slot / 2) * 23;
    }

    private void toggle(String label, boolean value, Consumer<Boolean> setter) {
        addRenderableWidget(CycleButton.onOffBuilder(value)
                .create(nextX(), nextY(), W, 20, Component.literal(label), (button, v) -> setter.accept(v)));
        slot++;
    }

    private <T> void choice(String label, List<T> values, T current, Function<T, String> name, Consumer<T> setter) {
        addRenderableWidget(CycleButton.<T>builder(v -> Component.literal(name.apply(v)), current)
                .withValues(values)
                .create(nextX(), nextY(), W, 20, Component.literal(label), (button, v) -> setter.accept(v)));
        slot++;
    }

    private void input(String hint, String value, Consumer<String> setter) {
        EditBox box = new EditBox(font, nextX(), nextY(), W, 20, Component.literal(hint));
        box.setMaxLength(20);
        box.setValue(value);
        box.setHint(Component.literal(hint));
        box.setResponder(setter);
        addRenderableWidget(box);
        slot++;
    }

    @Override
    public void onClose() {
        Storage.save();
        minecraft.setScreenAndShow(parent);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(width / 2 - 214, 2, width / 2 + 214, height - 2, 0xDD1C1418);
        graphics.fill(width / 2 - 214, 2, width / 2 + 214, 3, 0xFF7DF0BE);
        graphics.centeredText(font, Brand.NAME + " " + Brand.VERSION, width / 2, 8, 0xFFFFAA00);
        if (tab == 3) {
            graphics.centeredText(font, "10 Stufen: jede bringt mehr Effekte", width / 2, height - 42, 0xFFAAAAAA);
        }
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
    }
}
