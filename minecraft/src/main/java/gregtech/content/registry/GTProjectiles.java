package gregtech.content.registry;

import static gregtech.engine.mod.GregTechIdentity.REGISTRY_NAMESPACE;

import gregtech.bridge.platform.Mc;
import gregtech.bridge.registry.DeferredRegistry;
import gregtech.content.entity.MaterialArrowEntity;
import gregtech.content.item.MaterialArrowItem;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.projectile.AbstractArrow;

public final class GTProjectiles {
    private GTProjectiles() {}

    private static final DeferredRegistry<EntityType<?>> TYPES =
            DeferredRegistry.create(Registries.ENTITY_TYPE, REGISTRY_NAMESPACE);
    public static final Supplier<EntityType<MaterialArrowEntity>> MATERIAL_ARROW = TYPES.register(
            "material_arrow",
            () -> EntityType.Builder.<MaterialArrowEntity>of(MaterialArrowEntity::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F)
                    .clientTrackingRange(4)
                    .updateInterval(20)
                    .build("gt6ce:material_arrow"));

    public static void register(DeferredRegistry.Binder binder) {
        binder.register(TYPES);
    }

    public static void registerDispensers() {
        for (var holder : GTItems.allEntries()) {
            if (!(holder.get() instanceof MaterialArrowItem)) continue;
            Mc.registerProjectileDispenser(holder.get(), (level, x, y, z, stack) -> {
                var arrow = new MaterialArrowEntity(level, x, y, z, stack);
                arrow.pickup = AbstractArrow.Pickup.ALLOWED;
                return arrow;
            });
        }
    }
}
