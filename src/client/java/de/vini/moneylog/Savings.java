package de.vini.moneylog;

import de.vini.moneylog.core.Money;
import de.vini.moneylog.core.Settings;
import de.vini.moneylog.core.Wallet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/** Verbindet Geld-Meldungen mit Sparziel, Schulden und Top-Spendern. */
public final class Savings {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final int GREEN = 0xFF55E08A;
    private static final int GOLD = 0xFFFFC14A;

    static String date(String iso) {
        return LocalDate.parse(iso).format(DATE);
    }

    static String money(BigDecimal amount) {
        return Money.format(amount, true);
    }

    static void received(String player, BigDecimal amount) {
        if (!Storage.settings().enabled) return;
        Wallet wallet = Storage.wallet();
        if (wallet.income(player, amount, LocalDate.now())) goalReached();
        if (player != null && Storage.settings().debtsEnabled && wallet.settle(player, amount, false)) {
            Celebration.notice("Schulden weg!", player + " hat alles bezahlt", GREEN);
        }
        Storage.saveWallet();
    }

    static void paid(String player, BigDecimal amount) {
        if (!Storage.settings().enabled || !Storage.settings().debtsEnabled) return;
        if (Storage.wallet().settle(player, amount, true)) {
            Celebration.notice("Schulden weg!", "Du hast " + player + " alles bezahlt", GREEN);
        }
        Storage.saveWallet();
    }

    static void goalReached() {
        if (Storage.settings().savingsEnabled) {
            Celebration.notice("Sparziel erreicht!", money(Storage.wallet().goal) + " an einem Tag", GOLD);
        }
    }

    /** Einmal pro Sekunde: Tageswechsel um 0 Uhr und Abschluss zeigen. */
    static void tick(Minecraft client) {
        Wallet wallet = Storage.wallet();
        if (wallet.rollover(LocalDate.now())) Storage.saveWallet();
        Wallet.Day day = wallet.pending;
        if (day == null || client.player == null) return;
        if (Storage.settings().enabled && Storage.settings().savingsEnabled) {
            String text = "Bekommen: " + money(day.income);
            if (day.goal.signum() > 0) {
                text += day.income.compareTo(day.goal) >= 0 ? " - Ziel geschafft!" : " von " + money(day.goal);
            }
            Celebration.notice("Tagesabschluss " + date(day.date), text, GOLD);
        }
        wallet.pending = null;
        Storage.saveWallet();
    }

    /** Der Balken, der immer zu sehen ist. */
    static void render(GuiGraphicsExtractor g) {
        Settings s = Storage.settings();
        if (!s.enabled || !s.savingsEnabled || !s.savingsBar) return;
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.gui.screen() != null) return;
        Font font = client.font;
        Wallet wallet = Storage.wallet();
        boolean hasGoal = wallet.goal.signum() > 0;
        String text = money(wallet.today) + (hasGoal ? " / " + money(wallet.goal) : "");
        int width = Math.max(120, font.width("Heute  " + text) + 20);
        int height = hasGoal ? 30 : 22;

        int sw = g.guiWidth();
        int sh = g.guiHeight();
        int x = switch (s.savingsPosition) {
            case OBEN_LINKS, MITTE_LINKS -> 5;
            case OBEN_MITTE, MITTE -> (sw - width) / 2;
            default -> sw - width - 5;
        };
        int y = switch (s.savingsPosition) {
            case MITTE_LINKS, MITTE_RECHTS, MITTE -> (sh - height) / 2;
            default -> 5;
        };
        Ui.k = (float) client.getWindow().getGuiScale();
        Ui.panel(g, x, y, width, height, 8, 0xB0241719, 0x40FFFFFF);
        g.text(font, "Heute", x + 8, y + 7, GOLD, false);
        g.text(font, text, x + width - 8 - font.width(text), y + 7, 0xFFF4F0F2, false);
        if (hasGoal) {
            float part = wallet.today.divide(wallet.goal, 4, RoundingMode.DOWN).min(BigDecimal.ONE).floatValue();
            Ui.round(g, x + 8, y + 19, width - 16, 5, 3, 0x40FFFFFF);
            int filled = Math.round((width - 16) * part);
            if (filled > 2) Ui.round(g, x + 8, y + 19, filled, 5, 3, part >= 1 ? GREEN : s.accent.argb);
        }
    }

    private Savings() {
    }
}
