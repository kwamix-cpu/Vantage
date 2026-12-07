package vantage.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import vantage.Vantage;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Every option in the mod, saved together as one flat JSON object (config/vantage/settings.json) keyed
 * by option id. Unknown keys are kept on save, so a setting from a newer or older version is never lost.
 */
public final class Settings {
    private static final Map<String, Option<?>> OPTIONS = new LinkedHashMap<>();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static JsonObject loaded = new JsonObject();
    private static boolean dirty;

    private Settings() {}

    static void register(Option<?> o) {
        if (OPTIONS.containsKey(o.id)) throw new IllegalStateException("Duplicate option id " + o.id);
        OPTIONS.put(o.id, o);
        JsonElement saved = loaded.get(o.id);
        if (saved != null) o.fromJson(saved); // options created after load() still pick up their saved value
    }

    public static List<Option<?>> all() { return Collections.unmodifiableList(new ArrayList<>(OPTIONS.values())); }

    public static void markDirty() { dirty = true; }

    public static Path dir() { return FabricLoader.getInstance().getConfigDir().resolve("vantage"); }

    private static Path file() { return dir().resolve("settings.json"); }

    public static void load() {
        try {
            Path f = file();
            if (Files.exists(f)) {
                JsonElement e = JsonParser.parseString(Files.readString(f));
                if (e.isJsonObject()) loaded = e.getAsJsonObject();
            }
        } catch (Exception e) {
            Vantage.LOG.warn("Could not read settings, using defaults", e);
        }
        for (Option<?> o : OPTIONS.values()) {
            JsonElement saved = loaded.get(o.id);
            if (saved != null) o.fromJson(saved);
        }
        dirty = false;
    }

    public static void saveIfDirty() { if (dirty) save(); }

    public static void save() {
        try {
            JsonObject out = loaded.deepCopy();
            for (Option<?> o : OPTIONS.values()) out.add(o.id, o.toJson());
            Files.createDirectories(dir());
            Files.writeString(file(), GSON.toJson(out));
            loaded = out;
            dirty = false;
        } catch (Exception e) {
            Vantage.LOG.warn("Could not save settings", e);
        }
    }

    /** Resets every option whose id starts with the prefix ("" = everything). */
    public static void resetAll(String prefix) {
        for (Option<?> o : OPTIONS.values()) if (o.id.startsWith(prefix)) o.reset();
        save();
    }
}
