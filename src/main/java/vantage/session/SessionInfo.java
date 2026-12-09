package vantage.session;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * What a session recording is, saved as meta.json next to its parts: when and where it was recorded,
 * how long it is, and the moments worth jumping to (fights, dimension changes).
 */
public final class SessionInfo {
    public static final int FORMAT = 1;

    public int format = FORMAT;
    /** Minecraft version it was recorded on; a recording only plays on the same version. */
    public String mc = "";
    public String server = "";
    public String player = "";
    public long started;
    public long durationMs;
    public long bytes;
    public int parts;
    public boolean complete;
    /** Packets that could not be saved (the disk fell behind); 0 normally. */
    public long dropped;
    public List<Marker> markers = new ArrayList<>();

    /** The folder it lives in (not saved). */
    public transient Path dir;

    public static final int M_FIGHT = 0, M_WIN = 1, M_LOSS = 2, M_FIGHT_END = 3, M_DIMENSION = 4, M_DEATH = 5;

    public static final class Marker {
        public long t;
        public int kind;
        public String text;

        public Marker() {}

        public Marker(long t, int kind, String text) {
            this.t = t;
            this.kind = kind;
            this.text = text;
        }
    }

    public String title() {
        return (server == null || server.isBlank() ? "Session" : server);
    }
}
