package gregtech.content.block;

import net.minecraft.world.level.block.BaseRailBlock;

/**
 * Thin {@link BaseRailBlock} adapter that centralizes the 1.21.1 {@code MapCodec} stub without
 * holding gameplay fields or state.
 */
public abstract class GTBaseRailBlock extends BaseRailBlock {

    protected GTBaseRailBlock(boolean isStraight, Properties properties) {
        super(isStraight, properties);
    }

//? if >=1.21.1 {
    /*@Override
    protected com.mojang.serialization.MapCodec<? extends BaseRailBlock> codec() {
        return com.mojang.serialization.MapCodec.unit(this);
    }
*///?}
}
