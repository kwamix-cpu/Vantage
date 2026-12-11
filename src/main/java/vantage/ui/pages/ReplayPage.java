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
        l.card("Coach replays", "your fights, talked through by the coach");
        l.add(new Widgets.ActionRow("Coach replays", "Every live tip, mistake and good play on the 3D replay's timeline", "Open", true, () -> s.open(Pages.COACH_REPLAYS)));
        l.end();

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

        l.card("Recordings", "record your gameplay, start to stop");
        l.add(new Widgets.Note(() -> "Press F9 (or Record in the pause menu) to start recording everything you see, and again to stop. "
                + "Recordings are saved in Fight Logs \u2192 Recordings."));
        l.add(Widgets.option(Prefs.Replay.SESSION_STORAGE));
        l.add(Widgets.option(Prefs.Replay.SESSION_BADGE));
        l.add(new Widgets.ActionRow("See recordings", "Watch or delete them in Fight Logs", "Open", false,
                () -> FightLogsPage.open(s, FightLogsPage.RECORDINGS)));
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
