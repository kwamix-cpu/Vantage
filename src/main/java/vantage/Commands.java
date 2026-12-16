package vantage;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.network.chat.Component;
import vantage.config.Prefs;
import vantage.config.Settings;
import vantage.data.FightRecord;
import vantage.data.Opponent;
import vantage.data.Store;
import vantage.replay.FightExport;
import vantage.replay.ReplayRecorder;
import vantage.share.ShareLinks;

/** /vantage and its sub-commands. */
final class Commands {
    private Commands() {}

    private static LiteralArgumentBuilder<FabricClientCommandSource> lit(String name) { return vantage.compat.Hooks.literal(name); }

    private static <T> RequiredArgumentBuilder<FabricClientCommandSource, T> arg(String name, ArgumentType<T> type) { return vantage.compat.Hooks.argument(name, type); }

    static void register() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registry) -> {
            var root = lit("vantage").executes(ctx -> { Vantage.requestMenu(); return 1; });

            root.then(lit("note")
                    .then(arg("player", StringArgumentType.word())
                            .then(arg("text", StringArgumentType.greedyString())
                                    .executes(Commands::note))));

            root.then(lit("tag")
                    .then(arg("player", StringArgumentType.word())
                            .then(arg("tag", StringArgumentType.word())
                                    .executes(Commands::tag))));

            root.then(lit("show")
                    .then(arg("player", StringArgumentType.word())
                            .executes(Commands::show)));

            root.then(lit("forget")
                    .then(arg("player", StringArgumentType.word())
                            .executes(Commands::forget)));

            // Shareable links to the stats page on GitHub Pages (docs/ in this repo)
            root.then(lit("site")
                    .executes(ctx -> {
                        say(ctx, "Stats page: " + ShareLinks.pageUrl());
                        return 1;
                    })
                    .then(arg("address", StringArgumentType.greedyString()).executes(ctx -> {
                        String u = ShareLinks.setPageUrl(StringArgumentType.getString(ctx, "address"));
                        say(ctx, "Stats page set to " + u + ". Use /vantage site default to go back.");
                        return 1;
                    })));

            // Nick hider: what your name shows as on your own screen
            root.then(lit("nick")
                    .executes(ctx -> {
                        String n = vantage.config.Prefs.Tweaks.NICK.get();
                        say(ctx, n.isBlank() ? "No nick set. /vantage nick <name>" : "Your nick: " + n + (vantage.config.Prefs.Tweaks.NICK_HIDER.on() ? "" : " (nick hider is off)"));
                        return 1;
                    })
                    .then(arg("name", StringArgumentType.greedyString()).executes(ctx -> {
                        String n = StringArgumentType.getString(ctx, "name").trim();
                        boolean off = n.equalsIgnoreCase("off");
                        vantage.config.Prefs.Tweaks.NICK.set(off ? "" : n);
                        vantage.config.Prefs.Tweaks.NICK_HIDER.set(!off);
                        vantage.config.Settings.save();
                        say(ctx, off ? "Nick hider off." : "You now show as " + n + " on your screen. /vantage nick off to undo.");
                        return 1;
                    })));
            root.then(lit("servernick")
                    .then(arg("name", StringArgumentType.greedyString()).executes(ctx -> {
                        String n = StringArgumentType.getString(ctx, "name").trim();
                        vantage.config.Prefs.Tweaks.SERVER_NICK.set(n.equalsIgnoreCase("off") ? "" : n);
                        vantage.config.Settings.save();
                        say(ctx, n.equalsIgnoreCase("off") ? "Server nick cleared." : "Server nick " + n + " is hidden too.");
                        return 1;
                    })));

            root.then(lit("checkin").executes(ctx -> {
                say(ctx, vantage.badge.Presence.status());
                return 1;
            }));

            root.then(lit("link")
                    .executes(ctx -> {
                        FightRecord last = Store.latest();
                        if (last == null) { say(ctx, "No fights yet."); return 0; }
                        return ShareLinks.share(ShareLinks.fight(last), "Fight") ? 1 : 0;
                    })
                    .then(lit("stats").executes(ctx ->
                            ShareLinks.share(ShareLinks.stats(false), "Stats") ? 1 : 0))
                    .then(lit("session").executes(ctx ->
                            ShareLinks.share(ShareLinks.stats(true), "Session stats") ? 1 : 0)));

            root.then(lit("coach").executes(ctx -> {
                FightRecord last = null;
                for (FightRecord f : Store.fights()) if (f.has3d() && (last == null || f.start > last.start)) last = f;
                if (last == null) { say(ctx, "No 3D replays yet. Fight someone first."); return 0; }
                Vantage.requestReplay(last, true);
                return 1;
            }));

            root.then(lit("replay").executes(ctx -> {
                FightRecord last = null;
                for (FightRecord f : Store.fights()) if (f.has3d()) { last = f; break; }
                if (last == null) { say(ctx, "No 3D replays yet. Fight someone first."); return 0; }
                Vantage.requestReplay(last);
                return 1;
            }));

            root.then(lit("ffmpeg")
                    .executes(ctx -> {
                        ReplayRecorder.forgetSearch();
                        ReplayRecorder.findFfmpegAsync(f -> say(ctx, f != null ? "Using ffmpeg: " + f : "ffmpeg not found. Run /vantage ffmpeg <full path to ffmpeg.exe>"));
                        return 1;
                    })
                    .then(arg("path", StringArgumentType.greedyString()).executes(ctx -> {
                        Prefs.Replay.FFMPEG.set(StringArgumentType.getString(ctx, "path").replace("\"", "").trim());
                        Settings.save();
                        ReplayRecorder.forgetSearch();
                        ReplayRecorder.findFfmpegAsync(f -> say(ctx, f != null ? "Using ffmpeg: " + f : "That path didn't work. Check it points at ffmpeg.exe."));
                        return 1;
                    })));

            root.then(lit("videos").executes(ctx -> {
                try {
                    java.nio.file.Files.createDirectories(ReplayRecorder.videosDir());
                } catch (Exception ignored) {
                }
                FightExport.open(ReplayRecorder.videosDir());
                return 1;
            }));

            root.then(lit("update").executes(ctx -> {
                var st = vantage.remote.Updater.state();
                if (st == vantage.remote.Updater.State.READY) { say(ctx, vantage.remote.Updater.status() + "."); return 1; }
                say(ctx, "Checking for a new Vantage release... (now: " + vantage.Vantage.VERSION + ")");
                vantage.remote.Updater.checkNow();
                return 1;
            }));

            // staff only: the MOD MODE line above your name, for every Vantage player
            root.then(lit("modmode").executes(ctx -> {
                if (!vantage.badge.Roles.isStaff(vantage.badge.Roles.mine())) { say(ctx, "Mod Mode is for Vantage staff."); return 0; }
                boolean on = !vantage.config.Prefs.Updates.MOD_MODE.on();
                vantage.remote.ModMode.set(on);
                say(ctx, on ? "Mod Mode on: Vantage players see MOD MODE above your name." : "Mod Mode off.");
                return 1;
            }));

            root.then(lit("hud").executes(ctx -> { Vantage.requestEditor(); return 1; }));

            dispatcher.register(root);
        });
    }

    private static void say(CommandContext<FabricClientCommandSource> ctx, String msg) {
        ctx.getSource().sendFeedback(Component.literal("§5[Vantage] §f" + msg));
    }

    private static int note(CommandContext<FabricClientCommandSource> ctx) {
        Opponent o = Store.opponentNamed(StringArgumentType.getString(ctx, "player"));
        o.note = StringArgumentType.getString(ctx, "text");
        Store.save();
        say(ctx, "Note saved for " + o.name + ".");
        return 1;
    }

    private static int tag(CommandContext<FabricClientCommandSource> ctx) {
        String tag = StringArgumentType.getString(ctx, "tag");
        int idx = -1;
        for (int i = 0; i < Opponent.TAGS.length; i++) if (Opponent.TAGS[i].equalsIgnoreCase(tag)) idx = i;
        if (idx < 0) { say(ctx, "Tags: none, friend, rival, sus"); return 0; }
        Opponent o = Store.opponentNamed(StringArgumentType.getString(ctx, "player"));
        o.tag = idx;
        Store.save();
        say(ctx, o.name + " is now tagged " + Opponent.TAGS[idx] + ".");
        return 1;
    }

    private static int show(CommandContext<FabricClientCommandSource> ctx) {
        Opponent o = Store.byName(StringArgumentType.getString(ctx, "player"));
        if (o == null) { say(ctx, "Nothing saved about that player yet."); return 0; }
        int[] r = Store.recordAgainst(o);
        say(ctx, o.name + " §8|§f " + o.tagName() + " §8|§f " + r[0] + "W " + r[1] + "L §8|§f "
                + o.hitsDealt + " hits §8|§f " + (o.note == null || o.note.isBlank() ? "no note" : o.note));
        return 1;
    }

    private static int forget(CommandContext<FabricClientCommandSource> ctx) {
        Opponent o = Store.byName(StringArgumentType.getString(ctx, "player"));
        if (o == null) { say(ctx, "Nothing saved about that player."); return 0; }
        Store.forget(o);
        Store.save();
        say(ctx, "Forgot " + o.name + ".");
        return 1;
    }
}
