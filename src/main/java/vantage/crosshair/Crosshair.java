package vantage.crosshair;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;
import vantage.Vantage;
import vantage.combat.HitQuality;
import vantage.compat.Gfx;
import vantage.config.Prefs;
import vantage.hud.HudEvents;
import vantage.replay.ReplayActor;

import java.util.Objects;

/**
 * The crit-aware custom crosshair, after KWAMSTER 1.1.0 by builtdoor (MIT, see THIRD_PARTY_NOTICES.md).
 * It changes colour on a player in reach, when your next hit would crit, and when both, and flashes the
 * hit tier's colour when you land a hit.
 *
 * <p>Each version's {@code CrosshairMixin} hands every sprite vanilla's crosshair code draws to
 * {@link #onVanillaSprite}, so vanilla still decides whether a crosshair shows at all (first person,
 * spectator rule, F1, the F3 debug crosshair). Drawn in real screen pixels, so it stays sharp at every
 * GUI scale. Render thread only.
 */
public final class Crosshair {
    /** The four colour states. */
    public enum State { DEFAULT, ON_PLAYER, CRIT_READY, CRIT_READY_ON_PLAYER }

    private static final String CROSSHAIR = "minecraft:hud/crosshair";
    private static final String INDICATOR = "minecraft:hud/crosshair_attack_indicator_";

    /** Extra gap, in pixels, at the very start of a hit flash. */
    private static final double FLASH_GAP_PX = 2.0;
    private static final int CACHE_SLOTS = 4;
    private static final Key[] CACHE_KEYS = new Key[CACHE_SLOTS];
    private static final CrosshairShapes.Spans[] CACHE_SPANS = new CrosshairShapes.Spans[CACHE_SLOTS];
    private static int cacheNext;
    private static boolean failed;

    private Crosshair() {}

    /**
     * Decides one vanilla crosshair sprite and returns true to let vanilla draw it. The crosshair sprite
     * is replaced by Vantage's; the attack indicator sprites are kept or hidden per the setting. Never
     * throws: on any failure vanilla draws the sprite.
     */
    public static boolean onVanillaSprite(Gfx g, Object sprite) {
        try {
            if (!Prefs.Crosshair.ENABLED.on() || sprite == null) return true;
            String id = sprite.toString();
            if (CROSSHAIR.equals(id)) return !draw(g);
            if (id.startsWith(INDICATOR)) return Prefs.Crosshair.ATTACK_INDICATOR.i() == 0;
            return true;
        } catch (Throwable t) {
            if (!failed) {
                failed = true;
                Vantage.LOG.warn("Custom crosshair failed; drawing the vanilla one", t);
            }
            return true;
        }
    }

    /** Draws the custom crosshair at the centre of the screen; false when the window isn't ready. */
    private static boolean draw(Gfx g) {
        Minecraft mc = Minecraft.getInstance();
        int gs = (int) Math.round(mc.getWindow().getGuiScale());
        int fbW = mc.getWindow().getWidth(), fbH = mc.getWindow().getHeight();
        if (gs < 1 || fbW <= 0 || fbH <= 0) return false;
        int k = Prefs.Crosshair.SCALE_WITH_GUI.on() ? Math.max(1, Math.round(gs / 2f)) : 1;

        int colour = colour(state(mc));
        int gap = Prefs.Crosshair.GAP.i();
        HitQuality tier = HudEvents.lastTier;
        int flashMs = Prefs.Crosshair.FLASH_MS.i();
        if (Prefs.Crosshair.HIT_FLASH.on() && tier != null && flashMs > 0) {
            long age = System.currentTimeMillis() - HudEvents.lastHitAt;
            if (age >= 0 && age < flashMs) {
                colour = Prefs.Crosshair.FLASH_STYLE.i() == 1 ? Prefs.Crosshair.FLASH_COLOR.argb() : tier.color();
                gap += (int) Math.round(FLASH_GAP_PX * (1.0 - age / (double) flashMs));
            }
        }

        g.push();
        try {
            g.scale(1f / gs, 1f / gs);
            paint(g, spans(k, gap, fbW / 2, fbH / 2), withOpacity(colour));
        } finally {
            g.pop();
        }
        return true;
    }

    /** Paints spans (outline first, then fill) in the current pose's units. */
    public static void paint(Gfx g, CrosshairShapes.Spans spans, int colour) {
        int outline = outlineArgb();
        for (int[] r : spans.outline()) g.fill(r[0], r[1], r[2], r[3], outline);
        for (int[] r : spans.fill()) g.fill(r[0], r[1], r[2], r[3], colour);
    }

    /** A colour with the crosshair's Opacity setting applied. */
    public static int withOpacity(int argb) {
        int a = Math.round(255 * Prefs.Crosshair.OPACITY.pct());
        return (a << 24) | (argb & 0xFFFFFF);
    }

    /** The outline colour with its opacity, also scaled by the crosshair's Opacity. */
    public static int outlineArgb() {
        int a = Math.round(255 * Prefs.Crosshair.OUTLINE_OPACITY.pct() * Prefs.Crosshair.OPACITY.pct());
        return (a << 24) | (Prefs.Crosshair.OUTLINE_COLOR.argb() & 0xFFFFFF);
    }

    /** The configured colour of a state. */
    public static int colour(State s) {
        if (!Prefs.Crosshair.STATE_COLORS.on()) return Prefs.Crosshair.DEFAULT_COLOR.argb();
        return switch (s == null ? State.DEFAULT : s) {
            case DEFAULT -> Prefs.Crosshair.DEFAULT_COLOR.argb();
            case ON_PLAYER -> Prefs.Crosshair.ON_PLAYER_COLOR.argb();
            case CRIT_READY -> Prefs.Crosshair.CRIT_COLOR.argb();
            case CRIT_READY_ON_PLAYER -> Prefs.Crosshair.CRIT_ON_PLAYER_COLOR.argb();
        };
    }

    /** The crosshair's state this frame. */
    public static State state(Minecraft mc) {
        LocalPlayer self = mc == null ? null : mc.player;
        if (self == null) return State.DEFAULT;
        Entity looked = mc.hitResult instanceof EntityHitResult ehr ? ehr.getEntity() : null;
        boolean onTarget = isTarget(self, looked, Prefs.Crosshair.TARGET_MOBS.on());
        boolean critReady = self.getAttackStrengthScale(0.5f) > 0.9f && canCrit(self);
        if (critReady) return onTarget ? State.CRIT_READY_ON_PLAYER : State.CRIT_READY;
        return onTarget ? State.ON_PLAYER : State.DEFAULT;
    }

    /**
     * A player you can hit right now. Vanilla only picks an entity inside your attack reach, so an entity
     * hit result already means "in reach". Spectators, dead players and replay fighters don't count.
     */
    static boolean isTarget(LocalPlayer self, Entity e, boolean mobs) {
        // Not isAlive(): servers that hide health send NaN, which isAlive() reads as dead
        if (e == null || e == self || e.isRemoved() || e instanceof ReplayActor) return false;
        if (e instanceof LivingEntity living && living.isDeadOrDying()) return false;
        if (e instanceof Player p) return !p.isSpectator();
        return mobs && e instanceof LivingEntity;
    }

    /** Vanilla's attacker-side critical-hit conditions, the same ones Combat grades hits with. */
    static boolean canCrit(LocalPlayer self) {
        return self.fallDistance > 0
                && !self.onGround()
                && !self.onClimbable()
                && !self.isInWater()
                && !self.hasEffect(MobEffects.BLINDNESS)
                && !self.isPassenger()
                && !self.isSprinting();
    }

    /** Spans for the current settings with a scale factor and gap, from a small cache. */
    public static CrosshairShapes.Spans spans(int k, int gap, int cx, int cy) {
        Key key = new Key(CrosshairShapes.CrosshairShape.values()[Prefs.Crosshair.SHAPE.i()],
                Prefs.Crosshair.SIZE.i() * k, gap * k, Prefs.Crosshair.THICKNESS.i() * k,
                Prefs.Crosshair.CENTER_DOT.i() * k, Prefs.Crosshair.OUTLINE.i() * k, cx, cy);
        for (int i = 0; i < CACHE_SLOTS; i++) if (key.equals(CACHE_KEYS[i])) return CACHE_SPANS[i];
        CrosshairShapes.Spans built = CrosshairShapes.build(key.shape, key.size, key.gap, key.thickness,
                key.centerDot, key.outline, key.cx, key.cy);
        int slot = cacheNext;
        cacheNext = (cacheNext + 1) % CACHE_SLOTS;
        CACHE_KEYS[slot] = key;
        CACHE_SPANS[slot] = built;
        return built;
    }

    /** Everything the spans depend on, in physical pixels. */
    private record Key(CrosshairShapes.CrosshairShape shape, int size, int gap, int thickness,
                       int centerDot, int outline, int cx, int cy) {
        Key {
            shape = Objects.requireNonNullElse(shape, CrosshairShapes.CrosshairShape.CROSS);
        }
    }
}
