package vantage.tweaks;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.phys.BlockHitResult;
import vantage.config.Prefs;

import java.util.ArrayList;
import java.util.List;

/**
 * Instant sounds (1.3.6-beta.20), the sound-only parts of Mace Optimizer and Anchor Optimizer (ideas only; no
 * code from either). The mace smash and anchor charge sounds play on your side the moment you act, instead of
 * after a round trip to the server, and the server's copy a moment later is skipped so you don't hear it twice.
 *
 * Only sound changes: nothing is sent to the server, and no block, entity or item changes on your screen before
 * the server says so (the parts of those mods that do that are left out). If the server turns the action down,
 * you've still heard the sound once.
 */
public final class InstantSounds {
    private InstantSounds() {}

    /** A sound played early: the server's matching sound near here, until then, is skipped. */
    private record Early(SoundEvent sound, double x, double y, double z, long until) {}

    private static final List<Early> EARLY = new ArrayList<>();
    /** How long the server's copy can take to arrive, and how far from ours it can be. */
    private static final long WINDOW_MS = 1000;
    private static final double NEAR_SQ = 5 * 5;

    /** You attacked e: a mace smash plays its sound now, the one the server would pick. */
    public static void onAttack(Player you, Entity target) {
        if (!Prefs.Tweaks.INSTANT_MACE.on() || you == null || target == null || !target.isAlive()) return;
        if (!you.getMainHandItem().is(Items.MACE) || !MaceItem.canSmashAttack(you)) return;
        SoundEvent s = target.onGround()
                ? (you.fallDistance > 5 ? SoundEvents.MACE_SMASH_GROUND_HEAVY : SoundEvents.MACE_SMASH_GROUND)
                : SoundEvents.MACE_SMASH_AIR;
        play(s, SoundSource.PLAYERS, you.getX(), you.getY(), you.getZ());
    }

    /** You used a block: glowstone on a respawn anchor that isn't full plays the charge sound now. */
    public static void onUseBlock(Player you, InteractionHand hand, BlockHitResult hit) {
        if (!Prefs.Tweaks.INSTANT_ANCHOR.on() || you == null || hit == null) return;
        if (!you.getItemInHand(hand).is(Items.GLOWSTONE)) return;
        var level = you.level();
        BlockPos pos = hit.getBlockPos();
        var state = level.getBlockState(pos);
        if (!state.is(Blocks.RESPAWN_ANCHOR) || state.getValue(RespawnAnchorBlock.CHARGE) >= RespawnAnchorBlock.MAX_CHARGES) return;
        play(SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.BLOCKS, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
    }

    private static void play(SoundEvent s, SoundSource source, double x, double y, double z) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        mc.level.playLocalSound(x, y, z, s, source, 1f, 1f, false);
        synchronized (EARLY) {
            EARLY.add(new Early(s, x, y, z, System.currentTimeMillis() + WINDOW_MS));
        }
    }

    /** True to skip a sound from the server: we already played it (network or game thread). */
    public static boolean alreadyPlayed(SoundEvent s, double x, double y, double z) {
        if (s == null) return false;
        long now = System.currentTimeMillis();
        synchronized (EARLY) {
            if (EARLY.isEmpty()) return false;
            EARLY.removeIf(e -> e.until < now);
            for (Early e : EARLY) {
                if (e.sound != s) continue;
                double dx = e.x - x, dy = e.y - y, dz = e.z - z;
                if (dx * dx + dy * dy + dz * dz <= NEAR_SQ) return true;
            }
        }
        return false;
    }
}
