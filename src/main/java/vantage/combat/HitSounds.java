package vantage.combat;

import vantage.config.Prefs;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

/** The sounds a hit tier can play. Defaults follow KWAMSTER's tier table. */
public final class HitSounds {
    public static final String[] NAMES = {"Off", "XP orb", "Pling", "Chime", "Bell", "Hat", "Snare", "Bass", "Click"};

    private HitSounds() {}

    public static void play(int sound, float pitch) {
        Minecraft mc = Minecraft.getInstance();
        try {
            SimpleSoundInstance s = switch (sound) {
                case 1 -> SimpleSoundInstance.forUI(SoundEvents.EXPERIENCE_ORB_PICKUP, pitch);
                case 2 -> SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING, pitch);
                case 3 -> SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_CHIME, pitch);
                case 4 -> SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BELL, pitch);
                case 5 -> SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_HAT, pitch);
                case 6 -> SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_SNARE, pitch);
                case 7 -> SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BASS, pitch);
                case 8 -> SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, pitch);
                default -> null;
            };
            if (s != null) mc.getSoundManager().play(s);
        } catch (Throwable t) {
            vantage.Vantage.LOG.debug("hit sound failed", t);
        }
    }

    public static void play(HitQuality q) {
        if (Prefs.Combat.HIT_SOUNDS.on()) play(q.sound(), q.pitch);
    }
}
