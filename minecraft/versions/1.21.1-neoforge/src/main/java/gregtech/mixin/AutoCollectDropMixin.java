package gregtech.mixin;

import gregtech.engine.tool.GTToolHelper;
import java.util.List;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameRules;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Collects the final drops after NeoForge has posted the event and honored cancellation. */
@Mixin(value = CommonHooks.class, remap = false)
public abstract class AutoCollectDropMixin {
    @Redirect(
            method = "handleBlockDrops",
            at =
                    @At(
                            value = "INVOKE",
                            target = "Lnet/neoforged/neoforge/event/level/BlockDropsEvent;getDrops()Ljava/util/List;"),
            require = 1)
    private static List<ItemEntity> gregtech$collectDrops(BlockDropsEvent event) {
        List<ItemEntity> drops = event.getDrops();
        if (event.getBreaker() instanceof Player player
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
