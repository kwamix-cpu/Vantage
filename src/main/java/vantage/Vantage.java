package vantage;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import vantage.combat.BetterHitReg;
import vantage.combat.Combat;
import vantage.combat.FightTracker;
import vantage.config.Prefs;
import vantage.config.Settings;
import vantage.data.FightRecord;
import vantage.data.Store;
import vantage.compat.Hooks;
import vantage.hud.Hud;
import vantage.hud.HudEditorScreen;
import vantage.replay.Replay3D;
import vantage.replay.Replay3DScreen;
import vantage.replay.ReplayRecorder;
import vantage.ui.MenuScreen;
import vantage.compat.Mc;

/** Vantage 1.1 by KwamiX: fight tracking, HUD, optimizer and replays. */
public class Vantage implements ModInitializer {
    public static final String ID = "vantage";
    /** The version in the jar's fabric.mod.json, so the General page never shows an old number. */
    public static final String VERSION = net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("vantage")
            .map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("1.3.3");
    public static final Logger LOG = LoggerFactory.getLogger(ID);

    private static KeyMapping openKey;
    private static KeyMapping crosshairKey;
    private static KeyMapping recordKey;

    public static KeyMapping crosshairKey() { return crosshairKey; }

    /** The key bound to a key mapping as the menus show it ("V"), or null when there's none. */
    public static String keyName(KeyMapping k) {
        try {
            if (k == null || k.isUnbound()) return null;
            return k.getTranslatedKeyMessage().getString();
        } catch (Throwable t) {
            return null;
        }
    }

    /** What to open a few ticks from now: chat closes itself after a command, so screens wait for it. */
    private enum Pending { NONE, MENU, EDITOR, REPLAY }

    private static Pending pending = Pending.NONE;
    private static int pendingTicks;
    private static FightRecord pendingReplay;
    private static boolean pendingCoached;

    private static FightRecord worldReplay;
    private static int worldReplayWait;

    @Override
    public void onInitialize() {
        Prefs.init();
        Hud.init();
        Settings.load();
        Prefs.Appearance.migrate();
        Store.load();

        openKey = Hooks.key("Open Vantage", 260); // Insert
        crosshairKey = Hooks.key("Toggle custom crosshair", -1); // unbound until you pick a key
        recordKey = Hooks.key("Start / stop recording", 298); // F9
        vantage.tweaks.Tweaks.init();
        vantage.badge.Roles.init();
        vantage.remote.Remote.init();
        vantage.remote.Updater.init();

        ClientTickEvents.END_CLIENT_TICK.register(Vantage::tick);
        // Before your player reads its input: toggle sprint / sneak (only when you turn them on).
        // Movement keys are otherwise left entirely to vanilla.
        ClientTickEvents.START_CLIENT_TICK.register(mc -> {
            try {
                vantage.tweaks.Tweaks.startTick(mc);
            } catch (Throwable t) {
                LOG.debug("toggle sprint / sneak failed", t);
            }
        });
        // Before the world ticks, so the replay fighters move in step with real entities
        ClientTickEvents.START_CLIENT_TICK.register(Replay3D::tickActive);
        // Whole-session replays: feed the replay world before it ticks; your own movement after the tick
        ClientTickEvents.START_CLIENT_TICK.register(mc -> {
            try {
                vantage.session.SessionPlayer.tick(mc);
            } catch (Throwable t) {
                LOG.warn("Session replay tick failed", t);
            }
        });
        ClientTickEvents.END_CLIENT_TICK.register(vantage.session.SessionRecorder::tick);
        // Watching a replay through someone's eyes: their hand moves like yours does
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            try {
                vantage.replay.PovView.tick();
            } catch (Throwable t) {
                LOG.debug("replay first-person hand failed", t);
            }
        });

        AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            // Also fires for the integrated server's player; only react to you
            if (player == Minecraft.getInstance().player) {
                try {
                    Combat.onAttack(player, entity);
                    vantage.tweaks.InstantSounds.onAttack(player, entity);
                } catch (Throwable t) {
                    LOG.debug("attack capture failed", t);
                }
            }
            return InteractionResult.PASS;
        });

        // UHC coaching: which webs, blocks and buckets you place (read only; the click always goes through unchanged)
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (player == Minecraft.getInstance().player) vantage.coach.ShieldCoach.onUseBlock(player, hand, hit);
            if (player == Minecraft.getInstance().player) vantage.tweaks.InstantSounds.onUseBlock(player, hand, hit);
            return InteractionResult.PASS;
        });
        net.fabricmc.fabric.api.event.player.UseItemCallback.EVENT.register((player, level, hand) -> {
            if (player == Minecraft.getInstance().player) vantage.coach.ShieldCoach.onUseItem(player, hand);
            if (player == Minecraft.getInstance().player) vantage.coach.GuideCoach.onUseItem(player, hand);
            return InteractionResult.PASS;
        });

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> FightTracker.markDisconnect());
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            try {
                if (ReplayRecorder.active != null) ReplayRecorder.active.stop();
                Replay3D.stopActive();
                FightTracker.end();
                vantage.session.SessionRecorder.shutdown();
            } catch (Throwable t) {
                LOG.warn("Shutdown cleanup failed", t);
            }
            vantage.remote.Updater.onStopping();
            Settings.save();
            Store.saveNow();
        });

        // Kill feed and duel results decide WIN / LOSS on servers that hide deaths
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            try {
                FightTracker.onChat(message.getString());
            } catch (Throwable t) {
                LOG.debug("chat read failed", t);
            }
        });

        // After the world is drawn and before menus: grab the frame for MP4 recording
        Hooks.afterWorld(ReplayRecorder::onWorldRendered);

        // A Vantage button on the title screen, so fights and replays work without a world
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (screen instanceof TitleScreen) {
                Button button = Button.builder(Component.literal("Vantage"), b -> Mc.setScreen(new MenuScreen())).bounds(4, 4, 64, 20).build();
                Hooks.addButton(screen, button);
            } else if (screen instanceof PauseScreen && client.level != null && vantage.session.SessionPlayer.active() == null) {
                // Record / Stop right where you'd look for it
                Button button = Button.builder(recordLabel(), b -> {
                    toggleRecording();
                    b.setMessage(recordLabel());
                }).bounds(4, 4, 110, 20).build();
                Hooks.addButton(screen, button);
            }
        });

        Hooks.hud(g -> {
            Hud.render(g);
            vantage.session.SessionHud.draw(g);
        });

        Commands.register();
        LOG.info("Vantage {} by KwamiX loaded", VERSION);
    }

    public static void requestMenu() { schedule(Pending.MENU); }

    public static void requestEditor() { schedule(Pending.EDITOR); }

    /** Opens the 3D replay a few ticks from now (after chat closes, when run from a command). */
    public static void requestReplay(FightRecord r) { requestReplay(r, false); }

    /** Opens the 3D replay, coached or not, a few ticks from now. */
    public static void requestReplay(FightRecord r, boolean coached) {
        pendingReplay = r;
        pendingCoached = coached;
        schedule(Pending.REPLAY);
    }

    private static void schedule(Pending p) {
        pending = p;
        pendingTicks = 3;
    }

    /** A replay chosen on the title screen, started once a world has loaded. */
    public static void queueWorldReplay(FightRecord r) {
        worldReplay = r;
        worldReplayWait = 0;
    }

    private static Component recordLabel() {
        return Component.literal(vantage.session.SessionRecorder.recording()
                ? "\u25a0 Stop recording" : "\u25cf Record");
    }

    /** Starts or stops a session recording and says what happened. */
    public static void toggleRecording() {
        boolean was = vantage.session.SessionRecorder.recording();
        String msg = vantage.session.SessionRecorder.toggle();
        boolean ok = was != vantage.session.SessionRecorder.recording();
        Mc.chat(Component.literal((ok ? "\u00a7a" : "\u00a7c") + "[Vantage] " + msg));
    }

    private static void say(Minecraft mc, String msg) {
        Mc.chat(Component.literal("§c[Vantage] " + msg));
    }

    private static void tick(Minecraft mc) {
        vantage.combat.AttackQueue.tick();
        try {
            vantage.remote.Remote.tick(mc);
            vantage.remote.Updater.tick(mc);
        } catch (Throwable t) {
            LOG.debug("remote config tick failed", t);
        }
        if (worldReplay != null && mc.player != null && mc.level != null) {
            // give the world a moment to load around you before the fighters appear
            if (++worldReplayWait >= 40 && Mc.screen() == null) {
                FightRecord r = worldReplay;
                worldReplay = null;
                String why = Replay3D.open(r, null);
                if (why != null) say(mc, why);
            }
        }
        FightTracker.tick(mc);
        try {
            vantage.coach.ModeDetect.tick(mc);
        } catch (Throwable t) {
            LOG.debug("gamemode detect failed", t);
        }
        try {
            vantage.coach.Coach.tick(mc);
        } catch (Throwable t) {
            LOG.debug("coach tick failed", t);
        }
        BetterHitReg.tick(mc);
        try {
            vantage.perf.Performance.tick(mc);
        } catch (Throwable t) {
            LOG.debug("performance tick failed", t);
        }
        try {
            vantage.tweaks.Tweaks.endTick(mc);
        } catch (Throwable t) {
            LOG.debug("tweaks tick failed", t);
        }
        Settings.saveIfDirty();
        if (pending != Pending.NONE && --pendingTicks <= 0 && Mc.screen() == null) openPending(mc);
        while (crosshairKey.consumeClick()) Prefs.Crosshair.ENABLED.toggle();
        while (recordKey.consumeClick()) {
            if (mc.level != null && vantage.session.SessionPlayer.active() == null) toggleRecording();
        }
        while (openKey.consumeClick()) {
            if (Mc.screen() instanceof Replay3DScreen) continue;
            if (Mc.screen() == null) Mc.setScreen(new MenuScreen());
        }
    }

    private static void openPending(Minecraft mc) {
        Pending p = pending;
        pending = Pending.NONE;
        switch (p) {
            case MENU -> Mc.setScreen(new MenuScreen());
            case EDITOR -> Mc.setScreen(new HudEditorScreen(null));
            case REPLAY -> {
                FightRecord r = pendingReplay;
                pendingReplay = null;
                String why = pendingCoached ? Replay3D.openCoached(r, null) : Replay3D.open(r, null);
                if (why != null) say(mc, why);
            }
            default -> {}
        }
    }
}
