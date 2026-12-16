package vantage.config;

/**
 * Every setting outside the HUD modules (those live with their module), grouped by the menu page that
 * shows them. Ids are what the settings file uses; never rename one.
 */
public final class Prefs {
    private Prefs() {}

    /** Loads the classes below so their options register before settings are read. */
    public static void init() {
        Appearance.ACCENT.get();
        Combat.DISPLAY.get();
        Crosshair.ENABLED.get();
        Tiers.init();
        HitReg.TCP_NODELAY.get();
        Opponents.REMINDERS.get();
        Replay.CAPTURE_CHUNKS.get();
        Share.PAGE_URL.get();
        Updates.AUTO_UPDATE.get();
        Coach.FOCUS.get();
        Tweaks.TOGGLE_SPRINT.get();
        Performance.BACKGROUND_FPS.get();
    }

    private static String pct(int v) { return v + "%"; }

    public static final class Appearance {
        public static final ColorOption ACCENT = new ColorOption("app.accent", "Accent colour",
                "The highlight colour used across the menu and HUD", 0xFF22C3E6, false);
        /** The blue accent every version before 1.3.3-beta.20 started with. */
        static final int OLD_ACCENT = 0xFF405DFF;
        /** Set once the accent has been moved to the new cyan, so a blue picked on purpose later is kept. Not shown anywhere. */
        static final BoolOption ACCENT_MOVED = new BoolOption("app.accentMovedV20", "", "", false);

        /**
         * 1.3.3-beta.20 changed the starting accent from blue to cyan. Settings files save every value, so
         * an accent that was never changed is still the old blue there: move it once, keep any other colour.
         */
        public static void migrate() {
            if (ACCENT_MOVED.on()) return;
            if (ACCENT.get() == OLD_ACCENT) ACCENT.reset();
            ACCENT_MOVED.set(true);
        }
        public static final BoolOption BLUR = new BoolOption("app.blur", "Blur behind menus",
                "Blur the game behind Vantage's menu (off: just darken it)", true);
        public static final IntOption DIM = new IntOption("app.dim", "Background dim",
                "How dark the game gets behind the menu", 45, 0, 90, 5, Prefs::pct);
        public static final BoolOption SOUNDS = new BoolOption("app.sounds", "Click sounds",
                "Play a soft click when you press buttons in the menu", true);
        public static final BoolOption ANIMATIONS = new BoolOption("app.animations", "Animations",
                "Smooth hover and switch animations", true);
        // New id so a saved 100% from before 50% became the default doesn't keep the menu solid
        public static final IntOption OPACITY = new IntOption("app.menuOpacity", "Menu opacity",
                "How solid Vantage's menus and panels are. Lower lets the game show through.", 50, 20, 100, 5, Prefs::pct);
        // New id so the Auto saved before 2 became the default doesn't keep overriding it
        public static final ChoiceOption MENU_SCALE = new ChoiceOption("app.menuScaleV2", "Menu scale",
                "Size of Vantage's menu, like Minecraft's GUI Scale. Auto follows the game. Shrinks if it won't fit.",
                2, "Auto", "1", "2", "3", "4");
        public static final BoolOption ROUNDED = new BoolOption("app.rounded", "Rounded corners",
                "Round the corners of menus, buttons and HUD panels", true);
        public static final BoolOption TITLE_MENU = new BoolOption("app.titleMenu", "Custom main menu",
                "Replace Minecraft's title screen with Vantage's menu. Its Vanilla menu button still opens the normal one.", true);
        public static final IntOption RADIUS = new IntOption("app.radius", "Corner radius",
                "How round the corners are when Rounded corners is on", 6, 2, 8, 1, v -> v + " px");
    }

    public static final class Combat {
        public static final ChoiceOption DISPLAY = new ChoiceOption("combat.display", "Show stats as",
                "Live HUD, lines in chat, or both", 2, "HUD", "Chat", "Both");
        public static final BoolOption CHAT_SUMMARY = new BoolOption("combat.chatSummary", "Chat summary",
                "A one-line result in chat when a fight ends", true);
        public static final BoolOption CHAT_PER_HIT = new BoolOption("combat.chatPerHit", "Chat line per hit",
                "A short line in chat for every hit you land", false);
        public static final IntOption THREE_BLOCK = new IntOption("combat.threeBlock", "3-block distance",
                "Reach at which a hit counts as a 3-block hit", 300, 280, 300, 5, v -> String.format("%.2f", v / 100.0));
        public static final IntOption COMBO_TIMEOUT = new IntOption("combat.comboTimeout", "Combo resets after",
                "Time without landing a hit before your combo ends", 2500, 500, 6000, 250, v -> String.format("%.2f s", v / 1000.0));
        public static final IntOption FIGHT_END = new IntOption("combat.fightEnd", "Fight ends after",
                "Time without any hits before a fight is filed", 10, 3, 60, 1, v -> v + " s");
        public static final IntOption STOPLIGHT = new IntOption("combat.stoplight", "Direction sensitivity",
                "How fast the opponent must move for the direction light to change", 15, 3, 40, 1, v -> String.format("%.1f b/s", v / 10.0));
        // New id so an older saved window (5 or 80 ms) doesn't override the 300 ms default
        public static final IntOption RESET_WINDOW_MS = new IntOption("combat.resetWindowFullMs", "Jump reset window",
                "A jump from 0 to this many ms after being hit counts as a jump reset. Later is too late.",
                300, 0, 300, 5, v -> v + " ms");
        public static final BoolOption RESET_CHAT = new BoolOption("combat.resetChat", "Jump reset timings in chat",
                "A chat line with the ms timing of every jump reset attempt (only you see it)", false);
        public static final BoolOption HIT_SOUNDS = new BoolOption("combat.hitSounds", "Hit sounds",
                "Play each hit tier's sound when you land a hit", true);

        public static boolean hud() { return DISPLAY.i() != 1; }

        public static boolean chat() { return DISPLAY.i() != 0; }
    }

    /** The custom crosshair (Crosshair page). Shapes, states and defaults follow KWAMSTER 1.1.0 (MIT, builtdoor). */
    public static final class Crosshair {
        public static final BoolOption ENABLED = new BoolOption("crosshair.enabled", "Custom crosshair",
                "Replace the vanilla crosshair with Vantage's. Off gives you the vanilla one back.", true);
        public static final ChoiceOption SHAPE = new ChoiceOption("crosshair.shape", "Shape",
                "The crosshair's shape. The preview above shows it with your settings.", 0,
                "Cross", "T", "X", "Circle", "Dot", "Square", "Circle + cross", "Chevron", "Diamond", "Custom");
        public static final TextOption CUSTOM_GRID = new TextOption("crosshair.customGrid", "Your drawing",
                "The crosshair you drew (Custom shape)", vantage.crosshair.CustomGrid.DEFAULT);
        // New id so the old fixed default of 2 px doesn't override GUI scale as the default
        public static final IntOption CUSTOM_PIXEL = new IntOption("crosshair.customPixelV2", "Pixel size",
                "How big each square of your drawing is on screen. GUI scale matches Minecraft's GUI Scale.",
                0, 0, 10, 1, v -> v == 0 ? "GUI scale" : v + " px");
        public static final BoolOption CUSTOM_MIRROR = new BoolOption("crosshair.customMirror", "Mirror while drawing",
                "Paint all four corners at once, so your crosshair stays symmetrical", true);
        public static final IntOption SIZE = new IntOption("crosshair.size", "Arm length",
                "Length of each arm in pixels (the radius for Circle, the size for Dot)", 6, 1, 40, 1, v -> v + " px");
        public static final IntOption VERTICAL_SIZE = new IntOption("crosshair.verticalSize", "Vertical arm length",
                "Length of the top and bottom arms of a Cross or T. Same: matches Arm length.", 0, 0, 40, 1, v -> v == 0 ? "Same" : v + " px");
        public static final BoolOption ARM_TOP = new BoolOption("crosshair.armTop", "Top arm",
                "Draw the top arm (Cross and Circle + cross)", true);
        public static final BoolOption ARM_BOTTOM = new BoolOption("crosshair.armBottom", "Bottom arm",
                "Draw the bottom arm (Cross, T and Circle + cross)", true);
        public static final BoolOption ARM_LEFT = new BoolOption("crosshair.armLeft", "Left arm",
                "Draw the left arm (Cross, T and Circle + cross)", true);
        public static final BoolOption ARM_RIGHT = new BoolOption("crosshair.armRight", "Right arm",
                "Draw the right arm (Cross, T and Circle + cross)", true);
        public static final IntOption GAP = new IntOption("crosshair.gap", "Gap",
                "Empty space between the centre and each arm", 3, 0, 20, 1, v -> v + " px");
        public static final IntOption THICKNESS = new IntOption("crosshair.thickness", "Thickness",
                "How thick the arms or the ring are", 2, 1, 10, 1, v -> v + " px");
        public static final IntOption OUTLINE = new IntOption("crosshair.outline", "Outline",
                "A dark border around the crosshair so it shows on bright blocks", 1, 0, 3, 1, v -> v == 0 ? "Off" : v + " px");
        public static final ColorOption OUTLINE_COLOR = new ColorOption("crosshair.outlineColor", "Outline colour",
                "", 0xFF000000, false);
        public static final IntOption OUTLINE_OPACITY = new IntOption("crosshair.outlineOpacity", "Outline opacity",
                "How solid the outline is", 70, 10, 100, 5, Prefs::pct);
        public static final IntOption CENTER_DOT = new IntOption("crosshair.centerDot", "Centre dot",
                "A square dot in the middle", 0, 0, 10, 1, v -> v == 0 ? "Off" : v + " px");
        public static final BoolOption SCALE_WITH_GUI = new BoolOption("crosshair.scaleWithGui", "Scale with GUI scale",
                "Grow with Minecraft's GUI Scale. Off keeps the same pixel size at every GUI scale.", false);
        public static final ChoiceOption ATTACK_INDICATOR = new ChoiceOption("crosshair.attackIndicator", "Vanilla attack indicator",
                "The cooldown indicator vanilla draws under the crosshair (Options > Attack Indicator: Crosshair)", 0, "Keep", "Hide");
        public static final IntOption OPACITY = new IntOption("crosshair.opacity", "Opacity",
                "How solid the crosshair is. Lower lets the game show through it.", 100, 10, 100, 5, Prefs::pct);
        public static final BoolOption ON_PLAYER = new BoolOption("crosshair.onPlayer", "On a player in reach",
                "Change colour when your crosshair is on a player you can hit", true);
        public static final BoolOption CRIT = new BoolOption("crosshair.crit", "Crit ready",
                "Change colour when your next hit would be a critical hit", true);
        public static final BoolOption CRIT_ON_PLAYER = new BoolOption("crosshair.critOnPlayer", "Crit ready on a player",
                "Change colour when both are true. Off: shows Crit ready or On a player instead.", true);
        public static final ColorOption DEFAULT_COLOR = new ColorOption("crosshair.color", "Default",
                "", 0xFFFFFFFF, false);
        public static final ColorOption ON_PLAYER_COLOR = new ColorOption("crosshair.onPlayerColor", "On a player in reach",
                "", 0xFFFF4D4D, false);
        public static final ColorOption CRIT_COLOR = new ColorOption("crosshair.critColor", "Crit ready",
                "", 0xFF38D9FF, false);
        public static final ColorOption CRIT_ON_PLAYER_COLOR = new ColorOption("crosshair.critOnPlayerColor", "Crit ready on a player",
                "", 0xFFFF6BD6, false);
        public static final BoolOption TARGET_MOBS = new BoolOption("crosshair.targetMobs", "Mobs count as targets",
                "Use the on-player colours on any living mob in reach, not just players", false);
        public static final BoolOption HIT_FLASH = new BoolOption("crosshair.hitFlash", "Flash tier colour on hit",
                "When you land a hit, the crosshair briefly takes that hit tier's colour and opens up a little", true);
        public static final ChoiceOption FLASH_STYLE = new ChoiceOption("crosshair.flashStyle", "Flash colour",
                "The hit tier's colour (from the Combat page), or one colour of your own for every hit", 0, "Hit tier", "Custom");
        public static final ColorOption FLASH_COLOR = new ColorOption("crosshair.flashColor", "Custom flash colour",
                "Used when Flash colour is Custom", 0xFFFFD43B, false);
        public static final IntOption FLASH_MS = new IntOption("crosshair.flashMs", "Flash duration",
                "How long the hit flash lasts", 150, 50, 600, 25, v -> v + " ms");
    }

    /** Colour and sound per hit tier, in HitQuality order. */
    public static final class Tiers {
        public static final ColorOption[] COLOR = new ColorOption[7];
        public static final ChoiceOption[] SOUND = new ChoiceOption[7];
        static final String[] IDS = {"threeBlockCrit", "threeBlockSprint", "threeBlock", "crit", "sprint", "hit", "weak"};
        static final String[] LABELS = {"3-block crit", "3-block sprint", "3-block", "Crit", "Sprint", "Hit", "Weak"};
        static final int[] COLORS = {0xFFFFD43B, 0xFF3DDC97, 0xFFB794F6, 0xFFFF922B, 0xFF4DABF7, 0xFFE9ECEF, 0xFF868E96};
        static final int[] SOUNDS = {1, 2, 3, 4, 5, 0, 0};
        public static final String[] SOUND_NAMES = {"Off", "XP orb", "Pling", "Chime", "Bell", "Hat", "Snare", "Bass", "Click"};

        static {
            for (int i = 0; i < 7; i++) {
                COLOR[i] = new ColorOption("tier." + IDS[i] + ".color", LABELS[i] + " colour", "", COLORS[i], false);
                SOUND[i] = new ChoiceOption("tier." + IDS[i] + ".sound", LABELS[i] + " sound", "", SOUNDS[i], SOUND_NAMES);
            }
        }

        static void init() {}
    }

    public static final class HitReg {
        public static final BoolOption TCP_NODELAY = new BoolOption("hitreg.tcpNoDelay", "Send hits right away",
                "Keeps vanilla's TCP_NODELAY setting on your own connection if something turns it off. Changes nothing the server sees.", true);
    }

    public static final class Opponents {
        public static final BoolOption REMINDERS = new BoolOption("notes.reminders", "Reminders",
                "When you fight someone you've met before, show their tag, record and note in chat", true);
    }

    public static final class Replay {
        public static final IntOption CAPTURE_CHUNKS = new IntOption("replay.captureChunks", "Capture distance",
                "How far around the fight blocks are recorded for the 3D replay. Further costs more memory during fights", 4, 1, 8, 1, v -> v + (v == 1 ? " chunk" : " chunks"));
        public static final IntOption CAPTURE_BELOW = new IntOption("replay.below", "Capture depth",
                "How far below the fighters blocks are recorded", 32, 16, 64, 16, v -> v + " blocks");
        public static final IntOption CAPTURE_ABOVE = new IntOption("replay.above", "Capture height",
                "How far above the fighters blocks are recorded", 48, 16, 96, 16, v -> v + " blocks");
        public static final IntOption NEARBY = new IntOption("replay.nearby", "Nearby players",
                "Record other players within this distance of the fight", 32, 0, 64, 4, v -> v == 0 ? "Off" : v + " blocks");
        public static final ChoiceOption PLACE = new ChoiceOption("replay.place", "Where it plays",
                "On the real spot when the blocks there still match, or always rebuilt above you", 0, "Where it happened", "Above me");
        public static final ChoiceOption CAMERA = new ChoiceOption("replay.camera", "Starting camera",
                "The camera a 3D replay opens with (1-6 switch while watching)", 2,
                "Free camera", "Orbit", "Broadcast", "Your view", "Their view", "Camera path");
        public static final IntOption FLY_SPEED = new IntOption("replay.flySpeed", "Free camera speed",
                "Blocks per second when flying the free camera", 10, 2, 40, 2, v -> v + " b/s");
        public static final BoolOption SMOOTH_FLY = new BoolOption("replay.smoothFly", "Smooth free camera",
                "The free camera speeds up and glides to a stop, for smoother shots. Off: it starts and stops at once", true);
        public static final IntOption ORBIT = new IntOption("replay.orbit", "Orbit distance",
                "How far the orbit camera circles from the fight", 8, 3, 30, 1, v -> v + " blocks");
        public static final BoolOption NAMETAGS = new BoolOption("replay.nametags", "Names above players",
                "Show small names over the players in the 3D replay", true);
        public static final BoolOption SOUNDS = new BoolOption("replay.sounds", "Hit sounds in replays",
                "Play hit sounds as the replay reaches each hit", true);
        public static final ChoiceOption SOUND_STYLE = new ChoiceOption("replay.soundStyle", "Replay hit sounds",
                "The game's own combat sounds where each hit lands, or your hit tier sounds", 0,
                "Game sounds", "Hit tier sounds");
        public static final BoolOption HITBOXES = new BoolOption("replay.hitboxes", "Hitboxes",
                "Draw both fighters' hitboxes in the 3D replay (B while watching)", true);
        public static final BoolOption REACH_LINES = new BoolOption("replay.reachLines", "Reach lines",
                "On each hit, a line from the attacker's eyes to the closest point they could reach, with the distance", true);
        public static final BoolOption DISTANCE = new BoolOption("replay.distance", "Distance line",
                "A line between the fighters with how far apart they are (your eyes to their hitbox)", true);
        public static final IntOption SESSION_STORAGE = new IntOption("replay.sessionStorage", "Recording storage",
                "The most disk space recordings may use; the oldest are deleted past this", 10, 1, 100, 1, v -> v + " GB");
        public static final BoolOption SESSION_BADGE = new BoolOption("replay.sessionBadge", "Recording badge",
                "Show a small REC badge with the time while you are recording", true);
        public static final IntOption KEPT = new IntOption("replay.kept", "Replays kept",
                "Older fights keep their stats but lose their replay", 30, 5, 150, 5, v -> v + " fights");
        public static final ChoiceOption VIDEO_FPS = new ChoiceOption("replay.videoFps", "Video frame rate",
                "60 fps needs the game above 60 FPS while recording", 0, "30 fps", "60 fps");
        public static final ChoiceOption VIDEO_QUALITY = new ChoiceOption("replay.videoQuality", "Video quality",
                "Higher quality makes bigger files", 1, "Small", "Normal", "High");
        public static final TextOption FFMPEG = new TextOption("replay.ffmpeg", "ffmpeg path",
                "Set with /vantage ffmpeg <path> (empty: look in the usual places)", "");
    }

    public static final class Share {
        public static final TextOption PAGE_URL = new TextOption("share.pageUrl", "Stats page address",
                "Where shared links open. Empty: Vantage's own stats page. Set with /vantage site <address>.", "");
    }

    /** Updates and what the Vantage team sends to every client (General page; see vantage.remote). */
    public static final class Updates {
        public static final ChoiceOption AUTO_UPDATE = new ChoiceOption("updates.auto", "Auto-update",
                "When a new Vantage release is out: download it and swap it in when you close the game, just tell you, or do nothing",
                0, "Install on restart", "Just tell me", "Off");
        public static final BoolOption ANNOUNCEMENTS = new BoolOption("updates.announcements", "Vantage announcements",
                "Show news from the Vantage team in chat when you join a world", true);
        /** Staff only: the Mod Mode tag above your name. Not shown on any page except the Staff page. */
        public static final BoolOption MOD_MODE = new BoolOption("staff.modMode", "Mod Mode",
                "Show a MOD MODE tag above your name to every Vantage player (Vantage staff only)", false);
    }

    /** Live coaching (Coach page). Only reads what you could see or hear yourself. */
    public static final class Coach {
        public static final String[] FOCUS_NAMES = {"Everything", "Count their heals", "Never fight on an edge",
                "Only favoured fights", "Watch for third players", "Disengage early", "Sword mechanics"};
        public static final ChoiceOption MODE = new ChoiceOption("coach.mode", "Gamemode",
                "What you're playing. Picks which reads and tips the coach gives (heals, totems, pearls, mace drops...)",
                0, vantage.coach.CoachMode.labels());
        public static final BoolOption AUTO_MODE = new BoolOption("coach.autoMode", "Switch with what I play",
                "Picks the gamemode for the Coach and Skill Tier from your kit (armour, weapons, pots, crystals...) and the server's sidebar. Never mid-fight. A mode you pick yourself stays until your kit changes", true);
        public static final ChoiceOption FOCUS = new ChoiceOption("coach.focus", "Focus this session",
                "Train one habit at a time: only that kind of prompt shows, with a tally for the session", 0, FOCUS_NAMES);
        public static final BoolOption READS = new BoolOption("coach.reads", "Opponent reads",
                "Prompts when you see the opponent eat, drink, splash a potion or throw a pearl, with a running count", true);
        public static final BoolOption ENGAGE = new BoolOption("coach.engage", "Check before fighting",
                "Warns when a player comes at you while your health or armour is low, or they hold the high ground", true);
        public static final BoolOption EDGES = new BoolOption("coach.edges", "Edges, void and lava",
                "Warns when a fight drifts next to a big drop, the void or lava", true);
        public static final BoolOption THIRD = new BoolOption("coach.third", "Third players",
                "Warns when another player you can see or hear comes toward your fight", true);
        public static final BoolOption DISENGAGE = new BoolOption("coach.disengage", "Back off early",
                "Tells you to reset while it's still possible: losing the trade at low health, or chasing too far", true);
        public static final BoolOption CHAT = new BoolOption("coach.chat", "Coach messages in chat",
                "Also post the coach's after-fight lines (work on, why you lost, the breakdown, your tier) and gamemode switches in chat. Off: they stay on the Coach panel, the Coach page and replays", false);
        public static final BoolOption REVIEW = new BoolOption("coach.review", "Review after a loss",
                "After a lost fight, names the decision that most likely led to it, on the panel and in Replays", true);
        public static final IntOption LOW_HEALTH = new IntOption("coach.lowHealth", "Low health",
                "Below this much health a fight is not in your favour", 12, 4, 18, 1, v -> String.format("%.1f \u2764", v / 2.0));
        public static final IntOption LOW_ARMOR = new IntOption("coach.lowArmor", "Worn armour",
                "A piece of your armour below this durability counts as worn", 15, 5, 50, 5, v -> v + "%");
        public static final IntOption THIRD_RANGE = new IntOption("coach.thirdRange", "Third player range",
                "How close another player must be to count as joining your fight", 20, 8, 40, 2, v -> v + " blocks");
        public static final ChoiceOption AMOUNT = new ChoiceOption("coach.amount", "Tip amount",
                "How often live tips show in a fight. Few: only what needs an answer now. Normal: more kinds of tips. Lots: a tip whenever there's something to say, and advice in quiet moments",
                2, "Few", "Normal", "Lots");
        public static final BoolOption ADAPT = new BoolOption("coach.adapt", "Adapt to me",
                "Learns which tips you follow and which help: tips you've got show less, ones you skip and ones for your weakest skills show sooner", true);
        public static final BoolOption REPLAY_PAUSE = new BoolOption("coach.replayPause", "Pause on key moments",
                "On the replay's Coach tab, playback stops on big mistakes (getting comboed, crit out, swinging out of range, late jump resets) so you can look", true);
        public static final BoolOption SOUND = new BoolOption("coach.sound", "Warning sound",
                "A short sound with red warnings (edge, void, third player, back off)", true);
    }

    /**
     * Small game tweaks (1.3.3-beta.22): toggle sprint and sneak, the time and weather you see, the damage tint,
     * nametags, hitbox colours, chat and the scoreboard. Ideas from Polyfrost's mods, written fresh for Vantage.
     */
    public static final class Tweaks {
        // movement
        public static final BoolOption TOGGLE_SPRINT = new BoolOption("tweaks.toggleSprint", "Toggle sprint",
                "Sprint stays on without holding the key. The Toggle sprint key in Controls flips it", false);
        /** Toggle sneak's on/off, kept across restarts like toggle sprint. Flipped with its key. */
        public static final BoolOption TOGGLE_SNEAK = new BoolOption("tweaks.toggleSneak", "Toggle sneak",
                "Sneak stays on without holding the key. The Toggle sneak key in Controls flips it", false);
        public static final BoolOption SNEAK_OFF_FLYING = new BoolOption("tweaks.sneakOffFlying", "Stop sneaking to fly",
                "Toggle sneak turns itself off when you start flying, so you don't sink", true);

        // world look
        public static final BoolOption TIME = new BoolOption("tweaks.time", "Change the time",
                "Show a time of day you pick. Only what you see changes; the server's time stays the same", false);
        public static final IntOption TIME_OF_DAY = new IntOption("tweaks.timeOfDay", "Time of day",
                "The time you see. 6:00 is sunrise, 18:00 sunset", 720, 0, 1435, 15, Tweaks::clock);
        public static final BoolOption REAL_TIME = new BoolOption("tweaks.realTime", "Use my real time",
                "Follow your computer's clock instead of the slider", false);
        public static final ChoiceOption WEATHER = new ChoiceOption("tweaks.weather", "Weather",
                "The weather you see. Only you see it; the server's weather stays the same", 0,
                "Server's", "Clear", "Rain", "Thunder");
        public static final IntOption WEATHER_STRENGTH = new IntOption("tweaks.weatherStrength", "Weather strength",
                "How heavy the rain or storm you picked is", 100, 10, 100, 5, Prefs::pct);

        // damage tint
        public static final BoolOption TINT = new BoolOption("tweaks.tint", "Custom damage tint",
                "Change the red flash players and mobs get when they're hurt", false);
        public static final ColorOption TINT_COLOR = new ColorOption("tweaks.tintColor", "Tint colour",
                "The colour of the hurt flash", 0xFFFF0000, false);
        public static final IntOption TINT_OPACITY = new IntOption("tweaks.tintOpacity", "Tint strength",
                "How strong the hurt flash is. The game's own is 70%", 70, 0, 100, 5, Prefs::pct);

        // nametags
        public static final BoolOption OWN_NAMETAG = new BoolOption("tweaks.ownNametag", "Your own nametag",
                "Show your nametag above you in third person (F5)", false);
        public static final BoolOption HIDE_NAMETAGS = new BoolOption("tweaks.hideNametags", "Hide all nametags",
                "Hide the names above players and mobs", false);
        public static final IntOption TAG_SCALE = new IntOption("tweaks.tagScale", "Size",
                "How big nametags are", 100, 50, 200, 5, Prefs::pct);
        public static final IntOption TAG_BG_OPACITY = new IntOption("tweaks.tagBgOpacity", "Background opacity",
                "How see-through the box behind names is; 0 hides it", 25, 0, 100, 5, Prefs::pct);
        public static final ColorOption TAG_BG_COLOR = new ColorOption("tweaks.tagBgColor", "Background colour",
                "The colour of the box behind names", 0xFF000000, true);
        public static final BoolOption TAG_SHADOW = new BoolOption("tweaks.tagShadow", "Text shadow",
                "A shadow under nametag text, so it reads on any background", false);
        public static final BoolOption TAG_THROUGH_WALLS = new BoolOption("tweaks.tagThroughWalls", "See through walls",
                "Faintly show names behind blocks, like the game does", true);
        public static final BoolOption TAG_HEALTH = new BoolOption("tweaks.tagHealth", "Show health",
                "Players' health after their name", false);
        public static final BoolOption TAG_PING = new BoolOption("tweaks.tagPing", "Show ping",
                "Players' ping after their name", false);
        public static final BoolOption ROLE_BADGES = new BoolOption("tweaks.roleBadges", "Vantage badges",
                "The Vantage logo next to the names of Vantage players, coloured by their role", true);
        public static final BoolOption TAB_BADGES = new BoolOption("tweaks.tabBadges", "Badges in the tab list",
                "The Vantage logo before Vantage players' names in the tab list too", true);
        public static final BoolOption SHOW_TIERS = new BoolOption("tweaks.showTiers", "Tiers by names",
                "Show Vantage players' skill tier before their name, like \"HT3 | Name\", on nametags and in the tab list", true);
        public static final ChoiceOption TIER_SHOWN = new ChoiceOption("tweaks.tierShown", "Tier shown",
                "Which skill tier shows by names: their highest kit, their overall skill tier, or one kit", 0, vantage.badge.TierTags.choices());
        public static final ChoiceOption TIER_COLORS = new ChoiceOption("tweaks.tierColors", "Tier colour",
                "How tiers are coloured: gold, silver and bronze by tier, the player's role colour, or white", 0,
                "Tier colours", "Role colour", "White");
        public static final ChoiceOption TIER_SEPARATOR = new ChoiceOption("tweaks.tierSeparator", "Tier separator",
                "What goes between the tier and the name", 0, "HT3 | Name", "HT3 • Name", "[HT3] Name", "HT3 Name");
        public static final BoolOption SHARE_TIER = new BoolOption("tweaks.shareTier", "Share my tier",
                "Send your skill tiers with your check-in so other Vantage players can see your tier", true);
        public static final BoolOption CHECK_IN = new BoolOption("tweaks.checkIn", "Show others you use Vantage",
                "Check in with the Vantage server (your Minecraft UUID only) so Vantage players see each other's logo", true);
        public static final BoolOption NICK_HIDER = new BoolOption("tweaks.nickHider", "Nick hider",
                "Show a nick in place of your name everywhere on your screen. Only you see it", false);
        public static final TextOption NICK = new TextOption("tweaks.nick", "Your nick",
                "What your name turns into. Set with /vantage nick <name>", "");
        public static final TextOption SERVER_NICK = new TextOption("tweaks.serverNick", "Server nick",
                "A nick the server gave you, hidden too. Set with /vantage servernick <name>", "");
        public static final BoolOption HIDE_SKIN = new BoolOption("tweaks.hideSkin", "Hide your skin",
                "With the nick hider on, you wear the default skin on your own screen", false);

        // hitboxes (shown with F3 + B)
        public static final BoolOption HITBOX = new BoolOption("tweaks.hitbox", "Custom hitbox colours",
                "Recolour the hitboxes you turn on with F3 + B", false);
        public static final ColorOption HITBOX_COLOR = new ColorOption("tweaks.hitboxColor", "Hitbox",
                "The outline of every hitbox", 0xFFFFFFFF, true);
        public static final ColorOption HITBOX_TARGET = new ColorOption("tweaks.hitboxTarget", "Looked at",
                "The hitbox of whatever is under your crosshair", 0xFF55FF55, false);
        public static final ColorOption HITBOX_HURT = new ColorOption("tweaks.hitboxHurt", "Can't be hit yet",
                "While a player or mob is still in its hurt time after a hit (i-frames)", 0xFFFF5555, false);
        public static final ColorOption HITBOX_EYES = new ColorOption("tweaks.hitboxEyes", "Eye line",
                "The thin line at eye height", 0xFFFF0000, false);

        // chat and scoreboard
        // 1.3.6-beta.20: the sound-only parts of Mace Optimizer and Anchor Optimizer (ideas only)
        public static final BoolOption INSTANT_MACE = new BoolOption("tweaks.instantMace", "Instant mace smash sound",
                "Hear a mace smash the moment you hit, not after your ping. Only the sound: the hit itself is still the server's call", false);
        public static final BoolOption INSTANT_ANCHOR = new BoolOption("tweaks.instantAnchor", "Instant anchor charge sound",
                "Hear a respawn anchor charge the moment you add glowstone, not after your ping. Only the sound: the anchor changes when the server says", false);
        public static final BoolOption STACK_CHAT = new BoolOption("tweaks.stackChat", "Stack repeated messages",
                "The same message twice in a row shows once with a count, like \"Hello (x3)\"", true);
        public static final BoolOption HIDE_SCORES = new BoolOption("tweaks.hideScores", "Hide scoreboard numbers",
                "Hide the red numbers on the right of the sidebar scoreboard", false);

        /** 0..1439 minutes as "06:30". */
        static String clock(int minutes) { return String.format("%02d:%02d", minutes / 60, minutes % 60); }
    }

    /** FPS boosts (1.3.5-beta.19); see vantage.perf.Performance. */
    public static final class Performance {
        private static String blocks(int v) { return v + " blocks"; }

        public static final BoolOption BACKGROUND_FPS = new BoolOption("perf.backgroundFps", "Lower FPS in the background",
                "Cap the frame rate while you're tabbed out, so your PC stays cool and fast for when you come back", true);
        public static final IntOption BACKGROUND_LIMIT = new IntOption("perf.backgroundLimit", "Background FPS",
                "The frame rate while the game isn't the window you're using", 30, 5, 60, 5, v -> v + " FPS");
        // 1.3.6-beta.18: frame-rate states after Dynamic FPS (MIT, ideas only): minimized, idle, and a clean-up on tab-out
        public static final BoolOption MINIMIZED_PAUSE = new BoolOption("perf.minimizedPause", "Almost stop when minimized",
                "Draw 1 frame a second while the game is minimized, instead of the game's 10", true);
        public static final BoolOption IDLE_FPS = new BoolOption("perf.idleFps", "Lower FPS when idle",
                "Cap the frame rate when you haven't touched the mouse or keyboard for a while (never during a fight)", true);
        public static final IntOption IDLE_MINUTES = new IntOption("perf.idleMinutes", "Idle after",
                "How long without input before the idle cap starts", 3, 1, 15, 1, v -> v + (v == 1 ? " minute" : " minutes"));
        public static final IntOption IDLE_LIMIT = new IntOption("perf.idleLimit", "Idle FPS",
                "The frame rate while you're idle", 30, 5, 60, 5, v -> v + " FPS");
        public static final BoolOption CLEAN_ON_TABOUT = new BoolOption("perf.cleanOnTabOut", "Free memory when you tab out",
                "Tidy up unused memory once each time you leave the game window, so it isn't done mid-fight later", false);
        // 1.3.6-beta.19: HUD caching. Index 0 is every frame; the rest are refreshes per second
        public static final ChoiceOption HUD_REFRESH = new ChoiceOption("perf.hudRefresh", "HUD refresh rate",
                "How often Vantage's HUD is drawn again. It's drawn as one picture, and in between the game just shows that picture, which costs almost nothing",
                2, "Every frame", "240 a second", "120 a second", "60 a second");
        // 1.3.6-beta.25: switches for the optimizations that used to be always on
        public static final BoolOption HUD_PICTURE = new BoolOption("perf.hudPicture", "Draw the HUD as one picture",
                "Draw Vantage's HUD into one picture at the refresh rate below and show that picture in between. Off draws every element every frame", true);
        public static final BoolOption HUD_BATCH = new BoolOption("perf.hudBatch", "Batch HUD boxes",
                "Keep every rounded box Vantage draws in one shared texture, so the game draws them all at once instead of one by one (the idea of GUI batching mods like ImmediatelyFast)", true);
        public static final BoolOption TEXT_CACHE = new BoolOption("perf.textCache", "Keep HUD text layout",
                "Remember how each piece of HUD text is laid out instead of working it out again every frame", true);
        public static final BoolOption NAMETAG_REUSE = new BoolOption("perf.nametagReuse", "Reuse nametag layout",
                "When a player's nametag hasn't changed, hand the game last frame's copy so it keeps its text layout instead of redoing it", true);
        public static int hudRefreshHz() { return switch (HUD_REFRESH.i()) { case 1 -> 240; case 2 -> 120; case 3 -> 60; default -> 0; }; }
        public static final BoolOption ENTITY_CULL = new BoolOption("perf.entityCull", "Hide far mobs and objects",
                "Don't draw mobs, dropped items, armour stands and other objects past the distance below. Players and projectiles always show", false);
        public static final IntOption ENTITY_DISTANCE = new IntOption("perf.entityDistance", "Mob and object distance",
                "How far away mobs and objects are still drawn", 48, 16, 128, 8, Performance::blocks);
        public static final BoolOption PARTICLE_CULL = new BoolOption("perf.particleCull", "Hide far particles",
                "Don't make particles past the distance below. Big fights and lobbies spawn thousands", false);
        public static final IntOption PARTICLE_DISTANCE = new IntOption("perf.particleDistance", "Particle distance",
                "How far away particles still show", 24, 8, 64, 4, Performance::blocks);
        // 1.3.6-beta.20: block entities, after Titanium's block entity culling (LGPL, ideas only)
        public static final BoolOption BLOCK_ENTITY_CULL = new BoolOption("perf.blockEntityCull", "Hide far chests, signs and heads",
                "Don't draw chests, signs, heads, banners, beds and other block entities past the distance below. Lobbies are full of them. Beacons always show", false);
        public static final IntOption BLOCK_ENTITY_DISTANCE = new IntOption("perf.blockEntityDistance", "Chest, sign and head distance",
                "How far away block entities are still drawn", 32, 8, 96, 4, Performance::blocks);
        // 1.3.6-beta.22: culling after MoreCulling's ideas (none of its code): leaf faces, sign text, item frames
        public static final ChoiceOption LEAF_CULL = new ChoiceOption("perf.leafCull", "Hide hidden leaf faces",
                "Leaves keep their see-through look, but faces pressed against other leaves aren't drawn. Tops and bottoms only is hard to spot; all of them is fastest",
                1, "Off", "Tops and bottoms", "All of them");
        public static final BoolOption SIGN_TEXT_CULL = new BoolOption("perf.signTextCull", "Hide sign text you can't read",
                "Don't draw the writing on the side of a sign facing away from you, or on signs past the distance below", true);
        public static final IntOption SIGN_TEXT_DISTANCE = new IntOption("perf.signTextDistance", "Sign text distance",
                "How far away the writing on signs still shows", 24, 8, 64, 4, Performance::blocks);
        public static final BoolOption FRAME_CULL = new BoolOption("perf.frameCull", "Hide items in far item frames",
                "Don't draw the item or map in an item frame seen from behind, or past the distance below. The frame itself still shows", true);
        public static final IntOption FRAME_DISTANCE = new IntOption("perf.frameDistance", "Item frame distance",
                "How far away items and maps in frames still show", 32, 8, 96, 4, Performance::blocks);
        public static final BoolOption NAMETAG_CULL = new BoolOption("perf.nametagCull", "Hide far nametags",
                "Don't draw nametags past the distance below. Busy lobbies have dozens", false);
        public static final IntOption NAMETAG_DISTANCE = new IntOption("perf.nametagDistance", "Nametag distance",
                "How far away nametags still show", 32, 8, 64, 4, Performance::blocks);
    }
}
