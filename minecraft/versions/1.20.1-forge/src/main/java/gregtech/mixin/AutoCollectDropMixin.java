package gregtech.mixin;

import gregtech.content.tool.PlayerBlockHarvest;
import gregtech.engine.tool.GTToolHelper;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Sends the computed block loot to the collecting tool's player before spawning the remainder. */
@Mixin(Block.class)
public abstract class AutoCollectDropMixin {
    @Redirect(
            method =
                    "dropResources(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/ItemStack;Z)V",
            at = @At(value = "INVOKE", target = "Ljava/util/List;forEach(Ljava/util/function/Consumer;)V"),
            require = 1,
            remap = false)
    private static void gregtech$collectDrops(
            List<ItemStack> drops,
            Consumer<ItemStack> spawn,
            BlockState state,
            Level level,
            BlockPos pos,
            BlockEntity blockEntity,
            Entity breaker,
            ItemStack tool,
            boolean dropXp) {
        var machine = PlayerBlockHarvest.machineCollector();
        if (machine != null) {
            for (ItemStack drop : drops) {
                var remainder = machine.apply(drop);
                if (!remainder.isEmpty()) spawn.accept(remainder);
            }
            return;
        }
        if (!(breaker instanceof Player player)
                || player.getAbilities().instabuild
                || !GTToolHelper.canCollectDrops(tool)
                || !level.getGameRules().getBoolean(GameRules.RULE_DOBLOCKDROPS)
                || level.restoringBlockSnapshots) {
            drops.forEach(spawn);
            return;
        }
        for (ItemStack drop : drops) {
            player.getInventory().add(drop);
            if (!drop.isEmpty()) spawn.accept(drop);
        }
    }
}
