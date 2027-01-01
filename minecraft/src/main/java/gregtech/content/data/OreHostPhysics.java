package gregtech.content.data;

import gregtech.api.material.*;
import gregtech.content.block.OreBlock;
import gregtech.engine.prefix.BlockMaterialPrefix;
import java.util.Optional;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/** Resolves mining hardness, blast resistance, and harvest tiers for GT ore blocks. */
public final class OreHostPhysics {
    private OreHostPhysics() {}

    public static Optional<SourceOreHostPhysics.Params> params(BlockState state) {
        if (state == null || !(state.getBlock() instanceof OreBlock block)) return Optional.empty();
        var prefix = block.prefix();
        if (prefix != BlockMaterialPrefix.ore && prefix != BlockMaterialPrefix.oreSmall) return Optional.empty();
        var material = block.material().resolve();
        if (!material.isValid() || material.has(MaterialProperty.EXPLOSIVE)) return Optional.empty();

        var mode = prefix == BlockMaterialPrefix.oreSmall
                ? SourceOreHostPhysics.Mode.SMALL
                : SourceOreHostPhysics.Mode.NORMAL;
        return SourceOreHostPhysics.lookup(OreBlock.stoneOf(state).id(), mode, material.getToolQuality());
    }

    public static Optional<SourceOreHostPhysics.Params> itemParams(ItemStack stack) {
        if (stack.isEmpty()
                || !(stack.getItem() instanceof BlockItem item)
                || !(item.getBlock() instanceof OreBlock block)) return Optional.empty();
        var host = OreBlock.validHost(stack);
        return host == null ? Optional.empty() : params(block.stateFor(host));
    }
}
