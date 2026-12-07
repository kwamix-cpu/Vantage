package vantage.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.minecraft.world.entity.player.Player;
import vantage.Vantage;
import vantage.config.Prefs;
import vantage.config.Settings;
import vantage.replay.Arena;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Saved fights and opponents (config/vantage/notebook.json, the same file as earlier versions, so
 * nothing is lost when updating). Written in the background so saving never stalls the game.
 */
public final class Store {
    private static final int MAX_FIGHTS = 300;
    public static final long SESSION_START = System.currentTimeMillis();

    private static final class SaveFile {
        List<Opponent> opponents = new ArrayList<>();
        List<FightRecord> fights = new ArrayList<>();
    }

    private static final Gson GSON = new GsonBuilder().create();
    private static final Map<String, Opponent> OPPONENTS = new LinkedHashMap<>();
    private static final List<FightRecord> FIGHTS = new ArrayList<>();
    private static boolean dirty;

    private Store() {}

    public static List<FightRecord> fights() { return FIGHTS; }

    public static FightRecord latest() { return FIGHTS.isEmpty() ? null : FIGHTS.get(0); }

    private static Path file() { return Settings.dir().resolve("notebook.json"); }

    public static void load() {
        try {
            Path f = file();
            if (!Files.exists(f)) return;
            SaveFile s = GSON.fromJson(Files.readString(f), SaveFile.class);
            if (s == null) return;
            if (s.opponents != null) for (Opponent o : s.opponents) if (o != null && o.uuid != null) OPPONENTS.put(o.uuid, o);
            if (s.fights != null) for (FightRecord r : s.fights) if (r != null) FIGHTS.add(r);
        } catch (Exception e) {
            Vantage.LOG.warn("Could not read saved fights", e);
        }
    }

    public static void touch() { dirty = true; }

    public static void saveIfDirty() { if (dirty) save(); }

    /** One background writer, so saves never overlap and always land in order. */
    private static final java.util.concurrent.ExecutorService IO = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Vantage save");
        t.setDaemon(true);
        return t;
    });

    /** Saves in the background. */
    public static void save() {
        String json = snapshot();
        if (json != null) IO.execute(() -> write(json));
    }

    /** Saves and waits (for shutdown). */
    public static void saveNow() {
        String json = snapshot();
        if (json == null) return;
        try {
            IO.submit(() -> write(json)).get(10, java.util.concurrent.TimeUnit.SECONDS);
        } catch (Exception e) {
            write(json);
        }
    }

    private static String snapshot() {
        SaveFile s = new SaveFile();
        s.opponents.addAll(OPPONENTS.values());
        s.fights.addAll(FIGHTS);
        try {
            String json = GSON.toJson(s);
            dirty = false;
            return json;
        } catch (Exception e) {
            Vantage.LOG.warn("Could not save fights", e);
            return null;
        }
    }

    private static void write(String json) {
        try {
            Path f = file();
            Files.createDirectories(f.getParent());
            Path tmp = f.resolveSibling("notebook.json.tmp");
            Files.writeString(tmp, json);
            Files.move(tmp, f, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) {
            Vantage.LOG.warn("Could not save fights", e);
        }
    }

    // ------------------------------------------------------------------ fights

    public static void addFight(FightRecord r) {
        FIGHTS.add(0, r);
        while (FIGHTS.size() > MAX_FIGHTS) removeFight(FIGHTS.size() - 1);
        for (int i = Prefs.Replay.KEPT.i(); i < FIGHTS.size(); i++) {
            if (FIGHTS.get(i).hasReplay()) FIGHTS.get(i).dropReplay();
        }
        touch();
    }

    public static void removeFight(int index) {
        FightRecord r = FIGHTS.remove(index);
        Arena.delete(r.arena);
        touch();
    }

    public static void clearFights() {
        for (FightRecord r : FIGHTS) Arena.delete(r.arena);
        FIGHTS.clear();
        touch();
    }

    /** {wins, losses, ended} over fights since the session started (or all time). */
    public static int[] record(boolean sessionOnly) {
        int w = 0, l = 0, e = 0;
        for (FightRecord f : FIGHTS) {
            if (sessionOnly && f.start < SESSION_START) continue;
            if (f.result == FightRecord.WIN) w++;
            else if (f.result == FightRecord.LOSS) l++;
            else e++;
        }
        return new int[]{w, l, e};
    }

    // ------------------------------------------------------------------ opponents

    public static List<Opponent> opponentsByRecent() {
        List<Opponent> list = new ArrayList<>(OPPONENTS.values());
        list.sort((a, b) -> Long.compare(b.lastSeen, a.lastSeen));
        return list;
    }

    public static int opponentCount() { return OPPONENTS.size(); }

    /** Finds (or creates) the entry for a player. Notes added by name are adopted by UUID. */
    public static Opponent opponentFor(Player p) {
        String key = p.getUUID().toString();
        String name = p.getName().getString();
        Opponent o = OPPONENTS.get(key);
        if (o == null) {
            o = byName(name);
            if (o != null) {
                OPPONENTS.remove(o.uuid);
                o.uuid = key;
            } else {
                o = new Opponent();
                o.uuid = key;
                o.firstSeen = System.currentTimeMillis();
            }
            OPPONENTS.put(key, o);
        }
        o.name = name;
        touch();
        return o;
    }

    public static Opponent byName(String name) {
        for (Opponent o : OPPONENTS.values()) if (o.name.equalsIgnoreCase(name)) return o;
        return null;
    }

    /** For commands: an entry for a typed name, created if they haven't been fought yet. */
    public static Opponent opponentNamed(String name) {
        Opponent o = byName(name);
        if (o != null) return o;
        o = new Opponent();
        o.name = name;
        o.uuid = "name:" + name.toLowerCase();
        o.firstSeen = System.currentTimeMillis();
        OPPONENTS.put(o.uuid, o);
        touch();
        return o;
    }

    public static void forget(Opponent o) {
        OPPONENTS.remove(o.uuid);
        touch();
    }

    /** {wins, losses, fights} against an opponent, counted from the fights list (so corrections show). */
    public static int[] recordAgainst(Opponent o) {
        int w = 0, l = 0, n = 0;
        for (FightRecord f : FIGHTS) {
            if (!f.opponent.equalsIgnoreCase(o.name)) continue;
            n++;
            if (f.result == FightRecord.WIN) w++;
            else if (f.result == FightRecord.LOSS) l++;
        }
        return new int[]{w, l, n};
    }
}
