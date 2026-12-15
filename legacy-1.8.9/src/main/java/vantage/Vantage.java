package vantage;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiIngame;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.EnumChatFormatting;
import net.minecraftforge.client.ClientCommandHandler;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.client.event.MouseEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.ArrowLooseEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.entity.player.PlayerUseItemEvent;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.input.Keyboard;
import vantage.coach.LiveCoach;
import vantage.coach.ModeDetect;
import vantage.combat.Cps;
import vantage.combat.FightTracker;
import vantage.config.Config;
import vantage.crosshair.Crosshair;
import vantage.data.FightLog;
import vantage.hud.Hud;
import vantage.tweaks.Tweaks;
import vantage.ui.MenuScreen;

/**
 * Vantage for Minecraft 1.8.9 (Forge): a PvP HUD, custom crosshair, fight tracker with logs, a skill profile and
 * tier per Hypixel mode, and a coach with 1.8.9 advice for each mode. Client-side only; no mixins, all Forge events.
 */
@Mod(modid = Vantage.MODID, name = "Vantage", version = Vantage.VERSION, clientSideOnly = true,
        acceptedMinecraftVersions = "[1.8.9]")
public final class Vantage {
    public static final String MODID = "vantage";
    public static final String VERSION = "0.1.0-beta.1";
    public static final Logger LOG = LogManager.getLogger("Vantage");

    private static KeyBinding openKey;
    private static boolean openNextTick;
    private static String lastTitle;

    @Mod.EventHandler
    public void init(FMLInitializationEvent e) {
        Config.load();
        openKey = new KeyBinding("Open Vantage", Keyboard.KEY_RSHIFT, "Vantage");
        ClientRegistry.registerKeyBinding(openKey);
        MinecraftForge.EVENT_BUS.register(this);
        ClientCommandHandler.instance.registerCommand(new Command());
        new Thread(new Runnable() { public void run() { FightLog.all(); } }, "Vantage fight logs").start();
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (openNextTick) { openNextTick = false; mc.displayGuiScreen(new MenuScreen()); }
        while (openKey.isPressed()) if (mc.currentScreen == null) mc.displayGuiScreen(new MenuScreen());
        if (mc.thePlayer == null || mc.theWorld == null) return;
        try {
            ModeDetect.tick(mc);
            FightTracker.tick(mc);
            pollTitle(mc);
            LiveCoach.tick(mc);
            Tweaks.tick(mc);
        } catch (Throwable t) {
            LOG.error("Vantage tick failed", t);
        }
    }

    /** Hypixel's win and loss screens are titles; Forge has no event for them, so read the HUD's current title. */
    private static void pollTitle(Minecraft mc) {
        GuiIngame gui = mc.ingameGUI;
        if (gui == null) return;
        String title;
        try {
            title = ReflectionHelper.getPrivateValue(GuiIngame.class, gui, "displayedTitle", "field_175201_x");
        } catch (Throwable t) {
            return;
        }
        if (title != null && !title.isEmpty() && !title.equals(lastTitle)) {
            FightTracker.onTitle(EnumChatFormatting.getTextWithoutFormattingCodes(title));
        }
        lastTitle = title;
    }

    @SubscribeEvent
    public void onOverlayPre(RenderGameOverlayEvent.Pre e) {
        if (e.type == RenderGameOverlayEvent.ElementType.CROSSHAIRS && Crosshair.replaces()) {
            e.setCanceled(true);
            Crosshair.render();
        }
    }

    @SubscribeEvent
    public void onOverlayPost(RenderGameOverlayEvent.Post e) {
        if (e.type != RenderGameOverlayEvent.ElementType.ALL) return;
        if (Minecraft.getMinecraft().currentScreen instanceof vantage.hud.HudEditor) return;
        Hud.render(false);
    }

    @SubscribeEvent
    public void onAttack(AttackEntityEvent e) {
        if (e.entityPlayer == Minecraft.getMinecraft().thePlayer) FightTracker.onAttack(e.target);
    }

    @SubscribeEvent
    public void onMouse(MouseEvent e) {
        if (!e.buttonstate || Minecraft.getMinecraft().currentScreen != null) return;
        Cps.click(e.button);
        if (e.button == 0) FightTracker.onLeftClick();
    }

    @SubscribeEvent
    public void onInteract(PlayerInteractEvent e) {
        Minecraft mc = Minecraft.getMinecraft();
        if (e.entityPlayer != mc.thePlayer || !e.world.isRemote) return;
        if (e.action == PlayerInteractEvent.Action.LEFT_CLICK_BLOCK) return;
        FightTracker.onUse(e.entityPlayer.getHeldItem(), e.action == PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK);
    }

    @SubscribeEvent
    public void onArrow(ArrowLooseEvent e) {
        if (e.entityPlayer == Minecraft.getMinecraft().thePlayer && e.entityPlayer.worldObj.isRemote) FightTracker.onArrowLoose();
    }

    @SubscribeEvent
    public void onEat(PlayerUseItemEvent.Finish e) {
        if (e.entityPlayer == Minecraft.getMinecraft().thePlayer && e.entityPlayer.worldObj.isRemote) FightTracker.onEaten(e.item);
    }

    @SubscribeEvent
    public void onSound(PlaySoundEvent e) {
        if ("random.successful_hit".equals(e.name)) FightTracker.onArrowHitSound();
    }

    @SubscribeEvent
    public void onChat(ClientChatReceivedEvent e) {
        if (e.type == 2) return;
        String plain = EnumChatFormatting.getTextWithoutFormattingCodes(e.message.getUnformattedText());
        if (plain != null && ModeDetect.onChat(plain.trim())) e.setCanceled(true);
    }

    @SubscribeEvent
    public void onWorldLoad(WorldEvent.Load e) {
        if (!e.world.isRemote) return;
        FightTracker.onWorldChange();
        ModeDetect.onWorldChange();
    }

    @SubscribeEvent
    public void onNametag(RenderLivingEvent.Specials.Post<?> e) {
        if (e.entity instanceof EntityPlayer) Tweaks.nametag((EntityPlayer) e.entity, e.x, e.y, e.z);
    }

    /** /vantage opens the menu; /vantage mode shows what was detected. */
    private static final class Command extends CommandBase {
        @Override public String getCommandName() { return "vantage"; }

        @Override public String getCommandUsage(ICommandSender sender) { return "/vantage [mode]"; }

        @Override public int getRequiredPermissionLevel() { return 0; }

        @Override public boolean canCommandSenderUseCommand(ICommandSender sender) { return true; }

        @Override
        public void processCommand(ICommandSender sender, String[] args) {
            if (args.length > 0 && args[0].equalsIgnoreCase("mode")) {
                sender.addChatMessage(new ChatComponentText(EnumChatFormatting.AQUA + "[Vantage] " + EnumChatFormatting.RESET
                        + "Mode: " + ModeDetect.current().label + " (detected from " + ModeDetect.source() + ")"));
                return;
            }
            openNextTick = true;
        }
    }
}
