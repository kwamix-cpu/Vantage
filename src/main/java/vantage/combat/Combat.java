package vantage.combat;

import vantage.config.Prefs;
import vantage.hud.HudEvents;
import vantage.ui.Theme;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.HitResult;
import vantage.compat.Mc;

/** Classifies each of your swings: reach, charge, crit, sprint, tier, aim placement, and misses. */
public final class Combat {
    public static final String[] AIM_NAMES = {"CENTER", "EDGE", "HIGH", "LOW"};

    private Combat() {}

    /** Every left-click attack, called from the startAttack mixin, including ones that hit nothing. */
    public static void onStartAttack(Minecraft mc) {
        try {
            if (mc.player == null || Mc.screen() != null) return;
            FightTracker.noteSwing();
            KitStats.onSwing(mc.player);
            HudEvents.click();
            HitResult hr = mc.hitResult;
            if (hr != null && hr.getType() == HitResult.Type.ENTITY) return;
            Player aimAt = AimTrack.target(mc);
            if (aimAt != null && aimAt.distanceTo(mc.player) <= 6) AimTrack.swing(mc.player, aimAt, false);
            Entity target = FightTracker.target();
            double reach = target != null && !target.isRemoved()
                    ? Math.sqrt(target.getBoundingBox().distanceToSqr(mc.player.getEyePosition())) : -1;
            FightTracker.onMiss(reach);
        } catch (Throwable t) {
            vantage.Vantage.LOG.debug("swing capture failed", t);
        }
    }

    /**
     * You attacked an entity (Fabric AttackEntityCallback, before vanilla resets the attack charge and sends the
     * attack). Only what has to be read before the attack (charge, sprint, crit, reach, aim) is read here; the
     * recording runs after the attack has gone out (AttackQueue), so it never delays the packet.
     */
    public static void onAttack(Player self, Entity target) {
        if (!(target instanceof LivingEntity)) {
            AttackQueue.later(() -> KitStats.onAttack(self, target));   // end crystals
            return;
        }
        float charge = self.getAttackStrengthScale(0.5f);
        boolean charged = charge > 0.9f;
        boolean sprinting = self.isSprinting();
        // Vanilla's critical-hit conditions
        boolean crit = charged
                && self.fallDistance > 0
                && !self.onGround()
                && !self.onClimbable()
                && !self.isInWater()
                && !self.hasEffect(MobEffects.BLINDNESS)
                && !self.isPassenger()
                && !sprinting;
        double reach = Math.sqrt(target.getBoundingBox().distanceToSqr(self.getEyePosition()));
        HitQuality q = HitQuality.grade(charged, crit, charged && sprinting, reach, Prefs.Combat.THREE_BLOCK.i() / 100.0);
        int zone = aimZone(self, target);
        int cell = lastCell;
        boolean real = target instanceof Player p && p != self && FightTracker.isRealPlayer(p);
        double dmg = real ? DamageEstimate.hit(self, (Player) target, charge, crit) : -1;
        // a sweep: a charged sword hit from the ground, not sprinting and not a crit (the weakest knockback)
        boolean sweep = real && charged && !sprinting && !crit && self.onGround() && DamageEstimate.holdingSword(self);
        boolean sprintHit = charged && sprinting;

        AttackQueue.later(() -> {
            HudEvents.hit(q, reach);
            HitSounds.play(q);
            if (!real) return;
            Player p = (Player) target;
            FightTracker.onHit(p, q, reach, zone);
            FightTracker.addDamage(dmg, charge);
            if (sweep) FightTracker.addSweep();
            FightTracker.noteHit(cell, reach);
            try {
                KitStats.onAttack(self, p);
            } catch (Throwable t) {
                vantage.Vantage.LOG.debug("kit attack read failed", t);
            }
            AimTrack.swing(self, p, true);
            vantage.coach.Coach.onMyHit(p, q);
            vantage.coach.ShieldCoach.onAttack(self, p, crit, sprintHit);
            perHitChat(q, reach);
        });
    }

    /**
     * Where your crosshair ray meets the target's hitbox: 0 center, 1 edge, 2 high, 3 low.
     * Computed from positions and rotations only (slab test against the box built from the entity's size).
     */
    /** Heatmap cell of the last aimZone call. */
    static int lastCell = -1;

    public static int aimZone(Player self, Entity target) {
        lastCell = -1;
        double yaw = Math.toRadians(self.getYRot()), pitch = Math.toRadians(self.getXRot());
        double dx = -Math.sin(yaw) * Math.cos(pitch), dy = -Math.sin(pitch), dz = Math.cos(yaw) * Math.cos(pitch);
        double ox = self.getX(), oy = self.getEyeY(), oz = self.getZ();
        double hw = target.getBbWidth() / 2.0, h = target.getBbHeight();
        double minX = target.getX() - hw, maxX = target.getX() + hw;
        double minY = target.getY(), maxY = target.getY() + h;
        double minZ = target.getZ() - hw, maxZ = target.getZ() + hw;

        double tNear = -1e9, tFar = 1e9;
        double[][] slabs = {{ox, dx, minX, maxX}, {oy, dy, minY, maxY}, {oz, dz, minZ, maxZ}};
        boolean hit = true;
        for (double[] sl : slabs) {
            if (Math.abs(sl[1]) < 1e-9) {
                if (sl[0] < sl[2] || sl[0] > sl[3]) { hit = false; break; }
            } else {
                double t1 = (sl[2] - sl[0]) / sl[1], t2 = (sl[3] - sl[0]) / sl[1];
                tNear = Math.max(tNear, Math.min(t1, t2));
                tFar = Math.min(tFar, Math.max(t1, t2));
            }
        }
        double t;
        if (hit && tNear <= tFar && tFar >= 0) {
            t = Math.max(0, tNear);
        } else {
            // Ray misses the client box (lag); use the point on the ray closest to the box centre
            double cx = target.getX() - ox, cy = minY + h / 2 - oy, cz = target.getZ() - oz;
            t = Math.max(0, cx * dx + cy * dy + cz * dz);
        }
        double px = ox + dx * t, py = oy + dy * t, pz = oz + dz * t;
        double fy = (py - minY) / Math.max(1e-6, h);
        // heatmap cell: row 0 is the top of their head, column 0 is your left
        double rx = -Math.cos(yaw), rz = -Math.sin(yaw);
        double u = ((px - target.getX()) * rx + (pz - target.getZ()) * rz) / Math.max(1e-6, hw);
        int col = (int) Math.floor((Math.max(-1, Math.min(0.999, u)) + 1) / 2 * 5);
        int row = (int) Math.floor((1 - Math.max(0, Math.min(0.999, fy))) * 8);
        lastCell = Math.max(0, Math.min(7, row)) * 5 + Math.max(0, Math.min(4, col));
        double side = Math.hypot(px - target.getX(), pz - target.getZ()) / Math.max(1e-6, hw);
        if (fy > 0.8) return 2;
        if (fy < 0.35) return 3;
        return side > 0.6 ? 1 : 0;
    }

    private static void perHitChat(HitQuality q, double reach) {
        if (!Prefs.Combat.CHAT_PER_HIT.on() || !Prefs.Combat.chat()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        String line = q.chatColor + String.format("%.2f", reach) + " " + q.label
                + " \u00a78\u00b7 \u00a77combo \u00a7f" + FightTracker.combo
                + " \u00a78\u00b7 \u00a77" + Theme.pct(FightTracker.hits, FightTracker.swings);
        Mc.chat(Component.literal(line));
    }
}
