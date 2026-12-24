package gregtech.content.block;

import net.minecraft.world.level.block.BushBlock;

/**
 * Thin {@link BushBlock} adapter that centralizes the 1.21.1 {@code MapCodec} stub without holding
 * gameplay fields or state.
 */
public abstract class GTBushBlock extends BushBlock {

    protected GTBushBlock(Properties properties) {
        super(properties);
    }

//? if >=1.21.1 {
    /*@Override
    protected com.mojang.serialization.MapCodec<? extends BushBlock> codec() {
        return com.mojang.serialization.MapCodec.unit(this);
    }
*///?}
}
