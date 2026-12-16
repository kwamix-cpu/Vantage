package vantage.combat;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * "minecraft:ender_pearl" and so on for an entity; the field names of entity types differ between versions, ids
 * don't. 1.3.9-beta.1: each type's id is worked out once and kept, instead of building a new string for every entity
 * near you every tick of a fight.
 */
public final class EntityIds {
    private EntityIds() {}

    private static final Map<EntityType<?>, String> IDS = new ConcurrentHashMap<>();

    public static String of(Entity e) {
        if (e == null) return "";
        try {
            EntityType<?> t = e.getType();
            String id = IDS.get(t);
            if (id == null) {
                id = String.valueOf(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(t));
                IDS.put(t, id);
            }
            return id;
        } catch (Throwable t) {
            return "";
        }
    }
}
