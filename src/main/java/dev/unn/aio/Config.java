package dev.unn.aio;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;

public final class Config {
    private static final Logger LOG = LoggerFactory.getLogger("aio");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("MC_unnAllinOneMode_hackk.json");
    private static Config instance;

    public boolean oreEsp = false;
    public int oreRadius = 48;
    public int maxBoxes = 1500;
    public Map<String, Boolean> oreEnabled = new LinkedHashMap<>();
    public Map<String, Integer> oreColors = new LinkedHashMap<>();

    public boolean lavaFinder = false;
    public int lavaRadius = 12;
    public int lavaMarkerLimit = 10;
    public boolean lavaWarning = true;
    public int lavaWarnDistance = 5;
    public int lavaColor = 0xFF5A00;

    public boolean autoRefill = true;
    public boolean refillFromHotbar = false;
    public int refillDelay = 2;

    public boolean guard = true;
    public boolean fullbright = false;
    public int guardThreshold = 5;
    public Map<String, Boolean> guardCategories = new LinkedHashMap<>();
    public Map<String, Boolean> guardItems = new LinkedHashMap<>();

    /** GLFW key codes. 39 = apostrophe (Э), 342 = left Alt. */
    public int menuKey = 39;
    public int oreEspKey = 88;       // X
    public int lavaFinderKey = 76;   // L
    public int autoRefillKey = 82;   // R
    public int durabilityGuardKey = 74; // J
    public int fullbrightKey = 66;   // B
    public int modifierKey = 342;

    public static Config get() {
        if (instance == null) load();
        return instance;
    }

    private static void load() {
        Config c = null;
        if (Files.exists(FILE)) {
            try {
                c = GSON.fromJson(Files.readString(FILE), Config.class);
            } catch (Exception e) {
                LOG.warn("Config is broken, restoring defaults", e);
                try {
                    Files.move(FILE, FILE.resolveSibling(FILE.getFileName() + ".broken"), StandardCopyOption.REPLACE_EXISTING);
                } catch (IOException ignored) {
                }
            }
        }
        instance = c == null ? new Config() : c;
        instance.sanitize();
        save();
    }

    private void sanitize() {
        if (oreEnabled == null) oreEnabled = new LinkedHashMap<>();
        if (oreColors == null) oreColors = new LinkedHashMap<>();
        if (guardCategories == null) guardCategories = new LinkedHashMap<>();
        if (guardItems == null) guardItems = new LinkedHashMap<>();
        oreEnabled.values().removeIf(v -> v == null);
        oreColors.values().removeIf(v -> v == null);
        guardCategories.values().removeIf(v -> v == null);
        guardItems.values().removeIf(v -> v == null);
        for (Ore o : Ore.values()) {
            oreEnabled.putIfAbsent(o.name(), true);
            oreColors.putIfAbsent(o.name(), o.color);
        }
        for (String s : DurabilityGuard.CATEGORIES) guardCategories.putIfAbsent(s, true);
        oreRadius = Math.clamp(oreRadius, 8, 128);
        maxBoxes = Math.clamp(maxBoxes, 100, 5000);
        lavaRadius = Math.clamp(lavaRadius, 4, 32);
        lavaMarkerLimit = Math.clamp(lavaMarkerLimit, 1, 24);
        lavaWarnDistance = Math.clamp(lavaWarnDistance, 2, 12);
        refillDelay = Math.clamp(refillDelay, 0, 20);
        guardThreshold = Math.clamp(guardThreshold, 1, 100);
    }

    public static void save() {
        if (instance == null) return;
        try {
            Files.createDirectories(FILE.getParent());
            Path tmp = FILE.resolveSibling(FILE.getFileName() + ".tmp");
            Files.writeString(tmp, GSON.toJson(instance));
            Files.move(tmp, FILE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            LOG.error("Cannot save config", e);
        }
    }
}
