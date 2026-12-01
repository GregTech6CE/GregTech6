package gregtech.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import gregtech.content.tool.PlayerBlockHarvest;
import gregtech.engine.tool.GTToolHelper;
import java.util.List;
import java.util.function.UnaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Collects the final drops after NeoForge has posted the event and honored cancellation. */
@Mixin(value = CommonHooks.class, remap = false)
public abstract class AutoCollectDropMixin {
    @Inject(method = "handleBlockDrops", at = @At("HEAD"), require = 1)
    private static void gregtech$includeMachineRemovalDrops(
            ServerLevel level,
            BlockPos pos,
            BlockState state,
            BlockEntity owner,
            List<ItemEntity> drops,
            Entity breaker,
            ItemStack tool,
            CallbackInfo ci,
            @Share("machineCollector") LocalRef<UnaryOperator<ItemStack>> collector) {
        collector.set(PlayerBlockHarvest.claimDropEvent(drops));
    }

    @WrapOperation(
            method = "handleBlockDrops",
            at =
                    @At(
                            value = "INVOKE",
                            target = "Lnet/neoforged/neoforge/event/level/BlockDropsEvent;getDrops()Ljava/util/List;"),
            require = 1)
    private static List<ItemEntity> gregtech$collectDrops(
            BlockDropsEvent event,
            Operation<List<ItemEntity>> getDrops,
            @Share("machineCollector") LocalRef<UnaryOperator<ItemStack>> collector) {
        List<ItemEntity> drops = getDrops.call(event);
        var machine = collector.get();
        if (machine != null) {
            drops.removeIf(entity -> PlayerBlockHarvest.collectMachineDrop(entity, machine));
        } else if (event.getBreaker() instanceof Player player
                && !player.getAbilities().instabuild
                && GTToolHelper.canCollectDrops(event.getTool())
                && event.getLevel().getGameRules().getBoolean(GameRules.RULE_DOBLOCKDROPS)
                && !event.getLevel().restoringBlockSnapshots) {
            drops.removeIf(entity -> {
                player.getInventory().add(entity.getItem());
                return entity.getItem().isEmpty();
            });
        }
        return drops;
    }
}
