package vantage.compat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Game calls whose names differ between Minecraft versions. */
public final class Mc {
    private Mc() {}

    /** The class of resource ids (Identifier from 1.21.11, ResourceLocation before). */
    public static final Class<?> ID_CLASS = net.minecraft.resources.Identifier.class;

    public static net.minecraft.resources.Identifier id(String path) { return net.minecraft.resources.Identifier.fromNamespaceAndPath("vantage", path); }

    public static Object parseId(String id) { return net.minecraft.resources.Identifier.parse(id); }

    /** "minecraft:overworld" and so on. */
    public static String dimension(net.minecraft.client.multiplayer.ClientLevel level) { return level.dimension().identifier().toString(); }

    public static Screen screen() { return Minecraft.getInstance().gui.screen(); }

    public static void setScreen(Screen s) { Minecraft.getInstance().gui.setScreen(s); }

    public static boolean hudHidden() { return Minecraft.getInstance().gui.hud.isHidden(); }

    public static void setHudHidden(boolean hidden) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.gui.hud.isHidden() != hidden) mc.gui.hud.toggle();
    }

    /** A message in your chat (only you see it). */
    public static void chat(Component c) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) mc.player.sendSystemMessage(c);
    }

    /** A title in the middle of the screen, with an optional smaller line under it. */
    public static void title(Component title, Component subtitle) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        mc.gui.hud.setTimes(10, 80, 20);
        mc.gui.hud.setSubtitle(subtitle == null ? Component.empty() : subtitle);
        mc.gui.hud.setTitle(title);
    }

    /** The item with this id ("minecraft:diamond_sword"), or null. Unobfuscated, so a lookup by method name is safe here. */
    public static net.minecraft.world.item.Item item(String id) throws Exception {
        Object o = registryLookup(net.minecraft.core.registries.BuiltInRegistries.ITEM, id);
        return o instanceof net.minecraft.world.item.Item i ? i : null;
    }

    /** The block with this id ("minecraft:stone"), or null. */
    public static net.minecraft.world.level.block.Block block(String id) throws Exception {
        Object o = registryLookup(net.minecraft.core.registries.BuiltInRegistries.BLOCK, id);
        return o instanceof net.minecraft.world.level.block.Block b ? b : null;
    }

    private static Object registryLookup(Object registry, String id) throws Exception {
        for (String name : new String[]{"getValue", "get"}) {
            for (java.lang.reflect.Method m : registry.getClass().getMethods()) {
                if (m.getName().equals(name) && m.getParameterCount() == 1 && m.getParameterTypes()[0].isAssignableFrom(ID_CLASS)) {
                    Object o = m.invoke(registry, parseId(id));
                    if (o instanceof java.util.Optional<?> opt) o = opt.orElse(null);
                    if (o != null && !(o instanceof net.minecraft.world.item.Item) && !(o instanceof net.minecraft.world.level.block.Block))
                        o = o.getClass().getMethod("value").invoke(o); // a Holder
                    return o;
                }
            }
        }
        return null;
    }

    /** Opens a file or folder with the system's default app. */
    public static boolean openPath(java.nio.file.Path file) {
        for (String cls : new String[]{"net.minecraft.util.Util", "net.minecraft.Util"}) {
            try {
                Object platform = Class.forName(cls).getMethod("getPlatform").invoke(null);
                for (java.lang.reflect.Method m : platform.getClass().getMethods()) {
                    if (m.getParameterCount() != 1) continue;
                    Class<?> p = m.getParameterTypes()[0];
                    if (m.getName().equals("openPath") && p == java.nio.file.Path.class) { m.invoke(platform, file); return true; }
                    if (m.getName().equals("openFile") && p == java.io.File.class) { m.invoke(platform, file.toFile()); return true; }
                    if (m.getName().equals("openUri") && p == java.net.URI.class) { m.invoke(platform, file.toUri()); return true; }
                }
            } catch (Throwable ignored) {
            }
        }
        return false;
    }

    public static boolean cameraReady() { return Minecraft.getInstance().gameRenderer.mainCamera().isInitialized(); }

    /** Rebuilds every chunk mesh, as the game does when a block-look setting changes. */
    public static void reloadChunks() { var x = Minecraft.getInstance().levelExtractor; if (x != null) x.allChanged(); }

    public static net.minecraft.world.phys.Vec3 cameraPos() { return Minecraft.getInstance().gameRenderer.mainCamera().position(); }

    public static org.joml.Vector3fc cameraForward() { return Minecraft.getInstance().gameRenderer.mainCamera().forwardVector(); }

    /** Buffer usage: map for reading + copy destination (the same flags Minecraft's screenshots use). */
    private static final int USAGE_READBACK = 9;

    /** Copies the current frame off the GPU and hands its pixels to sink once they are ready. */
    public static void captureFrame(int frameBytes, java.util.function.Consumer<java.nio.ByteBuffer> sink) {
        Minecraft mc = Minecraft.getInstance();
        com.mojang.renderpearl.api.device.GpuDevice device = com.mojang.blaze3d.systems.RenderSystem.getDevice();
        com.mojang.renderpearl.api.commands.CommandEncoder encoder = device.createCommandEncoder();
        com.mojang.renderpearl.api.buffers.GpuBuffer buffer = device.createBuffer(() -> "Vantage video frame", USAGE_READBACK, (long) frameBytes);
        encoder.copyTextureToBuffer(mc.gameRenderer.mainRenderTarget().getColorTexture(), buffer, 0L, () -> {
            com.mojang.renderpearl.api.buffers.GpuBufferSlice.MappedView view = null;
            try {
                view = buffer.map(true, false);
                sink.accept(view.data());
            } catch (Throwable t) {
                vantage.Vantage.LOG.debug("frame readback failed", t);
            } finally {
                if (view != null) view.close();
                buffer.close();
            }
        }, 0);
        encoder.submit();
    }

    /** Frames drawn in the last second. */
    public static int fps() { return Minecraft.getInstance().getFps(); }

    /** Ticks since the world began on its day clock (24000 a day), as you see it. */
    public static long dayTime(net.minecraft.client.multiplayer.ClientLevel level) { return level.getDefaultClockTime(); }

    /** Minecraft's Options screen, returning to {@code parent}. */
    public static Screen optionsScreen(Screen parent) { return new net.minecraft.client.gui.screens.options.OptionsScreen(parent, Minecraft.getInstance().options); }

    public static String minecraftVersion() {
        return net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("minecraft")
                .map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("?");
    }

    // ---- Entity state and raw input, whose shape changed in 26.3 ----

    public static boolean swinging(net.minecraft.world.entity.LivingEntity e) { return e.isSwinging(); }

    /** Ticks since the current swing started. */
    public static int swingTime(net.minecraft.world.entity.LivingEntity e) {
        return ((vantage.mixin.SwingStateAccessor) ((vantage.mixin.LivingSwingAccessor) e).vantage$swingState()).vantage$ticks();
    }

    public static void swing(net.minecraft.world.entity.LivingEntity e, net.minecraft.world.InteractionHand hand) {
        e.swing(hand, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
    }

    public static int invulnerableTime(net.minecraft.world.entity.Entity e) { return e.getInvulnerableTime(); }

    public static void setInvulnerableTime(net.minecraft.world.entity.Entity e, int ticks) { e.setInvulnerableTime(ticks); }

    public static boolean windowMinimized() { return Minecraft.getInstance().getWindow().isIconified(); }

    /** Is this keyboard key (a GLFW key code, translated to SDL's) physically held? */
    public static boolean keyDown(int glfwKey) {
        int k = Keys.toGame(glfwKey);
        return k >= 0 && com.mojang.blaze3d.platform.InputConstants.isKeyDown(k);
    }

    /** Is the keyboard key this keybind is set to physically held? Mouse buttons and unbound keys: no. */
    public static boolean keybindDown(net.minecraft.client.KeyMapping k) {
        if (k == null || k.isUnbound()) return false;
        var key = com.mojang.blaze3d.platform.InputConstants.getKey(k.saveString());
        return key.getType() == com.mojang.blaze3d.platform.InputConstants.Type.KEYBOARD && key.getValue() >= 0
                && com.mojang.blaze3d.platform.InputConstants.isKeyDown(key.getValue());
    }
}
