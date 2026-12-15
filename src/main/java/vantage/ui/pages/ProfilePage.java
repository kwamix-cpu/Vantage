package vantage.ui.pages;

import vantage.coach.CoachMode;
import vantage.coach.Profile;
import vantage.coach.Rank;
import vantage.data.FightRecord;
import vantage.ui.Layout;
import vantage.ui.MenuScreen;
import vantage.ui.Page;
import vantage.ui.Theme;
import vantage.ui.Widget;
import vantage.ui.Widgets;

import java.util.ArrayList;
import java.util.List;

/**
 * Your skill profile: a grade for each part of your game, per kit, with how it's moved over your recent
 * fights, where your hits land on their hitbox, the distances you hit from, and a breakdown by kit.
 */
public final class ProfilePage extends Page {
    @Override public boolean showsFights() { return true; }

    private static int kitSel;      // 0 = all kits, else CoachMode ordinal + 1; only what this page views
    private static int followed = -1; // the auto switch this page last followed
    private static int openedAt = -1; // the menu opening this page last reset its tab on
    private static final int WINDOW = Profile.WINDOW;
    private static boolean confirmReset;

    @Override public String title() { return "Tier Ranking"; }

    @Override public Theme.Icon icon() { return Theme.Icon.PEOPLE; }

    @Override public String subtitle() { return "Your rank and rank rating (RR) per kit, and your skill grades"; }

    private static CoachMode kit() { return kitSel <= 0 ? null : CoachMode.values()[kitSel - 1]; }

    /**
     * The kit the page shows (null = all kits). Picking a tab only changes what this page views: the coach, its
     * panel and the Tier Ranking HUD keep following the kit you play (1.3.3-beta.15). The tab goes back to the kit
     * you play each time the menu opens, and after each automatic switch.
     */
    public static CoachMode shownKit() {
        int sw = vantage.coach.ModeDetect.switches();
        if (followed != sw || openedAt != vantage.ui.MenuScreen.opens) {
            followed = sw;
            openedAt = vantage.ui.MenuScreen.opens;
            kitSel = CoachMode.current().ordinal() + 1;
        }
        return kit();
    }

    @Override public void build(MenuScreen s, Layout l) {
        shownKit();
        CoachMode[] modes = CoachMode.values();
        String[] names = new String[modes.length + 1];
        names[0] = "All kits";
        for (int i = 0; i < modes.length; i++) names[i + 1] = modes[i].label;
        boolean wide = l.fullWidth() >= 600;
        int per = wide ? 6 : 4;
        for (int start = 0; start < names.length; start += per) {
            int from = start, n = Math.min(per, names.length - start);
            String[] row = new String[n];
            System.arraycopy(names, from, row, 0, n);
            l.add(new Widgets.Chips(row, () -> kitSel - from, i -> { kitSel = from + i; s.requestRebuild(); }));
            l.gap(3);
        }
        l.gap(3);

        CoachMode kit = kit();
        Profile.Snapshot snap = Profile.snapshot(kit);
        List<FightRecord> fights = snap.fights;
        String kitName = kit == null ? "all kits" : kit.label;
        if (fights.isEmpty()) {
            l.card("Tier Ranking", kitName);
            l.add(new Widgets.Note(() -> kit == null ? "No fights yet. Your tiers fill in as you fight."
                    : "No " + kit.label + " fights yet. Fights are tagged with the Coach page's gamemode, which "
                    + "switches to what you're playing (or pick " + kit.label + " there before you play it)."));
            l.end();
            return;
        }

        Profile.Sums all = snap.all;
        int[] sc = snap.sc, recent = snap.recent, old = snap.old;
        boolean hasOld = snap.before.fights > 0;

        // wide: grades on the left in two columns, progress and kits on the right
        Layout[] top = wide ? l.split(0.64f) : null;
        Layout sl = top == null ? l : top[0];
        sl.card("Tier Ranking", kitName + " · " + fights.size() + (fights.size() == 1 ? " fight" : " fights"));
        sl.add(new RankHead(kit == null ? "Overall Rank" : kit.label + " Rank", Rank.of(kit), snap.overall, snap.recentOverall, snap.beforeOverall));
        int[] shown = Profile.visible(kit);
        int nSk = shown.length;
        if (kit == null && !snap.kits.isEmpty()) {
            // All kits: each kit's own tier, MCTiers-style, instead of sword skills over every fight
            List<Widget> rows = new ArrayList<>();
            for (Profile.KitTier t : snap.kits) {
                rows.add(new RankBar(shortKit(t.kit), t.fights + (t.fights == 1 ? " fight" : " fights") + ". Open the " + t.kit.label
                        + " tab for its skills.", Rank.of(t.kit)));
            }
            if (wide) {
                int half = (rows.size() + 1) / 2;
                for (int i = 0; i < half; i++) sl.row(rows.get(i), i + half < rows.size() ? rows.get(i + half) : new Layout.Spacer(16));
            } else for (Widget w : rows) sl.add(w);
            sl.add(new Widgets.Note(() -> "Each kit has its own rank, and your overall rank counts every fight."));
        } else if (wide) {
            // down the left column, then the right, so related skills stay together
            int half = (nSk + 1) / 2;
            for (int i = 0; i < half; i++) {
                Widget left = bar(shown[i], sc, recent, old, hasOld);
                Widget right = i + half < nSk ? bar(shown[i + half], sc, recent, old, hasOld) : new Layout.Spacer(16);
                sl.row(left, right);
            }
        } else {
            for (int i = 0; i < nSk; i++) sl.add(bar(shown[i], sc, recent, old, hasOld));
        }
        if (kit != null || snap.kits.isEmpty()) sl.add(new Widgets.Note(() -> "Skill tiers come from your skill scores ("
                + Profile.tierTable() + "); arrows compare your last " + WINDOW + " fights with the " + WINDOW + " before them, "
                + "and scores from only a few fights are pulled toward the middle until there's enough to go on."));
        sl.add(Widgets.option(vantage.hud.Hud.PROFILE.enabled));
        sl.add(new Widgets.ActionRow("Start ranking over", confirmReset ? "Sure? Every rank goes back to placements, and only fights from now on count"
                : "A fresh start: every rank goes back to placements on your next fights", confirmReset ? "Sure?" : "Reset", false, () -> {
            if (!confirmReset) { confirmReset = true; s.requestRebuild(); return; }
            confirmReset = false;
            Rank.reset();
            s.requestRebuild();
        }));
        sl.add(new Widgets.ActionRow("   Tier Ranking HUD settings", "Gamemode, skills, totals, trend, when it shows", "Edit", false,
                () -> s.open(new ModulePage(vantage.hud.Hud.PROFILE))));
        sl.end();
        rulesCard(sl);

        // progress: each fight's score, oldest to newest
        Layout pl = top == null ? l : top[1];
        List<Integer> pts = new ArrayList<>();
        for (int i = Math.min(fights.size(), 30) - 1; i >= 0; i--) pts.add(Profile.fightScore(fights.get(i)));
        pl.card("Progress", "last " + pts.size() + " fights" + (wide ? "" : ", oldest on the left"));
        pl.add(new Spark(pts));
        if (wide) pl.add(new Widgets.Note(() -> "Each fight's score, oldest on the left."));
        pl.end();
        Rank.Ladder lad = Rank.of(kit);
        pl.card("RR per fight", lad.history().isEmpty() ? null : "last " + lad.history().size() + " fights");
        pl.add(new RrBars(lad.history()));
        pl.add(new Widgets.Note(() -> lad.history().isEmpty() ? "Your RR changes show here after your first fight."
                : "Points each fight gave or took, oldest on the left. Dots are placement fights; a bright bar is a rank up or down."
                + (lad.peak().isEmpty() ? "" : " " + lad.peak() + ".")));
        pl.end();
        if (wide && kit == null) byKit(s, pl, modes);
        if (top != null) l.join(top);

        // charts: three across when wide (hit distance and angle stacked), else two by two
        if (wide) {
            Layout[] a = l.split(0.34f);
            Layout[] b = a[1].split(0.5f);
            heatCard(a[0], all);
            dotCard(b[0], all);
            spreadCard(b[1], all);
            angleCard(b[1], all);
            a[1].join(b);
            l.join(a);
        } else {
            Layout[] cols = l.fullWidth() >= 360 ? l.split(0.5f) : null;
            heatCard(cols == null ? l : cols[0], all);
            spreadCard(cols == null ? l : cols[1], all);
            if (cols != null) l.join(cols);
            Layout[] cols2 = l.fullWidth() >= 360 ? l.split(0.5f) : null;
            dotCard(cols2 == null ? l : cols2[0], all);
            angleCard(cols2 == null ? l : cols2[1], all);
            if (cols2 != null) l.join(cols2);
        }

        l.card("Numbers", kitName);
        numbers(l, wide, kit, all);
        l.end();

        if (kit == null && !wide) byKit(s, l, modes);
    }

    /**
     * The Numbers card (1.3.5-beta.9): your own numbers only, in small groups that match the graded skills, side by
     * side (three columns when wide, two otherwise). Nothing about the opponent.
     */
    private static void numbers(Layout l, boolean wide, CoachMode kit, Profile.Sums all) {
        List<String[]> groups = groups(kit, all);
        int n = wide ? 3 : l.fullWidth() >= 360 ? 2 : 1;
        for (int i = 0; i < groups.size(); i += n) {
            Widget[] row = new Widget[n];
            for (int k = 0; k < n; k++) {
                if (i + k >= groups.size()) { row[k] = new Layout.Spacer(16); continue; }
                String[] g = groups.get(i + k);
                String[] cells = java.util.Arrays.copyOfRange(g, 1, g.length);
                row[k] = new Widgets.StatGrid(g[0], () -> cells).cols(2);
            }
            if (n == 1) l.add(row[0]); else l.row(row);
        }
    }

    /**
     * The groups (1.3.5-beta.12): a title, then label/value pairs. Results first, then one group for each skill the
     * kit is graded on, in the kit's own order, with everything tracked for it. Never anything about the opponent,
     * and nothing for the ungraded skills (sprint hits, crits, trading, damage trade, defence, knockback, first hits, pot speed, armour). The finer skills show under their main skill.
     */
    private static List<String[]> groups(CoachMode kit, Profile.Sums a) {
        List<String[]> out = new ArrayList<>();
        int played = a.wins + a.losses;
        List<String> res = new ArrayList<>(List.of("Results",
                "Fights", String.valueOf(a.fights),
                "Wins / losses", a.wins + " / " + a.losses,
                "Win rate", played == 0 ? "-" : Theme.pct(a.wins, played),
                "No result", String.valueOf(a.fights - played),
                "Avg fight", a.fights == 0 ? "-" : String.format("%.0f s", a.durationMs / 1000.0 / a.fights)));
        if (kit != null && kit.has(CoachMode.Flag.PEARL)) { res.add("Pearls / fight"); res.add(per(a.pearls, a.fights)); }
        out.add(res.toArray(new String[0]));
        java.util.Set<Integer> done = new java.util.HashSet<>();
        for (int skill : Profile.visible(kit)) {
            int i = Profile.parent(skill);
            if (!done.add(i)) continue;
            String[] g = group(i, a, done);
            if (g != null) out.add(g);
        }
        return out;
    }

    private static String per(int n, int fights) { return fights == 0 ? "-" : String.format("%.1f", n / (double) fights); }

    private static String ms(long sum, int n) { return n == 0 ? "-" : Math.round(sum / (double) n) + " ms"; }

    private static String of(int a, int b) { return b == 0 ? "-" : a + " / " + b + " (" + Theme.pct(a, b) + ")"; }

    /** One skill's numbers. Skills shown together (pots and pot speed, crystals and d-taps, mace and stun slams) are marked done. */
    private static String[] group(int skill, Profile.Sums a, java.util.Set<Integer> done) {
        return switch (skill) {
            case Profile.AIM -> new String[]{"Aim",
                    "Swings that hit", Theme.pct(a.hits, a.swings),
                    "Crosshair on them", a.trackTicks == 0 ? "-" : Theme.pct(a.trackOn, a.trackTicks),
                    "Clicks per second", a.cps() <= 0 ? "-" : String.format("%.1f", a.cps()),
                    "Hit charge (avg)", a.dmgHits == 0 ? "-" : Math.round(a.chargeSum / (double) a.dmgHits) + "%",
                    "Time between swings", a.intervalFights == 0 ? "-" : Math.round(a.intervalSum / (double) a.intervalFights) + " ms",
                    "Swings / fight", per(a.swings, a.fights)};
            case Profile.SPACING -> new String[]{"Spacing",
                    "Avg hit distance", a.hits == 0 ? "-" : String.format("%.2f blocks", a.reach()),
                    "Hits from 3 blocks", Theme.pct(a.three, a.hits),
                    "Swings out of range", Theme.pct(a.over, a.swings),
                    "W-taps / S-taps", a.tapHits == 0 ? "-" : a.wTaps + " / " + a.sTaps,
                    "Hits you tapped after", a.tapHits == 0 ? "-" : Theme.pct(a.taps, a.tapHits),
                    "Taps on time", a.taps == 0 ? "-" : Theme.pct(a.tapsOnTime, a.taps),
                    "Taps that kept the trade", a.taps == 0 ? "-" : Theme.pct(a.tapsKept, a.taps),
                    "Ran into them after a hit", a.tapHits == 0 ? "-" : Theme.pct(a.crowded, a.tapHits)};
            case Profile.COMBOS -> new String[]{"Combos",
                    "Best combo (avg)", a.fights == 0 ? "-" : String.format("%.1f hits", a.comboSum / (double) a.fights),
                    "Hits in a row (avg)", a.runs == 0 ? "-" : String.format("%.1f", a.runHits / (double) a.runs),
                    "Hits in 3+ hit combos", a.runHits == 0 ? "-" : Theme.pct(a.longRunHits, a.runHits),
                    "Best hit streak (avg)", per(a.streakSum, a.fights)};
            case Profile.RESETS -> new String[]{"Jump resets",
                    "Hits you reset", Theme.pct(a.resetsTried, a.taken),
                    "Resets on time", a.resetsTried == 0 ? "-" : Theme.pct(a.resetsOk, a.resetsTried),
                    "Timing off by (avg)", ms(a.resetMsSum, a.resetMsN)};
            case Profile.GAMESENSE -> new String[]{"Gamesense",
                    "Deflects", String.valueOf(a.deflects),
                    "Swings on autopilot", Theme.pct(a.autopilot, a.swings),
                    "Coach tips followed", a.tipsFollowed + a.tipsIgnored == 0 ? "-" : Theme.pct(a.tipsFollowed, a.tipsFollowed + a.tipsIgnored)};
            case Profile.DISABLES -> new String[]{"Shield disables",
                    "Disables", of(a.disables, Math.max(a.disables, a.disableChances)),
                    "Followed up", of(a.disableFollow, a.disables),
                    "Sword hits into their shield", String.valueOf(a.swordIntoShield),
                    "Hits inside their shield delay", String.valueOf(a.delayPunish),
                    "Axe to sword swap", ms(a.swapMsSum, a.swapN)};
            case Profile.UTILITY -> new String[]{"Utility",
                    "Webs, lava and water placed", String.valueOf(a.utilPlaced),
                    "Landed on them", of(a.utilLanded, a.utilPlaced),
                    "Placed inside their reach", of(a.utilPunished, a.utilPlaced),
                    "Stun webs", String.valueOf(a.stunWebs),
                    "Lava drains", String.valueOf(a.drains)};
            case Profile.HEALS -> new String[]{"Gaps and heads",
                    "Eaten", String.valueOf(a.heals),
                    "Eaten while being hit", of(a.healsHit, a.heals),
                    "Eaten in their face", of(a.healsInFace, a.heals),
                    "Wasted (above 9 hearts)", of(a.healsWasted, a.heals),
                    "Pre-gapped", of(a.preGap, a.preGapChances)};
            case Profile.POTTING -> new String[]{"Potting",
                    "Pots thrown", String.valueOf(a.potsThrown),
                    "Pots / fight", per(a.potsThrown, a.fights),
                    "Landed on you", of(a.potsLanded, a.potsThrown),
                    "Wasted", of(a.potsWasted, a.potsThrown)};
            case Profile.SHIELD -> new String[]{"Shield",
                    "Hits blocked", String.valueOf(a.shieldBlocks),
                    "Shield up", a.fightTicks == 0 ? "-" : Theme.pct(a.shieldTicks, a.fightTicks) + " of the fight",
                    "Shield disabled", String.valueOf(a.shieldLost)};
            case Profile.CRYSTALS, Profile.DTAPS -> {
                done.add(Profile.CRYSTALS); done.add(Profile.DTAPS);
                yield new String[]{"Crystals",
                        "Placed", String.valueOf(a.crystalsPlaced),
                        "Broken", of(a.crystalsBroken, a.crystalsPlaced),
                        "Place to break", ms(a.crystalMs, a.crystalMsN),
                        "D-taps", of(a.dTaps, a.crystalsBroken)};
            }
            case Profile.ANCHORS -> new String[]{"Anchors",
                    "Anchors placed", String.valueOf(a.anchors),
                    "Charged", of(a.anchorCharges, a.anchors),
                    "Place to charge", ms(a.anchorMs, a.anchorMsN)};
            case Profile.TOTEMS -> new String[]{"Totems",
                    "Totems you popped", String.valueOf(a.popsDealt),
                    "Your totems used", String.valueOf(a.popsTaken),
                    "Re-totem speed", ms(a.retotemMs, a.retotemN)};
            case Profile.MACE, Profile.STUN -> {
                done.add(Profile.MACE); done.add(Profile.STUN);
                yield new String[]{"Mace",
                        "Mace hits", String.valueOf(a.maceHits),
                        "Smashes", of(a.smashHits, a.smashTries),
                        "Avg fall", a.smashHits == 0 ? "-" : String.format("%.1f blocks", a.fallSum / 10.0 / a.smashHits),
                        "Highest fall", a.fallMax == 0 ? "-" : String.format("%.1f blocks", a.fallMax / 10.0),
                        "Breach hits", String.valueOf(a.breachHits),
                        "Stun slams", of(a.stunSlams, a.stunChances),
                        "Wind charges", String.valueOf(a.windCharges)};
            }
            case Profile.LUNGES -> new String[]{"Spear",
                    "Spear hits", of(a.spearHits, a.spearSwings),
                    "Lunges landed", of(a.lungeHits, a.lunges)};
            case Profile.PROJECTILES -> new String[]{"Bow and rod",
                    "Shots and casts", String.valueOf(a.projShots),
                    "Hit them", of(a.projHits, a.projShots)};
            default -> null;
        };
    }

    /** A kit's name short enough for a skill row. */
    public static String shortKit(CoachMode m) { return m.label; }

    private static Widget bar(int i, int[] sc, int[] recent, int[] old, boolean hasOld) {
        return new SkillBar(Profile.SKILLS[i], Profile.HELP[i], sc[i], recent[i], hasOld ? old[i] : -1);
    }

    private static void heatCard(Layout a, Profile.Sums all) {
        a.card("Where your hits land", total(all.heat) + " hits");
        a.add(new Heatmap(all.heat));
        a.add(new Widgets.Note(() -> heatNote(all.heat)));
        a.end();
    }

    private static void spreadCard(Layout b, Profile.Sums all) {
        b.card("Hit distance", all.hits == 0 ? null : String.format("avg %.2f", all.reach()));
        b.add(new Spread(all.reachHist));
        b.add(new Widgets.Note(() -> spreadNote(all.reachHist)));
        b.end();
    }

    private static void dotCard(Layout a, Profile.Sums all) {
        a.card("Hit map", all.dots.isEmpty() ? null : all.dots.size() + " swings");
        a.add(new DotMap(all.dots));
        a.add(new Widgets.Note(() -> all.dots.isEmpty() ? "Swings are recorded from 1.3.2-beta.9 on. Green hit, red miss."
                : "Each of your recent swings on their hitbox as you saw it. Green hit, red miss."));
        a.end();
    }

    private static void angleCard(Layout b, Profile.Sums all) {
        b.card("Hitbox angle", "accuracy by view");
        b.add(new AngleBars(all.angleHits, all.angleSwings));
        b.add(new Widgets.Note(() -> angleNote(all.angleHits, all.angleSwings)));
        b.end();
    }

    /** Each kit's overall grade and record; click one to see its profile. */
    private static void byKit(MenuScreen s, Layout l, CoachMode[] modes) {
        l.card("By kit", "fights tagged with a gamemode");
        boolean any = false;
        for (CoachMode m : modes) {
            Profile.Snapshot ksnap = Profile.snapshot(m);
            List<FightRecord> fl = ksnap.fights;
            if (fl.isEmpty()) continue;
            any = true;
            Profile.Sums ks = ksnap.all;
            int o = ksnap.overall;
            List<String> kt = Profile.kitTotals(m, ks);
            String key = kt.size() >= 2 ? kt.get(1) + " " + kt.get(0).toLowerCase() : Theme.pct(ks.hits, ks.swings) + " acc";
            l.add(new KitRow(m.label, fl.size() + (fl.size() == 1 ? " fight" : " fights") + " · " + record(ks) + " · "
                    + key + (o < 0 ? "" : " · skill " + Profile.tier(o)), Rank.of(m), () -> { kitSel = m.ordinal() + 1; s.requestRebuild(); }));
        }
        if (!any) l.add(new Widgets.Note(() -> "No tagged fights yet. Fights are tagged with the gamemode picked on the Coach page."));
        l.end();
    }

    /** Wins and losses, plus fights that ended with neither (they left, or the fight timed out), so it adds up. */
    private static String record(Profile.Sums s) {
        int none = s.fights - s.wins - s.losses;
        return s.wins + "W " + s.losses + "L" + (none > 0 ? " · " + none + " no result" : "");
    }

    private static int total(int[] a) { int t = 0; for (int v : a) t += v; return t; }

    private static String heatNote(int[] heat) {
        int n = total(heat);
        if (n < 5) return "Land a few more hits to see where they go.";
        int head = 0, body = 0, legs = 0, left = 0, right = 0, mid = 0;
        for (int r = 0; r < 8; r++) for (int c = 0; c < 5; c++) {
            int v = heat[r * 5 + c];
            if (r < 2) head += v; else if (r < 5) body += v; else legs += v;
            if (c < 2) left += v; else if (c > 2) right += v; else mid += v;
        }
        String s = "Head " + head * 100 / n + "%, body " + body * 100 / n + "%, legs " + legs * 100 / n + "%. ";
        if (legs * 100 / n >= 35) s += "You aim low: bring your crosshair up to their chest.";
        else if (head * 100 / n >= 45) s += "You aim high: their chest is the bigger target when they strafe.";
        else if (Math.abs(left - right) * 100 / n >= 25) s += "Your hits drift to your " + (left > right ? "left" : "right") + ": lead your aim the other way.";
        else s += mid * 100 / n >= 40 ? "Centred aim. Good." : "Spread across the box: track their centre.";
        return s;
    }

    private static String angleNote(int[] ah, int[] as) {
        if (as[0] + as[1] + as[2] < 10) return "Hitboxes don't turn: at a corner (30-45\u00b0) their box looks up to 41% wider. Needs more swings.";
        int flat = as[0] < 3 ? -1 : ah[0] * 100 / as[0], corner = as[2] < 3 ? -1 : ah[2] * 100 / as[2];
        if (flat >= 0 && corner >= 0 && corner - flat >= 10) return "You hit " + corner + "% at corners vs " + flat + "% square-on. Strafe to fight them at a diagonal.";
        if (flat >= 0 && corner >= 0 && flat - corner >= 10) return "You miss more at corners (" + corner + "% vs " + flat + "%). Aim at the centre when they're at a diagonal.";
        return "Corner views give a wider box (up to 41%). Strafing to a diagonal makes them easier to hit.";
    }

    private static String spreadNote(int[] h) {
        int n = total(h);
        if (n < 5) return "Land a few more hits to see your distances.";
        int close = (h[0] + h[1]) * 100 / n, edge = (h[3] + h[4]) * 100 / n;
        if (close >= 45) return close + "% of your hits are under 2.5 blocks: you're letting them in. Hit first at 2.8 to 3.";
        if (edge >= 45) return edge + "% of your hits are from 2.8 or further. Good spacing.";
        return "Most hits land between 2.5 and 2.8. Push for the edge of reach.";
    }

    /** How ranks work, one short line per rule (1.3.6-beta.11), for the "How ranking works" card. */
    static final String[] RANK_RULES = {
            "Placements: your first " + Rank.PLACEMENTS + " ranked fights in a kit. Each win moves your starting tier up one step, "
                    + "from LT5 with no wins to MT3 with " + Rank.PLACE_CAP + " or more.",
            "RR: a win gives about 15 and a loss takes about 17, so you need to win more than you lose to climb. "
                    + "Your hidden MMR nudges it: above your rank, wins give more and losses take less.",
            "Only wins and losses count. Fights with no result, and free hits (they never fought back), don't change your rank.",
            "Up to MT3: at 100 RR you play a promotion series. Win 3 before you lose 3 to go up a tier. RR still moves "
                    + "in it (capped at 100), so losing the series leaves you below 100 and you climb back before the next one.",
            "HT3 and up: reach the RR shown (like 214/250), then win two promotion phases of 4 points each. "
                    + "Failing a phase halves your RR.",
            "A promotion starts the new tier at 20 RR. Dropping a tier puts you at 70% of the tier below's target.",
            "Below 0 RR (up to HT3) is the demotion zone: at -25 you defend your tier (win 2 before you lose 2), "
                    + "and at -100 you drop a tier.",
            "Tier 2 gives a shield each time you enter it: it takes one loss at 0 RR instead of dropping you. "
                    + "Tier 1 doesn't drop from losses, but 3 days below 0 RR in Tier 2 or Tier 1 drops a tier.",
            "MT1: at LT1's target you play 8 fights against 8 different players and take MT1 with a win at the end.",
            "Skill is separate: it grades how you play, and never changes your RR.",
    };

    /** A card that explains the rank rules, one line each. */
    static void rulesCard(Layout l) {
        l.card("How ranking works", null);
        for (String r : RANK_RULES) l.add(new Widgets.Note(() -> r));
        l.end();
    }

    /** A tier's colour: one colour per tier number (5 red, 4 amber, 3 accent, 2 and 1 green), with LT muted, MT in between and HT full. */
    public static int gradeColor(int score) { return tierColor(Profile.tierIndex(score)); }

    /** The colour of a tier by index (0 LT5 .. 9 HT1), or grey for none. */
    public static int tierColor(int t) {
        if (t < 0) return Theme.OFF;
        int num = t / 3, step = t % 3;      // tier number 5..1 as 0..4; low, mid, high
        int base = num >= 3 ? Theme.GOOD : num == 2 ? Theme.accentSoft() : num == 1 ? Theme.WARN : Theme.BAD;
        // LT a little muted, MT in between, HT full colour (1.3.5-beta.11)
        return step == 2 ? base : Theme.mix(base, Theme.DIM, step == 1 ? 0.2f : 0.4f);
    }

    private static String trend(int now, int before) { return Profile.trend(now, before); }

    public static int trendColor(int now, int before) {
        int d = Profile.trendDir(now, before);
        return d > 0 ? Theme.GOOD : d < 0 ? Theme.BAD : Theme.DIM;
    }

    /** The rank at the top: tier badge, rank points with a bar, the last fight's points, and the skill score. */
    static final class RankHead extends Widget {
        final String label;
        final Rank.Ladder r;
        final int score, recent, before;

        RankHead(String label, Rank.Ladder r, int score, int recent, int before) {
            super(58);
            this.label = label; this.r = r; this.score = score; this.recent = recent; this.before = before;
        }

        @Override public void render(Ctx c) {
            Theme.box(c.g, x, y, w, h, Theme.ROW);
            int col = tierColor(r.tier);
            Theme.box(c.g, x + 6, y + 6, 30, 34, Theme.fade(col, 0.3f));
            Theme.centered(c.g, c.font, r.ranked() ? r.tierName() : "?", x + 21, y + 19, r.ranked() ? col : Theme.DIM);
            int tx = x + 44;
            Theme.text(c.g, c.font, label + " " + r.label(), tx, y + 6, Theme.TEXT);
            Rank.Change last = r.last();
            // 1.3.6-beta.12: the last fight's line goes on the title row only when it fits beside the title, else on a
            // row of its own under the status (a long note like "Defend your tier: ..." ran over "Sword Rank MT3")
            Last lf = lastFight(c.font);
            if (lf != null) {
                int lc = last.move == 2 || last.placement > 0 ? Theme.DIM : last.delta > 0 ? Theme.GOOD : last.delta < 0 ? Theme.BAD : Theme.DIM;
                if (lf.row == 0) Theme.right(c.g, c.font, lf.text, x + w - 6, y + 6, lc);
                else Theme.text(c.g, c.font, Theme.fit(c.font, lf.text, w - (tx - x) - 8), tx, y + lf.row, lc);
            }
            // the bar: rank points in the tier, or placements played
            int bx = tx, bw = Math.max(20, w - (tx - x) - 8);
            Theme.box(c.g, bx, y + 19, bw, 6, Theme.CONTROL);
            int fill = r.fill();
            if (fill > 0) Theme.box(c.g, bx, y + 19, Math.max(2, bw * fill / 100), 6, r.ranked() ? col : Theme.DIM);
            String skill = score < 0 ? "Skill -" : "Skill " + Profile.tier(score) + " · " + score + "/100";
            if (r.mmrLean() != 0) skill += r.mmrLean() > 0 ? "  · MMR above rank" : "  · MMR below rank";
            Theme.text(c.g, c.font, skill, tx, y + 31, Theme.DIM);
            String t = before < 0 ? "" : "last " + WINDOW + ": " + recent + " " + trend(recent, before);
            int rx = x + w - 6;
            if (!t.isEmpty()) { Theme.right(c.g, c.font, t, rx, y + 31, trendColor(recent, before)); rx -= Theme.width(c.font, t + "  "); }
            if (!r.peak().isEmpty() && rx - Theme.width(c.font, r.peak()) > tx + Theme.width(c.font, skill) + 8)
                Theme.right(c.g, c.font, r.peak(), rx, y + 31, Theme.DIM);
            // 1.3.6-beta.3: series, phases, demotion zone or shield (the confidence meter went in beta.11)
            String st = r.status();
            if (!st.isEmpty()) {
                int stc = st.startsWith("Promotion") || st.startsWith("MT1") || st.equals("Shield up") ? Theme.GOOD
                        : st.startsWith("Defending") || st.startsWith("Demotion") || st.contains("drops") ? Theme.BAD : Theme.DIM;
                Theme.text(c.g, c.font, Theme.fit(c.font, st, w - (tx - x) - 8), tx, y + 43, stc);
            }
        }

        /** Where the last fight's line goes: its text and row (0 = right of the title, else a y offset). */
        private record Last(String text, int row) {}

        private Last lastFight(net.minecraft.client.gui.Font f) {
            String ch = Rank.changeText(r.last());
            if (ch.isEmpty()) return null;
            int tx = 44;
            int room = w - tx - 6 - Theme.width(f, label + " " + r.label()) - 12;
            for (String s : new String[]{"Last ranked fight " + ch, "Last fight " + ch})
                if (Theme.width(f, s) <= room) return new Last(s, 0);
            return new Last("Last ranked fight " + ch, r.status().isEmpty() ? 43 : 55);
        }

        @Override public void measure(net.minecraft.client.gui.Font f) {
            Last lf = lastFight(f);
            h = lf != null && lf.row == 55 ? 70 : 58;
        }

        @Override public String tooltip(Ctx c) {
            return r.played + " ranked fights: " + r.wins + "W " + r.losses + "L"
                    + (r.mmrLean() > 0 ? "\nYour hidden MMR is above your rank: wins give more RR and losses take less."
                    : r.mmrLean() < 0 ? "\nYour hidden MMR is below your rank: wins give less RR and losses take more." : "\nYour hidden MMR is around your rank.")
                    + "\nSkill is the stat-based tier from your skill grades.";
        }
    }

    /** One kit's rank on the All kits tab: name, rank points bar, tier and the last fight's points. */
    static final class RankBar extends Widget {
        final String name, help;
        final Rank.Ladder r;

        RankBar(String name, String help, Rank.Ladder r) {
            super(16);
            this.name = name; this.help = help; this.r = r;
        }

        @Override public void render(Ctx c) {
            int col = tierColor(r.tier);
            Theme.text(c.g, c.font, name, x + 4, y + 4, Theme.TEXT);
            int bx = x + 78, bw = Math.max(20, w - 78 - 140);
            Theme.box(c.g, bx, y + 5, bw, 6, Theme.CONTROL);
            int fill = r.fill();
            if (fill > 0) Theme.box(c.g, bx, y + 5, Math.max(2, bw * fill / 100), 6, r.ranked() ? col : Theme.DIM);
            Theme.text(c.g, c.font, r.ranked() ? r.tierName() : r.placed + "/" + Rank.PLACEMENTS, bx + bw + 6, y + 4, r.ranked() ? col : Theme.DIM);
            Theme.text(c.g, c.font, r.ranked() ? r.trText() : "", bx + bw + 30, y + 4, Theme.DIM);
            Rank.Change last = r.last();
            if (last != null && r.ranked() && last.placement == 0)
                Theme.right(c.g, c.font, Rank.signed(last.delta), x + w - 4, y + 4, last.delta > 0 ? Theme.GOOD : last.delta < 0 ? Theme.BAD : Theme.DIM);
        }

        @Override public String tooltip(Ctx c) { return name + " " + r.label() + ": " + help + (r.peak().isEmpty() ? "" : "\n" + r.peak()); }
    }

    /** Rank points per fight: green up, red down, from a middle line; placements as dots. */
    static final class RrBars extends Widget {
        final List<Rank.Change> pts;

        RrBars(List<Rank.Change> pts) { super(46); this.pts = new ArrayList<>(pts); }

        @Override public void render(Ctx c) {
            Theme.box(c.g, x, y, w, h, Theme.ROW);
            int n = pts.size(), mid = y + h / 2;
            Theme.hline(c.g, x + 6, x + w - 6, mid, Theme.fade(Theme.LINE, 0.8f));
            if (n == 0) return;
            int pad = 6, bw = Math.max(2, (w - pad * 2) / Math.max(n, 1) - 1), half = h / 2 - 4;
            for (int i = 0; i < n; i++) {
                Rank.Change ch = pts.get(i);
                int bx = x + pad + i * (bw + 1);
                if (ch.placement > 0 && ch.move != 2) {
                    c.g.fill(bx, mid - 1, bx + bw, mid + 1, Theme.DIM);
                    continue;
                }
                int bh = Math.max(1, half * Math.min(30, Math.abs(ch.delta)) / 30);
                int col = ch.move == 2 ? Theme.accent() : ch.delta >= 0 ? Theme.GOOD : Theme.BAD;
                if (ch.move == 0) col = Theme.fade(col, 0.7f);
                if (ch.delta >= 0) c.g.fill(bx, mid - bh, bx + bw, mid, col);
                else c.g.fill(bx, mid, bx + bw, mid + bh, col);
            }
        }

        @Override public String tooltip(Ctx c) {
            int n = pts.size();
            if (n == 0) return null;
            int bw = Math.max(2, (w - 12) / n - 1);
            int i = (c.mx - x - 6) / (bw + 1);
            if (i < 0 || i >= n) return null;
            Rank.Change ch = pts.get(i);
            String when = n - i == 1 ? "Latest fight" : (n - i - 1) + " fights ago";
            String res = ch.result == FightRecord.WIN ? "Win" : ch.result == FightRecord.LOSS ? "Loss" : "No result";
            return when + " (" + res + "): " + Rank.changeText(ch) + (ch.tier >= 0 ? "\nAfter: " + Profile.TIERS[ch.tier] + " · " + ch.rr + " RR" : "");
        }
    }

    /** One skill: name, grade, a bar, and the trend. */
    static final class SkillBar extends Widget {
        final String name, help;
        final int score, recent, before;

        SkillBar(String name, String help, int score, int recent, int before) {
            super(16);
            this.name = name; this.help = help; this.score = score; this.recent = recent; this.before = before;
        }

        @Override public void render(Ctx c) {
            int col = gradeColor(score);
            // the bar starts after the longest skill name, so names like "Disable follow-ups" never run into it
            int lw = labelWidth(c.font);
            Theme.text(c.g, c.font, name, x + 4, y + 4, Theme.TEXT);
            int bx = x + lw, bw = Math.max(20, w - lw - 90);
            Theme.box(c.g, bx, y + 5, bw, 6, Theme.CONTROL);
            if (score > 0) Theme.box(c.g, bx, y + 5, Math.max(2, bw * score / 100), 6, col);
            Theme.text(c.g, c.font, Profile.grade(score), bx + bw + 6, y + 4, col);
            Theme.text(c.g, c.font, score < 0 ? "" : String.valueOf(score), bx + bw + 30, y + 4, Theme.DIM);
            Theme.right(c.g, c.font, trend(recent, before), x + w - 4, y + 4, trendColor(recent, before));
        }

        @Override public String tooltip(Ctx c) { return name + ": " + help + (score < 0 ? "\nNot enough fights yet." : ""); }

        private static int labelW = -1;

        /** Left padding, the widest skill name and a gap: where every bar starts, so they all line up. */
        static int labelWidth(net.minecraft.client.gui.Font f) {
            if (labelW < 0) {
                int m = 0;
                for (String s : Profile.SKILLS) m = Math.max(m, Theme.width(f, s));
                labelW = Math.max(78, 4 + m + 8);
            }
            return labelW;
        }
    }

    /** Each fight's overall score as a line of bars. */
    static final class Spark extends Widget {
        final List<Integer> pts;

        Spark(List<Integer> pts) { super(46); this.pts = pts; }

        @Override public void render(Ctx c) {
            Theme.box(c.g, x, y, w, h, Theme.ROW);
            int n = pts.size();
            if (n == 0) return;
            int pad = 6, bw = Math.max(2, (w - pad * 2) / Math.max(n, 1) - 1);
            for (int i = 0; i < n; i++) {
                int v = pts.get(i);
                int bh = v < 0 ? 1 : Math.max(1, (h - 12) * v / 100);
                int bx = x + pad + i * (bw + 1);
                c.g.fill(bx, y + h - 6 - bh, bx + bw, y + h - 6, v < 0 ? Theme.OFF : gradeColor(v));
            }
            // the 50 line
            Theme.hline(c.g, x + pad, x + w - pad, y + h - 6 - (h - 12) / 2, Theme.fade(Theme.LINE, 0.8f));
        }

        @Override public String tooltip(Ctx c) {
            int n = pts.size();
            if (n == 0) return null;
            int bw = Math.max(2, (w - 12) / n - 1);
            int i = (c.mx - x - 6) / (bw + 1);
            if (i < 0 || i >= n) return null;
            int v = pts.get(i);
            return (n - i == 1 ? "Latest fight" : (n - i - 1) + " fights ago") + ": " + (v < 0 ? "-" : Profile.tier(v) + " " + v);
        }
    }

    /** Their hitbox, 8 rows by 5 columns, shaded by how many of your hits landed in each part. */
    static final class Heatmap extends Widget {
        final int[] heat;

        Heatmap(int[] heat) { super(92); this.heat = heat; }

        @Override public void render(Ctx c) {
            Theme.box(c.g, x, y, w, h, Theme.ROW);
            int max = 1;
            for (int v : heat) max = Math.max(max, v);
            int cw = 10, ch = 10, gw = cw * 5, gx = x + (w - gw) / 2, gy = y + 6;
            for (int r = 0; r < 8; r++) for (int col = 0; col < 5; col++) {
                int v = heat[r * 5 + col];
                float t = v / (float) max;
                int fill = v == 0 ? Theme.fade(Theme.CONTROL, 0.7f) : Theme.mix(Theme.fade(Theme.accent(), 0.35f), Theme.BAD, t);
                c.g.fill(gx + col * cw, gy + r * ch, gx + col * cw + cw - 1, gy + r * ch + ch - 1, fill);
            }
            Theme.right(c.g, c.font, "head", gx - 4, gy + 6, Theme.DIM);
            Theme.right(c.g, c.font, "body", gx - 4, gy + 32, Theme.DIM);
            Theme.right(c.g, c.font, "legs", gx - 4, gy + 62, Theme.DIM);
        }

        @Override public String tooltip(Ctx c) {
            int cw = 10, gx = x + (w - cw * 5) / 2, gy = y + 6;
            int col = (c.mx - gx) / cw, r = (c.my - gy) / 10;
            if (col < 0 || col > 4 || r < 0 || r > 7) return "Where your hits land on their hitbox, as you see them (your left on the left)";
            return heat[r * 5 + col] + " hits here";
        }
    }

    /** Recent swings on their silhouette: green hits, red misses. */
    static final class DotMap extends Widget {
        final List<short[]> dots;

        DotMap(List<short[]> dots) { super(100); this.dots = dots; }

        @Override public void render(Ctx c) {
            Theme.box(c.g, x, y, w, h, Theme.ROW);
            int bw = 32, bh = 78, bx = x + (w - bw) / 2, by = y + (h - bh) / 2, cx = bx + bw / 2;
            c.g.fill(x + 4, by + bh / 2, x + w - 4, by + bh / 2 + 1, Theme.fade(Theme.LINE, 0.9f));
            c.g.fill(cx, y + 3, cx + 1, y + h - 3, Theme.fade(Theme.LINE, 0.9f));
            c.g.fill(bx, by, bx + bw, by + bh, Theme.fade(Theme.CONTROL, 0.35f));
            c.g.outline(bx, by, bw, bh, Theme.fade(0xFFFFFFFF, 0.55f));
            for (int i = dots.size() - 1; i >= 0; i--) {
                short[] d = dots.get(i);
                int px = cx + Math.round(d[0] / 100f * bw / 2), py = by + bh - Math.round(d[1] / 100f * bh);
                px = Math.max(x + 3, Math.min(x + w - 4, px));
                py = Math.max(y + 3, Math.min(y + h - 4, py));
                c.g.fill(px - 1, py - 1, px + 1, py + 1, Theme.fade(d[2] == 1 ? Theme.GOOD : Theme.BAD, 0.85f));
            }
        }
    }

    /** Swings and hit rate for flat, angled and corner views of their box. */
    static final class AngleBars extends Widget {
        static final String[] LABELS = {"Flat", "Angled", "Corner"};
        final int[] ah, as;

        AngleBars(int[] ah, int[] as) { super(46); this.ah = ah; this.as = as; }

        @Override public void render(Ctx c) {
            Theme.box(c.g, x, y, w, h, Theme.ROW);
            for (int i = 0; i < 3; i++) {
                int yy = y + 6 + i * 13;
                Theme.text(c.g, c.font, LABELS[i], x + 6, yy, Theme.DIM);
                int bx = x + 50, bw = Math.max(10, w - 50 - 62);
                Theme.box(c.g, bx, yy + 1, bw, 7, Theme.CONTROL);
                int pctHit = as[i] == 0 ? 0 : ah[i] * 100 / as[i];
                if (as[i] > 0) Theme.box(c.g, bx, yy + 1, Math.max(2, bw * pctHit / 100), 7, pctHit >= 70 ? Theme.GOOD : pctHit >= 50 ? Theme.accentSoft() : Theme.WARN);
                Theme.text(c.g, c.font, as[i] == 0 ? "-" : pctHit + "% of " + as[i], bx + bw + 4, yy, Theme.TEXT);
            }
        }

        @Override public String tooltip(Ctx c) {
            return "Hit rate by how square-on you were to their box: flat 0-12\u00b0, angled 12-30\u00b0, corner 30-45\u00b0";
        }
    }

    /** Hits by distance. */
    static final class Spread extends Widget {
        static final String[] LABELS = {"< 2.0", "2.0-2.5", "2.5-2.8", "2.8-3.0", "3.0+"};
        final int[] hist;

        Spread(int[] hist) { super(76); this.hist = hist; }

        @Override public void render(Ctx c) {
            Theme.box(c.g, x, y, w, h, Theme.ROW);
            int n = Math.max(1, total(hist)), max = 1;
            for (int v : hist) max = Math.max(max, v);
            for (int i = 0; i < 5; i++) {
                int yy = y + 6 + i * 13;
                Theme.text(c.g, c.font, LABELS[i], x + 6, yy, Theme.DIM);
                int bx = x + 56, bw = Math.max(10, w - 56 - 40);
                Theme.box(c.g, bx, yy + 1, bw, 7, Theme.CONTROL);
                int col = i <= 1 ? Theme.WARN : i == 2 ? Theme.accentSoft() : Theme.GOOD;
                if (hist[i] > 0) Theme.box(c.g, bx, yy + 1, Math.max(2, bw * hist[i] / max), 7, col);
                Theme.text(c.g, c.font, hist[i] * 100 / n + "%", bx + bw + 4, yy, Theme.TEXT);
            }
        }
    }

    /** A kit in the "By kit" list; click to open its profile. */
    static final class KitRow extends Widget {
        final String name, detail;
        final Rank.Ladder r;
        final Runnable open;

        KitRow(String name, String detail, Rank.Ladder r, Runnable open) {
            super(22);
            this.name = name; this.detail = detail; this.r = r; this.open = open;
        }

        @Override public void render(Ctx c) {
            Theme.card(c.g, x, y, w, h, hoverColor(c, Theme.ROW, Theme.ROW_HOVER), hover > 0.5f);
            int col = tierColor(r.tier);
            Theme.box(c.g, x + 4, y + 4, 22, 14, Theme.fade(col, 0.3f));
            Theme.centered(c.g, c.font, r.ranked() ? r.tierName() : "?", x + 15, y + 7, r.ranked() ? col : Theme.DIM);
            Theme.text(c.g, c.font, name, x + 30, y + 7, Theme.TEXT);
            Theme.text(c.g, c.font, Theme.fit(c.font, detail, w - 170), x + 100, y + 7, Theme.DIM);
            Theme.right(c.g, c.font, r.ranked() ? r.trText() : r.label(), x + w - 6, y + 7, r.ranked() ? col : Theme.DIM);
        }

        @Override public boolean click(Ctx c, int b) {
            if (b != 0) return false;
            clickSound();
            open.run();
            return true;
        }

        @Override public String tooltip(Ctx c) { return "Open the " + name + " tiers"; }
    }
}
