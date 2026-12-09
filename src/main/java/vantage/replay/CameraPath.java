package vantage.replay;

import vantage.config.Settings;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Camera keyframes for the 3D replay's "Camera path" camera. Each keyframe pins where the camera is,
 * where it looks and how wide it sees (FOV) at one moment of the fight; between keyframes the camera
 * glides along a curve, so a few keyframes make a smooth cinematic shot.
 *
 * Each keyframe's {@link Ease} says how the camera moves from it to the next one: Smooth (a curve that
 * flows through every keyframe), Linear (straight, constant speed), Ease (straight, slowing into and out
 * of each keyframe) or Hold (stays put, then cuts).
 *
 * Positions are stored relative to the fight's starting point, so a path still fits when the replay is
 * rebuilt somewhere else. Paths are saved per fight in config/vantage/paths.
 *
 * The idea of keyframed replay cameras comes from replay editors such as Flashback; this is Vantage's
 * own implementation (no code was taken from Flashback, whose licence doesn't allow reuse).
 */
public final class CameraPath {
    public enum Ease {
        SMOOTH("Smooth"), LINEAR("Linear"), EASE("Ease in/out"), HOLD("Hold");
        public final String label;
        Ease(String label) { this.label = label; }
        Ease next() { return values()[(ordinal() + 1) % values().length]; }
    }

    /** One camera keyframe. x, y, z are relative to the fight's starting point. */
    public static final class Key {
        public double t;
        public double x, y, z;
        public float yaw, pitch, fov;
        public Ease ease;

        Key(double t, double x, double y, double z, float yaw, float pitch, float fov, Ease ease) {
            this.t = t;
            this.x = x;
            this.y = y;
            this.z = z;
            this.yaw = yaw;
            this.pitch = pitch;
            this.fov = fov;
            this.ease = ease;
        }
    }

    /** Where the camera is at a moment: relative position, yaw, pitch and FOV. */
    public record Pose(double x, double y, double z, float yaw, float pitch, float fov) {}

    /** Keyframes closer together than this (replay ms) count as the same one. */
    public static final double SAME_MS = 60;

    private final List<Key> keys = new ArrayList<>();
    private final String fightKey;

    private CameraPath(String fightKey) {
        this.fightKey = fightKey;
    }

    public List<Key> keys() { return keys; }

    public int size() { return keys.size(); }

    public boolean usable() { return keys.size() >= 1; }

    /** Adds a keyframe, or replaces the one already at (about) that time. Returns its index. */
    public int put(double t, double x, double y, double z, float yaw, float pitch, float fov, Ease ease) {
        int at = indexNear(t, SAME_MS);
        if (at >= 0) {
            Key k = keys.get(at);
            k.x = x; k.y = y; k.z = z; k.yaw = yaw; k.pitch = pitch; k.fov = fov;
            save();
            return at;
        }
        Key k = new Key(t, x, y, z, yaw, pitch, fov, ease);
        int i = 0;
        while (i < keys.size() && keys.get(i).t < t) i++;
        keys.add(i, k);
        save();
        return i;
    }

    public void remove(int i) {
        if (i < 0 || i >= keys.size()) return;
        keys.remove(i);
        save();
    }

    public void clear() {
        keys.clear();
        save();
    }

    public void cycleEase(int i) {
        if (i < 0 || i >= keys.size()) return;
        keys.get(i).ease = keys.get(i).ease.next();
        save();
    }

    /** Moves keyframe i to time t (while dragging it on the timeline; call {@link #commit} after). Returns its new index. */
    public int retime(int i, double t) {
        if (i < 0 || i >= keys.size()) return i;
        Key k = keys.remove(i);
        k.t = t;
        int j = 0;
        while (j < keys.size() && keys.get(j).t < t) j++;
        keys.add(j, k);
        return j;
    }

    /** Saves after changes made with {@link #retime}. */
    public void commit() { save(); }

    /** Index of the keyframe within tol ms of t (the closest), or -1. */
    public int indexNear(double t, double tol) {
        int best = -1;
        double bestD = tol;
        for (int i = 0; i < keys.size(); i++) {
            double d = Math.abs(keys.get(i).t - t);
            if (d <= bestD) { bestD = d; best = i; }
        }
        return best;
    }

    /** The first keyframe after t (or before it when back is true), or -1. */
    public int neighbour(double t, boolean back) {
        if (back) {
            for (int i = keys.size() - 1; i >= 0; i--) if (keys.get(i).t < t - 1) return i;
        } else {
            for (int i = 0; i < keys.size(); i++) if (keys.get(i).t > t + 1) return i;
        }
        return -1;
    }

    // ------------------------------------------------------------------ evaluating

    /** The camera at time t. Before the first keyframe and after the last, it holds that keyframe. */
    public Pose at(double t) {
        int n = keys.size();
        if (n == 0) return null;
        Key first = keys.get(0), last = keys.get(n - 1);
        if (n == 1 || t <= first.t) return pose(first, first.yaw);
        if (t >= last.t) return pose(last, (float) unwrappedYaw(n - 1));

        int i = 0;
        while (i < n - 2 && keys.get(i + 1).t <= t) i++;
        Key a = keys.get(i), b = keys.get(i + 1);
        double span = Math.max(1e-6, b.t - a.t);
        double s = Math.max(0, Math.min(1, (t - a.t) / span));

        // yaw unwrapped along the path, so the camera never spins the long way round
        double[] yaw = new double[n];
        yaw[0] = keys.get(0).yaw;
        for (int k = 1; k < n; k++) yaw[k] = yaw[k - 1] + wrap(keys.get(k).yaw - yaw[k - 1]);

        switch (a.ease) {
            case HOLD -> { return pose(a, (float) yaw[i]); }
            case LINEAR, EASE -> {
                double f = a.ease == Ease.EASE ? s * s * (3 - 2 * s) : s;
                return new Pose(lerp(a.x, b.x, f), lerp(a.y, b.y, f), lerp(a.z, b.z, f),
                        (float) lerp(yaw[i], yaw[i + 1], f), (float) lerp(a.pitch, b.pitch, f), (float) lerp(a.fov, b.fov, f));
            }
            default -> {
                return new Pose(
                        curve(i, s, span, k -> keys.get(k).x),
                        curve(i, s, span, k -> keys.get(k).y),
                        curve(i, s, span, k -> keys.get(k).z),
                        (float) curve(i, s, span, k -> yaw[k]),
                        (float) Math.max(-90, Math.min(90, curve(i, s, span, k -> keys.get(k).pitch))),
                        (float) Math.max(5, Math.min(150, curve(i, s, span, k -> keys.get(k).fov))));
            }
        }
    }

    private Pose pose(Key k, float yaw) { return new Pose(k.x, k.y, k.z, yaw, k.pitch, k.fov); }

    private double unwrappedYaw(int upTo) {
        double y = keys.get(0).yaw;
        for (int k = 1; k <= upTo; k++) y += wrap(keys.get(k).yaw - y);
        return y;
    }

    private static double wrap(double d) {
        d = d % 360;
        if (d > 180) d -= 360;
        if (d < -180) d += 360;
        return d;
    }

    private static double lerp(double a, double b, double f) { return a + (b - a) * f; }

    private interface Val { double of(int k); }

    /**
     * Cubic Hermite curve between keyframes i and i+1 with tangents from the neighbouring keyframes,
     * scaled by real time so uneven gaps between keyframes don't make the camera lurch. A neighbouring
     * segment set to Hold or with no neighbour gives a flat tangent (the camera settles into the keyframe).
     */
    private double curve(int i, double s, double span, Val v) {
        double p0 = v.of(i), p1 = v.of(i + 1);
        double m0 = tangent(i, v), m1 = tangent(i + 1, v);
        double s2 = s * s, s3 = s2 * s;
        double h00 = 2 * s3 - 3 * s2 + 1, h10 = s3 - 2 * s2 + s, h01 = -2 * s3 + 3 * s2, h11 = s3 - s2;
        return h00 * p0 + h10 * span * m0 + h01 * p1 + h11 * span * m1;
    }

    /** Rate of change (per ms) through keyframe k. */
    private double tangent(int k, Val v) {
        int n = keys.size();
        boolean hasPrev = k > 0 && keys.get(k - 1).ease == Ease.SMOOTH;
        boolean hasNext = k < n - 1 && keys.get(k).ease == Ease.SMOOTH;
        if (hasPrev && hasNext) {
            double dt = keys.get(k + 1).t - keys.get(k - 1).t;
            return dt <= 0 ? 0 : (v.of(k + 1) - v.of(k - 1)) / dt;
        }
        return 0;
    }

    // ------------------------------------------------------------------ saving

    private static Path dir() { return Settings.dir().resolve("paths"); }

    /** The saved path for a fight (empty if it has none). */
    public static CameraPath load(String fightKey) {
        CameraPath p = new CameraPath(fightKey);
        if (fightKey == null) return p;
        try {
            Path f = dir().resolve(fightKey + ".txt");
            if (!Files.isRegularFile(f)) return p;
            for (String line : Files.readAllLines(f)) {
                String[] s = line.trim().split(" ");
                if (s.length < 8) continue;
                try {
                    Ease e;
                    try { e = Ease.valueOf(s[7]); } catch (IllegalArgumentException ex) { e = Ease.SMOOTH; }
                    p.keys.add(new Key(Double.parseDouble(s[0]), Double.parseDouble(s[1]), Double.parseDouble(s[2]),
                            Double.parseDouble(s[3]), Float.parseFloat(s[4]), Float.parseFloat(s[5]), Float.parseFloat(s[6]), e));
                } catch (NumberFormatException ignored) {
                }
            }
            p.keys.sort((a, b) -> Double.compare(a.t, b.t));
        } catch (Exception e) {
            vantage.Vantage.LOG.warn("Could not read the camera path", e);
        }
        return p;
    }

    private void save() {
        if (fightKey == null) return;
        try {
            Path f = dir().resolve(fightKey + ".txt");
            if (keys.isEmpty()) {
                Files.deleteIfExists(f);
                return;
            }
            Files.createDirectories(dir());
            StringBuilder sb = new StringBuilder();
            for (Key k : keys) {
                sb.append(String.format(Locale.ROOT, "%.1f %.4f %.4f %.4f %.3f %.3f %.2f %s%n", k.t, k.x, k.y, k.z, k.yaw, k.pitch, k.fov, k.ease.name()));
            }
            Path tmp = dir().resolve(fightKey + ".txt.tmp");
            Files.writeString(tmp, sb.toString());
            Files.move(tmp, f, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) {
            vantage.Vantage.LOG.warn("Could not save the camera path", e);
        }
    }
}
