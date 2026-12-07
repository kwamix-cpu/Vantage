package vantage;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.network.chat.Component;
import vantage.config.Prefs;
import vantage.config.Settings;
import vantage.data.FightRecord;
import vantage.data.Opponent;
import vantage.data.Store;
import vantage.replay.FightExport;
import vantage.replay.ReplayRecorder;

/** /vantage and its sub-commands. */
final class Commands {
    private Commands() {}

    static void register() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registry) -> {
            var root = ClientCommands.literal("vantage").executes(ctx -> { Vantage.requestMenu(); return 1; });

            root.then(ClientCommands.literal("note")
                    .then(ClientCommands.argument("player", StringArgumentType.word())
                            .then(ClientCommands.argument("text", StringArgumentType.greedyString())
                                    .executes(Commands::note))));

            root.then(ClientCommands.literal("tag")
                    .then(ClientCommands.argument("player", StringArgumentType.word())
                            .then(ClientCommands.argument("tag", StringArgumentType.word())
                                    .executes(Commands::tag))));

            root.then(ClientCommands.literal("show")
                    .then(ClientCommands.argument("player", StringArgumentType.word())
                            .executes(Commands::show)));

            root.then(ClientCommands.literal("forget")
                    .then(ClientCommands.argument("player", StringArgumentType.word())
                            .executes(Commands::forget)));

            root.then(ClientCommands.literal("share").executes(ctx -> {
                FightRecord last = Store.latest();
                if (last == null) { say(ctx, "No fights yet."); return 0; }
                FightExport.exportAndOpen(last);
                return 1;
            }));

            root.then(ClientCommands.literal("replay").executes(ctx -> {
                FightRecord last = null;
                for (FightRecord f : Store.fights()) if (f.has3d()) { last = f; break; }
                if (last == null) { say(ctx, "No 3D replays yet. Fight someone first."); return 0; }
                Vantage.requestReplay(last);
                return 1;
            }));

            root.then(ClientCommands.literal("ffmpeg")
                    .executes(ctx -> {
                        ReplayRecorder.forgetSearch();
                        String f = ReplayRecorder.findFfmpeg();
                        say(ctx, f != null ? "Using ffmpeg: " + f : "ffmpeg not found. Run /vantage ffmpeg <full path to ffmpeg.exe>");
                        return 1;
                    })
                    .then(ClientCommands.argument("path", StringArgumentType.greedyString()).executes(ctx -> {
                        Prefs.Replay.FFMPEG.set(StringArgumentType.getString(ctx, "path").replace("\"", "").trim());
                        Settings.save();
                        ReplayRecorder.forgetSearch();
                        String f = ReplayRecorder.findFfmpeg();
                        say(ctx, f != null ? "Using ffmpeg: " + f : "That path didn't work. Check it points at ffmpeg.exe.");
                        return 1;
                    })));

            root.then(ClientCommands.literal("videos").executes(ctx -> {
                try {
                    java.nio.file.Files.createDirectories(ReplayRecorder.videosDir());
                } catch (Exception ignored) {
                }
                FightExport.open(ReplayRecorder.videosDir());
                return 1;
            }));

            root.then(ClientCommands.literal("hud").executes(ctx -> { Vantage.requestEditor(); return 1; }));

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
