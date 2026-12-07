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
    public static double missReachSum, missReachMax;
    public static int missReachN;
    public static long intervalSum;
    public static int intervalN;
    private static long prevHitForInterval;
    public static int combo, bestCombo, streak, bestStreak;
    public static double reachSum, reachMax, damageTaken;
    public static Direction direction = Direction.IDLE;

    private static float lastHealth = -1;
    private static volatile boolean disconnectPending;
    private static FightRecord lastFiled;
    private static long lastFiledAt;

    // jump resets (tick based)
    private static long tickNo;
    private static boolean prevGround = true;
    private static double prevY;
    private static long lastJumpTick = -100;
    private static long resetHitTick = -100;   // tick of a grounded hit waiting for its jump
    private static boolean resetOpen;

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
        HitReg.onHit(target);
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
        if (track != null) track.event((int) (now - start), 0, q.ordinal(), reach);
        Store.touch();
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

    /** DISCONNECT fires on a network thread: only set a flag there; the next tick closes the fight. */
    public static void markDisconnect() { disconnectPending = true; }

    /** Called every client tick. */
    public static void tick(Minecraft mc) {
        HitReg.tick(mc);
        if (disconnectPending) { disconnectPending = false; end(FightRecord.ENDED); }
        if (mc.player == null) { lastHealth = -1; return; }
        long now = System.currentTimeMillis();
        float health = mc.player.getHealth();
        tickNo++;

        // A jump: on the ground last tick, in the air now, and moving up
        boolean ground = mc.player.onGround();
        double y = mc.player.getY();
        boolean jumped = prevGround && !ground && y > prevY + 0.01;
        prevGround = ground;
        prevY = y;

        if (opponent != null && lastHealth >= 0 && health < lastHealth) {
            lastHurtAt = now;
            damageTaken += lastHealth - health;
            taken++;
            combo = 0;
            lastActivity = now;
            if (track != null) track.event((int) (now - start), 1, 0, 0);
            // Grounded hit: a jump in the next two ticks is a reset; a jump 1-3 ticks early is a failed try
            boolean groundedHit = ground || jumped;
            if (groundedHit) {
                if (tickNo - lastJumpTick >= 1 && tickNo - lastJumpTick <= 3 && !jumped) {
                    resetsTried++;
                    if (track != null) track.event((int) (now - start), 4, 0, 0);
                } else {
                    resetHitTick = tickNo;
                    resetOpen = true;
                }
            }
        }
        lastHealth = health;

        if (jumped) {
            lastJumpTick = tickNo;
            if (opponent != null && resetOpen) {
                long d = tickNo - resetHitTick;
                if (d <= Prefs.Combat.RESET_WINDOW.i()) {
                    resetsOk++;
                    resetsTried++;
                    resetOpen = false;
                    if (track != null) track.event((int) (now - start), 3, 0, 0);
                } else if (d <= 6) {
                    resetsTried++;
                    resetOpen = false;
                    if (track != null) track.event((int) (now - start), 4, 0, 0);
                }
            }
        }
        if (resetOpen && tickNo - resetHitTick > 6) resetOpen = false;

        if (opponent == null) return;

        updateDirection(mc);
        sample(mc, now);

        int verdict = verdict(mc, now);
        if (verdict != FightRecord.ENDED) { end(verdict); return; }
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
    private static int verdict(Minecraft mc, long now) {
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
        boolean youJumped = !Double.isNaN(prevYouX) && Math.hypot(me.getX() - prevYouX, me.getZ() - prevYouZ) > 16;
        prevYouX = me.getX();
        prevYouZ = me.getZ();

        // them
        boolean oppJumped = false, oppGone = opp != null && opp.isRemoved();
        if (opp != null && !oppGone) {
            if (opp.getHealth() <= 0 || opp.isDeadOrDying()) return FightRecord.WIN;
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
        if (youJumped && youRecentlyHurt) return FightRecord.LOSS;
        if (oppGone && now - lastHitAt < 2000) return FightRecord.WIN;
        if (oppJumped && themRecentlyHit) return FightRecord.WIN;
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
        if (lastFiled != null && System.currentTimeMillis() - lastFiledAt < 6000 && lastFiled.result == FightRecord.ENDED) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null) return;
            int r = readChat(text, mc.player.getName().getString(), lastFiled.opponent);
            if (r != FightRecord.ENDED) {
                lastFiled.result = r;
                Store.save();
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
        HitReg.resetFight();
        prevYouX = Double.NaN;
        prevOppX = Double.NaN;
        pendingChat = null;
        lastHurtAt = 0;
        java.util.Arrays.fill(aim, 0);
        missReachSum = missReachMax = 0;
        missReachN = 0;
        intervalSum = 0;
        intervalN = 0;
        prevHitForInterval = 0;
        resetOpen = false;

        combo = bestCombo = streak = bestStreak = 0;
        reachSum = reachMax = damageTaken = 0;
        lastHitAt = 0;
        histN = 0;
        direction = Direction.IDLE;
        targetEntity = target;
        beginTrack(target);
        remind(o);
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
            dimension = mc.level.dimension().identifier().toString();
        } catch (Throwable t) {
            dimension = "unknown";
        }
        lastOpp = snap(target);
        prevOppSwinging = target.swinging;
        prevOppSwingTime = target.swingTime;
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
            boolean sw = opp.swinging;
            int st = opp.swingTime;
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
                st = new int[]{slot, p.swinging ? 1 : 0, p.swingTime, p.hurtTime};
                extraSlots.put(p.getUUID(), st);
                ReplayActor.rememberSkin(p.getUUID().toString());
            }
            int flags = 0;
            boolean sw = p.swinging;
            if (sw && (st[1] == 0 || p.swingTime < st[2])) flags |= FightRecord.Extra.X_SWING;
            st[1] = sw ? 1 : 0;
            st[2] = p.swingTime;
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
        r.resetsOk = resetsOk;
        r.regOk = HitReg.ok;
        r.regFail = HitReg.fail;
        r.regCooldown = HitReg.cooldown;
        r.regDelay = HitReg.delayAvg();
        r.resetsTried = resetsTried;
        r.intervalAvg = intervalAvg();
        r.aim = aim.clone();
        r.missReachAvg = Math.round(missReachAvg() * 100.0) / 100.0;
        r.missReachMax = Math.round(missReachMax * 100.0) / 100.0;
        r.overReach = overReach;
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
        Store.addFight(r);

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

    /** Saves the blocks recorded during the fight, so the 3D replay can rebuild them anywhere. */
    private static void saveArena(FightRecord r) {
        WorldTape tp = tape;
        tape = null;
        if (tp == null || !r.has3d()) return;
        try {
            Arena a = tp.finish();
            if (a == null) return;
            String name = r.start + ".arena";
            r.arena = name;
            r.arenaLive = a;
            Thread t = new Thread(() -> {
                try {
                    a.save(name);
                } catch (Exception e) {
                    vantage.Vantage.LOG.warn("Could not save the arena", e);
                }
            }, "Vantage arena save");
            t.setDaemon(true);
            t.start();
        } catch (Throwable t) {
            vantage.Vantage.LOG.warn("Arena save failed", t);
        }
    }

    private static void chatSummary(FightRecord r) {
        if (!Prefs.Combat.CHAT_SUMMARY.on() || !Prefs.Combat.chat()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        String color = r.result == FightRecord.WIN ? "\u00a7a" : r.result == FightRecord.LOSS ? "\u00a7c" : "\u00a77";
        int acc = r.accuracy();
        String line = color + "\u00a7l" + r.resultText() + " \u00a77vs \u00a7f" + r.opponent
                + " \u00a78\u00b7 \u00a7f" + (acc < 0 ? "-" : acc + "%") + " \u00a77acc"
                + " \u00a78\u00b7 \u00a7f" + String.format("%.2f", r.reachAvg) + " \u00a77reach"
                + " \u00a78\u00b7 \u00a77combo \u00a7f" + r.bestCombo
                + " \u00a78\u00b7 \u00a77resets \u00a7f" + r.resetsOk + "/" + r.resetsTried
                + " \u00a78\u00b7 \u00a77crits \u00a7f" + r.crits
                + " \u00a78\u00b7 \u00a77registered \u00a7f" + r.regOk + "/" + (r.regOk + r.regFail)
                + " \u00a78\u00b7 \u00a77" + Theme.clock(r.durationMs);
        mc.player.sendSystemMessage(Component.literal(line));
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
        mc.player.sendSystemMessage(Component.literal(sb.toString()));
    }
}
