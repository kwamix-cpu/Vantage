package vantage.hud;

import net.minecraft.client.gui.Font;
import vantage.coach.CoachMode;
import vantage.coach.Profile;
import vantage.coach.Rank;
import vantage.combat.FightTracker;
import vantage.compat.Gfx;
import vantage.config.BoolOption;
import vantage.config.ChoiceOption;
import vantage.ui.Theme;
import vantage.ui.pages.ProfilePage;

import java.util.ArrayList;
import java.util.List;

/**
 * The Profile page's overall statistics on screen: your rank (LT5 to HT1) with its rank points and the last fight's
 * gain or loss, each skill's tier, and a few totals, for the same gamemode the Profile page shows.
 */
public final class ProfileHud extends HudModule {
    public static final String[] KITS = {"Kit you're playing", "Coach's gamemode", "All kits"};
    public static final String[] SKILL_VIEW = {"All skills", "Best and weakest", "Off"};
    public static final String[] WHEN = {"Always", "Between fights", "During fights"};

    final ChoiceOption kitOpt = own(new ChoiceOption("hud.profile.kit", "Gamemode",
            "Which fights the stats are from: the kit you're playing (what your inventory looks like), the Coach's gamemode, or all kits. Viewing another kit on the Tier Ranking page never changes it", 0, KITS));
    final ChoiceOption skills = own(new ChoiceOption("hud.profile.skills", "Skills",
            "Each skill's tier, only your best and weakest, or none", 0, SKILL_VIEW));
    final BoolOption twoCols = own(new BoolOption("hud.profile.cols", "Two columns", "Skills side by side in two columns, so the panel is shorter", true));
    final BoolOption scores = own(new BoolOption("hud.profile.scores", "Skill scores", "The 0-100 score next to each skill's tier", false));
    final BoolOption totals = own(new BoolOption("hud.profile.totals", "Totals", "Record, win rate, hit accuracy and average reach", true));
    final BoolOption trend = own(new BoolOption("hud.profile.trend", "Last fight's points", "The rank rating (RR) your last fight gave or took, like +15", true));
    final BoolOption header = own(new BoolOption("hud.profile.header", "Header", "\"Tier Ranking\" and the gamemode at the top", true));
    final ChoiceOption when = own(new ChoiceOption("hud.profile.when", "Show", "When the panel is on screen", 0, WHEN));

    private static final int ROW = 10, PAD = 6;
    private static final int[] SAMPLE = new int[Profile.SKILLS.length];
    static {
        java.util.Arrays.fill(SAMPLE, -1);
        System.arraycopy(new int[]{74, 81, 77, 63, 52, 88, 59, 46, 70, 66, 83, 72}, 0, SAMPLE, 0, 12);
        SAMPLE[Profile.DAMAGE] = 61;
        for (int i = Profile.TRACKING; i < SAMPLE.length; i++) SAMPLE[i] = 48 + (i * 37) % 45;
    }

    /** The numbers drawn, worked out from the saved fights about once a second (not every frame). */
    private static final class Data {
        String kit;
        /** The newest fight in this kit, so the last rank change only shows when it was that fight's. */
        long newest;
        int fights, overall = -1, recent = -1, before = -1, best = -1, weakest = -1;
        int[] sc = new int[0];
        int[] show;   // skill indexes for the kit; null = all
        String record = "-", winRate = "-", acc = "-", reach = "-", cps = "-";
        /** The four totals, label then value: Record, then the kit's own numbers, then accuracy, reach and CPS. */
        String[] cells() {
            List<String> c = new ArrayList<>(List.of("Record", record, "Win rate", winRate));
            for (int i = 0; i + 1 < kitTotals.size() && c.size() < 8; i += 2) { c.add(short_(kitTotals.get(i))); c.add(kitTotals.get(i + 1)); }
            String[] rest = sword ? new String[]{"Hit acc", acc, "Reach", reach, "CPS", cps} : new String[0];
            for (int i = 0; i < rest.length && c.size() < 8; i++) c.add(rest[i]);
            while (c.size() < 8) c.add("");
            return c.toArray(new String[0]);
        }
        List<String> kitTotals = List.of();
        boolean sword = true;
        Rank.Ladder rank = new Rank.Ladder();

        int[] shown() { return show != null ? show : Profile.visible(null); }

        /** All kits: each kit's own tier, shown instead of skills (1.3.3-beta.14). Empty for one kit. */
        List<Profile.KitTier> kits = List.of();

        int rowCount() { return kits.isEmpty() ? shown().length : kits.size(); }
    }

    private Data data;
    private Profile.Snapshot dataFrom;
    private int dataRank;

    ProfileHud() {
        super("profile", "Tier Ranking", "Your rank and rank rating (RR), kit ranks, skill tiers and totals from the Tier Ranking page", false, 2, -6, 30, true, 0);
    }

    @Override public Theme.Icon icon() { return Theme.Icon.PEOPLE; }

    @Override public boolean active() {
        return switch (when.i()) {
            case 1 -> !FightTracker.active();
            case 2 -> FightTracker.active();
            default -> true;
        };
    }

    // ------------------------------------------------------------------ data

    private CoachMode kit() {
        return switch (kitOpt.i()) {
            case 1 -> CoachMode.current();
            case 2 -> null;
            default -> {
                // the kit you're playing: what your kit looks like when auto-detect is on, else the Coach's mode
                yield vantage.coach.ModeDetect.playing();
            }
        };
    }

    private Data data(boolean p) {
        if (p) return SAMPLE_DATA != null ? SAMPLE_DATA : (SAMPLE_DATA = sample());
        // the same numbers as the Profile page: one shared snapshot, redone whenever a fight is saved
        Profile.Snapshot snap = Profile.snapshot(kit());
        int rr = Rank.revision();
        if (data != null && snap == dataFrom && rr == dataRank) return data;
        dataFrom = snap;
        dataRank = rr;
        Data d = new Data();
        d.rank = Rank.of(snap.kit);
        java.util.List<vantage.data.FightRecord> fs = vantage.coach.Profile.fights(snap.kit);
        d.newest = fs.isEmpty() ? 0 : fs.get(0).start;
        d.kit = snap.kitName();
        d.show = Profile.visible(snap.kit);
        d.fights = snap.count();
        if (d.fights > 0) {
            Profile.Sums s = snap.all;
            d.sc = snap.sc;
            d.overall = snap.overall;
            d.recent = snap.recentOverall;
            d.before = snap.beforeOverall;
            d.best = snap.best;
            d.weakest = snap.weakest;
            d.kits = snap.kits;
            d.record = s.wins + "W " + s.losses + "L";
            d.winRate = s.wins + s.losses == 0 ? "-" : Theme.pct(s.wins, s.wins + s.losses);
            d.acc = Theme.pct(s.hits, s.swings);
            d.reach = s.hits == 0 ? "-" : String.format("%.2f", s.reach());
            d.cps = s.cps() <= 0 ? "-" : String.format("%.1f", s.cps());
            d.kitTotals = Profile.kitTotals(snap.kit, s);
            d.sword = Profile.swordNumbers(snap.kit);
        }
        data = d;
        return d;
    }

    private static Data SAMPLE_DATA;

    private static Data sample() {
        Data d = new Data();
        d.kit = "Sword";
        d.show = Profile.visible(CoachMode.SWORD);
        d.fights = 42;
        d.sc = SAMPLE;
        d.overall = Profile.overall(SAMPLE, CoachMode.SWORD);
        d.recent = d.overall + 2;
        d.before = d.overall - 3;
        d.best = 5;
        d.weakest = 7;
        d.record = "27W 15L";
        d.winRate = "64%";
        d.acc = "68%";
        d.reach = "2.87";
        d.cps = "9.4";
        d.rank = Rank.sample();
        return d;
    }

    // ------------------------------------------------------------------ layout

    private int nameW(Font f) {
        int w = 0;
        for (String s : Profile.SKILLS) w = Math.max(w, Theme.width(f, s));
        for (CoachMode m : CoachMode.values()) w = Math.max(w, Theme.width(f, ProfilePage.shortKit(m)));
        return w;
    }

    private int colW(Font f) {
        return nameW(f) + 6 + Theme.width(f, "MT1") + (scores.on() ? 4 + Theme.width(f, "100") : 0);
    }

    private boolean twoColumns() { return twoCols.on() && skills.i() == 0; }

    // width() measures many strings; it is asked several times a frame, so keep it until the numbers or options change
    private Data wData;
    private int wKey = Integer.MIN_VALUE, wVal;
    private long wAt;

    @Override public int width(Font f) {
        Data dd = data(preview());
        int key = (skills.i() * 31 + (twoCols.on() ? 7 : 0) + (scores.on() ? 13 : 0) + (totals.on() ? 17 : 0)) ^ System.identityHashCode(f);
        long now = System.currentTimeMillis();
        if (dd == wData && key == wKey && now - wAt < 1000) return wVal;
        wVal = measure(f, dd);
        wData = dd; wKey = key; wAt = now;
        return wVal;
    }

    private int measure(Font f, Data dd) {
        int cols = twoColumns() ? 2 : 1;
        int skillsW = PAD * 2 + cols * colW(f) + (cols - 1) * 10;
        int topW = PAD * 2 + 24 + 6 + Math.max(Theme.width(f, head(dd) + " Placements 10/10  +30"), Theme.width(f, "300 fights · Skill HT1"));
        int bestW = skills.i() == 1 ? PAD * 2 + Theme.width(f, "Weakest ") + nameW(f) + 6 + Theme.width(f, "MT1") : 0;
        int totalsW = 0;
        if (totals.on()) {
            // each half of the totals fits its label and its whole value, so "151W 11L" never runs into "Acc"
            String[] c = dd.cells();
            int left = Math.max(Theme.width(f, c[0]) + 6 + Theme.width(f, c[1]), Theme.width(f, c[4]) + 6 + Theme.width(f, c[5]));
            int right = Math.max(Theme.width(f, c[2]) + 6 + Theme.width(f, c[3]), Theme.width(f, c[6]) + 6 + Theme.width(f, c[7]));
            totalsW = PAD * 2 + 10 + 2 * Math.max(left, right);
        }
        return Math.max(Math.max(Math.max(skillsW, topW), Math.max(bestW, 130)), totalsW);
    }

    private static boolean preview() {
        var screen = vantage.compat.Mc.screen();
        return screen instanceof HudEditorScreen || screen instanceof vantage.ui.MenuScreen;
    }

    private int skillRows(Data d) {
        if (d.fights == 0) return 0;
        return switch (skills.i()) {
            case 0 -> twoColumns() ? (d.rowCount() + 1) / 2 : d.rowCount();
            case 1 -> 2;
            default -> 0;
        };
    }

    private int top() { return header.on() ? 20 : 5; }

    private int height(Font f, boolean p) {
        Data d = data(p);
        if (d.fights == 0) return top() + ROW + 4;
        int h = top() + 26;                         // the overall badge
        int rows = skillRows(d);
        if (rows > 0) h += 4 + rows * ROW;
        if (totals.on()) h += 5 + 2 * ROW;
        return h + 3;
    }

    @Override public int height(Font f) {
        return height(f, preview());
    }

    // ------------------------------------------------------------------ drawing

    @Override public void draw(Gfx g, Font f, boolean p) {
        Data d = data(p);
        int w = width(f), h = height(f, p);
        panel(g, w, h, true);
        if (header.on()) {
            text(g, f, "Tier Ranking", PAD, 5, Theme.TEXT);
            right(g, f, Theme.fit(f, d.kit, w - 56), w - PAD, 5, Theme.DIM);
            g.fill(1, 16, w - 1, 17, Theme.LINE);
        }
        int y = top();
        if (d.fights == 0) {
            text(g, f, Theme.fit(f, "No " + (d.kit.equals("All kits") ? "" : d.kit + " ") + "fights yet", w - PAD * 2), PAD, y + 1, Theme.DIM);
            return;
        }

        // the rank, big, with its points and the last fight's gain or loss beside it (1.3.5)
        Rank.Ladder rk = d.rank;
        int col = ProfilePage.tierColor(rk.tier);
        Theme.box(g, PAD, y + 1, 24, 22, Theme.fade(col, 0.3f));
        centered(g, f, rk.ranked() ? rk.tierName() : "?", PAD + 12, y + 8, rk.ranked() ? col : Theme.DIM);
        int tx = PAD + 30;
        String head = head(d);
        text(g, f, head, tx, y + 3, Theme.LABEL);
        String pts = rk.ranked() ? rk.trText() : rk.label();
        int sx = tx + Theme.width(f, head + " ");
        text(g, f, pts, sx, y + 3, Theme.TEXT);
        Rank.Change last = rk.last();
        // only the newest fight's change: a fight that wasn't ranked (no result) must not keep showing the one before
        if (trend.on() && rk.ranked() && last != null && last.placement == 0 && last.start == d.newest) {
            text(g, f, Rank.signed(last.delta), sx + Theme.width(f, pts + " "), y + 3,
                    last.delta > 0 ? Theme.GOOD : last.delta < 0 ? Theme.BAD : Theme.DIM);
        }
        text(g, f, d.fights + (d.fights == 1 ? " fight" : " fights") + (d.overall < 0 ? "" : " · Skill " + Profile.tier(d.overall)), tx, y + 13, Theme.DIM);
        // rank points (or placements played) as a thin bar
        int bw = w - PAD - tx, fill = rk.fill();
        g.fill(tx, y + 22, tx + bw, y + 24, Theme.CONTROL);
        if (fill > 0) g.fill(tx, y + 22, tx + Math.max(1, bw * fill / 100), y + 24, rk.ranked() ? col : Theme.DIM);
        y += 26;

        // skills
        int[] sc = d.sc;
        int rows = skillRows(d);
        if (rows > 0) {
            g.fill(PAD, y + 1, w - PAD, y + 2, Theme.LINE);
            y += 4;
            if (!d.kits.isEmpty()) {
                // All kits: each kit's own tier, or the best and weakest kit
                List<Profile.KitTier> ks = d.kits;
                if (skills.i() == 1) {
                    Profile.KitTier hi = ks.get(0), lo = ks.get(0);
                    for (Profile.KitTier t : ks) {
                        int o = Rank.order(Rank.of(t.kit));
                        if (o > Rank.order(Rank.of(hi.kit))) hi = t;
                        if (o < Rank.order(Rank.of(lo.kit))) lo = t;
                    }
                    int lw = Theme.width(f, "Weakest ");
                    text(g, f, "Best", PAD, y, Theme.DIM);
                    kitRow(g, f, hi, PAD + lw, y, w - PAD);
                    text(g, f, "Weakest", PAD, y + ROW, Theme.DIM);
                    kitRow(g, f, lo, PAD + lw, y + ROW, w - PAD);
                } else {
                    int cw = colW(f);
                    for (int i = 0; i < ks.size(); i++) {
                        int c = twoColumns() ? i / rows : 0, r = twoColumns() ? i % rows : i;
                        int x0 = PAD + c * (cw + 10);
                        kitRow(g, f, ks.get(i), x0, y + r * ROW, x0 + cw);
                    }
                }
            } else if (skills.i() == 1) {
                int lo = d.weakest, hi = d.best;   // the same picks as the coach's after-fight line
                int lw = Theme.width(f, "Weakest ");
                text(g, f, "Best", PAD, y, Theme.DIM);
                if (hi >= 0) skill(g, f, hi, sc[hi], PAD + lw, y, w - PAD);
                text(g, f, "Weakest", PAD, y + ROW, Theme.DIM);
                if (lo >= 0) skill(g, f, lo, sc[lo], PAD + lw, y + ROW, w - PAD);
            } else {
                int[] shown = d.shown();
                int n = shown.length, cw = colW(f);
                for (int i = 0; i < n; i++) {
                    int c = twoColumns() ? i / rows : 0, r = twoColumns() ? i % rows : i;
                    int x0 = PAD + c * (cw + 10);
                    int k = shown[i];
                    skill(g, f, k, k < sc.length ? sc[k] : -1, x0, y + r * ROW, x0 + cw);
                }
            }
            y += rows * ROW;
        }

        // totals, two by two
        if (totals.on()) {
            g.fill(PAD, y + 2, w - PAD, y + 3, Theme.LINE);
            y += 5;
            int half = (w - PAD * 2 - 10) / 2, x2 = PAD + half + 10;
            String[] c = d.cells();
            stat(g, f, c[0], c[1], PAD, y, PAD + half);
            stat(g, f, c[2], c[3], x2, y, w - PAD);
            stat(g, f, c[4], c[5], PAD, y + ROW, PAD + half);
            stat(g, f, c[6], c[7], x2, y + ROW, w - PAD);
        }
    }

    /** One kit: its name, then its rank (and rank points) at the right edge. */
    private void kitRow(Gfx g, Font f, Profile.KitTier t, int x, int y, int rightX) {
        Rank.Ladder r = Rank.of(t.kit);
        int col = ProfilePage.tierColor(r.tier);
        text(g, f, ProfilePage.shortKit(t.kit), x, y, Theme.LABEL);
        if (scores.on()) {
            right(g, f, r.ranked() ? String.valueOf(r.rr) : "", rightX, y, Theme.DIM);
            rightX -= Theme.width(f, "100") + 4;
        }
        right(g, f, r.ranked() ? r.tierName() : r.placed + "/" + Rank.PLACEMENTS, rightX, y, r.ranked() ? col : Theme.DIM);
    }

    /** "Overall Rank" on All kits, else the kit's ("Sword Rank"). */
    private static String head(Data d) { return d.kit.equals("All kits") ? "Overall Rank" : d.kit + " Rank"; }

    /** One skill: its name, then its tier (and score) at the right edge. */
    private void skill(Gfx g, Font f, int i, int score, int x, int y, int rightX) {
        int col = ProfilePage.gradeColor(score);
        text(g, f, Profile.SKILLS[i], x, y, Theme.LABEL);
        if (scores.on()) {
            right(g, f, score < 0 ? "" : String.valueOf(score), rightX, y, Theme.DIM);
            rightX -= Theme.width(f, "100") + 4;
        }
        right(g, f, Profile.tier(score), rightX, y, col);
    }

    /** Shorter labels for the HUD's narrow cells. */
    private static String short_(String label) {
        return switch (label) {
            case "Crystals placed / broken" -> "Crystals";
            case "Place to break" -> "Speed";
            case "Pops dealt / taken" -> "Pops";
            case "Anchors / charges" -> "Anchors";
            case "Shield blocks" -> "Blocks";
            case "Lowest armour" -> "Armour";
            case "Bow and rod hits" -> "Bow/rod";
            case "Utility landed" -> "Utility";
            default -> label;
        };
    }

    private void stat(Gfx g, Font f, String label, String value, int x, int y, int rightX) {
        text(g, f, label, x, y, Theme.DIM);
        right(g, f, Theme.fit(f, value, rightX - x - Theme.width(f, label) - 4), rightX, y, Theme.TEXT);
    }
}
