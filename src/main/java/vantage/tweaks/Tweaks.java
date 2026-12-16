package vantage.tweaks;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import vantage.compat.Hooks;
import vantage.compat.Mc;
import vantage.config.Prefs;

import java.time.LocalTime;

/**
 * The small game tweaks on the Tweaks page: toggle sprint and sneak, the time and weather you see,
 * nametags and hitbox colours. Written for Vantage; the ideas come from Polyfrost's PolySprint, PolyTime,
 * PolyWeather, PolyNametag and PolyHitbox, none of their code is used.
 */
public final class Tweaks {
    private Tweaks() {}

    private static KeyMapping sprintKey, sneakKey;

    public static KeyMapping sprintKey() { return sprintKey; }

    public static KeyMapping sneakKey() { return sneakKey; }
    /** Whether Vantage pressed the key last tick, so it lets go exactly once when a toggle turns off. */
    private static boolean heldSprint, heldSneak;
    private static boolean wasFlying;

    public static void init() {
        sprintKey = Hooks.key("Toggle sprint", -1); // unbound until you pick a key
        sneakKey = Hooks.key("Toggle sneak", -1);
    }

    // ------------------------------------------------------------------ toggle sprint and sneak

    /** Before the player reads its input: hold sprint / sneak down while toggled on. */
    public static void startTick(Minecraft mc) {
        if (mc.player == null || mc.level == null) {
            heldSprint = heldSneak = false;
            return;
        }
        Options o = mc.options;
        boolean flying = mc.player.getAbilities().flying;
        if (flying && !wasFlying && Prefs.Tweaks.TOGGLE_SNEAK.on() && Prefs.Tweaks.SNEAK_OFF_FLYING.on())
            Prefs.Tweaks.TOGGLE_SNEAK.set(false);
        wasFlying = flying;

        // the game's own toggle mode already does this, and pressing a toggle key every tick would flip it
        // kept held while a menu is open too, so opening your inventory doesn't stand you up
        boolean sprint = Prefs.Tweaks.TOGGLE_SPRINT.on() && !o.toggleSprint().get();
        boolean sneak = Prefs.Tweaks.TOGGLE_SNEAK.on() && !o.toggleCrouch().get();
        heldSprint = hold(o.keySprint, sprint, heldSprint);
        heldSneak = hold(o.keyShift, sneak, heldSneak);
    }

    private static boolean hold(KeyMapping k, boolean want, boolean held) {
        if (want) {
            k.setDown(true);
            return true;
        }
        // a toggle just turned off: hand the key back as it physically is, the way vanilla does when a menu closes
        if (held) k.setDown(physicallyDown(k));
        return false;
    }

    private static boolean physicallyDown(KeyMapping k) {
        try {
            if (k.isUnbound()) return false;
            com.mojang.blaze3d.platform.InputConstants.Key key = com.mojang.blaze3d.platform.InputConstants.getKey(k.saveString());
            if (key.getType() != com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM || key.getValue() < 0) return false;
            return com.mojang.blaze3d.platform.InputConstants.isKeyDown(Minecraft.getInstance().getWindow(), key.getValue());
        } catch (Throwable t) {
            return false;
        }
    }

    private static Object connection;
    private static long joinedAt;

    /** When you joined this server or world (ms), or 0 when not in one. Changing worlds on one server keeps it. */
    public static long joinedAt() { return joinedAt; }

    /** After the tick: the toggle keys. */
    public static void endTick(Minecraft mc) {
        Object conn = mc.getConnection();
        if (conn != connection) {
            connection = conn;
            joinedAt = conn == null ? 0 : System.currentTimeMillis();
        }
        while (sprintKey.consumeClick()) Prefs.Tweaks.TOGGLE_SPRINT.toggle();
        while (sneakKey.consumeClick()) Prefs.Tweaks.TOGGLE_SNEAK.toggle();
        DamageTint.update();
    }

    /** What the sprint status HUD says: "Sprinting (toggled)", "Sneaking (key held)" and so on, or null. */
    public static String movementState() {
        Minecraft mc = Minecraft.getInstance();
        var p = mc.player;
        if (p == null) return null;
        if (p.isPassenger()) return "Riding";
        if (p.getAbilities().flying) return p.isSprinting() ? "Flying (boost)" : "Flying";
        if (Prefs.Tweaks.TOGGLE_SNEAK.on() && heldSneak) return "Sneaking (toggled)";
        if (p.isShiftKeyDown()) return "Sneaking (key held)";
        if (Prefs.Tweaks.TOGGLE_SPRINT.on() && heldSprint) return p.isSprinting() ? "Sprinting (toggled)" : "Sprint toggled";
        if (p.isSprinting()) return mc.options.keySprint.isDown() ? "Sprinting (key held)" : "Sprinting (vanilla)";
        return null;
    }

    // ------------------------------------------------------------------ time and weather

    /** The day time to show instead of the server's, keeping the day count (and so the moon phase). */
    public static long dayTicks(long ticks) {
        if (!Prefs.Tweaks.TIME.on()) return ticks;
        int minutes;
        if (Prefs.Tweaks.REAL_TIME.on()) {
            LocalTime t = LocalTime.now();
            minutes = t.getHour() * 60 + t.getMinute();
        } else {
            minutes = Prefs.Tweaks.TIME_OF_DAY.i();
        }
        // tick 0 is 06:00; 1000 ticks an hour
        long want = Math.floorMod((long) Math.round((minutes - 360) * 1000 / 60.0), 24000L);
        return ticks - Math.floorMod(ticks, 24000L) + want;
    }

    /** The rain level to show (0..1), or -1 to keep the server's. */
    public static float rain() {
        return switch (Prefs.Tweaks.WEATHER.i()) {
            case 1 -> 0f;
            case 2, 3 -> Prefs.Tweaks.WEATHER_STRENGTH.pct();
            default -> -1f;
        };
    }

    /** The thunder level to show (0..1), or -1 to keep the server's. */
    public static float thunder() {
        return switch (Prefs.Tweaks.WEATHER.i()) {
            case 1, 2 -> 0f;
            case 3 -> Prefs.Tweaks.WEATHER_STRENGTH.pct();
            default -> -1f;
        };
    }

    // ------------------------------------------------------------------ nametags

    /** Overrides whether an entity's name shows; null keeps the game's answer. */
    public static Boolean nametag(Entity e) {
        if (Prefs.Tweaks.HIDE_NAMETAGS.on()) return false;
        Minecraft mc = Minecraft.getInstance();
        if (Prefs.Tweaks.OWN_NAMETAG.on() && e == mc.player && e == mc.getCameraEntity()
                && !mc.options.getCameraType().isFirstPerson() && !e.isInvisible() && !Mc.hudHidden()
                && !vantage.badge.ServerTags.hasServerTag(e)) return true; // the server draws its own tag: don't add a second
        return null;
    }

    // ------------------------------------------------------------------ hitboxes

    private static Entity hitboxEntity;

    public static void hitboxFor(Entity e) { hitboxEntity = e; }

    /** Swaps one of the game's hitbox colours for the player's. */
    public static int hitboxColor(int vanilla) {
        if (!Prefs.Tweaks.HITBOX.on()) return vanilla;
        if (vanilla == 0xFFFF0000) return Prefs.Tweaks.HITBOX_EYES.argb();
        if (vanilla != 0xFFFFFFFF) return vanilla;
        Entity e = hitboxEntity;
        Minecraft mc = Minecraft.getInstance();
        if (e != null && e == mc.crosshairPickEntity) return Prefs.Tweaks.HITBOX_TARGET.argb();
        if (e instanceof LivingEntity l && l.hurtTime > 0) return Prefs.Tweaks.HITBOX_HURT.argb();
        return Prefs.Tweaks.HITBOX_COLOR.argb();
    }
}
