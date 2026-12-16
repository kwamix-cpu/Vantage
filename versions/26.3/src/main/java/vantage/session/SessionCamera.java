package vantage.session;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import vantage.config.Prefs;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The camera while watching a recording. By default it follows the player who recorded it from behind
 * (so you never lose them), and like the 3D replay it can also look through their eyes, circle them,
 * or fly free. N switches which player it follows.
 *
 * The camera is placed every frame, after the game has set it up and before anything is drawn
 * ({@code SessionCameraMixin}), from where the followed player is drawn that frame, so it moves exactly
 * with them instead of a tick behind.
 */
public final class SessionCamera {
    public enum Mode {
        FOLLOW("Follow"), POV("Their view"), ORBIT("Orbit"), FREE("Free cam");
        public final String label;
        Mode(String label) { this.label = label; }
    }

    /** Movement keys held this frame (free camera), set by the replay screen. */
    public static double inForward, inStrafe, inUp;
    public static boolean inFast;

    public static Mode mode = Mode.FOLLOW;
    private static UUID targetId;
    private static String targetName;

    // where the camera is
    private static double x, y, z;
    private static float yaw, pitch;
    private static boolean ready;
    // follow camera
    private static float followYaw;
    private static boolean followReady;
    /** Your drag around the followed player, added to their facing. */
    public static float dragYaw, dragPitch = 18;
    public static double distance = 4.5;
    // orbit and free camera
    private static double orbitAngle;
    private static double velX, velY, velZ;
    private static long lastNanos;

    private SessionCamera() {}

    /** A new replay: follow whoever recorded it. */
    static void reset(SessionInfo info) {
        mode = Mode.FOLLOW;
        targetId = null;
        targetName = info == null ? null : info.player;
        dragYaw = 0;
        dragPitch = 18;
        distance = 4.5;
        restart();
    }

    /** The world was rebuilt (seeking back): place the camera fresh. */
    static void restart() {
        ready = false;
        followReady = false;
        velX = velY = velZ = 0;
    }

    public static void setMode(Mode m) {
        Minecraft mc = Minecraft.getInstance();
        if (m == Mode.FREE && mode == Mode.POV) {
            Player t = target(mc);
            if (t != null) {
                x = t.getX(); y = t.getEyeY(); z = t.getZ();
                yaw = t.getYHeadRot(); pitch = t.getXRot();
                ready = true;
            }
        }
        if (m == Mode.FOLLOW) followReady = false;
        velX = velY = velZ = 0;
        mode = m;
        SessionPlayer p = SessionPlayer.active();
        if (p != null) {
            Player t = target(mc);
            String who = t == null ? "" : " " + t.getName().getString();
            p.say(switch (m) {
                case FOLLOW -> "Following" + who;
                case POV -> "Through" + (t == null ? " their" : who + "'s") + " eyes";
                case ORBIT -> "Circling" + who;
                case FREE -> "Free camera";
            });
        }
    }

    /** Players you can follow, by name (never the invisible camera). */
    public static List<Player> players() {
        Minecraft mc = Minecraft.getInstance();
        List<Player> out = new ArrayList<>();
        if (mc.level == null) return out;
        for (Player pl : mc.level.players()) if (pl != mc.player && !pl.isRemoved()) out.add(pl);
        out.sort((a, b) -> a.getName().getString().compareToIgnoreCase(b.getName().getString()));
        return out;
    }

    /** Follows the next player (by name, wrapping round). */
    public static void nextTarget() {
        Minecraft mc = Minecraft.getInstance();
        List<Player> ps = players();
        SessionPlayer p = SessionPlayer.active();
        if (ps.isEmpty()) { if (p != null) p.say("No players in view"); return; }
        Player cur = target(mc);
        int i = cur == null ? -1 : ps.indexOf(cur);
        Player next = ps.get((i + 1) % ps.size());
        targetId = next.getUUID();
        targetName = next.getName().getString();
        followReady = false;
        if (mode == Mode.FREE) mode = Mode.FOLLOW;
        if (p != null) p.say((mode == Mode.POV ? "Watching " : "Following ") + targetName);
    }

    /** The player being followed, or null when they aren't in the world right now. */
    public static Player target(Minecraft mc) {
        if (mc.level == null) return null;
        Player byName = null;
        for (Player pl : mc.level.players()) {
            if (pl == mc.player || pl.isRemoved()) continue;
            if (targetId != null && targetId.equals(pl.getUUID())) return pl;
            if (byName == null && targetName != null && targetName.equalsIgnoreCase(pl.getName().getString())) byName = pl;
        }
        if (byName != null) {
            targetId = byName.getUUID();
            return byName;
        }
        return null;
    }

    public static String targetName() {
        Player t = target(Minecraft.getInstance());
        return t != null ? t.getName().getString() : targetName;
    }

    /** Free camera: turn by a mouse drag (degrees). Follow camera: move around the player. */
    public static void look(double dYaw, double dPitch) {
        if (mode == Mode.FREE) {
            yaw += (float) dYaw;
            pitch = Mth.clamp(pitch + (float) dPitch, -90, 90);
        } else if (mode == Mode.FOLLOW || mode == Mode.ORBIT) {
            dragYaw += (float) dYaw;
            dragPitch = Mth.clamp(dragPitch + (float) dPitch, -60, 85);
            if (mode == Mode.ORBIT) orbitAngle += Math.toRadians(dYaw);
        }
    }

    public static void zoom(int step) {
        distance = Mth.clamp(distance - step * 0.5, 1.5, 16);
    }

    /**
     * Every frame, once the game has set its camera up: where the replay camera is instead, as
     * {x, y, z, yaw, pitch}, or null to leave the game's (looking through a player's eyes).
     */
    public static double[] frame() {
        SessionPlayer p = SessionPlayer.active();
        Minecraft mc = Minecraft.getInstance();
        if (p == null || mc.level == null || mc.player == null) { lastNanos = 0; vantage.replay.PovView.setSession(null); return null; }
        long now = System.nanoTime();
        double dt = lastNanos == 0 ? 16 : Math.min(100, (now - lastNanos) / 1_000_000.0);
        lastNanos = now;
        float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        Player t = target(mc);

        vantage.replay.PovView.setSession(mode == Mode.POV && t instanceof net.minecraft.client.player.AbstractClientPlayer a ? a : null);
        if (mode == Mode.POV) {
            if (t != null) {
                if (mc.getCameraEntity() != t) mc.setCameraEntity(t);
                Vec3 e = t.getEyePosition(pt);
                x = e.x; y = e.y; z = e.z;
                yaw = t.getViewYRot(pt); pitch = t.getViewXRot(pt);
                ready = true;
                return null;
            }
            // nobody to look through (yet): hold the last spot
        }
        Entity camEnt = mc.getCameraEntity();
        if (camEnt != mc.player) mc.setCameraEntity(mc.player);
        if (!ready) {
            Vec3 e = t != null ? t.getEyePosition(pt) : mc.player.getEyePosition(pt);
            x = e.x; y = e.y; z = e.z;
            yaw = t != null ? t.getViewYRot(pt) : mc.player.getYRot();
            pitch = 15;
            ready = true;
        }

        switch (mode) {
            case FOLLOW -> {
                if (t != null) {
                    Vec3 eye = t.getEyePosition(pt);
                    float facing = t.getViewYRot(pt);
                    if (!followReady) { followYaw = facing; followReady = true; }
                    // turn with the player, smoothly, so their head wobble doesn't shake the camera
                    followYaw += Mth.wrapDegrees(facing - followYaw) * (float) (1 - Math.exp(-dt / 400.0));
                    float cy = followYaw + dragYaw, cp = dragPitch;
                    Vec3 dir = Vec3.directionFromRotation(cp, cy);
                    Vec3 want = eye.subtract(dir.scale(distance));
                    // stay in front of walls between you and them
                    try {
                        var hit = mc.level.clip(new ClipContext(eye, want, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
                        if (hit.getType() != HitResult.Type.MISS) {
                            double d = Math.max(0.6, hit.getLocation().distanceTo(eye) - 0.3);
                            want = eye.subtract(dir.scale(d));
                        }
                    } catch (Throwable ignored) {
                    }
                    x = want.x; y = want.y; z = want.z;
                    yaw = cy; pitch = cp;
                }
            }
            case ORBIT -> {
                if (t != null) {
                    if (!p.paused) orbitAngle += dt / 16000.0 * Math.PI * 2 * Math.min(4, p.speed());
                    Vec3 eye = t.getEyePosition(pt);
                    double r = Math.max(2, Prefs.Replay.ORBIT.i());
                    x = eye.x + Math.cos(orbitAngle) * r;
                    y = eye.y + 2;
                    z = eye.z + Math.sin(orbitAngle) * r;
                    lookAt(eye.x, eye.y - 0.4, eye.z);
                }
            }
            case FREE, POV -> {
                double tvx = 0, tvy = 0, tvz = 0;
                if (mode == Mode.FREE) {
                    double speed = Prefs.Replay.FLY_SPEED.i() / 1000.0 * (inFast ? 3 : 1);
                    double yr = Math.toRadians(yaw);
                    double fx = -Math.sin(yr), fz = Math.cos(yr);
                    double rx = -fz, rz = fx;
                    tvx = (fx * inForward + rx * inStrafe) * speed;
                    tvz = (fz * inForward + rz * inStrafe) * speed;
                    tvy = inUp * speed;
                }
                double ease = Prefs.Replay.SMOOTH_FLY.on() ? 1 - Math.exp(-dt / 140.0) : 1;
                velX += (tvx - velX) * ease;
                velY += (tvy - velY) * ease;
                velZ += (tvz - velZ) * ease;
                x += velX * dt;
                y += velY * dt;
                z += velZ * dt;
            }
        }
        // the invisible camera player goes along, so chunks and sounds are around the camera
        if (mc.player.distanceToSqr(x, y, z) > 1) {
            mc.player.setPos(x, y - mc.player.getEyeHeight(), z);
            mc.player.setOldPosAndRot();
        }
        return new double[]{x, y, z, yaw, pitch};
    }

    private static void lookAt(double tx, double ty, double tz) {
        double dx = tx - x, dy = ty - y, dz = tz - z;
        yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
    }
}
