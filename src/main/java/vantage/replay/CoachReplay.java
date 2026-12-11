package vantage.replay;

import vantage.combat.HitQuality;
import vantage.data.FightRecord;
import vantage.ui.Theme;

import java.util.ArrayList;
import java.util.List;

/**
 * The coaching layer of the 3D replay: the moments of a saved fight worth a word, found from its recorded
 * events (your hits, their hits, misses, jump resets) plus the tips the live coach gave during it, each with
 * what happened and what to do. Key mistakes can pause the replay so you can look at the moment.
 */
public final class CoachReplay {
    public static final int GOOD = 0, BAD = 1, INFO = 2, TIP = 3;

    /** One moment: when (replay ms), what kind, a title and the advice. Key moments can pause playback. */
    public record Moment(int at, int kind, String title, String advice, boolean key, int color) {
        public int col() { return color != 0 ? color : kind == GOOD ? Theme.GOOD : kind == BAD ? Theme.BAD : Theme.INFO; }
    }

    public final List<Moment> moments;
    /** The moment the replay last paused on, or -1. */
    public int pausedOn = -1;
    private double lastPlayhead = -1;

    private CoachReplay(List<Moment> moments) { this.moments = moments; }

    /** The moments of a fight, in time order. */
    public static CoachReplay build(FightRecord r) {
        List<Moment> out = new ArrayList<>();
        int n = r.et == null || r.ek == null ? 0 : Math.min(r.et.length, r.ek.length);
        int theirRun = 0, theirRunStart = 0, yourRun = 0, yourRunAt = -1, resetFails = 0, resetsInRun = 0, badResetsInRun = 0;
        int lastExchange = -10000, critRun = 0, lastCritAt = -10000;
        int missRun = 0, missRunStart = 0, farMisses = 0, farMissStart = 0;
        double farReach = 0;
        int threeBlocks = 0, longTaken = 0;
        for (int i = 0; i < n; i++) {
            int t = r.et[i], k = r.ek[i];
            int q = r.eq != null && i < r.eq.length ? r.eq[i] : 0;
            double reach = r.er != null && i < r.er.length ? r.er[i] : 0;
            boolean exchange = (k == 0 || k == 1) && t - lastExchange >= 1200;
            if (k == 0 || k == 1) lastExchange = t;
            if (k == 0) {
                // your hit
                if (exchange) out.add(new Moment(t, GOOD, "You won the first hit", "Now w-tap and keep them at the edge of your reach.", false, 0));
                if (theirRun >= 3) theirRun = 0;
                theirRun = 0;
                resetsInRun = badResetsInRun = 0;
                yourRun++;
                if (yourRun == 3) yourRunAt = out.size();
                if (yourRun >= 3) {
                    Moment m = new Moment(t, GOOD, yourRun + "-hit combo",
                            "This is the plan: w-tap every hit and strafe with them so they can't turn.", false, 0);
                    if (yourRunAt >= 0 && yourRunAt < out.size() && out.get(yourRunAt).title().endsWith("-hit combo")) out.set(yourRunAt, new Moment(out.get(yourRunAt).at(), GOOD, m.title(), m.advice(), false, 0));
                    else { yourRunAt = out.size(); out.add(m); }
                }
                HitQuality hq = HitQuality.byCode(q);
                if (hq.threeBlock() && threeBlocks++ < 6)
                    out.add(new Moment(t, GOOD, "3-block hit", "Perfect spacing: they can't hit back from there.", false, hq.color()));
                missRun = 0;
            } else if (k == 1) {
                // their hit on you
                if (exchange) out.add(new Moment(t, BAD, "They won the first hit",
                        "Hold at 3.2 and hit as they step in. Don't walk into their swing.", false, 0));
                yourRun = 0;
                yourRunAt = -1;
                if (theirRun == 0) theirRunStart = t;
                theirRun++;
                if (theirRun == 3) {
                    String adv = badResetsInRun > 0 ? "Your jump resets were off: jump the moment their hit lands, then hold S and strafe out of their line."
                            : resetsInRun == 0 ? "No jump resets: jump as each hit lands to cut the knockback, then strafe out."
                            : "Strafe out of their line and s-tap so their next hit lands short.";
                    out.add(new Moment(t, BAD, "They're comboing you", adv, true, 0));
                } else if (theirRun > 3) {
                    Moment last = out.get(out.size() - 1);
                    if (last.title().startsWith("They're comboing you") || last.title().startsWith("Comboed"))
                        out.set(out.size() - 1, new Moment(last.at(), BAD, "Comboed: " + theirRun + " hits in a row", last.advice(), true, 0));
                }
                if ((q & Track.T_LONG) != 0 && longTaken++ < 4)
                    out.add(new Moment(t, INFO, String.format("They hit you from %.1f blocks", reach > 0 ? reach : 3.0),
                            "You walked into their range: stop at 3.2 and let them come to you.", false, 0));
                if ((q & Track.T_CRIT) != 0) {
                    critRun = t - lastCritAt < 3000 ? critRun + 1 : 1;
                    lastCritAt = t;
                    if (critRun == 2) out.add(new Moment(t, BAD, "Crit out",
                            "They're critting you: back off with S as they jump, or sprint-hit right after their hit to deflect.", true, 0));
                }
            } else if (k == 2) {
                // your miss
                if (missRun == 0 || t - missRunStart > 1500) { missRun = 0; missRunStart = t; }
                missRun++;
                if (missRun == 3) out.add(new Moment(t, BAD, "Spamming: 3 misses",
                        "Hit select: fewer swings, timed as they step in, land more and keep your knockback.", false, 0));
                if (reach > 3.2) {
                    if (farMisses == 0 || t - farMissStart > 2000) { farMisses = 0; farMissStart = t; farReach = 0; }
                    farMisses++;
                    farReach = Math.max(farReach, reach);
                    if (farMisses == 2) out.add(new Moment(t, BAD, String.format("Swinging out of range (%.1f)", farReach),
                            "Wait at 3.2 and let them step in: swing when they're at 3.", true, 0));
                }
            } else if (k == 3 || k == 4) {
                resetsInRun++;
                if (k == 4) {
                    badResetsInRun++;
                    int ms = (int) Math.round(reach);
                    if (resetFails++ < 4) out.add(new Moment(t, BAD, ms > 0 ? "Jump reset late (+" + ms + " ms)" : "Jump reset early (" + ms + " ms)",
                            ms > 0 ? "Jump the moment their hit lands, not after." : "Wait for the hit, then jump.", resetFails <= 2, 0));
                }
            }
        }

        // what the live coach said, when it said it
        if (r.tipT != null && r.tipText != null) {
            for (int i = 0; i < r.tipT.length && i < r.tipText.length; i++) {
                int col = r.tipColor != null && i < r.tipColor.length ? r.tipColor[i] : Theme.accentSoft();
                out.add(new Moment(r.tipT[i], TIP, "Coach said", r.tipText[i], false, col));
            }
        }

        out.sort((a, b) -> Integer.compare(a.at(), b.at()));
        // the end: the result, and what to work on
        int end = r.durationMs > 0 ? (int) r.durationMs : n > 0 ? r.et[n - 1] + 500 : 0;
        if (r.result != FightRecord.ENDED || r.workOn != null) {
            String title = r.result == FightRecord.WIN ? "You won" : r.result == FightRecord.LOSS ? "You lost" : "Fight over";
            out.add(new Moment(end, r.result == FightRecord.WIN ? GOOD : r.result == FightRecord.LOSS ? BAD : INFO, title,
                    r.workOn != null ? "Work on: " + r.workOn : r.review != null ? r.review : "Watch the red markers again: those are the moments that decided it.", false, 0));
        }
        return new CoachReplay(out);
    }

    /** Called every frame: pauses on a key moment the playhead just passed (when pausing is on). */
    public void update(Replay3D r, boolean pauseOnKey) {
        double now = r.playhead;
        if (r.playing && pauseOnKey && lastPlayhead >= 0 && now > lastPlayhead && now - lastPlayhead < 1000) {
            for (int i = 0; i < moments.size(); i++) {
                Moment m = moments.get(i);
                if (m.key() && m.at() > lastPlayhead && m.at() <= now && i != pausedOn) {
                    r.playing = false;
                    r.seekTo(m.at());
                    pausedOn = i;
                    now = m.at();
                    break;
                }
            }
        }
        if (r.playing && pausedOn >= 0 && now - moments.get(pausedOn).at() > 400) pausedOn = -1;
        lastPlayhead = now;
    }

    /** The moment to show now: the newest one in the last 4 seconds (the paused one while paused), or -1. */
    public int current(double playhead) {
        if (pausedOn >= 0) return pausedOn;
        int best = -1;
        for (int i = 0; i < moments.size(); i++) {
            Moment m = moments.get(i);
            if (m.at() > playhead) break;
            if (playhead - m.at() <= 4000) best = i;
        }
        return best;
    }

    /** The next (or previous) moment from the playhead, or -1. */
    public int step(double playhead, boolean forward) {
        if (forward) {
            for (int i = 0; i < moments.size(); i++) if (moments.get(i).at() > playhead + 50) return i;
        } else {
            for (int i = moments.size() - 1; i >= 0; i--) if (moments.get(i).at() < playhead - 300) return i;
        }
        return -1;
    }

    public int count(int kind) {
        int c = 0;
        for (Moment m : moments) if (m.kind() == kind) c++;
        return c;
    }
}
