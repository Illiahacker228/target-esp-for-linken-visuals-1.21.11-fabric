package dev.polygonys.targetesp;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public class Config {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("targetesp.json");

    public static final String[] COLOR_NAMES = {"Белый", "Голубой", "Фиолетовый", "Красный", "Зелёный"};
    public static final int[] COLORS = {0xFFFFFF, 0x30E8FF, 0xB060FF, 0xFF3040, 0x40FF70};

    public static final String[] HEART_COLOR_NAMES = {"Зелёное", "Белое"};
    public static final int[] HEART_COLORS = {0x3CFF78, 0xEBF0FF};

    public boolean heart = true;
    public int heartColor = 0;
    public int heartSize = 100; // %

    public boolean cat = true;
    public int catSize = 100; // %

    public boolean enabled = true;
    public boolean newSouls = true;
    public boolean players = true;
    public boolean mobs = true;
    public int color = 0;
    public int count = 3;
    public int size = 100;      // %
    public int speed = 100;     // %
    public int tail = 100;      // %
    public int distance = 16;   // блоки
    public int hold = 2;        // секунды после того, как увёл прицел

    public static Config load() {
        try {
            if (Files.exists(FILE)) {
                Config c = GSON.fromJson(Files.readString(FILE), Config.class);
                if (c != null) {
                    c.color = Math.floorMod(c.color, COLORS.length);
                    c.heartColor = Math.floorMod(c.heartColor, HEART_COLORS.length);
                    return c;
                }
            }
        } catch (Exception ignored) {
            // битый конфиг: берём значения по умолчанию
        }
        return new Config();
    }

    public void save() {
        try {
            Files.writeString(FILE, GSON.toJson(this));
        } catch (IOException ignored) {
        }
    }
}
