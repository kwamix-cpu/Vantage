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

    public static Screen screen() { return Minecraft.getInstance().screen; }

    public static void setScreen(Screen s) { Minecraft.getInstance().setScreen(s); }

    public static boolean hudHidden() { return Minecraft.getInstance().options.hideGui; }

    public static void setHudHidden(boolean hidden) {
        Minecraft.getInstance().options.hideGui = hidden;
    }

    /** A message in your chat (only you see it). */
    public static void chat(Component c) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) mc.player.displayClientMessage(c, false);
    }

    /** A title in the middle of the screen, with an optional smaller line under it. */
    public static void title(Component title, Component subtitle) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        mc.gui.setTimes(10, 80, 20);
        mc.gui.setSubtitle(subtitle == null ? Component.empty() : subtitle);
        mc.gui.setTitle(title);
    }

    /** The item with this id ("minecraft:diamond_sword"), or null. Direct calls: names are obfuscated at runtime on 1.21.11. */
    public static net.minecraft.world.item.Item item(String id) {
        return net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(net.minecraft.resources.Identifier.parse(id)).orElse(null);
    }

    /** The block with this id ("minecraft:stone"), or null. */
    public static net.minecraft.world.level.block.Block block(String id) {
        return net.minecraft.core.registries.BuiltInRegistries.BLOCK.getOptional(net.minecraft.resources.Identifier.parse(id)).orElse(null);
    }

    /** Opens a file or folder with the system's default app. */
    public static boolean openPath(java.nio.file.Path file) {
        try {
            net.minecraft.util.Util.getPlatform().openPath(file);
            return true;
        } catch (Throwable t) {
            vantage.Vantage.LOG.debug("could not open {}", file, t);
            return false;
        }
    }

    public static boolean cameraReady() { return Minecraft.getInstance().gameRenderer.getMainCamera().isInitialized(); }

    /** Rebuilds every chunk mesh, as the game does when a block-look setting changes. */
    public static void reloadChunks() { var x = Minecraft.getInstance().levelRenderer; if (x != null) x.allChanged(); }

    public static net.minecraft.world.phys.Vec3 cameraPos() { return Minecraft.getInstance().gameRenderer.getMainCamera().position(); }

    public static org.joml.Vector3fc cameraForward() { return Minecraft.getInstance().gameRenderer.getMainCamera().forwardVector(); }

    private static final int USAGE_READBACK = com.mojang.blaze3d.buffers.GpuBuffer.USAGE_MAP_READ | com.mojang.blaze3d.buffers.GpuBuffer.USAGE_COPY_DST;

    /** Copies the current frame off the GPU and hands its pixels to sink once they are ready. */
    public static void captureFrame(int frameBytes, java.util.function.Consumer<java.nio.ByteBuffer> sink) {
        Minecraft mc = Minecraft.getInstance();
        com.mojang.blaze3d.systems.GpuDevice device = com.mojang.blaze3d.systems.RenderSystem.getDevice();
        com.mojang.blaze3d.systems.CommandEncoder encoder = device.createCommandEncoder();
        com.mojang.blaze3d.buffers.GpuBuffer buffer = device.createBuffer(() -> "Vantage video frame", USAGE_READBACK, (long) frameBytes);
        encoder.copyTextureToBuffer(mc.getMainRenderTarget().getColorTexture(), buffer, 0L, () -> {
            com.mojang.blaze3d.buffers.GpuBuffer.MappedView view = null;
            try {
                view = com.mojang.blaze3d.systems.RenderSystem.getDevice().createCommandEncoder().mapBuffer(buffer, true, false);
                sink.accept(view.data());
            } catch (Throwable t) {
                vantage.Vantage.LOG.debug("frame readback failed", t);
            } finally {
                if (view != null) view.close();
                buffer.close();
            }
        }, 0);
    }

    /** Frames drawn in the last second. */
    public static int fps() { return Minecraft.getInstance().getFps(); }

    /** Ticks since the world began on its day clock (24000 a day), as you see it. */
    public static long dayTime(net.minecraft.client.multiplayer.ClientLevel level) { return level.getDayTime(); }

    /** Minecraft's Options screen, returning to {@code parent}. */
    public static Screen optionsScreen(Screen parent) { return new net.minecraft.client.gui.screens.options.OptionsScreen(parent, Minecraft.getInstance().options); }

    public static String minecraftVersion() {
        return net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("minecraft")
                .map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("?");
    }

    // ---- Entity state and raw input, whose shape changed in 26.3 ----

    public static boolean swinging(net.minecraft.world.entity.LivingEntity e) { return e.swinging; }

    /** Ticks since the current swing started. */
    public static int swingTime(net.minecraft.world.entity.LivingEntity e) { return e.swingTime; }

    public static void swing(net.minecraft.world.entity.LivingEntity e, net.minecraft.world.InteractionHand hand) { e.swing(hand); }

    public static int invulnerableTime(net.minecraft.world.entity.Entity e) { return e.invulnerableTime; }

    public static void setInvulnerableTime(net.minecraft.world.entity.Entity e, int ticks) { e.invulnerableTime = ticks; }

    public static boolean windowMinimized() { return Minecraft.getInstance().getWindow().isMinimized(); }

    /** Is this keyboard key (a GLFW key code) physically held? */
    public static boolean keyDown(int glfwKey) {
        return glfwKey >= 0 && com.mojang.blaze3d.platform.InputConstants.isKeyDown(Minecraft.getInstance().getWindow(), glfwKey);
    }

    /** Is the keyboard key this keybind is set to physically held? Mouse buttons and unbound keys: no. */
    public static boolean keybindDown(net.minecraft.client.KeyMapping k) {
        if (k == null || k.isUnbound()) return false;
        var key = com.mojang.blaze3d.platform.InputConstants.getKey(k.saveString());
        return key.getType() == com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM && keyDown(key.getValue());
    }
}
