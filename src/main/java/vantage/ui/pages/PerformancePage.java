package vantage.ui.pages;

import vantage.combat.BetterHitReg;
import vantage.combat.HitReg;
import vantage.config.Option;
import vantage.config.Prefs;
import vantage.data.FightRecord;
import vantage.data.Store;
import vantage.ui.Layout;
import vantage.ui.MenuScreen;
import vantage.ui.Page;
import vantage.ui.Theme;
import vantage.ui.Widgets;

/**
 * Performance (1.3.6-beta.18): FPS boost and the Optimizer together on one Settings tab. The left column is about
 * frames (when to slow down, what far-off things to skip, the game's own settings), the right one about your
 * connection and how your hits registered.
 */
final class PerformancePage extends Page {
    private static String result;

    @Override public String title() { return "Performance"; }

    @Override public Theme.Icon icon() { return Theme.Icon.BOLT; }

    @Override public String subtitle() { return "More frames, and hits sent without delay"; }

    @Override public void build(MenuScreen s, Layout l) {
        Layout[] c = l.columns();
        Layout a = c[0], b = c[1];

        // ---------------------------------------------------------------- frames
        a.card("Frame rate", "slows down only when you aren't playing");
        a.add(new Widgets.InfoRow("Right now", "What the frame rate is held to at the moment",
                vantage.perf.Performance::state, () -> Theme.LABEL));
        options(a, Prefs.Performance.BACKGROUND_FPS, Prefs.Performance.BACKGROUND_LIMIT,
                Prefs.Performance.IDLE_FPS, Prefs.Performance.IDLE_MINUTES, Prefs.Performance.IDLE_LIMIT,
                Prefs.Performance.MINIMIZED_PAUSE, Prefs.Performance.CLEAN_ON_TABOUT);
        a.add(new Widgets.Note(() -> "Never during a fight or while you watch a replay. Moving the mouse or pressing a key "
                + "brings your full frame rate back at once."));
        a.end();

        a.card("Vantage HUD", "less work every frame");
        options(a, Prefs.Performance.HUD_PICTURE, Prefs.Performance.HUD_REFRESH, Prefs.Performance.HUD_BATCH,
                Prefs.Performance.TEXT_CACHE, Prefs.Performance.NAMETAG_REUSE);
        a.add(new Widgets.Note(() -> "With the picture on, your whole HUD is drawn this often and every other frame the game only "
                + "shows that picture. 120 looks the same as every frame. All of these are on by default; turn one off only "
                + "if something on your HUD or nametags looks wrong."));
        a.end();

        a.card("Draw less", "far away only; players always show");
        options(a, Prefs.Performance.ENTITY_CULL, Prefs.Performance.ENTITY_DISTANCE,
                Prefs.Performance.PARTICLE_CULL, Prefs.Performance.PARTICLE_DISTANCE,
                Prefs.Performance.NAMETAG_CULL, Prefs.Performance.NAMETAG_DISTANCE,
                Prefs.Performance.BLOCK_ENTITY_CULL, Prefs.Performance.BLOCK_ENTITY_DISTANCE);
        a.add(new Widgets.Note(() -> "Players, what they ride (server nametags) and projectiles like pearls and arrows are "
                + "never hidden, so nothing you need in a fight disappears."));
        a.end();

        a.card("Culling", "things you can't see anyway");
        options(a, Prefs.Performance.LEAF_CULL, Prefs.Performance.SIGN_TEXT_CULL, Prefs.Performance.SIGN_TEXT_DISTANCE,
                Prefs.Performance.FRAME_CULL, Prefs.Performance.FRAME_DISTANCE);
        a.add(new Widgets.Note(() -> "Built in, so you don't need MoreCulling, and it works with Sodium. "
                + "Changing the leaves setting redraws the world once."));
        a.end();

        a.card("Instant sounds", "sound only, nothing sent");
        options(a, Prefs.Tweaks.INSTANT_MACE, Prefs.Tweaks.INSTANT_ANCHOR);
        a.add(new Widgets.Note(() -> "The sound-only parts of the mace and anchor optimizers. The server's copy of the sound is "
                + "skipped so you never hear it twice. The crystal, anchor and eating optimizers stay out: they act before "
                + "the server confirms, which anticheats can flag."));
        a.end();

        a.card("Game settings", "one click");
        a.add(new Widgets.ActionRow("Set the game up for FPS", "Clouds and entity shadows off, fewer particles, no biome blend",
                "Apply", true, () -> { result = vantage.perf.Performance.applyPreset(); s.requestRebuild(); }));
        a.add(new Widgets.Note(() -> result == null
                ? "Vantage badges by names cost a little too: turn them off on the Nametags page if you need every frame."
                : result));
        a.end();

        // ---------------------------------------------------------------- connection and hits
        b.card("Connection", "your side only");
        b.add(Widgets.option(Prefs.HitReg.TCP_NODELAY));
        b.add(new Widgets.InfoRow("Status", "Whether it is active on your current connection", BetterHitReg::status,
                BetterHitReg::color));
        b.add(new Widgets.InfoRow("Hit timing", "How your hits are being confirmed on this server",
                () -> HitReg.precise() ? "Exact, to the ms" : "By hurt animation",
                () -> HitReg.precise() ? Theme.GOOD : Theme.LABEL));
        b.add(new Widgets.Note(() -> "Vanilla already sends small packets like attacks straight away (TCP_NODELAY), but "
                + "only sets it once, and a proxy or network mod can undo it. This checks your own connection every second "
                + "and puts vanilla's setting back. The server can't see it and nothing about your hits changes, so there's "
                + "nothing for an anticheat to flag. Strict servers may still ban mods by name: check their rules."));
        b.end();

        int[] good = {Theme.GOOD, Theme.BAD, Theme.INFO, Theme.INFO, Theme.WARN, Theme.LABEL};
        b.add(new Widgets.StatGrid("Hits this session", PerformancePage::session, good));
        b.add(new Widgets.StatGrid("Hits last fight", PerformancePage::lastFight, good));
        b.gap(6);

        b.card("How hits are judged");
        b.add(new Widgets.Note(() -> "A hit counts as registered when the server sends back the damage event for it, and "
                + "only if it says you dealt it. The delay is timed from your attack to the server's answer. Hits thrown "
                + "into the opponent's half-second hit cooldown are counted apart, because the server ignores those by "
                + "design. Servers that send no damage events fall back to the opponent's hurt animation."));
        b.add(new Widgets.ActionRow("Reset session stats", "Start counting again from zero", "Reset", false, () -> {
            HitReg.resetSession();
            s.toast("Session hit-registration stats reset.");
        }));
        b.end();
        l.join(a, b);
    }

    private static void options(Layout l, Option<?>... os) {
        for (Option<?> o : os) l.add(Widgets.option(o));
    }

    private static String[] session() {
        int judged = HitReg.sOk + HitReg.sFail;
        return new String[]{
                "Registered", HitReg.pct(HitReg.sOk, judged),
                "Ghost hits", String.valueOf(HitReg.sFail),
                "Avg delay", HitReg.sOk == 0 ? "-" : HitReg.sDelayAvg() + " ms",
                "Best delay", HitReg.sBest < 0 ? "-" : HitReg.sBest + " ms",
                "In cooldown", String.valueOf(HitReg.sCooldown),
                "Hits judged", String.valueOf(judged)};
    }

    private static String[] lastFight() {
        FightRecord f = Store.latest();
        if (f == null) return new String[]{"Registered", "-", "Ghost hits", "-", "Avg delay", "-"};
        int judged = f.regOk + f.regFail;
        return new String[]{
                "Registered", HitReg.pct(f.regOk, judged),
                "Ghost hits", String.valueOf(f.regFail),
                "Avg delay", f.regOk == 0 ? "-" : f.regDelay + " ms",
                "In cooldown", String.valueOf(f.regCooldown),
                "Opponent", f.opponent,
                "When", Theme.ago(f.start)};
    }
}
