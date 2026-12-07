package vantage;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
//? if >=26.1 {
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
//?} else {
/*import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
*///?}
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import vantage.combat.Combat;
import vantage.combat.FightTracker;
import vantage.config.Prefs;
import vantage.config.Settings;
import vantage.data.FightRecord;
import vantage.data.Store;
import vantage.compat.Gfx;
import vantage.hud.Hud;
import vantage.hud.HudEditorScreen;
import vantage.replay.Replay3D;
import vantage.replay.Replay3DScreen;
import vantage.replay.ReplayRecorder;
import vantage.ui.MenuScreen;
import vantage.compat.Mc;

/** Vantage 1.0 by KwamiX: fight tracking, HUD, BetterHitReg and replays. */
public class Vantage implements ModInitializer {
    public static final String ID = "vantage";
    public static final String VERSION = "1.0.0";
    public static final Logger LOG = LoggerFactory.getLogger(ID);

    private static KeyMapping openKey;

    /** What to open a few ticks from now: chat closes itself after a command, so screens wait for it. */
    private enum Pending { NONE, MENU, EDITOR, REPLAY }

    private static Pending pending = Pending.NONE;
    private static int pendingTicks;
    private static FightRecord pendingReplay;

    private static FightRecord worldReplay;
    private static int worldReplayWait;

    @Override
    public void onInitialize() {
        Prefs.init();
        Hud.init();
        Settings.load();
        Store.load();

        KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(ID, "vantage"));
        KeyMapping key = new KeyMapping("Open Vantage", InputConstants.Type.KEYSYM, InputConstants.KEY_INSERT, category);
        //? if >=26.1 {
        openKey = KeyMappingHelper.registerKeyMapping(key);
        //?} else {
        /*openKey = KeyBindingHelper.registerKeyBinding(key);
        *///?}

        ClientTickEvents.END_CLIENT_TICK.register(Vantage::tick);
        // Before the world ticks, so the replay fighters move in step with real entities
        ClientTickEvents.START_CLIENT_TICK.register(Replay3D::tickActive);

        AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            // Also fires for the integrated server's player; only react to you
            if (player == Minecraft.getInstance().player) {
                try {
                    Combat.onAttack(player, entity);
                } catch (Throwable t) {
                    LOG.debug("attack capture failed", t);
                }
            }
            return InteractionResult.PASS;
        });

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> FightTracker.markDisconnect());
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            try {
                if (ReplayRecorder.active != null) ReplayRecorder.active.stop();
                Replay3D.stopActive();
                FightTracker.end();
            } catch (Throwable t) {
                LOG.warn("Shutdown cleanup failed", t);
            }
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
        //? if >=26.1 {
        LevelRenderEvents.END_MAIN.register(context -> ReplayRecorder.onWorldRendered());
        //?} else {
        /*WorldRenderEvents.END_MAIN.register(context -> ReplayRecorder.onWorldRendered());
        *///?}

        // A Vantage button on the title screen, so fights and replays work without a world
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (screen instanceof TitleScreen) {
                Button button = Button.builder(Component.literal("Vantage"), b -> Mc.setScreen(new MenuScreen())).bounds(4, 4, 64, 20).build();
                //? if >=26.1 {
                Screens.getWidgets(screen).add(button);
                //?} else {
                /*Screens.getButtons(screen).add(button);
                *///?}
            }
        });

        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(ID, "hud"), (context, tickCounter) -> Hud.render(new Gfx(context)));

        Commands.register();
        LOG.info("Vantage {} by KwamiX loaded", VERSION);
    }

    public static void requestMenu() { schedule(Pending.MENU); }

    public static void requestEditor() { schedule(Pending.EDITOR); }

    /** Opens the 3D replay a few ticks from now (after chat closes, when run from a command). */
    public static void requestReplay(FightRecord r) {
        pendingReplay = r;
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

    private static void say(Minecraft mc, String msg) {
        Mc.chat(Component.literal("§c[Vantage] " + msg));
    }

    private static void tick(Minecraft mc) {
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
        Settings.saveIfDirty();
        if (pending != Pending.NONE && --pendingTicks <= 0 && Mc.screen() == null) openPending(mc);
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
                String why = Replay3D.open(r, null);
                if (why != null) say(mc, why);
            }
            default -> {}
        }
    }
}
