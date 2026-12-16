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
 * nothing is lost when updating). Written on the IO thread ({@link Io}) so saving never stalls the game.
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
    private static int fightsRev;

    /** Bumps whenever the saved fights change (a fight added, removed or cleared, or the file loaded). */
    public static int fightsRevision() { return fightsRev; }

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
            fightsRev++;
        } catch (Exception e) {
            Vantage.LOG.warn("Could not read saved fights", e);
        }
    }

    public static void touch() { dirty = true; }

    public static void saveIfDirty() { if (dirty) save(); }

    /**
     * The newest copy waiting to be written. Saves that pile up while one is being written collapse into
     * one, so a burst of saves costs one write.
     */
    private static final java.util.concurrent.atomic.AtomicReference<SaveFile> NEXT = new java.util.concurrent.atomic.AtomicReference<>();

    /**
     * Saves in the background. Only the two lists are copied here (a few hundred references); turning
     * them into JSON, which with 30 kept replays is several megabytes, happens on the IO thread. Doing
     * that here used to stall the game for a moment every time a fight ended (the freeze on a kill).
     */
    public static void save() {
        SaveFile s = copy();
        dirty = false;
        if (NEXT.getAndSet(s) == null) Io.run(Store::writeNext);
    }

    /** Saves and waits (for shutdown). */
    public static void saveNow() {
        save();
        if (!Io.flush(10)) {
            SaveFile s = NEXT.getAndSet(null);
            if (s == null) s = copy();
            write(s);
        }
    }

    private static SaveFile copy() {
        SaveFile s = new SaveFile();
        s.opponents.addAll(OPPONENTS.values());
        s.fights.addAll(FIGHTS);
        return s;
    }

    private static void writeNext() {
        SaveFile s = NEXT.getAndSet(null);
        if (s == null) return;
        write(s);
    }

    /**
     * Writes the notebook straight to the file as JSON. 1.3.9-beta.1: it used to be built as one string first,
     * several megabytes with kept replays, made again on every save; that left a pile of garbage after each
     * fight for the garbage collector to clear while the next fight was already going.
     */
    private static void write(SaveFile s) {
        try {
            Path f = file();
            Files.createDirectories(f.getParent());
            Path tmp = f.resolveSibling("notebook.json.tmp");
            try (java.io.Writer w = Files.newBufferedWriter(tmp, java.nio.charset.StandardCharsets.UTF_8)) {
                GSON.toJson(s, w);
            }
            Files.move(tmp, f, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) {
            Vantage.LOG.warn("Could not save fights", e);
        }
    }

    // ------------------------------------------------------------------ fights

    public static void addFight(FightRecord r) {
        FIGHTS.add(0, r);
        fightsRev++;
        while (FIGHTS.size() > MAX_FIGHTS) removeFight(FIGHTS.size() - 1);
        for (int i = Prefs.Replay.KEPT.i(); i < FIGHTS.size(); i++) {
            if (FIGHTS.get(i).hasReplay()) FIGHTS.get(i).dropReplay();
        }
        keepArenaInMemory(r);
        touch();
    }

    /**
     * Only one fight keeps its blocks in memory (up to ~25 MB each); the rest are read back from
     * config/vantage/arenas when a replay opens. Keeping every fight's arena used to grow the heap
     * by tens of megabytes per kill until the garbage collector froze the game.
     */
    public static void keepArenaInMemory(FightRecord keep) {
        for (FightRecord f : FIGHTS) {
            if (f == keep) continue;
            f.arenaLive = null;
            f.arenaJob = null;
        }
    }

    /** A saved fight was corrected (say its result came in late): pages and ranks pick it up, and it's saved. */
    public static void fightChanged() {
        fightsRev++;
        save();
    }

    public static void removeFight(int index) {
        FightRecord r = FIGHTS.remove(index);
        fightsRev++;
        Arena.delete(r.arena);
        touch();
    }

    public static void clearFights() {
        for (FightRecord r : FIGHTS) Arena.delete(r.arena);
        FIGHTS.clear();
        fightsRev++;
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
