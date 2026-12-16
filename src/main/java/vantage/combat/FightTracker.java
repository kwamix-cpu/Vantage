package vantage.combat;

import vantage.config.Prefs;
import vantage.data.FightRecord;
import vantage.data.Opponent;
import vantage.data.Store;
import vantage.hud.HudEvents;
import vantage.replay.Arena;
import vantage.replay.ReplayActor;
import vantage.replay.ReplayItems;
import vantage.replay.Track;
import vantage.replay.WorldTape;
import vantage.ui.Theme;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import vantage.compat.Mc;

/**
 * Live fight state: opens a fight on your first hit on a player, keeps KWAMSTER-style stats
 * (accuracy, reach, combo, streak, tiers, taken, advantage), reads the opponent's movement for the
 * stoplight, records the replay, and decides WIN / LOSS / ENDED.
 */
public final class FightTracker {
    private static long idleEndMs() { return Prefs.Combat.FIGHT_END.i() * 1000L; }
    private static long comboTimeoutMs() { return Prefs.Combat.COMBO_TIMEOUT.i(); }

    public enum Direction { FORWARD, IDLE, BACKWARD }

    public static Opponent opponent;
    public static long start;
    public static long lastActivity;
    public static long lastHitAt;

    public static int hits, swings, misses, crits, sprints, threeBlock, taken;
    public static int resetsOk, resetsTried, overReach;
    public static final int[] aim = new int[4];
    public static final int[] heat = new int[40], reachHist = new int[5];
    public static final int[] angleHits = new int[3], angleSwings = new int[3];
    private static final short[] DOTS = new short[600];
    private static int dotN;
    public static double missReachSum, missReachMax;
    public static int missReachN;
    public static long intervalSum;
    public static int intervalN;
    private static long prevHitForInterval;
    public static int combo, bestCombo, streak, bestStreak;
    public static double reachSum, reachMax, damageTaken;
    /** Estimated damage you dealt (DamageEstimate), the hits it was worked out for, and their attack charge (% summed). */
    public static double damageDealt;
    public static int dmgHits, chargeSum;
    /** Sweep hits: charged sword hits from the ground without sprinting or a crit (1.3.3-beta.18). */
    public static int sweeps;
    /** Crosshair tracking (1.3.4-beta.4): ticks you were squared up to them in range, and how many of those your crosshair was on their hitbox. */
    public static int trackTicks, trackOn;
    // the opponent's reach on hits they landed on you (OppReach)
    public static int oppReachN, oppLongHits, oppReachSkipped;
    public static double oppReachSum, oppReachMax;
    private static double prevOppY = Double.NaN;
    public static Direction direction = Direction.IDLE;

    private static float lastHealth = -1;
    private static volatile boolean disconnectPending;
    private static FightRecord lastFiled;
    private static long lastFiledAt;

    // jump resets: timings of this fight's attempts (see JumpResets)
    private static int[] resetMs = new int[16];
    private static int resetN;
    public static JumpResets.Attempt lastReset;

    // stoplight: opponent position history (one entry per tick)
    private static final double[] histX = new double[6], histZ = new double[6];
    private static int histN;

    // replay recording
    private static Player targetEntity;
    private static Track track;
    private static double originX, originY, originZ;
    private static String dimension;
    private static Track.Snap lastOpp;
    private static boolean youSwungThisTick;
    private static boolean prevOppSwinging;
    private static int prevOppSwingTime, prevOppHurt, prevYouHurt;
    private static String[] gearYou, gearOpp;
    private static Object[] liveYou, liveOpp;
    private static WorldTape tape;

    // other players near the fight: slot in the track, and their swing / hurt state last tick
    private static final java.util.Map<java.util.UUID, int[]> extraSlots = new java.util.HashMap<>(); // {slot, swinging, swingTime, hurt}

    private FightTracker() {}

    // who hurt you last, from the server's damage packet (see LivingEntityMixin)
    private static volatile long hurtSignalAt;
    private static volatile Object hurtBy;           // the entity, or null for fall, fire, poison...
    private static volatile boolean hurtHookWorks;

    /** The server says you were hurt, by this entity (a projectile's shooter counts as them), or null. */
    public static void onHurtBy(net.minecraft.world.entity.Entity by) {
        hurtBy = by;
        hurtSignalAt = System.currentTimeMillis();
        hurtHookWorks = true;
    }

    /**
     * A real player you can fight: not you, not a mob, not a replay actor, not a spectator, and not a server
     * NPC (NPC plugins use version 2 UUIDs, or leave them off the player list).
     */
    public static boolean isRealPlayer(net.minecraft.world.entity.Entity e) {
        if (!(e instanceof Player p)) return false;
        Minecraft mc = Minecraft.getInstance();
        if (p == mc.player || p instanceof ReplayActor || p.isSpectator()) return false;
        java.util.UUID id = p.getUUID();
        if (id == null || id.version() == 2) return false;
        var conn = mc.getConnection();
        return conn == null || conn.getPlayerInfo(id) != null;
    }

    /**
     * Whether the health you just lost came from the player you're fighting. With the damage packet's source:
     * only them. Without it (older hook missing): only when they're within 6 blocks.
     */
    private static boolean hurtByOpponent(Player opp, Minecraft mc, long now) {
        if (hurtHookWorks && now - hurtSignalAt <= 1000) {
            Object by = hurtBy;
            return by != null && (by == opp || (opp != null && by instanceof Player p && p.getUUID().equals(opp.getUUID())));
        }
        return opp != null && opp.distanceTo(mc.player) <= 6.0F;
    }

    public static boolean active() { return opponent != null; }

    public static long elapsed() { return opponent == null ? 0 : System.currentTimeMillis() - start; }

    public static double reachAvg() { return hits == 0 ? 0 : reachSum / hits; }

    public static double missReachAvg() { return missReachN == 0 ? 0 : missReachSum / missReachN; }

    public static int intervalAvg() { return intervalN == 0 ? 0 : (int) (intervalSum / intervalN); }

    public static Player target() { return targetEntity; }

    /** -1 (them) .. +1 (you), from hits dealt vs hits taken. */
    public static double advantage() {
        int total = hits + taken;
        return total == 0 ? 0 : (hits - taken) / (double) total;
    }

    public static boolean comboLive() {
        return opponent != null && combo >= 2 && System.currentTimeMillis() - lastHitAt <= comboTimeoutMs();
    }

    // ------------------------------------------------------------------ events

    /** You hit another player. */
    public static void onHit(Player target, HitQuality q, double reach, int zone) {
        if (!isRealPlayer(target)) return;
        long now = System.currentTimeMillis();
        Opponent o = Store.opponentFor(target);

        if (opponent != null && (opponent != o || now - lastActivity > idleEndMs())) end(FightRecord.ENDED);
        if (opponent == null) begin(o, target, now);

        targetEntity = target;
        hits++;
        swings++;
        reachSum += reach;
        reachMax = Math.max(reachMax, reach);
        if (q.crit()) crits++;
        if (q.sprint()) sprints++;
        if (q.threeBlock()) threeBlock++;
        Taps.onHit();
        if (zone >= 0 && zone < 4) aim[zone]++;
        if (prevHitForInterval > 0) {
            long gap = now - prevHitForInterval;
            if (gap <= 1500) { intervalSum += gap; intervalN++; }
        }
        prevHitForInterval = now;
        if (now - lastHitAt > comboTimeoutMs()) combo = 0;
        combo++;
        bestCombo = Math.max(bestCombo, combo);
        streak++;
        bestStreak = Math.max(bestStreak, streak);
        lastHitAt = now;
        lastActivity = now;

        o.hitsDealt++;
        o.lastSeen = now;
        Track tr = track;
        int ev = tr != null ? tr.event((int) (now - start), 0, q.ordinal(), reach) : -1;
        // the server's answer comes up to 1.5 s later; it's written into the recording (and the saved
        // fight, if it has ended by then) so the replay can show ghost hits
        HitReg.onHit(target, tr == null ? null : result -> tr.setReg(ev, result));
        Store.touch();
    }

    /** The hit just counted by {@link #onHit} was a sweep hit. */
    public static void addSweep() { if (opponent != null) sweeps++; }

    /** The estimated damage of the hit just counted by {@link #onHit}, and how charged it was. */
    public static void addDamage(double dmg, float charge) {
        if (opponent == null || dmg < 0) return;
        damageDealt += dmg;
        dmgHits++;
        chargeSum += Math.round(Math.max(0, Math.min(1, charge)) * 100);
    }

    /**
     * A player you hurt without a melee hit (a crystal or anchor you set off, your arrow or rod, a spear jab): starts
     * a fight with them like a first hit does, or keeps the current one going. Returns whether you're now fighting them.
     */
    public static boolean engage(Player target) {
        if (!isRealPlayer(target)) return false;
        long now = System.currentTimeMillis();
        Opponent o = Store.opponentFor(target);
        if (opponent != null && opponent != o) {
            if (now - lastActivity <= idleEndMs()) return false;   // busy with someone else
            end(FightRecord.ENDED);
        }
        if (opponent != null && now - lastActivity > idleEndMs()) end(FightRecord.ENDED);
        if (opponent == null) begin(o, target, now);
        targetEntity = target;
        lastActivity = now;
        o.lastSeen = now;
        return true;
    }

    /** A swing at the player you're fighting: its spot on their silhouette, and the angle you saw their box at. */
    public static void noteDot(net.minecraft.world.entity.Entity target, float u, float v, boolean hit, float viewAngle) {
        if (opponent == null || target != targetEntity) return;
        int b = viewAngle < 12 ? 0 : viewAngle < 30 ? 1 : 2;
        angleSwings[b]++;
        if (hit) angleHits[b]++;
        if (dotN + 3 <= DOTS.length) {
            DOTS[dotN++] = (short) Math.max(-500, Math.min(500, Math.round(u * 100)));
            DOTS[dotN++] = (short) Math.max(-300, Math.min(400, Math.round(v * 100)));
            DOTS[dotN++] = (short) (hit ? 1 : 0);
        }
    }

    /** Where a hit landed on their hitbox (cell 0..39, or -1) and its distance, for the heatmap and spread. */
    public static void noteHit(int cell, double reach) {
        if (opponent == null) return;
        if (cell >= 0 && cell < heat.length) heat[cell]++;
        reachHist[reach < 2.0 ? 0 : reach < 2.5 ? 1 : reach < 2.8 ? 2 : reach < 3.0 ? 3 : 4]++;
    }

    /** An Attack click that hit nothing, during a fight. */
    public static void onMiss(double reach) {
        if (opponent == null) return;
        long now = System.currentTimeMillis();
        if (now - lastActivity > idleEndMs()) return;
        swings++;
        misses++;
        streak = 0;
        HitReg.onMiss();
        if (reach >= 0) {
            missReachSum += reach;
            missReachN++;
            missReachMax = Math.max(missReachMax, reach);
            if (reach > 3.0) overReach++;
        }
        if (track != null) track.event((int) (now - start), 2, 0, Math.max(0, reach));
    }

    /** Every attempt's timing in chat, in or out of a fight (counted in stats only during one). */
    private static void resetChat(Minecraft mc, JumpResets.Attempt a) {
        if (!Prefs.Combat.RESET_CHAT.on() || mc.player == null) return;
        String word = a.result() == JumpResets.Result.OK ? "\u00a7aJump reset"
                : a.result() == JumpResets.Result.EARLY ? "\u00a7cToo early" : "\u00a7cToo late";
        vantage.compat.Mc.chat(Component.literal("\u00a75[Vantage] " + word + " \u00a7f"
                + (a.deltaMs() > 0 ? "+" : "") + a.deltaMs() + " ms"));
    }

    /** A finished jump reset attempt during a fight. */
    private static void onReset(JumpResets.Attempt a, long now) {
        resetsTried++;
        boolean ok = a.result() == JumpResets.Result.OK;
        if (ok) resetsOk++;
        if (resetN == resetMs.length) resetMs = java.util.Arrays.copyOf(resetMs, resetN * 2);
        resetMs[resetN++] = a.deltaMs();
        lastReset = a;
        lastActivity = now;
        HudEvents.reset(a);
        // kind 3 = reset ok, 4 = missed; the "reach" slot carries the timing in ms for the viewers
        if (track != null) track.event((int) (now - start), ok ? 3 : 4, a.result().ordinal(), a.deltaMs());
    }

    /** The opponent's reach on one of their hits is known (or couldn't be judged). */
    private static void oppReachDone(int event, double reach, int why) {
        if (track == null) return;
        int how = track.tier(event) & (Track.T_CRIT | Track.T_SPRINT);
        if (reach < 0) {
            oppReachSkipped++;
            track.update(event, how | why, 0);
            return;
        }
        boolean isLong = reach > OppReach.LONG;
        oppReachN++;
        oppReachSum += reach;
        oppReachMax = Math.max(oppReachMax, reach);
        if (isLong) oppLongHits++;
        track.update(event, how | Track.T_MEASURED | (isLong ? Track.T_LONG : 0), reach);
    }

    public static double oppReachAvg() { return oppReachN == 0 ? 0 : oppReachSum / oppReachN; }

    /** DISCONNECT fires on a network thread: only set a flag there; the next tick closes the fight. */
    public static void markDisconnect() { disconnectPending = true; }

    /** Called every client tick. */
    public static void tick(Minecraft mc) {
        HitReg.tick(mc);
        try {
            KitStats.tick(mc);
        } catch (Throwable t) {
            vantage.Vantage.LOG.debug("kit stats failed", t);
        }
        if (disconnectPending) { disconnectPending = false; end(FightRecord.ENDED); }
        if (mc.player == null) { lastHealth = -1; JumpResets.tick(null); return; }
        long now = System.currentTimeMillis();
        // absorption hearts count too: a hit that only takes your gap hearts is still damage taken (1.3.3-beta.17)
        float health = mc.player.getHealth() + mc.player.getAbsorptionAmount();
        Player opp = targetEntity != null && !targetEntity.isRemoved() ? targetEntity : null;

        if (opponent != null) {
            try {
                OppReach.tick(mc.player, opp, FightTracker::oppReachDone);
            } catch (Throwable t) {
                vantage.Vantage.LOG.debug("opponent reach tracking failed", t);
            }
        }

        // only health the opponent took counts: mobs, fall, fire and poison during a fight are left out
        if (opponent != null && lastHealth >= 0 && health < lastHealth && hurtByOpponent(opp, mc, now)) {
            lastHurtAt = now;
            damageTaken += lastHealth - health;
            taken++;
            combo = 0;
            Taps.onTaken();
            lastActivity = now;
            if (track != null) {
                // was it them, in melee range? Then note how they hit, and measure their reach
                boolean byOpp = opp != null && opp.distanceTo(mc.player) <= 6.0F;
                int how = 0;
                if (byOpp) {
                    if (!opp.onGround() && !Double.isNaN(prevOppY) && opp.getY() - prevOppY < -0.01) how |= Track.T_CRIT;
                    if (opp.isSprinting()) how |= Track.T_SPRINT;
                }
                int ev = track.event((int) (now - start), 1, how, 0);
                if (byOpp) {
                    try {
                        OppReach.start(mc.player, opp, ev);
                    } catch (Throwable t) {
                        vantage.Vantage.LOG.debug("opponent reach start failed", t);
                    }
                }
            }
        }
        lastHealth = health;
        prevOppY = opp != null ? opp.getY() : Double.NaN;

        JumpResets.Attempt a = JumpResets.tick(mc.player);
        if (a != null) {
            resetChat(mc, a);
            if (opponent != null) onReset(a, now);
        }

        if (opponent == null) return;

        updateDirection(mc);
        Taps.tick(mc, opp);
        trackAim(mc, opp);
        sample(mc, now);

        int verdict = verdict(mc, now);
        if (verdict != FightRecord.ENDED && !weakVerdict) { end(verdict); return; }
        if (verdict != FightRecord.ENDED && pendingVerdict == FightRecord.ENDED) { pendingVerdict = verdict; pendingAt = now; }
        if (pendingVerdict != FightRecord.ENDED && now - pendingAt >= CONFIRM_MS) {
            // a teleport or vanish only ends the fight if they don't turn up again near you (1.3.6-beta.1)
            int v = pendingVerdict;
            pendingVerdict = FightRecord.ENDED;
            if (!stillFighting(mc)) { endingWeak = true; end(v); return; }
        }
        if (now - lastActivity > idleEndMs()) end(FightRecord.ENDED);
    }

    // ------------------------------------------------------------------ who won

    private static double prevYouX = Double.NaN, prevYouZ, prevOppX = Double.NaN, prevOppZ;
    private static long lastHurtAt;
    private static String pendingChat;

    /**
     * WIN, LOSS or ENDED (no decision yet). Servers hide deaths in different ways, so several signs are
     * read: health reaching zero, switching to spectator, a sudden teleport right after a hit (respawn),
     * the opponent vanishing right after your hit, and kill or winner messages in chat.
     */
    /**
     * A weak sign (1.3.6-beta.1): someone teleported or vanished, with no death, kill message or spectator mode to back it
     * up. A pearl, a wind charge or running out of sight looks the same, so a weak verdict waits {@link #CONFIRM_MS}
     * and is dropped if the opponent is still alive and near you. Before this, one long fight with pearls could be
     * filed as many wins and losses, and use up every rank placement while it was still going.
     */
    private static boolean weakVerdict, endingWeak;
    private static int pendingVerdict = FightRecord.ENDED;
    private static long pendingAt;
    static final long CONFIRM_MS = 2500;

    /** Is the opponent still alive, in the world and within 32 blocks of you? */
    private static boolean stillFighting(Minecraft mc) {
        if (mc.player == null || mc.level == null || opponent == null) return false;
        if (mc.player.isDeadOrDying() || mc.player.isSpectator()) return false;
        for (Player p : mc.level.players()) {
            if (p == mc.player || p.isRemoved() || p.isSpectator() || p.isDeadOrDying()) continue;
            if (!p.getName().getString().equals(opponent.name)) continue;
            return p.distanceTo(mc.player) < 32;
        }
        return false;
    }

    /** The player you see as yourself last tick, to spot a respawn (a new player object). */
    private static Player lastMe;

    /** Is the opponent back in the world as a new entity (a respawn), alive? */
    private static boolean respawned(Minecraft mc, Player old) {
        if (mc.level == null || opponent == null) return false;
        for (Player p : mc.level.players()) {
            if (p == old || p == mc.player || p.isRemoved() || p.isSpectator() || p.isDeadOrDying()) continue;
            if (p.getName().getString().equals(opponent.name)) return true;
        }
        return false;
    }

    private static int verdict(Minecraft mc, long now) {
        weakVerdict = false;
        int v = verdictSigns(mc, now);
        return v;
    }

    private static int verdictSigns(Minecraft mc, long now) {
        Player me = mc.player;
        Player opp = targetEntity;

        // chat (kill feed, duel results)
        String chat = pendingChat;
        pendingChat = null;
        if (chat != null) {
            int r = readChat(chat, me.getName().getString(), opponent.name);
            if (r != FightRecord.ENDED) return r;
        }

        // you
        if (me.isDeadOrDying() || me.getHealth() <= 0) return FightRecord.LOSS;
        if (me.isSpectator()) return FightRecord.LOSS;
        // 1.3.6-beta.16: you respawned. The game makes a new player for you when you respawn, so with instant respawn
        // (or a death you never saw at 0 health) the only sign is that your player changed, right after you were hurt
        if (lastMe != null && me != lastMe && now - lastHurtAt < 5000) { lastMe = me; return FightRecord.LOSS; }
        lastMe = me;
        boolean youJumped = !Double.isNaN(prevYouX) && Math.hypot(me.getX() - prevYouX, me.getZ() - prevYouZ) > 16;
        prevYouX = me.getX();
        prevYouZ = me.getZ();

        // them
        boolean oppJumped = false, oppGone = opp != null && opp.isRemoved();
        // 1.3.6-beta.16: their health at 0 is a death even once they're gone. With instant respawn the dead body is
        // removed the same tick it dies, and this check used to be skipped for a removed player, so those wins ended
        // with no result
        if (opp != null && (opp.getHealth() <= 0 || opp.isDeadOrDying())) return FightRecord.WIN;
        // they respawned: the game removes a player and adds them again (as a new entity) when they respawn, so a
        // player who's gone right after your hit and is back in the world under the same name died
        if (oppGone && now - lastHitAt < 5000 && respawned(mc, opp)) return FightRecord.WIN;
        if (opp != null && !oppGone) {
            if (opp.isSpectator()) return FightRecord.WIN;
            oppJumped = !Double.isNaN(prevOppX) && Math.hypot(opp.getX() - prevOppX, opp.getZ() - prevOppZ) > 16;
            prevOppX = opp.getX();
            prevOppZ = opp.getZ();
        }

        // Respawn teleports and vanishing, right after the last exchange
        boolean youRecentlyHurt = now - lastHurtAt < 3000;
        boolean themRecentlyHit = now - lastHitAt < 3000;
        if (youJumped && (oppGone || oppJumped) && (youRecentlyHurt || themRecentlyHit)) {
            // both moved at once (round over): whoever took the last hit lost
            return lastHurtAt > lastHitAt ? FightRecord.LOSS : FightRecord.WIN;
        }
        // one side teleporting or vanishing alone: a pearl or running off looks the same, so these wait to be confirmed
        weakVerdict = true;
        if (youJumped && youRecentlyHurt) return FightRecord.LOSS;
        if (oppGone && now - lastHitAt < 2000) return FightRecord.WIN;
        if (oppJumped && themRecentlyHit) return FightRecord.WIN;
        weakVerdict = false;
        return FightRecord.ENDED;
    }

    private static final String[] DEATH_WORDS = {
            " was ", " died", " slain", " killed", " eliminated", " fell", " drowned", " burned", " blew up",
            " shot", " finished", " defeated", " knocked", " perished", " withered", " froze", " void"};

    /** A system message during or right after a fight. Fights already filed get corrected too. */
    public static void onChat(String text) {
        if (text == null || text.isBlank()) return;
        if (opponent != null) {
            pendingChat = text;
            return;
        }
        // The kill message often arrives just after the fight was filed as ENDED
        if (lastFiled != null && System.currentTimeMillis() - lastFiledAt < 10000 && (lastFiled.result == FightRecord.ENDED || lastFiled.weakEnd)) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null) return;
            int r = readChat(text, mc.player.getName().getString(), lastFiled.opponent);
            if (r != FightRecord.ENDED) {
                lastFiled.result = r;
                // 1.3.6-beta.12: a kill message backs up a teleport or vanish ending, so it's a real result now
                lastFiled.weakEnd = false;
                // bump the fights revision too, so the rank counts this result now and not on your next fight
                Store.fightChanged();
            }
        }
    }

    /** Reads a kill or result message: WIN, LOSS, or ENDED if it is not about this fight. */
    public static int readChat(String raw, String you, String opp) {
        String t = " " + raw.toLowerCase().replaceAll("\u00a7.", "") + " ";
        String y = you.toLowerCase(), o = opp.toLowerCase();
        int yi = t.indexOf(y), oi = t.indexOf(o);
        boolean hasY = yi >= 0 || t.contains(" you "), hasO = oi >= 0;

        // duel / minigame results
        if (t.contains("winner") || t.contains(" won") || t.contains("victory")) {
            if (yi >= 0 && (oi < 0 || yi < oi)) return FightRecord.WIN;
            if (oi >= 0 && (yi < 0 || oi < yi)) return FightRecord.LOSS;
            if (t.contains("you won") || t.contains("victory!")) return FightRecord.WIN;
        }
        if (t.contains("you died") || t.contains("you were killed") || t.contains("you lost") || t.contains("defeat!")) {
            return FightRecord.LOSS;
        }
        if (t.contains("you killed " + o) || t.contains("you eliminated " + o)) return FightRecord.WIN;

        // a player's chat line ("<Name> ...", "Name: ...", "Name » ...") or a combat-tag notice isn't a death
        // message, even when it says "killed" or "was" (1.3.6-beta.1)
        String plain = t.trim();
        if (plain.startsWith("<") || plain.contains(": ") || plain.contains(" \u00bb ") || plain.contains(" > ")
                || plain.contains("combat") || plain.contains("totem")) return FightRecord.ENDED;
        boolean death = false;
        for (String w : DEATH_WORDS) if (t.contains(w)) { death = true; break; }
        if (!death || !hasO && yi < 0) return FightRecord.ENDED;

        // "A killed B" (active): B is the one who died
        int k = t.indexOf(" killed ");
        if (k >= 0 && !t.startsWith("by ", k + 8)) {
            int after = k + 8;
            if (oi >= after && (yi < 0 || yi < k)) return FightRecord.WIN;
            if (yi >= after && (oi < 0 || oi < k)) return FightRecord.LOSS;
        }
        // "B was slain by A", "B died" (passive): the first name is the one who died
        if (hasO && yi >= 0) return oi < yi ? FightRecord.WIN : FightRecord.LOSS;
        if (hasO && oi <= 40) return FightRecord.WIN;   // only the opponent named, near the start
        if (yi >= 0 && yi <= 40) return FightRecord.LOSS;
        return FightRecord.ENDED;
    }

    // ------------------------------------------------------------------ internals

    private static void begin(Opponent o, Player target, long now) {
        opponent = o;
        start = now;
        hits = swings = misses = crits = sprints = threeBlock = taken = 0;
        resetsOk = resetsTried = overReach = 0;
        trackTicks = trackOn = 0;
        HitReg.resetFight();
        prevYouX = Double.NaN;
        prevOppX = Double.NaN;
        lastMe = Minecraft.getInstance().player;
        pendingChat = null;
        pendingVerdict = FightRecord.ENDED;
        lastHurtAt = 0;
        java.util.Arrays.fill(aim, 0);
        java.util.Arrays.fill(heat, 0);
        java.util.Arrays.fill(angleHits, 0);
        java.util.Arrays.fill(angleSwings, 0);
        dotN = 0;
        java.util.Arrays.fill(reachHist, 0);
        missReachSum = missReachMax = 0;
        missReachN = 0;
        intervalSum = 0;
        intervalN = 0;
        prevHitForInterval = 0;
        resetN = 0;
        lastReset = null;
        KitStats.reset();
        Taps.reset();

        combo = bestCombo = streak = bestStreak = 0;
        reachSum = reachMax = damageTaken = damageDealt = 0;
        dmgHits = chargeSum = sweeps = 0;
        oppReachN = oppLongHits = oppReachSkipped = 0;
        oppReachSum = oppReachMax = 0;
        prevOppY = Double.NaN;
        OppReach.reset();
        lastHitAt = 0;
        histN = 0;
        direction = Direction.IDLE;
        targetEntity = target;
        beginTrack(target);
        try {
            vantage.coach.Coach.onFightStart(target);
        } catch (Throwable t) {
            vantage.Vantage.LOG.debug("coach fight start failed", t);
        }
        remind(o);
        vantage.session.SessionRecorder.marker(vantage.session.SessionInfo.M_FIGHT, "Fight vs " + o.name);
    }

    /** Opponent's own speed toward (+) or away from (-) you over the last 5 ticks. */
    private static void updateDirection(Minecraft mc) {
        if (targetEntity == null || targetEntity.isRemoved() || mc.player == null) return;
        System.arraycopy(histX, 0, histX, 1, histX.length - 1);
        System.arraycopy(histZ, 0, histZ, 1, histZ.length - 1);
        histX[0] = targetEntity.getX();
        histZ[0] = targetEntity.getZ();
        histN = Math.min(histN + 1, histX.length);
        if (histN < histX.length) return;

        double mx = histX[0] - histX[5], mz = histZ[0] - histZ[5];          // their movement over 0.25 s
        double tx = mc.player.getX() - histX[0], tz = mc.player.getZ() - histZ[0]; // them -> you
        double len = Math.sqrt(tx * tx + tz * tz);
        if (len < 1e-3) return;
        double speed = (mx * tx + mz * tz) / len / 0.25;                     // blocks per second toward you
        double th = Prefs.Combat.STOPLIGHT.i() / 10.0;
        direction = speed > th ? Direction.FORWARD : speed < -th ? Direction.BACKWARD : Direction.IDLE;
    }

    /** Any Attack click by you (hit or miss), for the swing animation in the 3D replay. */
    public static void noteSwing() { youSwungThisTick = true; }

    private static void beginTrack(Player target) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        originX = mc.player.getX();
        originY = mc.player.getY();
        originZ = mc.player.getZ();
        try {
            dimension = Mc.dimension(mc.level);
        } catch (Throwable t) {
            dimension = "unknown";
        }
        lastOpp = snap(target);
        prevOppSwinging = vantage.compat.Mc.swinging(target);
        prevOppSwingTime = vantage.compat.Mc.swingTime(target);
        prevOppHurt = target.hurtTime;
        prevYouHurt = mc.player.hurtTime;
        youSwungThisTick = false;
        gearYou = ReplayItems.gearIds(mc.player);
        gearOpp = ReplayItems.gearIds(target);
        liveYou = ReplayItems.gearStacks(mc.player);
        liveOpp = ReplayItems.gearStacks(target);
        track = new Track();
        extraSlots.clear();
        stopTape = false;
        lastTapeYouX = Double.NaN;
        tape = new WorldTape(mc.level, (int) Math.floor(originX), (int) Math.floor(originY), (int) Math.floor(originZ),
                Prefs.Replay.CAPTURE_CHUNKS.i(), Prefs.Replay.CAPTURE_BELOW.i(), Prefs.Replay.CAPTURE_ABOVE.i());
        tape.around(0, mc.player.getX(), mc.player.getY(), mc.player.getZ());
        tape.around(1, target.getX(), target.getY(), target.getZ());
        sample(mc, start);
    }

    /** Furthest they can be (eyes to their box) for a tick to count toward tracking: a step or two past reach. */
    private static final double TRACK_RANGE = 6.0;
    /** How far your crosshair can be from their centre before you're counted as doing something else (running, potting, placing). */
    private static final float TRACK_FACING = 60f;

    /**
     * Once a tick in a fight: is your crosshair on their hitbox? Only ticks where you're actually fighting them
     * count: they're within 6 blocks and visible, no menu is open, you aren't eating, drinking, blocking or
     * drawing a bow, and you're roughly facing them (not turned away to run, pot or place blocks).
     */
    private static void trackAim(Minecraft mc, Player opp) {
        if (opp == null || opp.isRemoved() || opp.isInvisible() || !opp.isAlive() || Mc.screen() != null) return;
        Player me = mc.player;
        if (me == null || !me.isAlive() || me.isSpectator() || me.isUsingItem()) return;
        try {
            if (Math.sqrt(opp.getBoundingBox().distanceToSqr(me.getEyePosition())) > TRACK_RANGE) return;
            boolean on = AimTrack.onBox(me, opp);
            if (!on) {
                AimTrack.Aim a = AimTrack.aim(me, opp);
                if (a == null || a.u() > 8 || Math.hypot(a.yawOff(), a.pitchOff()) > TRACK_FACING) return;
            }
            trackTicks++;
            if (on) trackOn++;
        } catch (Throwable t) {
            vantage.Vantage.LOG.debug("aim tracking failed", t);
        }
    }

    private static Track.Snap snap(Player p) {
        return new Track.Snap(p.getX() - originX, p.getY() - originY, p.getZ() - originZ,
                p.getYRot(), p.getXRot(), p.getYHeadRot(), ReplayItems.mainHandId(p));
    }

    private static void sample(Minecraft mc, long now) {
        if (track == null || mc.player == null) return;
        int flags = 0;
        if (youSwungThisTick) flags |= Track.F_YOU_SWING;
        youSwungThisTick = false;
        if (mc.player.getPose() == Pose.CROUCHING) flags |= Track.F_YOU_CROUCH;
        int youHurt = mc.player.hurtTime;
        if (youHurt > prevYouHurt) flags |= Track.F_YOU_HURT;
        prevYouHurt = youHurt;

        Player opp = targetEntity;
        if (opp != null && !opp.isRemoved()) {
            lastOpp = snap(opp);
            boolean sw = vantage.compat.Mc.swinging(opp);
            int st = vantage.compat.Mc.swingTime(opp);
            if (sw && (!prevOppSwinging || st < prevOppSwingTime)) flags |= Track.F_OPP_SWING;
            prevOppSwinging = sw;
            prevOppSwingTime = st;
            if (opp.getPose() == Pose.CROUCHING) flags |= Track.F_OPP_CROUCH;
            int oh = opp.hurtTime;
            if (oh > prevOppHurt) flags |= Track.F_OPP_HURT;
            prevOppHurt = oh;
        }
        int t = (int) (now - start);
        track.sample(t, snap(mc.player), lastOpp, flags);
        try {
            float oppHp = opp != null && !opp.isRemoved() ? opp.getHealth() : -1;
            track.health(mc.player.getHealth(), oppHp);
        } catch (Throwable ignored) {
        }
        try {
            track.hud(vantage.replay.ReplayHud.of(mc.player));
        } catch (Throwable ignored) {
        }
        sampleExtras(mc, opp);

        if (tape != null && mc.level != null) {
            try {
                if (!tape.sameLevel(mc.level)) {
                    stopTape = true;   // you changed world: keep what was recorded, stop recording
                } else if (!stopTape) {
                    follow(0, mc.player);
                    if (opp != null && !opp.isRemoved()) follow(1, opp);
                    tape.tick(t);
                }
            } catch (Throwable e) {
                vantage.Vantage.LOG.warn("Block recording stopped", e);
                stopTape = true;
            }
        }
        lastTapeYouX = mc.player.getX();
        lastTapeYouZ = mc.player.getZ();
    }

    private static boolean stopTape;
    private static double lastTapeYouX = Double.NaN, lastTapeYouZ;

    /** Records blocks around a fighter, unless they just teleported (a respawn or the end of a duel). */
    private static void follow(int slot, Player p) {
        if (!tape.near(p.getX(), p.getZ())) return;
        if (p == Minecraft.getInstance().player && !Double.isNaN(lastTapeYouX)
                && Math.hypot(p.getX() - lastTapeYouX, p.getZ() - lastTapeYouZ) > 8) {
            stopTape = true;   // you were teleported: the fight is over as far as blocks go
            return;
        }
        tape.around(slot, p.getX(), p.getY(), p.getZ());
    }

    /** Records other players within reach of the fight (teammates, third parties, spectators in survival). */
    private static void sampleExtras(Minecraft mc, Player opp) {
        if (mc.level == null) return;
        for (Player p : mc.level.players()) {
            if (p == mc.player || p == opp || p.isRemoved() || p instanceof ReplayActor || p.isSpectator()) continue;
            double d = Math.min(p.distanceTo(mc.player), opp != null ? p.distanceTo(opp) : Double.MAX_VALUE);
            int[] st = extraSlots.get(p.getUUID());
            if (Prefs.Replay.NEARBY.i() == 0 || d > Prefs.Replay.NEARBY.i()) continue;
            if (st == null) {
                int slot = track.addExtra(p.getName().getString(), p.getUUID().toString(), ReplayItems.gearIds(p));
                if (slot < 0) continue;
                st = new int[]{slot, vantage.compat.Mc.swinging(p) ? 1 : 0, vantage.compat.Mc.swingTime(p), p.hurtTime};
                extraSlots.put(p.getUUID(), st);
                ReplayActor.rememberSkin(p.getUUID().toString());
            }
            int flags = 0;
            boolean sw = vantage.compat.Mc.swinging(p);
            if (sw && (st[1] == 0 || vantage.compat.Mc.swingTime(p) < st[2])) flags |= FightRecord.Extra.X_SWING;
            st[1] = sw ? 1 : 0;
            st[2] = vantage.compat.Mc.swingTime(p);
            if (p.getPose() == Pose.CROUCHING) flags |= FightRecord.Extra.X_CROUCH;
            if (p.hurtTime > st[3]) flags |= FightRecord.Extra.X_HURT;
            st[3] = p.hurtTime;
            track.extra(st[0], snap(p), flags);
        }
    }

    public static void end() { end(FightRecord.ENDED); }

    public static void end(int result) {
        if (opponent == null) return;
        long endAt = result == FightRecord.ENDED ? lastActivity : System.currentTimeMillis();

        FightRecord r = new FightRecord();
        r.opponent = opponent.name;
        r.start = start;
        r.durationMs = Math.max(0, endAt - start);
        r.result = result;
        r.weakEnd = endingWeak;
        endingWeak = false;
        r.hitsDealt = hits;
        r.swings = swings;
        r.misses = misses;
        r.crits = crits;
        r.sprints = sprints;
        r.threeBlock = threeBlock;
        r.taken = taken;
        r.bestCombo = bestCombo;
        r.bestStreak = bestStreak;
        r.reachAvg = Math.round(reachAvg() * 100.0) / 100.0;
        r.reachMax = Math.round(reachMax * 100.0) / 100.0;
        r.damageTaken = damageTaken;
        r.damageDealt = Math.round(damageDealt * 10) / 10.0;
        r.dmgHits = dmgHits;
        r.chargeSum = chargeSum;
        r.sweeps = sweeps;
        r.trackTicks = trackTicks;
        r.trackOn = trackOn;
        Taps.flush();
        r.tapHits = Taps.windows;
        r.taps = Taps.taps;
        r.wTaps = Taps.wTaps;
        r.sTaps = Taps.sTaps;
        r.tapsOnTime = Taps.onTime;
        r.tapsKept = Taps.kept;
        r.crowded = Taps.crowded;
        r.resetsOk = resetsOk;
        r.regOk = HitReg.ok;
        r.regFail = HitReg.fail;
        r.regCooldown = HitReg.cooldown;
        r.regDelay = HitReg.delayAvg();
        r.resetsTried = resetsTried;
        r.resetMs = java.util.Arrays.copyOf(resetMs, resetN);
        r.intervalAvg = intervalAvg();
        r.heat = heat.clone();
        r.dots = java.util.Arrays.copyOf(DOTS, dotN);
        r.angleHits = angleHits.clone();
        r.angleSwings = angleSwings.clone();
        r.reachHist = reachHist.clone();
        r.mode = vantage.coach.ModeDetect.playing().name(); // the kit the HUD shows, even if the mode switch waits for the fight to end
        r.aim = aim.clone();
        r.missReachAvg = Math.round(missReachAvg() * 100.0) / 100.0;
        r.missReachMax = Math.round(missReachMax * 100.0) / 100.0;
        r.overReach = overReach;
        KitStats.writeTo(r);
        try {
            OppReach.flush(FightTracker::oppReachDone);
        } catch (Throwable t) {
            vantage.Vantage.LOG.debug("opponent reach flush failed", t);
        }
        r.oppReachN = oppReachN;
        r.oppReachAvg = Math.round(oppReachAvg() * 100.0) / 100.0;
        r.oppReachMax = Math.round(oppReachMax * 100.0) / 100.0;
        r.oppLongHits = oppLongHits;
        if (track != null) {
            track.exportTo(r, (int) r.durationMs + 1000);
            r.dimension = dimension;
            r.originX = originX;
            r.originY = originY;
            r.originZ = originZ;
            r.pGear = gearYou;
            r.oGear = gearOpp;
            r.liveGearYou = liveYou;
            r.liveGearOpp = liveOpp;
            saveArena(r);
        }
        r.opponentUuid = opponent.uuid != null && !opponent.uuid.startsWith("name:") ? opponent.uuid : null;
        ReplayActor.rememberSkin(r.opponentUuid);
        String why = null;
        try {
            why = vantage.coach.Coach.onFightEnd(r);
        } catch (Throwable t) {
            vantage.Vantage.LOG.debug("coach review failed", t);
        }
        Store.addFight(r);
        final String coachWhy = why;
        vantage.session.SessionRecorder.marker(result == FightRecord.WIN ? vantage.session.SessionInfo.M_WIN
                : result == FightRecord.LOSS ? vantage.session.SessionInfo.M_LOSS : vantage.session.SessionInfo.M_FIGHT_END,
                (result == FightRecord.WIN ? "Won vs " : result == FightRecord.LOSS ? "Lost vs " : "Fight ended vs ") + r.opponent
                + (coachWhy != null ? " \u00b7 " + coachWhy : ""));

        opponent.fights++;
        lastFiled = r;
        lastFiledAt = System.currentTimeMillis();
        opponent.damageTaken += damageTaken;

        opponent = null;
        track = null;
        targetEntity = null;
        Store.saveIfDirty();

        HudEvents.summary(r);
        chatSummary(r);
    }

    /**
     * Saves the blocks recorded during the fight, so the 3D replay can rebuild them anywhere.
     * Building the arena copies every captured section (up to ~25 MB), so it happens on the IO
     * thread together with the write. It used to run here, on the game thread, at the moment of the
     * kill. The tape only holds plain arrays by now and is no longer touched by this class.
     */
    private static void saveArena(FightRecord r) {
        WorldTape tp = tape;
        tape = null;
        if (tp == null || !r.has3d()) return;
        String name = r.start + ".arena";
        r.arena = name;
        r.arenaJob = vantage.data.Io.submit(() -> {
            try {
                Arena a = tp.finish();
                if (a != null) a.save(name);
                return a;
            } catch (Throwable t) {
                vantage.Vantage.LOG.warn("Could not save the arena", t);
                return null;
            }
        });
    }

    private static void chatSummary(FightRecord r) {
        if (!Prefs.Combat.CHAT_SUMMARY.on() || !Prefs.Combat.chat()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        String color = r.result == FightRecord.WIN ? "\u00a7a" : r.result == FightRecord.LOSS ? "\u00a7c" : "\u00a77";
        int acc = r.accuracy();
        // kits without sword fighting (Crystal) skip the sword numbers and show their own
        boolean sword = vantage.coach.Profile.swordNumbers(vantage.coach.Profile.kitOf(r));
        String line = color + "\u00a7l" + r.resultText() + " \u00a77vs \u00a7f" + r.opponent
                + (sword ? swordPart(r, acc) : "")
                + kitPart(r)
                + (r.dmgHits > 0 ? String.format(" \u00a78\u00b7 \u00a77dmg \u00a7f%.1f\u00a77/\u00a7c%.1f \u2764", r.damageDealt / 2.0, r.damageTaken / 2.0) : "")
                + " \u00a78\u00b7 \u00a77" + Theme.clock(r.durationMs);
        Mc.chat(Component.literal(line));
    }

    private static String swordPart(FightRecord r, int acc) {
        return " \u00a78\u00b7 \u00a7f" + (acc < 0 ? "-" : acc + "%") + " \u00a77acc"
                + " \u00a78\u00b7 \u00a7f" + String.format("%.2f", r.reachAvg) + " \u00a77reach"
                + " \u00a78\u00b7 \u00a77combo \u00a7f" + r.bestCombo
                + " \u00a78\u00b7 \u00a77resets \u00a7f" + r.resetsOk + "/" + r.resetsTried
                + " \u00a78\u00b7 \u00a77crits \u00a7f" + r.crits
                + " \u00a78\u00b7 \u00a77registered \u00a7f" + r.regOk + "/" + (r.regOk + r.regFail);
    }

    /** The kit's own numbers for this fight (pots, crystals, smashes...), or "" for sword fights. */
    private static String kitPart(FightRecord r) {
        String k = vantage.coach.Profile.kitChat(r);
        return k.isEmpty() ? "" : " \u00a78\u00b7 \u00a77" + k;
    }

    private static void remind(Opponent o) {
        if (!Prefs.Opponents.REMINDERS.on()) return;
        boolean known = o.tag != 0 || !o.note.isBlank() || o.fights > 0;
        if (!known) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        StringBuilder sb = new StringBuilder("\u00a75[Vantage] \u00a7f").append(o.name);
        if (o.tag != 0) sb.append(" \u00a78\u00b7 \u00a7f").append(o.tagName());
        int[] rec = Store.recordAgainst(o);
        if (rec[2] > 0) sb.append(" \u00a78\u00b7 \u00a7a").append(rec[0]).append("W \u00a7c").append(rec[1]).append("L");
        if (!o.note.isBlank()) sb.append(" \u00a78\u00b7 \u00a7f").append(o.note);
        Mc.chat(Component.literal(sb.toString()));
    }
}
