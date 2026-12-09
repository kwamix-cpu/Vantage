package vantage.session;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import vantage.config.Prefs;
import vantage.config.Settings;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/** Where session recordings are kept (config/vantage/sessions/<folder>) and how they are listed and trimmed. */
public final class SessionFiles {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private SessionFiles() {}

    public static Path dir() { return Settings.dir().resolve("sessions"); }

    public static Path part(Path session, int i) { return session.resolve(String.format("part-%04d.bin.gz", i)); }

    public static void writeInfo(SessionInfo info) {
        try {
            String json;
            synchronized (info) {
                json = GSON.toJson(info);
            }
            Path tmp = info.dir.resolve("meta.json.tmp");
            Files.writeString(tmp, json);
            Files.move(tmp, info.dir.resolve("meta.json"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            vantage.Vantage.LOG.warn("Could not save the session info", e);
        }
    }

    public static SessionInfo readInfo(Path session) {
        try {
            SessionInfo info = GSON.fromJson(Files.readString(session.resolve("meta.json")), SessionInfo.class);
            if (info == null) return null;
            info.dir = session;
            if (info.markers == null) info.markers = new ArrayList<>();
            return info;
        } catch (Exception e) {
            return null;
        }
    }

    /** Every saved session, newest first. */
    public static List<SessionInfo> list() {
        List<SessionInfo> out = new ArrayList<>();
        if (!Files.isDirectory(dir())) return out;
        try (Stream<Path> s = Files.list(dir())) {
            s.filter(Files::isDirectory).forEach(p -> {
                SessionInfo i = readInfo(p);
                if (i != null) out.add(i);
            });
        } catch (IOException e) {
            vantage.Vantage.LOG.warn("Could not list sessions", e);
        }
        out.sort(Comparator.comparingLong((SessionInfo i) -> i.started).reversed());
        return out;
    }

    public static void delete(SessionInfo info) {
        if (info == null || info.dir == null) return;
        try (Stream<Path> s = Files.walk(info.dir)) {
            s.sorted(Comparator.reverseOrder()).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException ignored) {
                }
            });
        } catch (IOException e) {
            vantage.Vantage.LOG.warn("Could not delete the session", e);
        }
    }

    /** Total size of all sessions, in bytes. */
    public static long totalBytes() {
        long sum = 0;
        for (SessionInfo i : list()) sum += i.bytes;
        return sum;
    }

    /**
     * Deletes the oldest finished sessions until all of them fit in the storage limit (never the one
     * being recorded, never the newest).
     */
    public static void trim(Path keep) {
        long limit = Prefs.Replay.SESSION_STORAGE.i() * 1024L * 1024L * 1024L;
        List<SessionInfo> all = list();
        long sum = 0;
        for (SessionInfo i : all) sum += i.bytes;
        for (int k = all.size() - 1; k >= 1 && sum > limit; k--) {
            SessionInfo i = all.get(k);
            if (i.dir.equals(keep)) continue;
            sum -= i.bytes;
            delete(i);
            vantage.Vantage.LOG.info("Deleted old session recording {} to stay under the storage limit", i.dir.getFileName());
        }
    }

    public static String size(long bytes) {
        if (bytes >= 1024L * 1024 * 1024) return String.format("%.1f GB", bytes / (1024.0 * 1024 * 1024));
        if (bytes >= 1024L * 1024) return String.format("%.0f MB", bytes / (1024.0 * 1024));
        return Math.max(1, bytes / 1024) + " KB";
    }
}
