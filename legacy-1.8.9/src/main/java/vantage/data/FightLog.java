package vantage.data;

import com.google.gson.Gson;
import vantage.Vantage;
import vantage.coach.Profile;
import vantage.config.Config;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;

/**
 * Fight logs: every finished fight as a JSON file in .minecraft/vantage-1.8.9/fights/&lt;mode&gt;/. Loaded once at
 * start and kept in memory, newest first.
 */
public final class FightLog {
    private static final Gson GSON = new Gson();
    private static final List<FightRecord> fights = new ArrayList<FightRecord>();
    private static boolean loaded;

    private FightLog() {}

    public static File dir() {
        File d = new File(Config.dir(), "fights");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    public static synchronized List<FightRecord> all() {
        if (!loaded) load();
        return Collections.unmodifiableList(new ArrayList<FightRecord>(fights));
    }

    public static synchronized void save(FightRecord f) {
        if (!loaded) load();
        fights.add(0, f);
        Profile.invalidate();
        if (!Config.get().saveFights) return;
        File modeDir = new File(dir(), f.mode.toLowerCase());
        modeDir.mkdirs();
        String name = new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss").format(new Date(f.time)) + "_"
                + f.opponent.replaceAll("[^A-Za-z0-9_]", "") + ".json";
        try (Writer w = new OutputStreamWriter(new FileOutputStream(new File(modeDir, name)), StandardCharsets.UTF_8)) {
            GSON.toJson(f, w);
        } catch (Exception e) {
            Vantage.LOG.warn("Couldn't save fight log", e);
        }
    }

    public static synchronized void load() {
        loaded = true;
        fights.clear();
        File[] modes = dir().listFiles();
        if (modes == null) return;
        for (File m : modes) {
            File[] files = m.isDirectory() ? m.listFiles() : null;
            if (files == null) continue;
            for (File f : files) {
                if (!f.getName().endsWith(".json")) continue;
                try (Reader r = new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8)) {
                    FightRecord rec = GSON.fromJson(r, FightRecord.class);
                    if (rec != null && rec.mode != null) fights.add(rec);
                } catch (Exception e) {
                    Vantage.LOG.debug("Skipping unreadable fight log " + f, e);
                }
            }
        }
        Collections.sort(fights, new Comparator<FightRecord>() {
            @Override public int compare(FightRecord a, FightRecord b) { return Long.compare(b.time, a.time); }
        });
        Profile.invalidate();
    }

    /** Deletes every saved fight (files and memory). */
    public static synchronized void clear() {
        fights.clear();
        deleteTree(dir());
        Profile.invalidate();
    }

    private static void deleteTree(File f) {
        File[] kids = f.listFiles();
        if (kids != null) for (File k : kids) deleteTree(k);
        f.delete();
    }
}
