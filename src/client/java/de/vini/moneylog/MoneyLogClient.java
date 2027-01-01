package de.vini.moneylog;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.arguments.StringArgumentType;
import de.vini.moneylog.core.Money;
import de.vini.moneylog.core.Settings;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.resources.Identifier;
import de.vini.moneylog.core.ChatLines;
import de.vini.moneylog.core.ChatMessages;
import de.vini.moneylog.core.Direction;
import de.vini.moneylog.core.MoneyCalculator;
import de.vini.moneylog.core.PayMessages;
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
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

public class MoneyLogClient implements ClientModInitializer {
    static KeyMapping openKey;
    /** Eigene Taste je Modul, Name ist der Seitenname im Menü. */
    static final java.util.Map<String, KeyMapping> moduleKeys = new java.util.LinkedHashMap<>();
    private String openPage;
    private static MoneyLogClient instance;
    private final PageManager pages = new PageManager();
    private final List<String> debug = new ArrayList<>();
    private int announcedPage;
    private boolean openSettings;

    @Override
    public void onInitializeClient() {
        instance = this;
        ResultOverlay.register();
        KeyMapping.Category category = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath("hugosmp_moneylog", "main"));
        KeyMapping stopKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.hugosmp_moneylog.stop",
                InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), category));
        KeyMapping lastKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.hugosmp_moneylog.last",
                InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), category));
        openKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.hugosmp_moneylog.open",
                InputConstants.Type.KEYSYM, InputConstants.KEY_K, category));
        for (String[] module : new String[][]{{DashboardScreen.LOG, "log"}, {DashboardScreen.PAY, "pay"}, {DashboardScreen.MSG, "msg"}}) {
            moduleKeys.put(module[0], KeyMappingHelper.registerKeyMapping(new KeyMapping("key.hugosmp_moneylog.module_" + module[1],
                    InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), category)));
        }
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            moduleKeys.forEach((page, key) -> {
                while (key.consumeClick()) {
                    openSettings = true;
                    openPage = page;
                }
            });
            while (openKey.consumeClick()) openSettings = true;
            while (stopKey.consumeClick()) command("stop");
            while (lastKey.consumeClick()) showLast();
        });

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
            dispatcher.register(ClientCommands.literal("moneylog")
                .then(ClientCommands.literal("stop").executes(ctx -> {
                    command("stop");
                    return 1;
                }))
                .then(ClientCommands.literal("config").executes(ctx -> {
                    openSettings = true;
                    return 1;
                }))
                .then(ClientCommands.literal("verlauf").executes(ctx -> {
                    history();
                    return 1;
                }))
                .then(ClientCommands.literal("test")
                    .executes(ctx -> {
                        say("Beispiel: /moneylog test pay 1b  oder  /moneylog test get 100m");
                        return 1;
                    })
                    .then(ClientCommands.argument("betrag", StringArgumentType.greedyString())
                        .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(List.of("pay ", "get ", "msg", "msg send"), builder))
                        .executes(ctx -> {
                            test(StringArgumentType.getString(ctx, "betrag"));
                            return 1;
                        })))
                .then(ClientCommands.literal("mit")
                    .then(ClientCommands.argument("spieler", StringArgumentType.word())
                        // Vorschau: Namen der Spieler, die gerade online sind
                        .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(ctx.getSource().getOnlinePlayerNames(), builder))
                        .executes(ctx -> {
                            command(StringArgumentType.getString(ctx, "spieler"));
                            return 1;
                        })))
                .then(ClientCommands.argument("spieler", StringArgumentType.word())
                    .executes(ctx -> {
                        command(StringArgumentType.getString(ctx, "spieler"));
                        return 1;
                    })));
        });

        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (overlay) return;
            privateMessage(message);
            // Show beim Bezahlen oder Bekommen
            for (String line : message.getString().split("\n")) {
                PayMessages.Payment payment = PayMessages.parse(line);
                if (payment != null) Celebration.payment(payment);
            }
            if (!pages.isRunning()) return;
            List<ChatLines.Segment> segments = new ArrayList<>();
            collect(message, null, segments);
            for (ChatLines.Line line : ChatLines.split(segments)) {
                if (TransactionParser.clean(line.text()).startsWith("[BrokeFriends]")) continue;
                TransactionParser.Result result = TransactionParser.parse(line.text(), line.color(), pages.target());
                debug.add("Seite " + pages.page() + " | " + result.kind() + " | " + line.color() + " | " + line.text());
                pages.accept(result);
            }
        });

        ClientReceiveMessageEvents.CHAT.register((message, signed, sender, params, time) -> privateMessage(message));

        ClientTickEvents.END_CLIENT_TICK.register(this::tick);

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            pages.cancel();
            ResultOverlay.progress(null);
        });
    }

    private static void privateMessage(Component message) {
        ChatMessages.Message found = ChatMessages.parse(message.getString());
        if (found != null) Celebration.message(found);
    }

    private void command(String argument) {
        if (argument.equalsIgnoreCase("stop")) {
            pages.cancel();
            ResultOverlay.progress(null);
            say("§eAbfrage abgebrochen.");
            return;
        }
        if (!argument.matches("\\.?[A-Za-z0-9_]{3,16}")) {
            say("§cDas ist kein gültiger Spielername.");
            return;
        }
        Settings settings = Storage.settings();
        if (!settings.logEnabled) {
            say("§cDas Modul Money Log ist ausgeschaltet.");
            return;
        }
        if (!settings.enabled) {
            say("§cDie Mod ist ausgeschaltet. Einschalten: /moneylog config");
            return;
        }
        pages.setServer(settings.server);
        pages.configure(settings.maxPages, settings.pageDelaySeconds);
        if (!pages.start(argument)) {
            say("§cEs läuft schon eine Abfrage. Abbrechen mit /moneylog stop");
            return;
        }
        debug.clear();
        announcedPage = 0;
        if (chat()) say("Starte Transaktionsabfrage für " + argument + " ...");
    }

    private void tick(Minecraft client) {
        if (openSettings) {
            openSettings = false;
            client.setScreenAndShow(new DashboardScreen(null, openPage));
            openPage = null;
        }
        if (client.player == null || client.getConnection() == null) return;
        if (pages.isRunning()) {
            String command = pages.tick();
            if (command != null) {
                if (announcedPage != pages.page()) {
                    announcedPage = pages.page();
                    String progress = "Lade Seite " + pages.page() + (pages.totalPages() > 0 ? " von " + pages.totalPages() : "") + " ...";
                    if (chat()) say(progress);
                    ResultOverlay.progress(progress);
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
        ResultOverlay.progress(null);
        MoneyCalculator.Totals totals = MoneyCalculator.calculate(pages.transactions());
        String warning = null;
        if (pages.outcome() != PageManager.Outcome.COMPLETE) warning = pages.problem();
        else if (!pages.unrecognized().isEmpty()) warning = pages.unrecognized().size() + " Zeile(n) nicht erkannt und NICHT mitgerechnet";
        ResultData result = new ResultData(pages.target(), totals.received(), totals.sent(), totals.count(), warning);

        // Warnungen kommen immer in den Chat, auch bei "nur Overlay"
        if (warning != null) say("§cACHTUNG, Ergebnis unvollständig: " + warning);
        if (pages.duplicateLines() > 0) say("§e" + pages.duplicateLines() + " gleiche Zeile(n) auf mehreren Seiten. Bitte prüfen.");
        if (chat()) printResult(result);
        ResultOverlay.show(result);
        Storage.addHistory(result);
        try {
            Files.write(FabricLoader.getInstance().getGameDir().resolve("moneylog-debug.txt"), debug, StandardCharsets.UTF_8);
        } catch (IOException e) {
            say("§cDebug-Datei konnte nicht gespeichert werden.");
        }
    }

    private static boolean chat() {
        return Storage.settings().display != Settings.Display.NUR_OVERLAY;
    }

    private static void printResult(ResultData result) {
        Settings s = Storage.settings();
        String received = Money.format(result.received(), s.shortNumbers);
        String sent = Money.format(result.sent(), s.shortNumbers);
        String net = (result.net().signum() < 0 ? "Minus: " : "Plus: ") + Money.format(result.net().abs(), s.shortNumbers);
        say("§6Ergebnis für §e" + result.player());
        say("§aBekommen: §f" + received);
        say("§cGezahlt: §f" + sent);
        say("§e" + net);
        say("Zahlungen: " + result.count());
        Minecraft client = Minecraft.getInstance();
        if (s.copyButton && client.player != null) {
            String copy = result.player() + " | Bekommen: " + received + " | Gezahlt: " + sent + " | " + net;
            client.player.sendSystemMessage(Component.literal("§6[BrokeFriends] §b§n[Ergebnis kopieren]")
                    .withStyle(style -> style.withClickEvent(new ClickEvent.CopyToClipboard(copy))));
        }
    }

    /** Für die Knöpfe im Menü. */
    static void run(String action) {
        switch (action) {
            case "last" -> instance.showLast();
            case "history" -> instance.history();
            default -> instance.command(action);
        }
    }

    static void preview(boolean paid, BigDecimal amount) {
        Celebration.payment(new PayMessages.Payment(paid ? Direction.SENT : Direction.RECEIVED, "Steve", amount));
    }

    private void test(String input) {
        String[] parts = input.trim().split("\\s+");
        if (parts[0].equalsIgnoreCase("msg")) {
            boolean sent = parts.length > 1 && parts[1].equalsIgnoreCase("send");
            Celebration.message(new ChatMessages.Message(sent, "Steve", "Hey, hast du kurz Zeit?"));
            return;
        }
        if (parts.length == 2 && (parts[0].equalsIgnoreCase("pay") || parts[0].equalsIgnoreCase("get"))) {
            BigDecimal amount = Money.parse(parts[1]);
            if (amount != null) preview(parts[0].equalsIgnoreCase("pay"), amount);
            return;
        }
        BigDecimal received = Money.parse(parts[0]);
        BigDecimal sent = parts.length > 1 ? Money.parse(parts[1]) : BigDecimal.ZERO;
        if (received == null || sent == null || parts.length > 2) {
            say("§cBeispiel: /moneylog test 100m  oder  /moneylog test 100m 3");
            return;
        }
        ResultData result = new ResultData("TEST", received, sent, 0, null);
        if (chat()) printResult(result);
        ResultOverlay.show(result);
    }

    private void showLast() {
        List<ResultData> list = Storage.history();
        if (list.isEmpty()) {
            say("Noch kein Ergebnis gespeichert.");
            return;
        }
        printResult(list.get(0));
        ResultOverlay.show(list.get(0));
    }

    private void history() {
        List<ResultData> list = Storage.history();
        if (list.isEmpty()) say("Noch kein Ergebnis gespeichert.");
        for (ResultData r : list) {
            say(r.player() + ": " + (r.net().signum() < 0 ? "§cMinus " : "§aPlus ") + Money.format(r.net().abs(), Storage.settings().shortNumbers)
                    + (r.warning() != null ? " §7(unvollständig)" : ""));
        }
    }

    /** Sammelt alle Textteile mit ihrer Farbe. Unterteile erben die Farbe vom Oberteil. */
    private static void collect(Component part, TextColor inherited, List<ChatLines.Segment> out) {
        TextColor color = part.getStyle().getColor() != null ? part.getStyle().getColor() : inherited;
        out.add(new ChatLines.Segment(part.plainCopy().getString(), color == null ? null : color.getValue()));
        for (Component child : part.getSiblings()) collect(child, color, out);
    }

    private static void say(String text) {
        Minecraft client = Minecraft.getInstance();
        if (client.player != null) client.player.sendSystemMessage(Component.literal("§6[BrokeFriends] §r" + text));
    }
}
