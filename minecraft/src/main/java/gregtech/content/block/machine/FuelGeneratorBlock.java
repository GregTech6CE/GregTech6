package gregtech.content.block.machine;

import gregtech.api.addon.machine.FuelGenerator;
import gregtech.content.blockentity.machine.FuelGeneratorBlockEntity;
import gregtech.content.multiblock.MachineDefinition;
import gregtech.engine.addon.AddonMachines;
import gregtech.engine.machine.MachineSpec;
import gregtech.engine.material.GTMaterialRegistry;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/** Addon fuel generator shell. GregTech owns the block; the addon supplies the declaration. */
public class FuelGeneratorBlock extends GTFacingMachineBlock
        implements gregtech.engine.multiblock.StructurePreviewSource {
    public static final BooleanProperty RUNNING = BooleanProperty.create("running");
    private final MachineDefinition<AddonMachines.AcceptedFuel, ? extends FuelGeneratorBlockEntity> definition;
    private Supplier<BlockEntityType<?>> beType = () -> null;

    public FuelGeneratorBlock(
            MachineDefinition<AddonMachines.AcceptedFuel, ? extends FuelGeneratorBlockEntity> definition,
            Properties properties) {
        super(spec(definition.spec()), properties);
        this.definition = definition;
        registerDefaultState(defaultBlockState()
                .setValue(FACING, Direction.NORTH)
                .setValue(LIT, false)
                .setValue(RUNNING, false));
    }

    private static MachineSpec spec(AddonMachines.AcceptedFuel accepted) {
        FuelGenerator declaration = accepted.declaration();
        var material = GTMaterialRegistry.get(declaration.casing().material());
        return new MachineSpec(
                declaration.casing().id(),
                material.getLocalName(),
                material.getColor(),
                0,
                0,
                declaration.casing().machineType(),
                5.0F,
                5.0F);
    }

    public AddonMachines.AcceptedFuel accepted() {
        return definition.spec();
    }

    public FuelGenerator declaration() {
        return accepted().declaration();
    }

    public ResourceLocation modelId(String suffix) {
        return ResourceLocation.fromNamespaceAndPath(
                accepted().addonId(),
                "block/machine/basic/" + declaration().casing().machineType() + suffix);
    }

    public void setBeType(Supplier<BlockEntityType<?>> supplier) {
        this.beType = supplier;
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (!state.is(next.getBlock()) && level.getBlockEntity(pos) instanceof FuelGeneratorBlockEntity generator) {
            finishRemoval(generator::replaced, () -> super.onRemove(state, level, pos, next, moving));
            return;
        }
        super.onRemove(state, level, pos, next, moving);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, LIT, RUNNING);
    }

    @Override
    public FuelGeneratorBlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return definition.create(beType.get(), pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || type != beType.get()) return null;
        return definition.serverTicker();
    }
}
