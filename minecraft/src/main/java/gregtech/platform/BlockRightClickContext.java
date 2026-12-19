package gregtech.platform;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Loader-neutral view over a right-click-block interaction event so business handlers do not depend
 * on Forge or NeoForge event or result types.
 */
public interface BlockRightClickContext {
    Level level();

    Player player();

    InteractionHand hand();

    BlockPos pos();

    BlockHitResult hitVec();

    ItemStack itemStack();

    boolean isCanceled();

    void cancel(InteractionResult result);

    boolean isBlockUseDenied();

    void allowBlockUse();

    void denyBlockUse();

    void denyItemUse();
}
