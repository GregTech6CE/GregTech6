package gregtech.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import gregtech.content.tool.PlayerBlockHarvest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.world.Container;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Preserves the source of container contents spilled during native block removal. */
@Mixin(Containers.class)
public abstract class ContainerRemovalDropsMixin {
    @WrapMethod(
            method =
                    "dropContents(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/Container;)V",
            require = 1)
    private static void gregtech$withContainerSource(
            Level level, BlockPos source, Container container, Operation<Void> drop) {
        PlayerBlockHarvest.withRemovalDropSource(level, source, () -> drop.call(level, source, container));
    }

    @WrapMethod(
            method =
                    "dropContents(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/NonNullList;)V",
            require = 1)
    private static void gregtech$withInventorySource(
            Level level, BlockPos source, NonNullList<ItemStack> stacks, Operation<Void> drop) {
        PlayerBlockHarvest.withRemovalDropSource(level, source, () -> drop.call(level, source, stacks));
    }

    @WrapOperation(
            method = "dropItemStack",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"),
            require = 1)
    private static boolean gregtech$captureContentsDrop(Level level, Entity entity, Operation<Boolean> spawn) {
        return PlayerBlockHarvest.captureSourcedRemovalDrop(level, entity) || spawn.call(level, entity);
    }
}
