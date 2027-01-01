package gregtech.content.block.misc;

import gregtech.bridge.block.GTTransparentBlock;
import gregtech.content.block.BlockDrops;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.material.Materials;
import gregtech.content.registry.GTItems;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.HitResult;

/** GT6's {@code BlockGlassClear}/{@code BlockGlassGlow} coloured metadata family. */
public class ColoredGlassBlock extends GTTransparentBlock implements BlockDrops.Dynamic {
    public static final EnumProperty<DyeColor> COLOR = EnumProperty.create("color", DyeColor.class);
    private final boolean glow;

    public ColoredGlassBlock(boolean glow, Properties properties) {
        super(properties);
        this.glow = glow;
        registerDefaultState(
                stateDefinition.any().hasProperty(COLOR)
                        ? stateDefinition.any().setValue(COLOR, DyeColor.LIGHT_GRAY)
                        : stateDefinition.any());
    }

    public boolean glow() {
        return glow;
    }

    @Override
    public boolean skipRendering(BlockState state, BlockState adjacent, net.minecraft.core.Direction side) {
        if (adjacent.getBlock() instanceof ColoredGlassBlock glass && glass.glow() == glow())
            return FixedConstructionColor.colorOf(state) == FixedConstructionColor.colorOf(adjacent);
        return super.skipRendering(state, adjacent, side);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        if (!(this instanceof FixedConstructionColor)) builder.add(COLOR);
    }

    public static ItemStack coloredItem(Block block, DyeColor color) {
        Block variant = gregtech.content.registry.GTConstructionVariants.coloredBlock(block, color);
        if (variant != null) return new ItemStack(variant);
        ItemStack stack = new ItemStack(block);
        gregtech.bridge.stack.BlockStateData.writeProperties(stack, java.util.Map.of("color", color.getName()));
        return stack;
    }

    public static DyeColor itemColor(ItemStack stack) {
        if (stack.getItem() instanceof net.minecraft.world.item.BlockItem item
                && item.getBlock() instanceof FixedConstructionColor fixed) return fixed.color();
        String color = gregtech.bridge.stack.BlockStateData.getProperty(stack, "color");
        return DyeColor.byName(color == null ? "light_gray" : color, DyeColor.LIGHT_GRAY);
    }

    @Override
    protected ItemStack onGetCloneItemStack(
            BlockState state, @Nullable HitResult target, BlockGetter level, BlockPos pos, @Nullable Player player) {
        return coloredItem(this, FixedConstructionColor.colorOf(state));
    }

    /** GT6: breaking either full glass block returns 80 glass scraps, not the pane itself. */
    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder builder) {
        return super.getDrops(state, withBlockDrops(builder, out -> glassDrops().forEach(out)));
    }

    private List<ItemStack> glassDrops() {
        ItemStack full = GTItems.getStack(MaterialPrefix.scrapGt, Materials.Glass, 64);
        ItemStack rest = GTItems.getStack(MaterialPrefix.scrapGt, Materials.Glass, 16);
        if (full.isEmpty() || rest.isEmpty()) return List.of();
        return List.of(full, rest);
    }

    @Override
    public int getLightBlock(BlockState state, BlockGetter level, BlockPos pos) {
        return 0;
    }
}
