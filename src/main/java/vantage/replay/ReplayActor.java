package vantage.replay;

import vantage.config.Prefs;

import com.mojang.authlib.GameProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * A client-only player used by the 3D replay: either a fighter (wearing the real player's skin, gear
 * and held item, driven sample by sample) or the invisible camera. It exists only in your own client
 * world, never on the server, and has a fresh random UUID so it cannot clash with real players.
 */
public final class ReplayActor extends AbstractClientPlayer {
    /** Skins seen during fights this session, so a replay keeps the skin after the player logs off. */
    private static final Map<UUID, PlayerSkin> SKINS = new HashMap<>();

    /** What the fighter should look like on its next tick. */
    public record State(double x, double y, double z, float yaw, float pitch, float head, boolean crouch,
                 boolean swing, boolean hurt, ItemStack item) {}

    private final UUID skinOf;
    private final boolean camera;
    private State pending;
    private ItemStack shownItem = ItemStack.EMPTY;

    ReplayActor(ClientLevel level, int id, String name, UUID skinOf, boolean camera) {
        super(level, new GameProfile(UUID.randomUUID(), name.length() > 16 ? name.substring(0, 16) : name));
        this.skinOf = skinOf;
        this.camera = camera;
        setId(id);
        noPhysics = true;          // never pushes or is pushed by real players
        setNoGravity(true);
        if (camera) {
            setInvisible(true);
            getAbilities().flying = true;
            setPose(Pose.STANDING);
        }
    }

    public static void rememberSkin(String uuid) {
        if (uuid == null) return;
        try {
            UUID id = UUID.fromString(uuid);
            ClientPacketListener c = Minecraft.getInstance().getConnection();
            PlayerInfo info = c == null ? null : c.getPlayerInfo(id);
            if (info != null) SKINS.put(id, info.getSkin());
        } catch (Throwable ignored) {
        }
    }

    @Override
    public PlayerSkin getSkin() {
        if (skinOf != null) {
            try {
                ClientPacketListener c = Minecraft.getInstance().getConnection();
                PlayerInfo info = c == null ? null : c.getPlayerInfo(skinOf);
                if (info != null) {
                    PlayerSkin s = info.getSkin();
                    SKINS.put(skinOf, s);
                    return s;
                }
            } catch (Throwable ignored) {
            }
            PlayerSkin cached = SKINS.get(skinOf);
            if (cached != null) return cached;
        }
        return super.getSkin();
    }

    public void setGear(ItemStack[] gear) {
        for (int i = 0; i < ReplayItems.GEAR.length && i < gear.length; i++) {
            setItemSlot(ReplayItems.GEAR[i], gear[i] == null ? ItemStack.EMPTY : gear[i]);
        }
    }

    /** Applied on the next tick, so the game smooths the movement between ticks like a real player. */
    public void queue(State s) {
        pending = s;
    }

    /** Teleports straight to a state (after a seek), with no smoothing from the old spot. */
    public void snapNow(State s) {
        pending = null;
        apply(s, false);
        xo = getX();
        yo = getY();
        zo = getZ();
        yRotO = getYRot();
        xRotO = getXRot();
        yHeadRotO = yHeadRot;
        yBodyRot = s.yaw();
        yBodyRotO = s.yaw();
    }

    private void apply(State s, boolean effects) {
        setPos(s.x(), s.y(), s.z());
        setYRot(s.yaw());
        setXRot(s.pitch());
        setYHeadRot(s.head());
        setShiftKeyDown(s.crouch());
        if (effects && s.swing()) swing(InteractionHand.MAIN_HAND);
        if (effects && s.hurt()) hurtTime = 10;
        ItemStack want = s.item() == null ? ItemStack.EMPTY : s.item();
        if (!ItemStack.matches(want, shownItem)) {
            shownItem = want.copy();
            setItemSlot(EquipmentSlot.MAINHAND, shownItem);
        }
    }

    /** Places the camera so its eyes are exactly at (x, y, z), looking along yaw and pitch. */
    public void placeCamera(double x, double y, double z, float yaw, float pitch) {
        double feetY = y - getEyeHeight();
        setPos(x, feetY, z);
        setYRot(yaw);
        setXRot(pitch);
        xo = x;
        yo = feetY;
        zo = z;
        yRotO = yaw;
        xRotO = pitch;
        yHeadRot = yaw;
        yHeadRotO = yaw;
    }

    @Override
    public void tick() {
        if (camera) return; // the camera is placed every frame by the replay screen
        State s = pending;
        pending = null;
        if (s != null) apply(s, true);
        super.tick();
    }

    // The camera turns exactly where it is told, with no smoothing between ticks
    @Override
    public float getViewXRot(float partialTick) {
        return camera ? getXRot() : super.getViewXRot(partialTick);
    }

    @Override
    public float getViewYRot(float partialTick) {
        return camera ? getYRot() : super.getViewYRot(partialTick);
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    // Player.tick resets noPhysics every tick, so also refuse to push anyone directly:
    // a replay fighter must never nudge your real player.
    @Override
    protected void doPush(net.minecraft.world.entity.Entity entity) {
    }

    @Override
    public boolean shouldShowName() {
        return false; // names are drawn small by ReplayOverlay instead of the game's big name tags
    }

    public void despawn() {
        try {
            ((ClientLevel) level()).removeEntity(getId(), RemovalReason.DISCARDED);
        } catch (Throwable t) {
            vantage.Vantage.LOG.debug("replay actor despawn failed", t);
        }
    }

    public void spawn() {
        ((ClientLevel) level()).addEntity(this);
    }
}
