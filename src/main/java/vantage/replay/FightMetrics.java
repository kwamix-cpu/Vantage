package vantage.replay;

import net.minecraft.client.gui.Font;
import vantage.combat.HitQuality;
import vantage.data.FightRecord;
import vantage.ui.Theme;
import vantage.compat.Gfx;

import java.util.ArrayList;
import java.util.List;

/**
 * The replay's "fight metrics" panel and event log: everything worked out once from the saved fight
 * (accuracy, hit registration, reach spread, where your hits landed, jump resets, sprint hits, damage),
 * drawn as small cards down the right side. Nothing is made up: a card whose numbers the fight doesn't
 * have (an older save, no swings) is left out.
 */
final class FightMetrics {
    static final int W = 150;

    record Event(long at, String text, int color) {}

    private final FightRecord f;
    private final List<Event> events = new ArrayList<>();
    /** Hits landed per reach bin, 2.0 to 3.6 blocks in steps of 0.2 (the last bin takes anything longer). */
    private final int[] reachBins = new int[8];
    private int reachN;

    FightMetrics(FightRecord f) {
        this.f = f;
        if (f.et == null || f.ek == null) return;
        int combo = 0;
        long comboAt = 0;
        for (int i = 0; i < f.et.length && i < f.ek.length; i++) {
            int k = f.ek[i];
            long t = f.et[i];
            if (k == 0) {
                combo++;
                comboAt = t;
                float reach = f.er != null && i < f.er.length ? f.er[i] : -1;
                HitQuality q = f.eq != null && i < f.eq.length ? HitQuality.byCode(f.eq[i]) : HitQuality.NORMAL;
                events.add(new Event(t, "Hit" + (reach > 0 ? " " + Theme.fixed(reach, 2) : "") + " " + q.label.toLowerCase(), q.color()));
                if (reach > 0) {
                    reachBins[Math.max(0, Math.min(7, (int) Math.floor((reach - 2.0) / 0.2)))]++;
                    reachN++;
                }
            } else {
                if (k == 1) {
                    if (combo >= 3) events.add(new Event(comboAt, combo + "-hit combo", Theme.accentSoft()));
                    combo = 0;
                    events.add(new Event(t, "Hit taken", Theme.BAD));
                } else if (k == 3) events.add(new Event(t, "Jump reset", Theme.GOOD));
                else if (k == 4) events.add(new Event(t, "Late reset", Theme.WARN));
            }
        }
        if (combo >= 3) events.add(new Event(comboAt, combo + "-hit combo", Theme.accentSoft()));
        events.sort(java.util.Comparator.comparingLong(Event::at));
    }

    /** Up to n events at or before the playhead, oldest first. */
    List<Event> recent(double playhead, int n) {
        int end = 0;
        while (end < events.size() && events.get(end).at() <= playhead) end++;
        return events.subList(Math.max(0, end - n), end);
    }

    // ------------------------------------------------------------------ drawing

    private interface Card { int height(); void draw(Gfx g, Font font, int x, int y, int w); }

    private List<Card> cards() {
        List<Card> out = new ArrayList<>();
        if (f.swings > 0) out.add(bar("Accuracy", Theme.pct(f.hitsDealt, f.swings), f.hitsDealt / (float) f.swings,
                f.hitsDealt + " of " + f.swings + " swings landed"));
        int reg = f.regOk + f.regFail;
        if (reg > 0) out.add(bar("Hit registration", Theme.pct(f.regOk, reg), f.regOk / (float) reg,
                f.regFail == 0 ? "every hit counted" : f.regFail + (f.regFail == 1 ? " hit" : " hits") + " didn't count"));
        if (reachN > 0) out.add(new Card() {
            public int height() { return 52; }

            public void draw(Gfx g, Font font, int x, int y, int w) {
                title(g, font, x, y, w, "Reach spread", "avg " + Theme.fixed(f.reachAvg, 2));
                int max = 1;
                for (int b : reachBins) max = Math.max(max, b);
                int bw = (w - 16 - 7 * 2) / 8, by = y + 42;
                for (int i = 0; i < 8; i++) {
                    int bh = Math.max(1, Math.round(22f * reachBins[i] / max));
                    int bx = x + 8 + i * (bw + 2);
                    int col = Theme.mix(Theme.accent(), Theme.accent2(), i / 7f);
                    g.fill(bx, by - bh, bx + bw, by, reachBins[i] == 0 ? 0x30FFFFFF : col);
                    if (reachBins[i] > 0) g.fill(bx, by - bh, bx + bw, by - bh + 1, Theme.lighten(col));
                }
                Theme.small(g, font, "2.0", x + 8, by + 2, Theme.DIM);
                Theme.small(g, font, "3.6+", x + w - 8 - Math.round(Theme.width(font, "3.6+") * 0.75f), by + 2, Theme.DIM);
            }
        });
        int aimN = f.aim == null ? 0 : f.aim[0] + f.aim[1] + f.aim[2] + f.aim[3];
        if (aimN > 0) out.add(new Card() {
            public int height() { return 52; }

            public void draw(Gfx g, Font font, int x, int y, int w) {
                title(g, font, x, y, w, "Hits landed", Theme.pct(f.aim[0], aimN) + " centre");
                String[] names = {"Centre", "Edge", "High", "Low"};
                int[] cols = {Theme.GOOD, Theme.accentSoft(), Theme.WARN, Theme.WARN};
                for (int i = 0; i < 4; i++) {
                    int ry = y + 16 + i * 9;
                    Theme.small(g, font, names[i], x + 8, ry, Theme.LABEL);
                    int bx = x + 42, bw = w - 42 - 30;
                    Theme.pill(g, bx, ry + 1, bw, 4, 0x30FFFFFF);
                    Theme.pill(g, bx, ry + 1, Math.max(4, Math.round(bw * f.aim[i] / (float) aimN)), 4, cols[i]);
                    Theme.small(g, font, Theme.pct(f.aim[i], aimN), x + w - 26, ry, Theme.TEXT);
                }
            }
        });
        if (f.resetsTried > 0 || f.hitsDealt > 0) out.add(new Card() {
            public int height() { return 36; }

            public void draw(Gfx g, Font font, int x, int y, int w) {
                // a dial for jump resets (like the mockup's footwork gauge), the numbers beside it
                float resets = f.resetsTried == 0 ? -1 : f.resetsOk / (float) f.resetsTried;
                gauge(g, x + 8, y + 9, 12, resets);
                String rv = resets < 0 ? "-" : Theme.pct(f.resetsOk, f.resetsTried);
                g.text(font, rv, x + 20 - Theme.width(font, rv) / 2, y + 26, resets < 0 ? Theme.DIM : Theme.TEXT, true);
                int tx = x + 40;
                line(g, font, tx, y + 7, x + w - 6, "Jump resets", f.resetsTried == 0 ? "none" : f.resetsOk + "/" + f.resetsTried);
                line(g, font, tx, y + 19, x + w - 6, "Sprint hits", f.hitsDealt == 0 ? "-" : Theme.pct(f.sprints, f.hitsDealt));
            }
        });
        if (f.hitsDealt > 0 || f.taken > 0) out.add(new Card() {
            public int height() { return 54; }

            public void draw(Gfx g, Font font, int x, int y, int w) {
                line(g, font, x + 6, y + 5, x + w - 6, "Best combo", String.valueOf(f.bestCombo));
                line(g, font, x + 6, y + 17, x + w - 6, "Crits", String.valueOf(f.crits));
                String dealt = f.dmgHits > 0 ? Theme.fixed(f.damageDealt / 2, 1) : String.valueOf(f.hitsDealt);
                String took = f.damageTaken > 0 ? Theme.fixed(f.damageTaken / 2, 1) : String.valueOf(f.taken);
                line(g, font, x + 6, y + 29, x + w - 6, f.dmgHits > 0 ? "Hearts dealt" : "Hits dealt", dealt);
                line(g, font, x + 6, y + 41, x + w - 6, f.damageTaken > 0 ? "Hearts taken" : "Hits taken", took);
            }
        });
        return out;
    }

    void draw(Gfx g, Font font, int x, int y, int maxH) {
        List<Card> cards = cards();
        if (cards.isEmpty()) return;
        int h = 18, shown = 0;
        for (Card c : cards) {
            if (h + c.height() + 4 > maxH) break;
            h += c.height() + 4;
            shown++;
        }
        if (shown == 0) return;
        Theme.overlay(g, x, y, W, h + 2);
        Theme.gradientPill(g, x + 6, y + 6, 3, 8, Theme.accent(), Theme.accent2());
        g.text(font, "FIGHT METRICS", x + 13, y + 6, Theme.TEXT, true);
        Theme.small(g, font, "T hides", x + W - 6 - Math.round(Theme.width(font, "T hides") * Theme.smallScale(g)), y + 7, Theme.DIM);
        int cy = y + 18;
        for (int i = 0; i < shown; i++) {
            Card c = cards.get(i);
            Theme.card(g, x + 4, cy, W - 8, c.height(), 0x18FFFFFF, false);
            c.draw(g, font, x + 4, cy, W - 8);
            cy += c.height() + 4;
        }
    }

    private static void title(Gfx g, Font font, int x, int y, int w, String t, String right) {
        g.text(font, t, x + 6, y + 5, Theme.LABEL, true);
        if (right != null) g.text(font, right, x + w - 6 - Theme.width(font, right), y + 5, Theme.accentSoft(), true);
    }

    private static Card bar(String name, String value, float frac, String note) {
        return new Card() {
            public int height() { return 34; }

            public void draw(Gfx g, Font font, int x, int y, int w) {
                title(g, font, x, y, w, name, value);
                Theme.pill(g, x + 6, y + 17, w - 12, 4, 0x30FFFFFF);
                Theme.gradientPill(g, x + 6, y + 17, Math.max(4, Math.round((w - 12) * frac)), 4, Theme.accent(), Theme.mix(Theme.accent(), Theme.accent2(), frac));
                Theme.small(g, font, note, x + 6, y + 24, Theme.DIM);
            }
        };
    }

    /** A half-ring dial (like the mockup's footwork gauge), lit from the left by frac; empty when frac is below 0. */
    private static void gauge(Gfx g, int x, int y, int r, float frac) {
        int cx = x + r, cy = y + r;
        for (int a = 0; a <= 180; a += 5) {
            double rad = Math.toRadians(180 + a);
            int px = cx + (int) Math.round(Math.cos(rad) * r), py = cy + (int) Math.round(Math.sin(rad) * r);
            boolean lit = frac >= 0 && a <= frac * 180;
            g.fill(px - 1, py - 1, px + 1, py + 1, lit ? Theme.mix(Theme.accent(), Theme.accent2(), a / 180f) : 0x30FFFFFF);
        }
        if (frac >= 0) {
            // the needle
            double rad = Math.toRadians(180 + frac * 180);
            for (int i = 0; i < r - 3; i++) {
                int px = cx + (int) Math.round(Math.cos(rad) * i), py = cy + (int) Math.round(Math.sin(rad) * i);
                g.fill(px, py, px + 1, py + 1, 0xFFFFFFFF);
            }
        }
    }

    /** A label on the left and its value on the right of one line. */
    private static void line(Gfx g, Font font, int x, int y, int right, String label, String value) {
        g.text(font, label, x, y, Theme.LABEL, true);
        g.text(font, value, right - Theme.width(font, value), y, Theme.TEXT, true);
    }
}
