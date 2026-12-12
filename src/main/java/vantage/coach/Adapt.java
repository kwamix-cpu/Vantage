package vantage.coach;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import vantage.combat.FightTracker;
import vantage.config.Settings;
import vantage.data.FightRecord;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntSupplier;

/**
 * Makes the coach adapt to you. Every tip that can be checked is watched after it shows: did you do what it
 * said in the next few seconds, and did the fight go better? That's kept across sessions
 * (config/vantage/coach.json):
 * - tips you keep following are shown much less (you've got them);
 * - tips you keep ignoring come back sooner and land in your after-fight "work on";
 * - tips for your weakest skills in the profile come sooner, tips for your strong ones less often;
 * - tips that don't seem to help you are shown less than tips that do.
 */
public final class Adapt {
    private Adapt() {}

    /** One tip family's record. */
    static final class TipStat {
        int shown, followed, ignored, helped;
        /** The last 6 outcomes, newest last: 1 followed, 0 ignored. */
        String recent = "";

        void outcome(boolean f) {
            if (f) followed++; else ignored++;
            recent = (recent + (f ? "1" : "0"));
            if (recent.length() > 6) recent = recent.substring(recent.length() - 6);
        }

        int recentFollowed() { int n = 0; for (char c : recent.toCharArray()) if (c == '1') n++; return n; }
    }

    private static final class SaveFile { Map<String, TipStat> tips = new HashMap<>(); }

    private static final Gson GSON = new GsonBuilder().create();
    private static SaveFile data = new SaveFile();
    private static boolean loaded, dirty;

    /** A tip being watched: what to measure, its value when shown, and the momentum then. */
    private record Watch(String family, IntSupplier metric, int start, boolean wantUp, int need, long until, int mom, int ignoredBefore) {}

    private static final List<Watch> WATCHING = new java.util.ArrayList<>();
    /** Per fight: families shown, ignored this fight (for the work-on). */
    private static final Map<String, Integer> IGNORED_THIS_FIGHT = new HashMap<>();

    // ------------------------------------------------------------------ what each tip asks for

    /**
     * The measurement that shows a tip was followed: a counter that should go up (deflects, hits back) or
     * stay put (weak hits, autopilot swings). Null for tips there's no clean check for.
     */
    private static Watch watchFor(String family, long now, int mom) {
        int ign = 0;
        return switch (family) {
            case "plan:deflect" -> new Watch(family, () -> Coach.deflects(), Coach.deflects(), true, 1, now + 15000, mom, ign);
            case "plan:mo:behind" -> new Watch(family, () -> Coach.behindHitBack(), Coach.behindHitBack(), true, 1, now + 10000, mom, ign);
            case "delay:weak" -> new Watch(family, () -> Coach.weakHits(), Coach.weakHits(), false, 0, now + 10000, mom, ign);
            case "plan:autopilot" -> new Watch(family, () -> Coach.autopilotSwings(), Coach.autopilotSwings(), false, 0, now + 10000, mom, ign);
            case "plan:falling" -> new Watch(family, () -> Coach.fallingTotal(), Coach.fallingTotal(), false, 0, now + 12000, mom, ign);
            case "jr:spam" -> new Watch(family, () -> Coach.earlyResets(), Coach.earlyResets(), false, 0, now + 12000, mom, ign);
            case "plan:momentum", "plan:strafekb" -> new Watch(family, () -> Coach.slowOrStrafeHits(), Coach.slowOrStrafeHits(), false, 0, now + 12000, mom, ign);
            case "plan:rising" -> new Watch(family, () -> Coach.risingTotal(), Coach.risingTotal(), false, 0, now + 12000, mom, ign);
            case "reset:none" -> new Watch(family, () -> FightTracker.resetsTried, FightTracker.resetsTried, true, 1, now + 10000, mom, ign);
            case "plan:first" -> new Watch(family, () -> Coach.exchangesWon(), Coach.exchangesWon(), true, 1, now + 15000, mom, ign);
            case "wtap" -> new Watch(family, () -> FightTracker.sprints, FightTracker.sprints, true, 2, now + 10000, mom, ign);
            case "crit:none", "chase:crit" -> new Watch(family, () -> FightTracker.crits, FightTracker.crits, true, 1, now + 15000, mom, ign);
            case "urgent:comboed" -> new Watch(family, () -> FightTracker.hits, FightTracker.hits, true, 1, now + 4000, mom, ign);
            case "urgent:critout" -> new Watch(family, () -> Coach.deflects() + FightTracker.hits, Coach.deflects() + FightTracker.hits, true, 1, now + 6000, mom, ign);
            case "shield:sword" -> new Watch(family, ShieldCoach::swordIntoShield, ShieldCoach.swordIntoShield(), false, 0, now + 10000, mom, ign);
            case "shield:follow", "shield:disabled" -> new Watch(family, ShieldCoach::disableFollow, ShieldCoach.disableFollow(), true, 1, now + 12000, mom, ign);
            case "gap:face" -> new Watch(family, ShieldCoach::healsInFace, ShieldCoach.healsInFace(), false, 0, now + 20000, mom, ign);
            case "gap:hit" -> new Watch(family, ShieldCoach::healsHit, ShieldCoach.healsHit(), false, 0, now + 20000, mom, ign);
            case "util:range" -> new Watch(family, ShieldCoach::utilPunished, ShieldCoach.utilPunished(), false, 0, now + 15000, mom, ign);
            case "util:water" -> new Watch(family, ShieldCoach::badWater, ShieldCoach.badWater(), false, 0, now + 15000, mom, ign);
            case "pot:over" -> new Watch(family, GuideCoach::overPots, GuideCoach.overPots(), false, 0, now + 20000, mom, ign);
            case "pot:face" -> new Watch(family, GuideCoach::potsInFace, GuideCoach.potsInFace(), false, 0, now + 20000, mom, ign);
            case "mend:face" -> new Watch(family, GuideCoach::mendsInFace, GuideCoach.mendsInFace(), false, 0, now + 20000, mom, ign);
            case "gap:high" -> new Watch(family, GuideCoach::gapsHigh, GuideCoach.gapsHigh(), false, 0, now + 30000, mom, ign);
            default -> null;
        };
    }

    /** Which profile skill (Profile.SKILLS index) a tip is about, or -1. */
    static int skillOf(String f) {
        if (f.startsWith("aim:") || f.equals("hitselect") || f.equals("read:strafe")) return Profile.AIM;
        if (f.startsWith("reach:")) return Profile.SPACING;   // Reach isn't graded (1.3.3-beta.17)
        if (f.equals("zone") || f.startsWith("space:") || f.equals("3block") || f.equals("read:spacer") || f.equals("plan:recombo")) return Profile.SPACING;
        if (f.equals("wtap") || f.equals("sprintcut")) return Profile.SPRINT;
        if (f.startsWith("combo:") || f.equals("plan:flyout") || f.startsWith("delay:") || f.equals("doublehit") || f.equals("plan:broke")) return Profile.COMBOS;
        if (f.startsWith("crit:") || f.equals("chase:crit")) return Profile.CRITS;
        if (f.startsWith("reset:") || f.startsWith("jr:")) return Profile.RESETS;
        if (f.equals("urgent:comboed") || f.equals("plan:momentum") || f.equals("plan:rising") || f.equals("plan:strafekb")) return Profile.KNOCKBACK;
        if (f.equals("urgent:critout") || f.equals("plan:heal") || f.equals("backoff")) return Profile.DEFENCE;
        if (f.startsWith("mom:") || f.startsWith("plan:mo:") || f.equals("plan:autopilot") || f.equals("plan:deflect") || f.equals("plan:falling")
                || f.startsWith("read:") || f.equals("plan:tip")) return Profile.GAMESENSE;
        if (f.equals("plan:first") || f.equals("plan:firstwon") || f.equals("read:opener")) return Profile.FIRST;
        if (f.startsWith("shield:")) return Profile.DISABLES;
        if (f.startsWith("util:")) return Profile.UTILITY;
        if (f.startsWith("gap:")) return Profile.HEALS;
        if (f.startsWith("style:")) return Profile.GAMESENSE;
        if (f.startsWith("pot:")) return Profile.POTTING;
        if (f.startsWith("mend:")) return Profile.ARMOUR;
        if (f.startsWith("slam:")) return Profile.MACE;
        if (f.startsWith("range:")) return Profile.PROJECTILES;
        if (f.startsWith("totem:")) return Profile.TOTEMS;
        if (f.startsWith("axe:")) return Profile.DISABLES;
        if (f.startsWith("crystal:")) return Profile.GAMESENSE;
        return -1;
    }

    // ------------------------------------------------------------------ the coach asks

    /** The skill scores of your last 10 fights in this kit: the Profile's "last 10", redone whenever a fight is saved. */
    private static int[] skills() {
        Profile.Snapshot snap = Profile.snapshot(CoachMode.current());
        return snap.count() < 3 ? null : snap.recent;
    }

    /**
     * How much to stretch this tip's cooldown: under 1 shows it sooner, over 1 less often. Mastered tips
     * (followed in 5 of the last 6 times they showed) are shown far less; ignored ones sooner.
     */
    public static double cooldownScale(String family) {
        if (!Prefs.on()) return 1;
        load();
        double k = 1;
        TipStat t = data.tips.get(family);
        if (t != null && t.recent.length() >= 4) {
            int f = t.recentFollowed();
            if (t.recent.length() >= 5 && f >= t.recent.length() - 1) k *= 3.0;          // you've got it
            else if (f <= 1) k *= 0.7;                                                     // keeps being ignored: sooner
        }
        if (t != null && t.followed >= 5 && t.helped * 3 < t.followed) k *= 1.5;          // followed, but it doesn't seem to help you
        int skill = skillOf(family);
        int[] sc = skills();
        if (skill >= 0 && sc != null && sc[skill] >= 0) {
            if (sc[skill] < 50) k *= 0.6;          // a weak spot: tell you sooner
            else if (sc[skill] >= 80) k *= 1.8;    // a strength: less often
        }
        return k;
    }

    /** Whether a mastered tip should still show at all: one in three times, so it isn't gone for good. */
    public static boolean mastered(String family) {
        if (!Prefs.on()) return false;
        TipStat t = data.tips.get(family);
        return t != null && t.recent.length() >= 6 && t.recentFollowed() == 6;
    }

    /** A tip just showed: start watching what you do about it. */
    public static void shown(String family, int mom) {
        if (!Prefs.on()) return;
        load();
        TipStat t = data.tips.computeIfAbsent(family, k -> new TipStat());
        t.shown++;
        dirty = true;
        Watch w = watchFor(family, System.currentTimeMillis(), mom);
        if (w == null) return;
        WATCHING.removeIf(x -> x.family().equals(family));
        WATCHING.add(w);
    }

    /** Every tick of a fight: settle the tips whose window ran out (or that were clearly followed early). */
    public static void tick(long now, int mom) {
        if (WATCHING.isEmpty()) return;
        var it = WATCHING.iterator();
        while (it.hasNext()) {
            Watch w = it.next();
            int v = w.metric().getAsInt();
            boolean followed;
            if (w.wantUp()) {
                if (v - w.start() >= w.need()) followed = true;
                else if (now < w.until()) continue;
                else followed = false;
            } else {
                if (v > w.start()) followed = false;
                else if (now < w.until()) continue;
                else followed = true;
            }
            it.remove();
            TipStat t = data.tips.computeIfAbsent(w.family(), k -> new TipStat());
            t.outcome(followed);
            if (followed && mom > w.mom()) t.helped++;
            if (!followed) IGNORED_THIS_FIGHT.merge(w.family(), 1, Integer::sum);
            if (followed) followedThisFight++; else ignoredThisFight++;
            Coach.tipSettled(w.family(), followed);
            dirty = true;
        }
    }

    /** Coach tips settled this fight: followed, and not. Saved on the fight for the Gamesense skill. */
    static int followedThisFight, ignoredThisFight;

    /** A new fight: forget what was being watched. */
    public static void fightStart() {
        followedThisFight = ignoredThisFight = 0;
        WATCHING.clear();
        IGNORED_THIS_FIGHT.clear();
    }

    /** After a fight: the tip you were given most and didn't follow, for the work-on, or null. */
    public static String ignoredLine() {
        String best = null;
        int n = 0;
        for (var e : IGNORED_THIS_FIGHT.entrySet()) if (e.getValue() > n) { n = e.getValue(); best = e.getKey(); }
        if (best == null || n < 2) return null;
        return "the tip you skipped most: " + describe(best) + " (" + n + " times)";
    }

    /** Your weakest recent skill in this kit, as a short line for the start of a fight, or null. */
    public static String focusLine() {
        if (!Prefs.on()) return null;
        int[] sc = skills();
        if (sc == null) return null;
        int lo = -1;
        for (int i : Profile.visible(CoachMode.current())) {
            if (i != Profile.WINS && i < sc.length && sc[i] >= 0 && (lo < 0 || sc[i] < sc[lo])) lo = i;
        }
        if (lo < 0 || sc[lo] >= 50) return null;
        String tip = switch (lo) {
            case Profile.AIM -> "track their chest and swing less, but on time";
            case Profile.SPACING -> "w-tap or s-tap right after each hit so they can't hit back";
            case Profile.COMBOS -> "w-tap every hit to hold combos";
            case Profile.CRITS -> "jump for crits on free hits";
            case Profile.SPRINT -> "let go of W for a moment after each hit so the next is a sprint hit";
            case Profile.KNOCKBACK -> "when they combo you, jump reset, hold S and strafe out";
            case Profile.RESETS -> "jump reset on impact, not before";
            case Profile.TRADING -> "hit right after their hit, not into it";
            case Profile.DEFENCE -> "back out before trading low, and s-tap their crits";
            case Profile.GAMESENSE -> "read who has the momentum before every swing, and don't swing out of range";
            case Profile.DISABLES -> "axe their shield instead of swinging into it, then swap to sword and crit";
            case Profile.UTILITY -> "place webs and lava from 4 blocks, onto their feet or head";
            case Profile.HEALS -> "knock them back or make distance before you eat, never gap while being hit";
            case Profile.POTTING -> "look straight down and pot at about 5 hearts, not with only a heart or two missing";
            case Profile.POT_SPEED -> "keep pots next to your sword and throw the moment you swap";
            case Profile.SHIELD -> "raise your shield as they swing, before the hit, not after it";
            case Profile.ARMOUR -> "mend with XP bottles between fights, and back off before a piece breaks";
            case Profile.CRYSTALS -> "break each crystal the moment it appears";
            case Profile.DTAPS -> "after their pop, place and break a second crystal straight away";
            case Profile.ANCHORS -> "charge your anchor straight after placing it";
            case Profile.TOTEMS -> "re-totem straight after a pop, and push when they pop";
            case Profile.MACE -> "line up right above them before you drop, from 3+ blocks";
            case Profile.STUN -> "axe their shield and swap straight to the mace for the slam";
            case Profile.LUNGES -> "lunge only when they're in your spear's line";
            case Profile.PROJECTILES -> "rod or bow them only when they're coming straight at you";
            case Profile.DAMAGE -> "wait for a full charge before each hit, and back off instead of trading into their crits";
            default -> "wait at 3.2 and take the first hit";
        };
        return "Your weakest in your last " + Profile.WINDOW + " fights: " + Profile.SKILLS[lo] + " (" + Profile.tier(sc[lo]) + "). This fight: " + tip + ".";
    }

    /** What a tip family is about, in words, for summaries. */
    static String describe(String f) {
        return switch (f) {
            case "plan:deflect" -> "deflect their crits";
            case "plan:mo:behind" -> "hit right after their hit";
            case "delay:weak" -> "let the sword recharge";
            case "plan:autopilot" -> "stop swinging out of range";
            case "plan:falling" -> "don't sprint-hit falling players";
            case "jr:spam" -> "jump reset on impact";
            case "plan:momentum", "plan:strafekb" -> "keep moving in when hit";
            case "plan:rising" -> "be falling when they swing";
            case "reset:none" -> "jump reset";
            case "plan:first" -> "let them step into your first hit";
            case "wtap" -> "w-tap between hits";
            case "crit:none", "chase:crit" -> "land crits";
            case "urgent:comboed" -> "break their combo";
            case "urgent:critout" -> "answer their crits";
            default -> f;
        };
    }

    /** Tips you've mastered and tips you keep skipping, for the Coach page. */
    public static List<String> summary() {
        load();
        List<String> out = new java.util.ArrayList<>();
        for (var e : data.tips.entrySet()) {
            TipStat t = e.getValue();
            if (t.recent.length() < 4) continue;
            int f = t.recentFollowed();
            if (f >= t.recent.length() - 1) out.add("Got it: " + describe(e.getKey()) + " (followed " + f + " of the last " + t.recent.length() + ")");
            else if (f <= 1) out.add("Keeps coming up: " + describe(e.getKey()) + " (followed " + f + " of the last " + t.recent.length() + ")");
        }
        out.sort(String::compareTo);
        return out;
    }

    public static void reset() {
        data = new SaveFile();
        dirty = true;
        save();
    }

    // ------------------------------------------------------------------ file

    private static Path file() { return Settings.dir().resolve("coach.json"); }

    private static void load() {
        if (loaded) return;
        loaded = true;
        try {
            Path f = file();
            if (!Files.exists(f)) return;
            SaveFile s = GSON.fromJson(Files.readString(f), SaveFile.class);
            if (s != null && s.tips != null) data = s;
        } catch (Throwable t) {
            vantage.Vantage.LOG.debug("coach.json unreadable", t);
        }
    }

    /** Written after each fight, when something changed. */
    public static void save() {
        if (!dirty) return;
        dirty = false;
        try {
            Path f = file();
            Files.createDirectories(f.getParent());
            Path tmp = f.resolveSibling("coach.json.tmp");
            Files.writeString(tmp, GSON.toJson(data));
            Files.move(tmp, f, java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
        } catch (Throwable t) {
            vantage.Vantage.LOG.debug("coach.json not saved", t);
        }
    }

    /** The on/off switch lives with the other coach prefs. */
    static final class Prefs {
        static boolean on() { return vantage.config.Prefs.Coach.ADAPT.on(); }
    }
}
