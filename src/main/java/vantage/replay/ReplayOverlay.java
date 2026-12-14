package vantage.replay;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3fc;
import vantage.combat.HitQuality;
import vantage.combat.OppReach;
import vantage.compat.Gfx;
import vantage.config.Prefs;
import vantage.data.FightRecord;
import vantage.ui.Theme;

/**
 * Hitboxes and reach lines drawn over the 3D replay. Points in the world are projected onto the screen
 * with the camera the frame was drawn from, so this works with every camera mode and needs nothing from
 * the world renderer (which changes a lot between Minecraft versions).
 *
 * - Hitboxes: both fighters' boxes, following the replay players. They flash when that player gets hit.
 * - Reach lines: on each hit, a line from the attacker's eyes to the closest point of the other
 *   player's hitbox at that moment, labelled with the reach. Your hits use your tier colour; their hits
 *   are red when the reach was long (over 3.3), orange otherwise, grey with "?" when it couldn't be
 *   measured (high ping, a launch or a lag spike, or a fight recorded before 1.3).
 */
final class ReplayOverlay {
    /** How long a reach line stays up after its hit, in replay milliseconds. */
    private static final double LINE_MS = 1600;
    /** Draw at half-pixel resolution so lines stay thin at GUI scale 2 and up. */
    private static final int K = 2;

    private static final int YOU_BOX = 0xFF7CC4FF, THEM_BOX = 0xFFFFFFFF, THEM_NAME = 0xFFD3A6FF;

    // ------------------------------------------------------------------ trails and distance

    /** How far back a trail reaches, in replay ms (the whole fight on the Movement Tracks tab). */
    private static final double TRAIL_MS = 2600;

    /**
     * A glowing ribbon on the ground behind a fighter: where they were over the last few seconds, brightest
     * near their feet and fading out behind them, in their colour (you cyan, them violet).
     */
    private static void trail(Gfx g, View v, Replay3D r, boolean opp, boolean full) {
        if (r.mode == (opp ? Replay3D.Mode.THEM : Replay3D.Mode.YOU)) return;
        double now = r.playhead, from = full ? 0 : Math.max(0, now - TRAIL_MS);
        if (now - from < 60) return;
        int color = opp ? ReplayData.THEM : ReplayData.YOU;
        int steps = (int) Math.max(6, Math.min(full ? 220 : 60, (now - from) / 45));
        double[] prev = null;
        for (int i = 0; i <= steps; i++) {
            double t = from + (now - from) * i / steps;
            double[] p = r.pose(opp, t);
            if (prev != null) {
                if (Math.abs(p[0] - prev[0]) + Math.abs(p[2] - prev[2]) > 6) { prev = p; continue; } // a teleport
                float a = (float) i / steps;
                float fade = full ? 0.35f + 0.65f * a : a * a;
                Vec3 a0 = new Vec3(prev[0], prev[1] + 0.08, prev[2]), a1 = new Vec3(p[0], p[1] + 0.08, p[2]);
                // a soft wide glow under a bright core
                line3w(g, v, a0, a1, Theme.alpha(color, Math.round(40 * fade)), 9);
                line3w(g, v, a0, a1, Theme.alpha(color, Math.round(150 * fade)), 5);
                line3w(g, v, a0, a1, Theme.alpha(Theme.mix(color, 0xFFFFFFFF, 0.45f), Math.round(245 * fade)), 2);
            }
            prev = p;
        }
    }

    /** A line between the two fighters with how far apart they are (your eyes to their hitbox, like reach). */
    private static void distance(Gfx g, Font font, View v, Replay3D r) {
        double[] a = r.pose(false, r.playhead), b = r.pose(true, r.playhead);
        boolean ac = r.crouching(false, r.playhead), bc = r.crouching(true, r.playhead);
        Vec3 eye = new Vec3(a[0], a[1] + (ac ? 1.27 : 1.62), a[2]);
        double h = bc ? 1.5 : 1.8;
        AABB box = new AABB(b[0] - 0.3, b[1], b[2] - 0.3, b[0] + 0.3, b[1] + h, b[2] + 0.3);
        Vec3 near = new Vec3(Math.max(box.minX, Math.min(eye.x, box.maxX)), Math.max(box.minY, Math.min(eye.y, box.maxY)),
                Math.max(box.minZ, Math.min(eye.z, box.maxZ)));
        double d = eye.distanceTo(near);
        if (d > 8 || d < 0.05) return;
        Vec3 c0 = new Vec3(a[0], a[1] + 1.1, a[2]), c1 = new Vec3(b[0], b[1] + 1.1, b[2]);
        int col = d <= 3.0 ? 0xFFE9F6FF : d <= 3.6 ? 0xFFFFD480 : 0x90AEB8C8;
        line3w(g, v, c0, c1, Theme.alpha(ReplayData.YOU, 60), 3);
        line3(g, v, c0, c1, col);
        // arrow heads at both ends
        arrow(g, v, c1, c0, col);
        arrow(g, v, c0, c1, col);
        double[] mid = v.project(c0.add(c1).scale(0.5).add(0, 0.35, 0));
        if (mid == null || v.depth(c0) > 64) return;
        String label = Theme.fixed(d, 2) + "m";
        g.push();
        g.scale(K, K);
        int w = Theme.width(font, label);
        int x = (int) (mid[0] / K) - w / 2, y = (int) (mid[1] / K) - 4;
        g.fill(x - 3, y - 2, x + w + 3, y + 10, 0xB0101318);
        g.text(font, label, x, y, col, true);
        g.pop();
    }

    /** A small arrow head at `to`, pointing away from `from`, drawn on screen. */
    private static void arrow(Gfx g, View v, Vec3 from, Vec3 to, int color) {
        double[] p = v.project(from), q = v.project(to);
        if (p == null || q == null) return;
        double dx = q[0] - p[0], dy = q[1] - p[1], len = Math.hypot(dx, dy);
        if (len < 20) return;
        dx /= len;
        dy /= len;
        double s = 7 * K;
        // pull the tip back off the body a little
        double tx = q[0] - dx * 4 * K, ty = q[1] - dy * 4 * K;
        line2(g, tx, ty, tx - dx * s - dy * s * 0.6, ty - dy * s + dx * s * 0.6, color, v.w, v.h);
        line2(g, tx, ty, tx - dx * s + dy * s * 0.6, ty - dy * s - dx * s * 0.6, color, v.w, v.h);
    }

    /** A world-space segment drawn `width` pixels wide. */
    private static void line3w(Gfx g, View v, Vec3 a, Vec3 b, int color, int width) {
        double da = v.depth(a), db = v.depth(b), near = 0.05;
        if (da < near && db < near) return;
        if (da < near) a = a.add(b.subtract(a).scale((near - da) / (db - da)));
        else if (db < near) b = b.add(a.subtract(b).scale((near - db) / (da - db)));
        double[] p = v.project(a), q = v.project(b);
        if (p == null || q == null) return;
        line2(g, p[0], p[1], q[0], q[1], color, v.w, v.h, width);
    }

    private ReplayOverlay() {}

    static void draw(Gfx g, Font font, Replay3D r, int width, int height, float partialTick, boolean tactical, boolean fullTrails) {
        boolean boxes = Prefs.Replay.HITBOXES.on(), lines = Prefs.Replay.REACH_LINES.on(), names = Prefs.Replay.NAMETAGS.on();
        boolean trails = tactical && Prefs.Replay.TRAILS.on(), dist = tactical && Prefs.Replay.DISTANCE.on();
        if (!boxes && !lines && !names && !trails && !dist) return;
        Minecraft mc = Minecraft.getInstance();
        GameRenderer gr = mc.gameRenderer;
        if (gr == null || !vantage.compat.Mc.cameraReady()) return;
        // The float a screen is drawn with is the time since the last frame, not how far between two
        // ticks this frame is. The player models are drawn with the second one, so the boxes use it too:
        // otherwise they jump around the models instead of moving with them.
        try {
            partialTick = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        } catch (Throwable ignored) {
        }
        View v = new View(gr, width * K, height * K);

        g.push();
        g.scale(1f / K, 1f / K);
        try {
            if (trails) {
                trail(g, v, r, false, fullTrails);
                trail(g, v, r, true, fullTrails);
            }
            if (dist) distance(g, font, v, r);
            if (boxes) {
                if (r.mode != Replay3D.Mode.YOU) box(g, v, r.actor(false), partialTick, YOU_BOX, flash(r, false));
                if (r.mode != Replay3D.Mode.THEM) box(g, v, r.actor(true), partialTick, THEM_BOX, flash(r, true));
            }
            if (names) names(g, font, v, r, partialTick);
            if (lines) reachLines(g, font, v, r);
        } catch (Throwable t) {
            vantage.Vantage.LOG.debug("replay overlay failed", t);
        } finally {
            g.pop();
        }
    }

    /** 0..1: how strongly a fighter's box flashes red, from a hit on them in the last 400 ms of replay time. */
    private static float flash(Replay3D r, boolean opp) {
        FightRecord rec = r.rec;
        if (rec.et == null || rec.ek == null) return 0;
        float best = 0;
        for (int i = 0; i < rec.et.length; i++) {
            double age = r.playhead - rec.et[i];
            if (age < 0) break;
            if (age > 400) continue;
            int k = rec.ek[i];
            if (opp ? k == 0 : k == 1) best = Math.max(best, (float) (1 - age / 400));
        }
        return best;
    }

    // ------------------------------------------------------------------ camera path preview

    /**
     * The camera path in the world: the curve the "Camera path" camera will fly, each keyframe as a small
     * marker with a line showing where it looks, and its number. The selected keyframe is drawn brighter.
     */
    static void drawPath(Gfx g, Font font, Replay3D r, int width, int height, int selected) {
        CameraPath path = r.path;
        if (path.size() == 0 || r.mode == Replay3D.Mode.PATH) return;
        Minecraft mc = Minecraft.getInstance();
        GameRenderer gr = mc.gameRenderer;
        if (gr == null || !vantage.compat.Mc.cameraReady()) return;
        View v = new View(gr, width * K, height * K);
        int accent = Theme.accentSoft();
        g.push();
        g.scale(1f / K, 1f / K);
        try {
            java.util.List<CameraPath.Key> keys = path.keys();
            if (keys.size() >= 2) {
                double t0 = keys.get(0).t, t1 = keys.get(keys.size() - 1).t;
                int steps = (int) Math.max(8, Math.min(240, (t1 - t0) / 25));
                Vec3 prev = null;
                for (int i = 0; i <= steps; i++) {
                    CameraPath.Pose p = path.at(t0 + (t1 - t0) * i / steps);
                    Vec3 at = new Vec3(r.ax + p.x(), r.ay + p.y(), r.az + p.z());
                    if (prev != null) line3(g, v, prev, at, Theme.alpha(accent, 200));
                    prev = at;
                }
            }
            // where the path camera is right now
            CameraPath.Pose now = path.at(r.playhead);
            if (now != null) marker(g, v, now, r, 0.12, 0xFFFFFFFF);
            for (int i = 0; i < keys.size(); i++) {
                CameraPath.Key k = keys.get(i);
                boolean sel = i == selected;
                int c = sel ? 0xFFFFD43B : accent;
                CameraPath.Pose p = new CameraPath.Pose(k.x, k.y, k.z, k.yaw, k.pitch, k.fov);
                marker(g, v, p, r, sel ? 0.18 : 0.12, c);
                double[] s = v.project(new Vec3(r.ax + k.x, r.ay + k.y + 0.3, r.az + k.z));
                if (s != null && v.depth(new Vec3(r.ax + k.x, r.ay + k.y, r.az + k.z)) < 64) {
                    String n = String.valueOf(i + 1);
                    g.push();
                    g.translate((float) s[0], (float) s[1]);
                    g.scale(K * NAME_SCALE, K * NAME_SCALE);
                    int w = Theme.width(font, n);
                    g.fill(-w / 2 - 2, -9, w / 2 + 2, 1, 0x90000000);
                    g.text(font, n, -w / 2, -8, c, false);
                    g.pop();
                }
            }
        } catch (Throwable t) {
            vantage.Vantage.LOG.debug("camera path preview failed", t);
        } finally {
            g.pop();
        }
    }

    /** A small 3D cross at a camera spot, with a line pointing where it looks. */
    private static void marker(Gfx g, View v, CameraPath.Pose p, Replay3D r, double s, int color) {
        Vec3 c = new Vec3(r.ax + p.x(), r.ay + p.y(), r.az + p.z());
        line3(g, v, c.add(-s, 0, 0), c.add(s, 0, 0), color);
        line3(g, v, c.add(0, -s, 0), c.add(0, s, 0), color);
        line3(g, v, c.add(0, 0, -s), c.add(0, 0, s), color);
        double yaw = Math.toRadians(p.yaw()), pitch = Math.toRadians(p.pitch());
        Vec3 dir = new Vec3(-Math.sin(yaw) * Math.cos(pitch), -Math.sin(pitch), Math.cos(yaw) * Math.cos(pitch));
        line3(g, v, c, c.add(dir.scale(0.9)), Theme.alpha(color, 160));
    }

    // ------------------------------------------------------------------ hitboxes

    private static void box(Gfx g, View v, ReplayActor a, float pt, int color, float flash) {
        if (a == null || a.isRemoved()) return;
        Vec3 p = a.getPosition(pt);
        double w = a.getBbWidth() / 2.0, h = a.getBbHeight();
        if (p.y < -1000) return; // parked out of sight
        AABB b = new AABB(p.x - w, p.y, p.z - w, p.x + w, p.y + h, p.z + w);
        int c = flash > 0 ? Theme.mix(color, Theme.BAD, flash) | 0xFF000000 : color;
        wireBox(g, v, b, Theme.alpha(c, 230));
        // eye height, like the game's own hitbox view
        double eye = p.y + a.getEyeHeight();
        line3(g, v, new Vec3(b.minX, eye, b.minZ), new Vec3(b.maxX, eye, b.minZ), Theme.alpha(0xFFFF5A5F, 200));
        line3(g, v, new Vec3(b.maxX, eye, b.minZ), new Vec3(b.maxX, eye, b.maxZ), Theme.alpha(0xFFFF5A5F, 200));
        line3(g, v, new Vec3(b.maxX, eye, b.maxZ), new Vec3(b.minX, eye, b.maxZ), Theme.alpha(0xFFFF5A5F, 200));
        line3(g, v, new Vec3(b.minX, eye, b.maxZ), new Vec3(b.minX, eye, b.minZ), Theme.alpha(0xFFFF5A5F, 200));
    }

    private static void wireBox(Gfx g, View v, AABB b, int color) {
        Vec3[] c = {
                new Vec3(b.minX, b.minY, b.minZ), new Vec3(b.maxX, b.minY, b.minZ),
                new Vec3(b.maxX, b.minY, b.maxZ), new Vec3(b.minX, b.minY, b.maxZ),
                new Vec3(b.minX, b.maxY, b.minZ), new Vec3(b.maxX, b.maxY, b.minZ),
                new Vec3(b.maxX, b.maxY, b.maxZ), new Vec3(b.minX, b.maxY, b.maxZ)};
        int[][] edges = {{0, 1}, {1, 2}, {2, 3}, {3, 0}, {4, 5}, {5, 6}, {6, 7}, {7, 4}, {0, 4}, {1, 5}, {2, 6}, {3, 7}};
        for (int[] e : edges) line3(g, v, c[e[0]], c[e[1]], color);
    }

    // ------------------------------------------------------------------ names

    /** Text scale for names, in GUI pixels: small, but still crisp at GUI scale 2 and up. */
    private static final float NAME_SCALE = 0.75f;

    private static void names(Gfx g, Font font, View v, Replay3D r, float pt) {
        if (r.mode != Replay3D.Mode.YOU) name(g, font, v, r.actor(false), pt, YOU_BOX);
        if (r.mode != Replay3D.Mode.THEM) name(g, font, v, r.actor(true), pt, THEM_NAME);
        ReplayActor[] ex = r.extras();
        for (int k = 0; k < ex.length; k++) {
            if (r.extraShown(k)) name(g, font, v, ex[k], pt, 0xFFB4BAD3);
        }
    }

    private static void name(Gfx g, Font font, View v, ReplayActor a, float pt, int color) {
        if (a == null || a.isRemoved()) return;
        Vec3 p = a.getPosition(pt);
        if (p.y < -1000) return;
        Vec3 at = new Vec3(p.x, p.y + a.getBbHeight() + 0.3, p.z);
        double depth = v.depth(at);
        if (depth > 64) return;
        double[] s = v.project(at);
        if (s == null) return;
        String n = a.getName().getString();
        float sc = K * NAME_SCALE;
        g.push();
        g.translate((float) s[0], (float) s[1]);
        g.scale(sc, sc);
        int w = Theme.width(font, n);
        g.fill(-w / 2 - 2, -9, w / 2 + 2, 1, 0x90000000);
        g.text(font, n, -w / 2, -8, color, false);
        g.pop();
    }

    // ------------------------------------------------------------------ reach lines

    private static void reachLines(Gfx g, Font font, View v, Replay3D r) {
        FightRecord rec = r.rec;
        if (rec.et == null || rec.ek == null) return;
        for (int i = 0; i < rec.et.length; i++) {
            double age = r.playhead - rec.et[i];
            if (age < 0) break;
            if (age > LINE_MS) continue;
            int k = rec.ek[i];
            if (k != 0 && k != 1) continue;
            boolean youHit = k == 0;
            int bits = rec.eq != null ? rec.eq[i] : 0;
            double reach = rec.er != null ? rec.er[i] : 0;
            String label;
            int color;
            if (youHit) {
                HitQuality q = HitQuality.byCode(bits);
                boolean ghost = r.reg(i) == vantage.combat.HitReg.REG_GHOST;
                color = ghost ? Replay3DScreen.GHOST : q.color();
                label = Theme.fixed(reach, 2) + (ghost ? " GHOST" : "");
            } else if ((bits & Track.T_MEASURED) != 0) {
                boolean isLong = (bits & Track.T_LONG) != 0 || reach > OppReach.LONG;
                color = isLong ? Theme.BAD : 0xFFFF922B;
                label = Theme.fixed(reach, 2) + (isLong ? " LONG" : "");
            } else {
                color = Theme.DIM;
                label = whyNot(bits);
            }
            float a = age < LINE_MS * 0.6 ? 1f : (float) (1 - (age - LINE_MS * 0.6) / (LINE_MS * 0.4));
            drawReach(g, font, v, r, rec.et[i], youHit, Theme.fade(color, a), label);
        }
    }

    /** "?" with the reason a hit's reach couldn't be judged. */
    static String whyNot(int bits) {
        if ((bits & OppReach.WHY_PING) != 0) return "? high ping";
        if ((bits & OppReach.WHY_LAUNCH) != 0) return "? launched";
        return "?";
    }

    /** The attacker's eye at hit time, to the closest point of the target's hitbox at that time. */
    private static void drawReach(Gfx g, Font font, View v, Replay3D r, double t, boolean youHit, int color, String label) {
        double[] att = r.pose(!youHit, t), tgt = r.pose(youHit, t);
        boolean attCrouch = r.crouching(!youHit, t), tgtCrouch = r.crouching(youHit, t);
        Vec3 eye = new Vec3(att[0], att[1] + (attCrouch ? 1.27 : 1.62), att[2]);
        double h = tgtCrouch ? 1.5 : 1.8;
        AABB box = new AABB(tgt[0] - 0.3, tgt[1], tgt[2] - 0.3, tgt[0] + 0.3, tgt[1] + h, tgt[2] + 0.3);
        Vec3 near = new Vec3(
                Math.max(box.minX, Math.min(eye.x, box.maxX)),
                Math.max(box.minY, Math.min(eye.y, box.maxY)),
                Math.max(box.minZ, Math.min(eye.z, box.maxZ)));
        line3(g, v, eye, near, color);
        // small cross where it landed
        double s = 0.06;
        line3(g, v, near.add(-s, 0, 0), near.add(s, 0, 0), color);
        line3(g, v, near.add(0, -s, 0), near.add(0, s, 0), color);
        line3(g, v, near.add(0, 0, -s), near.add(0, 0, s), color);

        // the number sits above the head (and name tag) of the player who got hit, so it never covers the line
        double[] mid = v.project(new Vec3(tgt[0], box.maxY + (Prefs.Replay.NAMETAGS.on() ? 0.8 : 0.45), tgt[2]));
        if (mid != null) {
            g.push();
            g.scale(K, K);
            int x = (int) (mid[0] / K) - Theme.width(font, label) / 2, y = (int) (mid[1] / K) - 4;
            g.fill(x - 3, y - 2, x + Theme.width(font, label) + 3, y + 10, Theme.fade(0xD0101318, ((color >>> 24) & 0xFF) / 255f));
            g.text(font, label, x, y, color, true);
            g.pop();
        }
    }

    // ------------------------------------------------------------------ projection

    /** Projects world points with the camera this frame was drawn from. */
    private static final class View {
        final GameRenderer gr;
        final Vec3 cam;
        final Vector3fc fwd;
        final int w, h;

        View(GameRenderer gr, int w, int h) {
            this.gr = gr;
            this.cam = vantage.compat.Mc.cameraPos();
            this.fwd = vantage.compat.Mc.cameraForward();
            this.w = w;
            this.h = h;
        }

        /** Distance in front of the camera (negative: behind it). */
        double depth(Vec3 p) {
            return (p.x - cam.x) * fwd.x() + (p.y - cam.y) * fwd.y() + (p.z - cam.z) * fwd.z();
        }

        /** Screen position in this view's pixels, or null when behind the camera. */
        double[] project(Vec3 p) {
            if (depth(p) < 0.05) return null;
            Vec3 n = gr.projectPointToScreen(p);
            return new double[]{(n.x + 1) / 2 * w, (1 - n.y) / 2 * h};
        }
    }

    /** A world-space segment, clipped to what's in front of the camera. */
    private static void line3(Gfx g, View v, Vec3 a, Vec3 b, int color) {
        double da = v.depth(a), db = v.depth(b), near = 0.05;
        if (da < near && db < near) return;
        if (da < near) a = a.add(b.subtract(a).scale((near - da) / (db - da)));
        else if (db < near) b = b.add(a.subtract(b).scale((near - db) / (da - db)));
        double[] p = v.project(a), q = v.project(b);
        if (p == null || q == null) return;
        line2(g, p[0], p[1], q[0], q[1], color, v.w, v.h);
    }

    /** A 1-pixel line made of runs of fills (one per step along the shorter axis). */
    static void line2(Gfx g, double x0, double y0, double x1, double y1, int color, int w, int h) {
        line2(g, x0, y0, x1, y1, color, w, h, 1);
    }

    /** Like line2, `thick` pixels across: each run is one fill that thick, so a wide line costs no more than a thin one. */
    static void line2(Gfx g, double x0, double y0, double x1, double y1, int color, int w, int h, int thick) {
        int lo = -(thick / 2), hi = lo + thick;
        // clip to a margin around the screen (Liang-Barsky), so far-off ends don't cost anything
        double minX = -w * 0.5, maxX = w * 1.5, minY = -h * 0.5, maxY = h * 1.5;
        double dx = x1 - x0, dy = y1 - y0, t0 = 0, t1 = 1;
        double[] pp = {-dx, dx, -dy, dy}, qq = {x0 - minX, maxX - x0, y0 - minY, maxY - y0};
        for (int i = 0; i < 4; i++) {
            if (pp[i] == 0) {
                if (qq[i] < 0) return;
            } else {
                double t = qq[i] / pp[i];
                if (pp[i] < 0) { if (t > t1) return; if (t > t0) t0 = t; }
                else { if (t < t0) return; if (t < t1) t1 = t; }
            }
        }
        double cx0 = x0 + t0 * dx, cy0 = y0 + t0 * dy, cx1 = x0 + t1 * dx, cy1 = y0 + t1 * dy;
        x0 = cx0; y0 = cy0; x1 = cx1; y1 = cy1;
        dx = x1 - x0;
        dy = y1 - y0;
        if (Math.abs(dx) >= Math.abs(dy)) {
            if (dx < 0) { double t = x0; x0 = x1; x1 = t; t = y0; y0 = y1; y1 = t; dx = -dx; dy = -dy; }
            double slope = dx == 0 ? 0 : dy / dx;
            int runStart = (int) Math.round(x0), row = (int) Math.round(y0);
            int xEnd = (int) Math.round(x1);
            for (int x = runStart; x <= xEnd; x++) {
                int y = (int) Math.round(y0 + (x - x0) * slope);
                if (y != row) {
                    g.fill(runStart, row + lo, x, row + hi, color);
                    runStart = x;
                    row = y;
                }
            }
            g.fill(runStart, row + lo, xEnd + 1, row + hi, color);
        } else {
            if (dy < 0) { double t = x0; x0 = x1; x1 = t; t = y0; y0 = y1; y1 = t; dx = -dx; dy = -dy; }
            double slope = dy == 0 ? 0 : dx / dy;
            int runStart = (int) Math.round(y0), col = (int) Math.round(x0);
            int yEnd = (int) Math.round(y1);
            for (int y = runStart; y <= yEnd; y++) {
                int x = (int) Math.round(x0 + (y - y0) * slope);
                if (x != col) {
                    g.fill(col + lo, runStart, col + hi, y, color);
                    runStart = y;
                    col = x;
                }
            }
            g.fill(col + lo, runStart, col + hi, yEnd + 1, color);
        }
    }
}
