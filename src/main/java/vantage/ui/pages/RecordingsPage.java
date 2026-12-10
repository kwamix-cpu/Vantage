package vantage.ui.pages;

import vantage.compat.Mc;
import vantage.replay.FightExport;
import vantage.session.SessionFiles;
import vantage.session.SessionHud;
import vantage.session.SessionInfo;
import vantage.session.SessionPlayer;
import vantage.session.SessionRecorder;
import vantage.ui.Layout;
import vantage.ui.MenuScreen;
import vantage.ui.Page;
import vantage.ui.Theme;
import vantage.ui.Widgets;

import java.util.List;

/** Your gameplay recordings: Record / Stop, and everything you've recorded, to watch or delete. */
public final class RecordingsPage extends Page {
    @Override public String title() { return "Recordings"; }

    @Override public Theme.Icon icon() { return Theme.Icon.REC; }

    @Override public String subtitle() { return "Your gameplay, recorded from Record to Stop · F9 or the pause menu"; }

    @Override public void build(MenuScreen s, Layout l) {
        boolean rec = SessionRecorder.recording();
        l.card("Record", "everything you see, from Record until Stop");
        if (rec) {
            l.add(new Widgets.InfoRow("Recording now", "Stops when you press Stop, F9, or leave the world",
                    () -> SessionHud.time(SessionRecorder.elapsedMs()) + " · " + SessionFiles.size(SessionRecorder.bytes()), () -> Theme.BAD));
        }
        l.add(new Widgets.ActionRow(rec ? "Stop recording" : "Start recording",
                rec ? "Saves it to the list below" : net.minecraft.client.Minecraft.getInstance().level == null ? "Join a world or server first" : "Records chunks, blocks, players and dimension changes as you play",
                rec ? "Stop" : "Record", !rec, () -> {
                    vantage.Vantage.toggleRecording();
                    s.toast(SessionRecorder.recording() ? "Recording started." : rec ? "Recording saved." : "Couldn't start recording: see chat.");
                    s.requestRebuild();
                }));
        l.end();

        List<SessionInfo> sessions = SessionFiles.list();
        l.card(sessions.isEmpty() ? "No recordings yet" : sessions.size() + " recordings", "newest first");
        if (sessions.isEmpty()) l.add(new Widgets.Note(() -> "Press Record (or F9) while playing, and Stop when you're done. Your recording shows up here."));
        int shown = 0;
        for (SessionInfo info : sessions) {
            if (shown++ >= 60) break;
            String when = new java.text.SimpleDateFormat("d MMM, HH:mm").format(new java.util.Date(info.started));
            boolean live = info.dir.equals(SessionRecorder.recordingDir());
            String desc = when + " · " + SessionHud.time(info.durationMs) + " · " + SessionFiles.size(info.bytes)
                    + (info.markers.isEmpty() ? "" : " · " + info.markers.size() + " moments") + (live ? " · recording" : "");
            l.row(new Widgets.ActionRow(info.title(), desc, live ? "Recording" : "Watch", !live, () -> {
                        if (live) { s.toast("Still recording: press Stop first."); return; }
                        String why = SessionPlayer.open(info, 0);
                        if (why != null) s.toast(why);
                        else Mc.setScreen(null);
                    }),
                    new Widgets.Button("Delete", null, false, () -> {
                        if (live) { s.toast("Still recording: press Stop first."); return; }
                        SessionFiles.delete(info);
                        s.toast("Deleted.");
                        s.requestRebuild();
                    }));
        }
        l.add(new Widgets.ActionRow("Recordings folder", "Total " + SessionFiles.size(SessionFiles.totalBytes()),
                "Open", false, () -> {
                    try { java.nio.file.Files.createDirectories(SessionFiles.dir()); } catch (Exception ignored) {}
                    FightExport.open(SessionFiles.dir());
                }));
        l.end();
    }
}
