package de.vini.moneylog;

import de.vini.moneylog.core.Money;
import de.vini.moneylog.core.Settings;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.math.BigDecimal;
import java.util.function.Consumer;

/** Eingabe der zehn Geld-Stufen. */
public class SettingsScreen extends Screen {
    private static final int W = 150;

    private final Screen parent;
    private int slot;

    public SettingsScreen(Screen parent) {
        super(Component.literal(Brand.NAME));
        this.parent = parent;
    }

    @Override
    protected void init() {
        Settings s = Storage.settings();
        slot = 0;
        for (int i = 0; i < s.tiers.length; i++) {
            int index = i;
            input("Stufe " + (i + 1) + " ab (z. B. 1m, 1b)", String.valueOf(s.tiers[i]), value -> {
                BigDecimal amount = Money.parse(value);
                if (amount != null && amount.precision() - amount.scale() <= 15) s.tiers[index] = amount.longValue();
            });
        }
        addRenderableWidget(Button.builder(Component.literal("< Zurück"), b -> onClose())
                .bounds(width / 2 - W / 2, height - 28, W, 20).build());
    }

    private int nextX() {
        return width / 2 - 154 + (slot % 2) * 158;
    }

    private int nextY() {
        return 50 + (slot / 2) * 23;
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
        graphics.centeredText(font, "Geld-Stufen: jede bringt mehr Effekte", width / 2, height - 42, 0xFFAAAAAA);
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
    }
}
