package de.vini.moneylog;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MoneyLogClient implements ClientModInitializer {
    private static final Pattern AMOUNT = Pattern.compile("(?i)(?:€|\\$)?\\s*([0-9][0-9.,]*)\\s*(?:coins?|geld|€|\\$)?");
    private static final List<String> captured = new ArrayList<>();
    private static String target = "";
    private static int page = 0;
    private static int waitTicks = 0;
    private static boolean running = false;

    @Override
    public void onInitializeClient() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
            dispatcher.register(ClientCommandManager.literal("moneylog")
                .then(ClientCommandManager.argument("spieler", StringArgumentType.word())
                    .executes(ctx -> {
                        start(StringArgumentType.getString(ctx, "spieler"));
                        return 1;
                    }))
            )
        );

        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (running && !overlay) {
                String line = message.getString();
                if (line != null && !line.isBlank()) captured.add(line);
            }
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (!running || client.player == null || client.getConnection() == null) return;
            if (--waitTicks <= 0) {
                if (page == 0) {
                    page = 1;
                    sendPage(client);
                } else if (page < 10) {
                    page++;
                    sendPage(client);
                } else {
                    finish(client);
                }
            }
        });
    }

    private static void start(String playerName) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.getConnection() == null) return;
        target = playerName;
        captured.clear();
        page = 0;
        running = true;
        waitTicks = 1;
        client.player.displayClientMessage(Component.literal("§6[MoneyLog] §fLese Transaktionsseiten für §e" + target + "§f..."), false);
    }

    private static void sendPage(Minecraft client) {
        if (client.player == null || client.getConnection() == null) return;
        String command = "money log " + target + (page == 1 ? "" : " " + page);
        client.getConnection().sendCommand(command);
        waitTicks = 100; // 5 seconds at 20 TPS
    }

    private static void finish(Minecraft client) {
        running = false;
        String self = client.player.getName().getString();
        double sent = 0;
        double received = 0;
        int matched = 0;
        for (String line : captured) {
            String lower = line.toLowerCase(Locale.ROOT);
            if (!lower.contains(target.toLowerCase(Locale.ROOT))) continue;
            Matcher matcher = AMOUNT.matcher(line);
            double amount = -1;
            while (matcher.find()) {
                try {
                    String raw = matcher.group(1).replace(" ", "");
                    if (raw.contains(",") && raw.contains(".")) raw = raw.replace(".", "").replace(',', '.');
                    else if (raw.contains(",")) raw = raw.replace(',', '.');
                    amount = Double.parseDouble(raw);
                } catch (NumberFormatException ignored) { }
            }
            if (amount < 0) continue;
            if (lower.contains(self.toLowerCase(Locale.ROOT))) {
                if (lower.indexOf(self.toLowerCase(Locale.ROOT)) < lower.indexOf(target.toLowerCase(Locale.ROOT))) sent += amount;
                else received += amount;
                matched++;
            }
        }
        double net = received - sent;
        client.player.displayClientMessage(Component.literal("§6[MoneyLog] §fErgebnis für §e" + target), false);
        client.player.displayClientMessage(Component.literal("§cDu bezahlt: §f" + money(sent) + "   §aErhalten: §f" + money(received)), false);
        client.player.displayClientMessage(Component.literal("§eDifferenz: §f" + money(net) + "   §7Erkannte Einträge: " + matched), false);
        client.player.displayClientMessage(Component.literal("§8Hinweis: Falls die Summen nicht stimmen, brauche ich einen Screenshot des /money log-Ausgabeformats zur Parser-Anpassung."), false);
    }

    private static String money(double value) {
        return String.format(Locale.GERMANY, "%,.2f", value);
    }
}
