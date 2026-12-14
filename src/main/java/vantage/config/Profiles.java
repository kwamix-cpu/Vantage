package vantage.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import vantage.Vantage;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * Profiles (1.3.4-beta.12): named sets of every Vantage setting, HUD layout included. One is active; its
 * settings are the ones in use, and every save writes them to its file too (config/vantage/profiles/NAME.json).
 * Switching saves nothing extra: it just loads the other profile's file into the settings.
 */
public final class Profiles {
    private Profiles() {}

    public static final int MAX_NAME = 20;

    private static String active;

    private static Path dir() { return Settings.dir().resolve("profiles"); }

    private static Path file(String name) { return dir().resolve(name + ".json"); }

    private static Path activeMarker() { return dir().resolve("active.txt"); }

    /** The file the active profile is saved to, or null before profiles exist. */
    static Path activeFile() {
        String a = active();
        return a == null ? null : file(a);
    }

    /** The active profile's name. Creates "Default" from the current settings the first time. */
    public static String active() {
        if (active != null) return active;
        try {
            Path m = activeMarker();
            if (Files.exists(m)) {
                String n = Files.readString(m).trim();
                if (!n.isEmpty() && Files.exists(file(n))) return active = n;
            }
            List<String> all = list();
            active = all.isEmpty() ? "Default" : all.get(0);
            Files.createDirectories(dir());
            if (!Files.exists(file(active))) Files.writeString(file(active), Settings.toJson(Settings.snapshot()));
            Files.writeString(m, active);
        } catch (Exception e) {
            Vantage.LOG.warn("Could not set up profiles", e);
            if (active == null) active = "Default";
        }
        return active;
    }

    /** Every profile, by name. */
    public static List<String> list() {
        List<String> out = new ArrayList<>();
        if (!Files.isDirectory(dir())) return out;
        try (Stream<Path> s = Files.list(dir())) {
            s.forEach(p -> {
                String n = p.getFileName().toString();
                if (n.endsWith(".json")) out.add(n.substring(0, n.length() - 5));
            });
        } catch (Exception e) {
            Vantage.LOG.warn("Could not list profiles", e);
        }
        out.sort(String.CASE_INSENSITIVE_ORDER);
        return out;
    }

    /** Letters, digits, spaces, - and _; at most MAX_NAME long. Empty when nothing usable is left. */
    public static String clean(String name) {
        StringBuilder b = new StringBuilder();
        for (char c : (name == null ? "" : name).trim().toCharArray()) {
            if (Character.isLetterOrDigit(c) || c == ' ' || c == '-' || c == '_') b.append(c);
            if (b.length() >= MAX_NAME) break;
        }
        return b.toString().trim();
    }

    public static boolean exists(String name) {
        for (String n : list()) if (n.toLowerCase(Locale.ROOT).equals(name.toLowerCase(Locale.ROOT))) return true;
        return false;
    }

    /** A name like "Profile 2" that isn't taken yet. */
    public static String freeName(String base) {
        if (!exists(base)) return base;
        for (int i = 2; ; i++) if (!exists(base + " " + i)) return base + " " + i;
    }

    /** Switches to another profile: its settings and HUD layout replace the current ones. */
    public static boolean use(String name) {
        try {
            Path f = file(name);
            if (!Files.exists(f)) return false;
            Settings.save();   // the current profile keeps what you had
            JsonElement e = JsonParser.parseString(Files.readString(f));
            setActive(name);
            Settings.apply(e.isJsonObject() ? e.getAsJsonObject() : new JsonObject());
            return true;
        } catch (Exception e) {
            Vantage.LOG.warn("Could not load profile " + name, e);
            return false;
        }
    }

    /** A new profile starting from the current settings, which becomes the active one. */
    public static String create(String name) {
        String n = clean(name);
        if (n.isEmpty()) n = "Profile";
        n = freeName(n);
        try {
            Settings.save();
            Files.createDirectories(dir());
            Files.writeString(file(n), Settings.toJson(Settings.snapshot()));
            setActive(n);
        } catch (Exception e) {
            Vantage.LOG.warn("Could not create profile " + n, e);
        }
        return n;
    }

    /** Renames a profile; false if the new name is empty or taken. */
    public static boolean rename(String from, String to) {
        String n = clean(to);
        if (n.isEmpty() || (exists(n) && !n.equalsIgnoreCase(from))) return false;
        try {
            Files.move(file(from), file(n), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            if (from.equals(active)) setActive(n);
            return true;
        } catch (Exception e) {
            Vantage.LOG.warn("Could not rename profile " + from, e);
            return false;
        }
    }

    /** Deletes a profile that isn't the active one. */
    public static boolean delete(String name) {
        if (name.equals(active()) || list().size() <= 1) return false;
        try {
            Files.deleteIfExists(file(name));
            return true;
        } catch (Exception e) {
            Vantage.LOG.warn("Could not delete profile " + name, e);
            return false;
        }
    }

    private static void setActive(String name) throws java.io.IOException {
        active = name;
        Files.createDirectories(dir());
        Files.writeString(activeMarker(), name);
    }
}
