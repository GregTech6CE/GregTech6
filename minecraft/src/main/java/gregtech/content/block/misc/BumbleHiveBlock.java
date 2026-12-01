package gregtech.content.block.misc;

import gregtech.content.block.GTBlock;
import gregtech.content.blockentity.misc.BumbleHiveBlockEntity;
import gregtech.content.tool.PlayerBlockHarvest;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.MapColor;
import org.jetbrains.annotations.Nullable;

/**
 * GT6's wild bumblebee hive ({@code MultiTileEntityBumbleHive}): a painted block that holds the
 * colony the world generator put in it.
 *
 * <p>Current registrations use {@link FixedBumbleHiveBlock}, with the colour in the registered block
 * identity. The colour state and migration ticker here support the port's earlier state-based hives;
 * newly generated fixed variants do not carry that state.</p>
 *
 * <p>Breaking rule ({@code MultiTileEntityBumbleHive}): only a player's break sets
 * {@code mDroppable}, and only then does the hive hand out its contents — a piston, an explosion or
 * {@code /setblock} destroys the colony with the block.</p>
 */
public class BumbleHiveBlock extends GTBlock implements EntityBlock {

    /** Legacy colour state; current fixed variants omit this property. */
    public static final EnumProperty<DyeColor> COLOR =
            EnumProperty.create("color", DyeColor.class);

    public BumbleHiveBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().hasProperty(COLOR)
                ? stateDefinition.any().setValue(COLOR, DyeColor.LIGHT_GRAY) : stateDefinition.any());
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(COLOR);
    }

    public static DyeColor colorOf(BlockState state) {
        return state.getBlock() instanceof FixedBumbleHiveBlock hive ? hive.color() : state.getValue(COLOR);
    }

    @Override
    public <T extends BlockEntity> net.minecraft.world.level.block.entity.BlockEntityTicker<T> getTicker(
            Level level, BlockState state, net.minecraft.world.level.block.entity.BlockEntityType<T> type) {
        if (level.isClientSide || this instanceof FixedBumbleHiveBlock) return null;
        return (world, pos, current, entity) -> {
            if (entity instanceof BumbleHiveBlockEntity hive) hive.migrateLegacyVariant();
        };
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new BumbleHiveBlockEntity(pos, state);
    }

    /** Physical properties only; fire behaviour is inherited from the native block defaults. */
    public static Properties defaultProperties() {
        return Properties.of().mapColor(MapColor.COLOR_ORANGE).strength(1.0F, 1.0F)
                .sound(SoundType.WOOD).ignitedByLava();
    }

    @Override
    public boolean onDestroyedByPlayer(
            BlockState state, Level level, BlockPos pos, Player player, boolean willHarvest, FluidState fluid) {
        var owner = level.getBlockEntity(pos);
        if (!super.onDestroyedByPlayer(state, level, pos, player, willHarvest, fluid)) return false;
        if (!level.isClientSide && owner instanceof BumbleHiveBlockEntity hive) {
            var contents = hive.contents();
            hive.clearContents();
            for (var stack : contents) {
                if (player.isCreative() || !PlayerBlockHarvest.deferRemovalDrop(hive, stack))
                    popResource(level, pos, stack);
            }
        }
        return true;
    }

    /** GT6's thermometer tooltip ({@code addToolTips}), reusing the port's own lang key. */
    @Override
    protected void appendTooltip(ItemStack stack, @Nullable BlockGetter level, List<Component> tooltip,
                                TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.gt6ce.crucible.thermometer").withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
        super.appendTooltip(stack, level, tooltip, flag);
    }

    @Override
//? if >=1.21.1 {
    /*public boolean isPathfindable(BlockState state, net.minecraft.world.level.pathfinder.PathComputationType type) {
*///?} else {
    public boolean isPathfindable(BlockState state, net.minecraft.world.level.BlockGetter level, BlockPos pos,
                                  net.minecraft.world.level.pathfinder.PathComputationType type) {
//?}
        return false;
    }
}
