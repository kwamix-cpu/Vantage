package vantage.combat;

import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Player;
import vantage.config.Prefs;

import java.util.HashMap;
import java.util.Map;

/**
 * Instant hits, as in the Better Hitreg mod: the hit shows on the opponent the moment you land it (red hurt
 * flash and hurt sound) instead of one ping later when the server's answer arrives. When the server's
 * answer comes, the game doesn't play the same hit a second time.
 *
 * Better than a plain prediction: a hit the server is going to throw away because the opponent is still in
 * their hit cooldown (judged from your measured delay, see {@link HitReg}) is not shown, so you don't see
 * fake hits while spam-clicking. Only how the hit looks and sounds on your screen changes: nothing is sent,
 * and the server judges every hit exactly as before.
 */
public final class InstantHits {
    /** How long a shown hit waits for the server's answer before the next answer counts as a new hit. */
    private static final long WAIT_NS = 1_500_000_000L;
    private static final Map<Integer, Long> shown = new HashMap<>();

    private InstantHits() {}

    /** You hit a real player on your screen (game thread, before the attack packet is sent). */
    public static void onHit(Player target) {
        if (!Prefs.HitReg.INSTANT.on() || target == null || target.isRemoved() || !target.isAlive()) return;
        // only where the server sends damage events: then its answer can be matched to the hit already shown,
        // and hits are still judged by those events (not by the hurt animation this sets early)
        if (!HitReg.precise()) return;
        long now = System.nanoTime();
        if (HitReg.willBeInCooldown(target, now)) return;    // the server will ignore it: don't show a fake hit
        Long last = shown.get(target.getId());
        if (last != null && now - last < 450_000_000L) return; // already showing a hit inside the cooldown
        shown.put(target.getId(), now);
        target.hurtDuration = 10;
        target.hurtTime = 10;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) {
            float pitch = (target.getRandom().nextFloat() - target.getRandom().nextFloat()) * 0.2f + 1.0f;
            mc.level.playLocalSound(target.getX(), target.getY(), target.getZ(), SoundEvents.PLAYER_HURT,
                    target.getSoundSource(), 1.0f, pitch, false);
        }
    }

    /**
     * The server's damage event for this entity is being handled (game thread). True when it's the answer to
     * a hit already shown, so the game shouldn't flash and play it again.
     */
    public static boolean alreadyShown(int entityId) {
        Long at = shown.remove(entityId);
        return at != null && System.nanoTime() - at < WAIT_NS;
    }

    /** Forget everything (new world). */
    public static void clear() { shown.clear(); }
}
