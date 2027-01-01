package de.vini.moneylog;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import de.vini.moneylog.core.Settings;
import de.vini.moneylog.core.Wallet;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Speichert Einstellungen und die letzten 10 Ergebnisse. */
public final class Storage {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Settings settings;
    private static Wallet wallet;

    public static Wallet wallet() {
        if (wallet == null) {
            Wallet loaded = read("brokefriends-geld.json", Wallet.class);
            wallet = (loaded == null ? new Wallet() : loaded).fix();
        }
        return wallet;
    }

    public static void saveWallet() {
        write("brokefriends-geld.json", wallet());
    }

    public static Settings settings() {
        if (settings == null) {
            Settings loaded = read("hugosmp-moneylog.json", Settings.class);
            settings = (loaded == null ? new Settings() : loaded).fix();
        }
        return settings;
    }

    public static void save() {
        write("hugosmp-moneylog.json", settings().fix());
    }

    public static List<ResultData> history() {
        ResultData[] saved = read("hugosmp-moneylog-history.json", ResultData[].class);
        return saved == null ? new ArrayList<>() : new ArrayList<>(Arrays.asList(saved));
    }

    public static void addHistory(ResultData result) {
        List<ResultData> list = history();
        list.add(0, result);
        while (list.size() > 10) list.remove(list.size() - 1);
        write("hugosmp-moneylog-history.json", list);
    }

    private static Path path(String file) {
        return FabricLoader.getInstance().getConfigDir().resolve(file);
    }

    private static <T> T read(String file, Class<T> type) {
        try {
            return Files.exists(path(file)) ? GSON.fromJson(Files.readString(path(file), StandardCharsets.UTF_8), type) : null;
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    private static void write(String file, Object value) {
        try {
            Files.writeString(path(file), GSON.toJson(value), StandardCharsets.UTF_8);
        } catch (IOException ignored) {
        }
    }

    private Storage() {
    }
}
