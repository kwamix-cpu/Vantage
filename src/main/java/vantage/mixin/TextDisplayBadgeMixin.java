package vantage.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.entity.DisplayRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import vantage.badge.Roles;
import vantage.badge.ServerTags;

import java.util.Map;
import java.util.WeakHashMap;

/** Servers that draw their own nametag with a text display riding the player: the Vantage logo goes in front of the name. */
@Mixin(DisplayRenderer.TextDisplayRenderer.class)
public abstract class TextDisplayBadgeMixin {
    /** The role each text display's cached lines were built with, so a change rebuilds them. */
    private static final Map<Display.TextDisplay, Object> vantage$built = new WeakHashMap<>();

    /** What a display's lines were built from: the logo label and the Mod Mode line (null for none). */
    private record Built(Component label, Component mod) {}

    @WrapOperation(method = "extractRenderState(Lnet/minecraft/world/entity/Display$TextDisplay;Lnet/minecraft/client/renderer/entity/state/TextDisplayEntityRenderState;F)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Display$TextDisplay;cacheDisplay(Lnet/minecraft/world/entity/Display$TextDisplay$LineSplitter;)Lnet/minecraft/world/entity/Display$TextDisplay$CachedInfo;"),
            require = 0)
    private Display.TextDisplay.CachedInfo vantage$badge(Display.TextDisplay display, Display.TextDisplay.LineSplitter splitter,
                                                         Operation<Display.TextDisplay.CachedInfo> original) {
        Roles.Role role = null;
        String owner = null;
        Component label = null, mod = null;
        try {
            Display.TextDisplay.TextRenderState st = display.textRenderState();
            Component text = st == null ? null : st.text();
            role = Roles.roleForTag(display, text); // remembered per display, so cheap every frame
            if (role != null) {
                var p = ServerTags.ownerOf(display, text, text);
                if (p == null) role = null;
                else {
                    owner = p.getName().getString();
                    label = Roles.label(role, p.getUUID());
                    // Mod Mode: its own line on top of the server's tag
                    mod = vantage.remote.ModMode.tagFor(p);
                    if (mod != null) vantage.remote.ModMode.markInDisplay(p);
                }
            }
            // label and mod are kept objects (the same one back while nothing changes), so this compares them
            // as they are and makes nothing new per display per frame
            Object was = vantage$built.get(display);
            boolean same = was instanceof Built b ? label == b.label() && mod == b.mod() : label == null && was == null;
            if (!same) {
                ((TextDisplayCacheAccessor) display).vantage$setClientDisplayCache(null);
                if (label == null) vantage$built.remove(display); else vantage$built.put(display, new Built(label, mod));
            }
        } catch (Throwable t) {
            vantage.Vantage.LOG.debug("role badge on a text display failed", t);
            role = null;
        }
        if (label == null) return original.call(display, splitter);
        Component l = label, m = mod;
        String name = owner;
        return original.call(display, (Display.TextDisplay.LineSplitter) (input, width) -> {
            Component text = ServerTags.insert(input, name, l);
            if (m != null) text = Component.empty().append(m).append("\n").append(text);
            return splitter.split(text, width);
        });
    }
}
