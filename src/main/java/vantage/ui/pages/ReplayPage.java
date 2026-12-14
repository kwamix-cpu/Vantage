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
    @Override public String title() { return "Replay Settings"; }

    @Override public Theme.Icon icon() { return Theme.Icon.REC; }

    @Override public String subtitle() { return "Recording, 3D camera and MP4 videos"; }

    @Override public void build(MenuScreen s, Layout l) {
        // two columns: replays, recording settings, recordings and folders on the left; the 3D replay and videos on the right
        Layout[] c = l.columns();
        Layout a = c[0], b = c[1];
        a.card("Replays", "in Fight Logs");
        a.add(new Widgets.ActionRow("Watch your replays", "Every recorded fight, with your metrics, the rounds and the coach's insights", "Open", true, () -> FightLogsPage.open(s, FightLogsPage.REPLAYS)));
        a.end();

        a.card("Recording", "blocks and players around each fight");
        a.add(Widgets.option(Prefs.Replay.CAPTURE_CHUNKS));
        a.add(Widgets.option(Prefs.Replay.CAPTURE_BELOW));
        a.add(Widgets.option(Prefs.Replay.CAPTURE_ABOVE));
        a.add(Widgets.option(Prefs.Replay.NEARBY));
        a.add(Widgets.option(Prefs.Replay.KEPT));
        a.add(new Widgets.Note(() -> "Only chunks your game has loaded can be recorded: set your render distance to at least "
                + (Prefs.Replay.CAPTURE_CHUNKS.i() + 1) + " to capture the full distance."));
        a.end();

        b.card("3D replay");
        b.add(Widgets.option(Prefs.Replay.PLACE));
        b.add(Widgets.option(Prefs.Replay.CAMERA));
        b.add(Widgets.option(Prefs.Replay.ORBIT));
        b.add(Widgets.option(Prefs.Replay.FLY_SPEED));
        b.add(Widgets.option(Prefs.Replay.SMOOTH_FLY));
        b.add(Widgets.option(Prefs.Replay.NAMETAGS));
        b.add(Widgets.option(Prefs.Replay.SOUNDS));
        b.add(Widgets.option(Prefs.Replay.SOUND_STYLE));
        b.add(Widgets.option(Prefs.Replay.HITBOXES));
        b.add(Widgets.option(Prefs.Replay.REACH_LINES));
        b.add(Widgets.option(Prefs.Replay.TRAILS));
        b.add(Widgets.option(Prefs.Replay.DISTANCE));
        b.end();

        a.card("Recordings", "record your gameplay, start to stop");
        a.add(new Widgets.Note(() -> "Press F9 (or Record in the pause menu) to start recording everything you see, and again to stop. "
                + "Recordings are saved in Fight Logs \u2192 Recordings."));
        a.add(Widgets.option(Prefs.Replay.SESSION_STORAGE));
        a.add(Widgets.option(Prefs.Replay.SESSION_BADGE));
        a.add(new Widgets.ActionRow("See recordings", "Watch or delete them in Fight Logs", "Open", false,
                () -> FightLogsPage.open(s, FightLogsPage.RECORDINGS)));
        a.end();

        b.card("MP4 videos", "record button in the 3D replay");
        b.add(new Widgets.InfoRow("ffmpeg", "Needed to make videos. Put ffmpeg.exe in config/vantage or on your PATH.",
                ReplayRecorder::ffmpegStatus, () -> ReplayRecorder.ffmpegFound() ? Theme.GOOD : Theme.WARN));
        b.add(Widgets.option(Prefs.Replay.VIDEO_FPS));
        b.add(Widgets.option(Prefs.Replay.VIDEO_QUALITY));
        b.add(new Widgets.ActionRow("Look for ffmpeg again", "After installing it, without restarting", "Search", false, () -> {
            ReplayRecorder.forgetSearch();
            s.toast("Looking for ffmpeg...");
            ReplayRecorder.findFfmpegAsync(f -> s.toast(f != null ? "Found ffmpeg." : "ffmpeg still not found."));
        }));
        b.end();

        a.card("Folders");
        a.add(new Widgets.ActionRow("Videos", "Where MP4 recordings are saved", "Open", false, () -> FightExport.open(ReplayRecorder.videosDir())));
        a.add(new Widgets.ActionRow("Arenas", "The recorded blocks of each fight", "Open", false, () -> FightExport.open(Arena.dir())));
        l.join(a, b);
    }
}
