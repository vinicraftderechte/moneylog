package de.vini.moneylog;

import com.mojang.brigadier.arguments.StringArgumentType;
import de.vini.moneylog.core.ChatLines;
import de.vini.moneylog.core.MoneyCalculator;
import de.vini.moneylog.core.PageManager;
import de.vini.moneylog.core.TransactionParser;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class MoneyLogClient implements ClientModInitializer {
    private final PageManager pages = new PageManager();
    private final List<String> debug = new ArrayList<>();
    private int announcedPage;

    @Override
    public void onInitializeClient() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
            dispatcher.register(ClientCommands.literal("moneylog")
                .then(ClientCommands.argument("spieler", StringArgumentType.word())
                    .executes(ctx -> {
                        command(StringArgumentType.getString(ctx, "spieler"));
                        return 1;
                    }))));

        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (overlay || !pages.isRunning()) return;
            List<ChatLines.Segment> segments = new ArrayList<>();
            collect(message, null, segments);
            for (ChatLines.Line line : ChatLines.split(segments)) {
                if (TransactionParser.clean(line.text()).startsWith("[MoneyLog]")) continue;
                TransactionParser.Result result = TransactionParser.parse(line.text(), line.color(), pages.target());
                debug.add("Seite " + pages.page() + " | " + result.kind() + " | " + line.color() + " | " + line.text());
                pages.accept(result);
            }
        });

        ClientTickEvents.END_CLIENT_TICK.register(this::tick);

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> pages.cancel());
    }

    private void command(String argument) {
        if (argument.equalsIgnoreCase("stop")) {
            pages.cancel();
            say("§eAbfrage abgebrochen.");
            return;
        }
        if (!argument.matches("\\.?[A-Za-z0-9_]{3,16}")) {
            say("§cDas ist kein gültiger Spielername.");
            return;
        }
        if (!pages.start(argument)) {
            say("§cEs läuft schon eine Abfrage. Abbrechen mit /moneylog stop");
            return;
        }
        debug.clear();
        announcedPage = 0;
        say("Starte Transaktionsabfrage für " + argument + " ...");
    }

    private void tick(Minecraft client) {
        if (client.player == null || client.getConnection() == null) return;
        if (pages.isRunning()) {
            String command = pages.tick();
            if (command != null) {
                if (announcedPage != pages.page()) {
                    announcedPage = pages.page();
                    say("Lade Seite " + pages.page() + (pages.totalPages() > 0 ? " von " + pages.totalPages() : "") + " ...");
                }
                client.getConnection().sendCommand(command);
            }
        }
        if (pages.state() == PageManager.State.DONE) {
            report();
            pages.cancel();
        }
    }

    private void report() {
        MoneyCalculator.Totals totals = MoneyCalculator.calculate(pages.transactions());
        if (pages.outcome() == PageManager.Outcome.COMPLETE) {
            say("§aAlle Seiten verarbeitet.");
        } else {
            say("§cACHTUNG, Ergebnis unvollständig oder ungeprüft: " + pages.problem());
        }
        say("§6Ergebnis für §e" + pages.target());
        say("§cDu bezahlt: §f" + money(totals.sent()));
        say("§aErhalten: §f" + money(totals.received()));
        say("§eDifferenz: §f" + (totals.net().signum() > 0 ? "+" : "") + money(totals.net()));
        say("Erkannte Transaktionen: " + totals.count());
        say("Nicht erkannte Transaktionen: " + pages.unrecognized().size());
        if (!pages.unrecognized().isEmpty()) say("§cDie nicht erkannten Zeilen sind NICHT mitgerechnet.");
        if (pages.duplicateLines() > 0) say("§e" + pages.duplicateLines() + " gleiche Zeile(n) auf mehreren Seiten. Bitte prüfen.");
        try {
            Files.write(FabricLoader.getInstance().getGameDir().resolve("moneylog-debug.txt"), debug, StandardCharsets.UTF_8);
        } catch (IOException e) {
            say("§cDebug-Datei konnte nicht gespeichert werden.");
        }
    }

    /** Sammelt alle Textteile mit ihrer Farbe. Unterteile erben die Farbe vom Oberteil. */
    private static void collect(Component part, TextColor inherited, List<ChatLines.Segment> out) {
        TextColor color = part.getStyle().getColor() != null ? part.getStyle().getColor() : inherited;
        out.add(new ChatLines.Segment(part.plainCopy().getString(), color == null ? null : color.getValue()));
        for (Component child : part.getSiblings()) collect(child, color, out);
    }

    private static String money(BigDecimal value) {
        return new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.GERMANY)).format(value);
    }

    private static void say(String text) {
        Minecraft client = Minecraft.getInstance();
        if (client.player != null) client.player.sendSystemMessage(Component.literal("§6[MoneyLog] §r" + text));
    }
}
