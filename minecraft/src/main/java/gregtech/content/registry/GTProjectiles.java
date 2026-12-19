package gregtech.content.registry;

import static gregtech.engine.mod.GregTechIdentity.REGISTRY_NAMESPACE;

import gregtech.content.entity.MaterialArrowEntity;
import gregtech.content.item.MaterialArrowItem;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
//? if >=1.21.1 {
//?} else {
import net.minecraft.core.Position;
import net.minecraft.core.dispenser.AbstractProjectileDispenseBehavior;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
//?}
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.block.DispenserBlock;

public final class GTProjectiles {
    private GTProjectiles() {}

    private static final DeferredRegistry<EntityType<?>> TYPES =
            DeferredRegistry.create(Registries.ENTITY_TYPE, REGISTRY_NAMESPACE);
    public static final Supplier<EntityType<MaterialArrowEntity>> MATERIAL_ARROW = TYPES.register("material_arrow",
            () -> EntityType.Builder.<MaterialArrowEntity>of(MaterialArrowEntity::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F).clientTrackingRange(4).updateInterval(20).build("gt6ce:material_arrow"));

    public static void register(DeferredRegistry.Binder binder) {
        binder.register(TYPES);
    }

    public static void registerDispensers() {
//? if >=1.21.1 {
        /*for (var holder : GTItems.allEntries())
            if (holder.get() instanceof MaterialArrowItem) DispenserBlock.registerProjectileBehavior(holder.get());
*///?} else {
        for (var holder : GTItems.allEntries()) {
            if (!(holder.get() instanceof MaterialArrowItem)) continue;
            DispenserBlock.registerBehavior(holder.get(), new AbstractProjectileDispenseBehavior() {
                @Override
                protected Projectile getProjectile(Level level, Position pos, ItemStack stack) {
                    var arrow = new MaterialArrowEntity(level, pos.x(), pos.y(), pos.z(), stack);
                    arrow.pickup = AbstractArrow.Pickup.ALLOWED;
                    return arrow;
                }
            });
        }
//?}
    }
}
