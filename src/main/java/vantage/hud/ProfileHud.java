package vantage.hud;

import net.minecraft.client.gui.Font;
import vantage.coach.CoachMode;
import vantage.coach.Profile;
import vantage.combat.FightTracker;
import vantage.compat.Gfx;
import vantage.config.BoolOption;
import vantage.config.ChoiceOption;
import vantage.data.FightRecord;
import vantage.data.Store;
import vantage.ui.Theme;
import vantage.ui.pages.ProfilePage;

import java.util.List;

/**
 * The Profile page's overall statistics on screen: your overall PvP tier (LT5 to HT1) and score, how it's
 * moving, each skill's tier, and a few totals, for the same gamemode the Profile page shows.
 */
public final class ProfileHud extends HudModule {
    public static final String[] KITS = {"Same as Profile page", "Gamemode playing now", "All kits"};
    public static final String[] SKILL_VIEW = {"All skills", "Best and weakest", "Off"};
    public static final String[] WHEN = {"Always", "Between fights", "During fights"};

    final ChoiceOption kitOpt = own(new ChoiceOption("hud.profile.kit", "Gamemode",
            "Which fights the stats are from: the gamemode the Profile page shows (it follows what you play), the Coach's gamemode, or all kits", 0, KITS));
    final ChoiceOption skills = own(new ChoiceOption("hud.profile.skills", "Skills",
            "Each skill's tier, only your best and weakest, or none", 0, SKILL_VIEW));
    final BoolOption twoCols = own(new BoolOption("hud.profile.cols", "Two columns", "Skills side by side in two columns, so the panel is shorter", true));
    final BoolOption scores = own(new BoolOption("hud.profile.scores", "Skill scores", "The 0-100 score next to each skill's tier", false));
    final BoolOption totals = own(new BoolOption("hud.profile.totals", "Totals", "Record, accuracy, average reach and CPS", true));
    final BoolOption trend = own(new BoolOption("hud.profile.trend", "Trend", "How your last 10 fights compare with the 10 before them", true));
    final BoolOption header = own(new BoolOption("hud.profile.header", "Header", "\"Profile\" and the gamemode at the top", true));
    final ChoiceOption when = own(new ChoiceOption("hud.profile.when", "Show", "When the panel is on screen", 0, WHEN));

    private static final int ROW = 10, PAD = 6;
    private static final int[] SAMPLE = {74, 81, 77, 63, 52, 88, 59, 46, 70, 66, 83, 72, 61};

    /** The numbers drawn, worked out from the saved fights about once a second (not every frame). */
    private static final class Data {
        String kit;
        int fights, overall = -1, recent = -1, before = -1;
        int[] sc = new int[0];
        String record = "-", acc = "-", reach = "-", cps = "-";
    }

    private Data data;
    private long dataAt;
    private String dataKey = "";

    ProfileHud() {
        super("profile", "Profile stats", "Your overall PvP tier, skill tiers and totals from the Profile page", false, 2, -6, 30, true, 0);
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
            default -> ProfilePage.shownKit();
        };
    }

    private Data data(boolean p) {
        if (p) return sample();
        CoachMode kit = kit();
        List<FightRecord> all = Store.fights();
        String key = (kit == null ? "all" : kit.name()) + ":" + all.size() + ":" + (all.isEmpty() ? 0 : all.get(0).start);
        long now = System.currentTimeMillis();
        if (data != null && key.equals(dataKey) && now - dataAt < 5000) return data;
        dataKey = key;
        dataAt = now;
        Data d = new Data();
        d.kit = kit == null ? "All kits" : kit.label;
        List<FightRecord> fights = Profile.recent(kit);
        d.fights = fights.size();
        if (!fights.isEmpty()) {
            Profile.Sums s = Profile.sum(fights, 0, fights.size());
            d.sc = s.scores();
            d.overall = Profile.overall(d.sc);
            d.recent = Profile.sum(fights, 0, 10).overall();
            Profile.Sums old = Profile.sum(fights, 10, 20);
            d.before = old.fights > 0 ? old.overall() : -1;
            d.record = s.wins + "W " + s.losses + "L";
            d.acc = Theme.pct(s.hits, s.swings);
            d.reach = s.hits == 0 ? "-" : String.format("%.2f", s.reach());
            d.cps = s.cps() <= 0 ? "-" : String.format("%.1f", s.cps());
        }
        data = d;
        return d;
    }

    private static Data sample() {
        Data d = new Data();
        d.kit = "Sword";
        d.fights = 42;
        d.sc = SAMPLE;
        d.overall = Profile.overall(SAMPLE);
        d.recent = d.overall + 2;
        d.before = d.overall - 3;
        d.record = "27W 15L";
        d.acc = "68%";
        d.reach = "2.87";
        d.cps = "9.4";
        return d;
    }

    // ------------------------------------------------------------------ layout

    private int nameW(Font f) {
        int w = 0;
        for (String s : Profile.SKILLS) w = Math.max(w, Theme.width(f, s));
        return w;
    }

    private int colW(Font f) {
        return nameW(f) + 6 + Theme.width(f, "HT1") + (scores.on() ? 4 + Theme.width(f, "100") : 0);
    }

    private boolean twoColumns() { return twoCols.on() && skills.i() == 0; }

    @Override public int width(Font f) {
        int cols = twoColumns() ? 2 : 1;
        int skillsW = PAD * 2 + cols * colW(f) + (cols - 1) * 10;
        int topW = PAD * 2 + 24 + 6 + Theme.width(f, "Overall 100/100  ▲ 99");
        int bestW = skills.i() == 1 ? PAD * 2 + Theme.width(f, "Weakest ") + nameW(f) + 6 + Theme.width(f, "HT1") : 0;
        return Math.max(Math.max(skillsW, topW), Math.max(bestW, 130));
    }

    private int skillRows(Data d) {
        if (d.fights == 0) return 0;
        return switch (skills.i()) {
            case 0 -> twoColumns() ? (Profile.SKILLS.length + 1) / 2 : Profile.SKILLS.length;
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
        var screen = vantage.compat.Mc.screen();
        boolean p = screen instanceof HudEditorScreen || screen instanceof vantage.ui.MenuScreen;
        return height(f, p);
    }

    // ------------------------------------------------------------------ drawing

    @Override public void draw(Gfx g, Font f, boolean p) {
        Data d = data(p);
        int w = width(f), h = height(f, p);
        panel(g, w, h, true);
        if (header.on()) {
            text(g, f, "Profile", PAD, 5, Theme.TEXT);
            right(g, f, Theme.fit(f, d.kit, w - 56), w - PAD, 5, Theme.DIM);
            g.fill(1, 16, w - 1, 17, Theme.LINE);
        }
        int y = top();
        if (d.fights == 0) {
            text(g, f, Theme.fit(f, "No " + (d.kit.equals("All kits") ? "" : d.kit + " ") + "fights yet", w - PAD * 2), PAD, y + 1, Theme.DIM);
            return;
        }

        // the overall tier, big, with the score and trend beside it
        int col = ProfilePage.gradeColor(d.overall);
        Theme.box(g, PAD, y + 1, 24, 22, Theme.fade(col, 0.3f));
        centered(g, f, Profile.tier(d.overall), PAD + 12, y + 8, col);
        int tx = PAD + 30;
        text(g, f, "Overall", tx, y + 3, Theme.LABEL);
        String score = d.overall < 0 ? "-" : d.overall + "/100";
        int sx = tx + Theme.width(f, "Overall ");
        text(g, f, score, sx, y + 3, Theme.TEXT);
        if (trend.on() && d.recent >= 0 && d.before >= 0) {
            int diff = d.recent - d.before;
            String t = diff >= 3 ? "▲ " + diff : diff <= -3 ? "▼ " + (-diff) : "•";
            int tc = diff >= 3 ? Theme.GOOD : diff <= -3 ? Theme.BAD : Theme.DIM;
            text(g, f, t, sx + Theme.width(f, score + " "), y + 3, tc);
        }
        text(g, f, d.fights + (d.fights == 1 ? " fight" : " fights"), tx, y + 14, Theme.DIM);
        y += 26;

        // skills
        int[] sc = d.sc;
        int rows = skillRows(d);
        if (rows > 0) {
            g.fill(PAD, y + 1, w - PAD, y + 2, Theme.LINE);
            y += 4;
            if (skills.i() == 1) {
                int lo = -1, hi = -1;
                for (int i = 0; i < sc.length - 1; i++) {   // Wins stays out of best/weakest, like the coach
                    if (sc[i] < 0) continue;
                    if (lo < 0 || sc[i] < sc[lo]) lo = i;
                    if (hi < 0 || sc[i] > sc[hi]) hi = i;
                }
                int lw = Theme.width(f, "Weakest ");
                text(g, f, "Best", PAD, y, Theme.DIM);
                if (hi >= 0) skill(g, f, hi, sc[hi], PAD + lw, y, w - PAD);
                text(g, f, "Weakest", PAD, y + ROW, Theme.DIM);
                if (lo >= 0) skill(g, f, lo, sc[lo], PAD + lw, y + ROW, w - PAD);
            } else {
                int n = Profile.SKILLS.length, cw = colW(f);
                for (int i = 0; i < n; i++) {
                    int c = twoColumns() ? i / rows : 0, r = twoColumns() ? i % rows : i;
                    int x0 = PAD + c * (cw + 10);
                    skill(g, f, i, i < sc.length ? sc[i] : -1, x0, y + r * ROW, x0 + cw);
                }
            }
            y += rows * ROW;
        }

        // totals, two by two
        if (totals.on()) {
            g.fill(PAD, y + 2, w - PAD, y + 3, Theme.LINE);
            y += 5;
            int half = (w - PAD * 2 - 10) / 2, x2 = PAD + half + 10;
            stat(g, f, "Record", d.record, PAD, y, PAD + half);
            stat(g, f, "Acc", d.acc, x2, y, w - PAD);
            stat(g, f, "Reach", d.reach, PAD, y + ROW, PAD + half);
            stat(g, f, "CPS", d.cps, x2, y + ROW, w - PAD);
        }
    }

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

    private void stat(Gfx g, Font f, String label, String value, int x, int y, int rightX) {
        text(g, f, label, x, y, Theme.DIM);
        right(g, f, Theme.fit(f, value, rightX - x - Theme.width(f, label) - 4), rightX, y, Theme.TEXT);
    }
}
