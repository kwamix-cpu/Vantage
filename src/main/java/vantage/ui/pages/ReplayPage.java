package vantage.ui.pages;

import vantage.config.Prefs;
import vantage.replay.Arena;
import vantage.replay.FightExport;
import vantage.replay.ReplayRecorder;
import vantage.ui.Layout;
import vantage.ui.MenuScreen;
import vantage.ui.Page;
import vantage.ui.Theme;
import vantage.ui.Widgets;

/** What gets recorded around a fight, how the 3D replay looks, and MP4 export. */
public final class ReplayPage extends Page {
    @Override public String title() { return "Replays"; }

    @Override public Theme.Icon icon() { return Theme.Icon.REC; }

    @Override public String subtitle() { return "Recording, 3D camera and MP4 videos"; }

    @Override public void build(MenuScreen s, Layout l) {
        l.card("Recording", "blocks and players around each fight");
        l.add(Widgets.option(Prefs.Replay.CAPTURE_CHUNKS));
        l.add(Widgets.option(Prefs.Replay.CAPTURE_BELOW));
        l.add(Widgets.option(Prefs.Replay.CAPTURE_ABOVE));
        l.add(Widgets.option(Prefs.Replay.NEARBY));
        l.add(Widgets.option(Prefs.Replay.KEPT));
        l.add(new Widgets.Note(() -> "Only chunks your game has loaded can be recorded: set your render distance to at least "
                + (Prefs.Replay.CAPTURE_CHUNKS.i() + 1) + " to capture the full distance."));
        l.end();

        l.card("3D replay");
        l.add(Widgets.option(Prefs.Replay.PLACE));
        l.add(Widgets.option(Prefs.Replay.CAMERA));
        l.add(Widgets.option(Prefs.Replay.ORBIT));
        l.add(Widgets.option(Prefs.Replay.FLY_SPEED));
        l.add(Widgets.option(Prefs.Replay.SMOOTH_FLY));
        l.add(Widgets.option(Prefs.Replay.NAMETAGS));
        l.add(Widgets.option(Prefs.Replay.SOUNDS));
        l.add(Widgets.option(Prefs.Replay.SOUND_STYLE));
        l.add(Widgets.option(Prefs.Replay.HITBOXES));
        l.add(Widgets.option(Prefs.Replay.REACH_LINES));
        l.end();

        l.card("Whole sessions", "everything from joining until you leave");
        l.add(Widgets.option(Prefs.Replay.RECORD_MODE));
        l.add(Widgets.option(Prefs.Replay.SESSION_STORAGE));
        l.add(Widgets.option(Prefs.Replay.SESSION_BADGE));
        if (vantage.session.SessionRecorder.recording()) {
            l.add(new Widgets.InfoRow("Recording now", "This session, so far",
                    () -> vantage.session.SessionHud.time(vantage.session.SessionRecorder.elapsedMs()) + " \u00b7 "
                            + vantage.session.SessionFiles.size(vantage.session.SessionRecorder.bytes()), () -> Theme.BAD));
        }
        java.util.List<vantage.session.SessionInfo> sessions = vantage.session.SessionFiles.list();
        if (sessions.isEmpty()) {
            l.add(new Widgets.Note(() -> Prefs.Replay.RECORD_MODE.i() == 1
                    ? "Your next join is recorded from start to finish. Watch it here afterwards."
                    : "Set What to record to Whole session to record entire play sessions (Manhunt games, long fights, exploring)."));
        }
        int shown = 0;
        for (vantage.session.SessionInfo info : sessions) {
            if (shown++ >= 12) break;
            String when = new java.text.SimpleDateFormat("d MMM, HH:mm").format(new java.util.Date(info.started));
            String desc = when + " \u00b7 " + vantage.session.SessionHud.time(info.durationMs) + " \u00b7 " + vantage.session.SessionFiles.size(info.bytes)
                    + (info.markers.isEmpty() ? "" : " \u00b7 " + info.markers.size() + " moments") + (info.complete ? "" : " \u00b7 recording");
            boolean live = info.dir.equals(vantage.session.SessionRecorder.recordingDir());
            l.row(new Widgets.ActionRow(info.title(), desc, live ? "Recording" : "Watch", !live, () -> {
                        if (live) { s.toast("Still recording: leave the world first."); return; }
                        String why = vantage.session.SessionPlayer.open(info, 0);
                        if (why != null) s.toast(why);
                        else vantage.compat.Mc.setScreen(null);
                    }),
                    new Widgets.Button("Delete", null, false, () -> {
                        if (live) { s.toast("Still recording."); return; }
                        vantage.session.SessionFiles.delete(info);
                        s.toast("Deleted.");
                        s.requestRebuild();
                    }));
        }
        l.add(new Widgets.ActionRow("Session folder", "Total " + vantage.session.SessionFiles.size(vantage.session.SessionFiles.totalBytes()),
                "Open", false, () -> {
                    try { java.nio.file.Files.createDirectories(vantage.session.SessionFiles.dir()); } catch (Exception ignored) {}
                    FightExport.open(vantage.session.SessionFiles.dir());
                }));
        l.end();

        l.card("MP4 videos", "record button in the 3D replay");
        l.add(new Widgets.InfoRow("ffmpeg", "Needed to make videos. Put ffmpeg.exe in config/vantage or on your PATH.",
                ReplayRecorder::ffmpegStatus, () -> ReplayRecorder.ffmpegFound() ? Theme.GOOD : Theme.WARN));
        l.add(Widgets.option(Prefs.Replay.VIDEO_FPS));
        l.add(Widgets.option(Prefs.Replay.VIDEO_QUALITY));
        l.add(new Widgets.ActionRow("Look for ffmpeg again", "After installing it, without restarting", "Search", false, () -> {
            ReplayRecorder.forgetSearch();
            s.toast("Looking for ffmpeg...");
            ReplayRecorder.findFfmpegAsync(f -> s.toast(f != null ? "Found ffmpeg." : "ffmpeg still not found."));
        }));
        l.end();

        l.card("Folders");
        l.add(new Widgets.ActionRow("Videos", "Where MP4 recordings are saved", "Open", false, () -> FightExport.open(ReplayRecorder.videosDir())));
        l.add(new Widgets.ActionRow("Arenas", "The recorded blocks of each fight", "Open", false, () -> FightExport.open(Arena.dir())));
        l.end();
    }
}
