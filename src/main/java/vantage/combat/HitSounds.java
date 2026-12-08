package vantage.combat;

import vantage.config.Prefs;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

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

    /**
     * The game's own combat sounds for one hit, played where the player who got hit stands: the swing
     * (crit, knockback for sprint hits, weak for uncharged ones, strong otherwise) and the hurt sound.
     * Used by the 3D replay.
     */
    public static void playGame(double x, double y, double z, boolean crit, boolean sprint, boolean weak) {
        playGame(x, y, z, crit, sprint, weak, false);
    }

    /** As above; a ghost hit (the server never took it) plays the game's "no damage" swing and no hurt sound. */
    public static void playGame(double x, double y, double z, boolean crit, boolean sprint, boolean weak, boolean ghost) {
        Minecraft mc = Minecraft.getInstance();
        try {
            RandomSource rnd = RandomSource.create();
            if (ghost) {
                mc.getSoundManager().play(new SimpleSoundInstance(SoundEvents.PLAYER_ATTACK_NODAMAGE, SoundSource.PLAYERS, 1.0f, 1.0f, rnd, x, y, z));
                return;
            }
            SoundEvent swing = crit ? SoundEvents.PLAYER_ATTACK_CRIT
                    : sprint ? SoundEvents.PLAYER_ATTACK_KNOCKBACK
                    : weak ? SoundEvents.PLAYER_ATTACK_WEAK
                    : SoundEvents.PLAYER_ATTACK_STRONG;
            mc.getSoundManager().play(new SimpleSoundInstance(swing, SoundSource.PLAYERS, 1.0f, 1.0f, rnd, x, y, z));
            mc.getSoundManager().play(new SimpleSoundInstance(SoundEvents.PLAYER_HURT, SoundSource.PLAYERS, 1.0f,
                    0.9f + rnd.nextFloat() * 0.2f, rnd, x, y, z));
        } catch (Throwable t) {
            vantage.Vantage.LOG.debug("replay hit sound failed", t);
        }
    }
}
