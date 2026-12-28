package gregtech.content.block.tool;

import gregtech.api.material.*;
import gregtech.bridge.block.InteractableBlock;
import gregtech.bridge.block.TooltipBlock;
import gregtech.bridge.capability.BlockCapabilities;
import gregtech.bridge.fluid.FluidCompat;
import gregtech.content.blockentity.machine.ProtocolSlot;
import gregtech.content.registry.GTFluids;
import gregtech.content.tool.FluidAttachmentSpec;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.material.*;
import net.minecraft.core.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** Material-defined attachment; explicit source tool access precedes ordinary fluid capabilities. */
public class FluidAttachmentBlock extends Block
        implements gregtech.engine.tool.ToolInteractionTarget, TooltipBlock, InteractableBlock {
    public static final net.minecraft.world.level.block.state.properties.DirectionProperty FACING =
            net.minecraft.world.level.block.state.properties.DirectionProperty.create("facing", d -> d != Direction.UP);
    private final java.util.EnumMap<Direction, net.minecraft.world.phys.shapes.VoxelShape> shapes =
            new java.util.EnumMap<>(Direction.class);
    private final FluidAttachmentSpec spec;

    @Override
    public InteractionResult useBlock(
            BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (gregtech.engine.tool.ToolInteractions.use(state, level, pos, player, hand, hit))
            return InteractionResult.sidedSuccess(level.isClientSide);
        if (level.isClientSide) {
            // Original GT6 FluidFunnel/Tap/Nozzle/CapNozzle unconditionally consume non-sneaking clicks.
            return InteractionResult.SUCCESS;
        }
        var facing = state.getValue(FACING);
        var targetPos = pos.relative(facing);
        var handler = attachedHandler(level, targetPos, facing.getOpposite());
        if (handler != null) {
            var held = player.getItemInHand(hand);
            var tankAccess = access(handler);
            if (held.isEmpty() && spec.shape().equals("tap")) {
                pourBelow(level, pos, tankAccess);
            } else {
                gregtech.engine.fluid.FluidContainerInteraction.use(player, hand, tankAccess);
            }
        }
        return InteractionResult.CONSUME;
    }

    @Override
    public java.util.List<net.minecraft.world.item.ItemStack> getDrops(
            BlockState state, net.minecraft.world.level.storage.loot.LootParams.Builder builder) {
        return java.util.List.of(new net.minecraft.world.item.ItemStack(this));
    }

    public FluidAttachmentBlock(FluidAttachmentSpec spec, Properties properties) {
        super(properties.noOcclusion());
        this.spec = spec;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
        var shape = net.minecraft.world.phys.shapes.Shapes.empty();
        for (int[] bounds : gregtech.content.tool.OriginalToolShapes.bounds(spec.shape()))
            shape = net.minecraft.world.phys.shapes.Shapes.or(
                    shape, box(bounds[0], bounds[1], bounds[2], bounds[3], bounds[4], bounds[5]));
        for (var direction : new Direction[] {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST}) {
            shapes.put(direction, shape.optimize());
            var rotated = net.minecraft.world.phys.shapes.Shapes.empty();
            for (var bounds : shape.toAabbs())
                rotated = net.minecraft.world.phys.shapes.Shapes.or(
                        rotated,
                        net.minecraft.world.phys.shapes.Shapes.box(
                                1 - bounds.maxZ, bounds.minY, bounds.minX, 1 - bounds.minZ, bounds.maxY, bounds.maxX));
            shape = rotated;
        }
        shapes.put(
                Direction.DOWN,
                net.minecraft.world.phys.shapes.Shapes.or(
                        box(5, 2, 5, 11, 3, 11), box(6, 1, 6, 10, 2, 10), box(7, 0, 7, 9, 1, 9)));
    }

    @Override
    protected void createBlockStateDefinition(
            net.minecraft.world.level.block.state.StateDefinition.Builder<
                            net.minecraft.world.level.block.Block, BlockState>
                    builder) {
        builder.add(FACING);
    }

    @Override
    public net.minecraft.world.phys.shapes.VoxelShape getShape(
            BlockState state,
            BlockGetter level,
            BlockPos pos,
            net.minecraft.world.phys.shapes.CollisionContext context) {
        if (gregtech.content.cover.CoverPlacement.toolFullSelection(state, context))
            return net.minecraft.world.phys.shapes.Shapes.block();
        return shapes.get(state.getValue(FACING));
    }

    @Override
    public BlockState rotate(BlockState state, net.minecraft.world.level.block.Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, net.minecraft.world.level.block.Mirror mirror) {
        return rotate(state, mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    public gregtech.engine.tool.ToolInteractionSpec toolInteraction(
            BlockState state, net.minecraft.world.item.ItemStack tool) {
        return gregtech.engine.tool.GTToolHelper.isMachineWrench(tool)
                ? gregtech.engine.tool.ToolInteractionSpec.facing(
                        FACING,
                        spec.shape().equals("fluid_funnel")
                                ? gregtech.engine.tool.MachineRotationType.ALL
                                : gregtech.engine.tool.MachineRotationType.HORIZONTAL)
                : null;
    }

    public FluidAttachmentSpec spec() {
        return spec;
    }

    @Override
    public void appendTooltip(
            net.minecraft.world.item.ItemStack stack,
            @org.jetbrains.annotations.Nullable BlockGetter level,
            java.util.List<net.minecraft.network.chat.Component> lines,
            net.minecraft.world.item.TooltipFlag flag) {
        String key = spec.fillsTarget()
                ? (spec.acceptsGas()
                        ? "tooltip.gt6ce.ui.attachment.fill_gas"
                        : "tooltip.gt6ce.ui.attachment.fill_liquid")
                : (spec.acceptsGas() ? "gt.tooltip.nozzle.1" : "gt.tooltip.tap.1");
        lines.add(net.minecraft.network.chat.Component.translatable(key).withStyle(net.minecraft.ChatFormatting.GOLD));
        if (spec.shape().equals("tap"))
            lines.add(net.minecraft.network.chat.Component.translatable("tooltip.gt6ce.ui.attachment.pour")
                    .withStyle(net.minecraft.ChatFormatting.GOLD));
        if (spec.acidProof())
            lines.add(net.minecraft.network.chat.Component.translatable("gt.lang.proof.acid")
                    .withStyle(net.minecraft.ChatFormatting.GOLD));
        lines.add(net.minecraft.network.chat.Component.translatable("tooltip.gt6ce.machine.tool.wrench_facing")
                .withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
    }

    public int tintRgb() {
        return spec.material().getColor();
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        if (!context.getClickedFace().getAxis().isHorizontal()
                && !(spec.shape().equals("fluid_funnel") && context.getClickedFace() == Direction.UP)) return null;
        // Original meshes lie against the named facing, i.e. facing points into the attached tank.
        return defaultBlockState().setValue(FACING, context.getClickedFace().getOpposite());
    }

    public boolean accepts(FluidAmount fluid) {
        if (fluid.isEmpty()) return false;
        boolean gas = FluidCompat.isLighterThanAir(fluid.fluid()), acid = false;
        // entryForFluid, not the FluidType key, keeps the GT6 metadata for the registered fluid.
        var entry = GTFluids.entryForFluid(fluid.fluid());
        if (entry != null) {
            gas |= entry.gas();
            if (entry.materialKey() != null)
                acid = GTMaterialRegistry.get(entry.materialKey()).resolve().has(MaterialProperty.ACID);
        }
        return gas == spec.acceptsGas() && (!acid || spec.acidProof());
    }

    /** Native attachment entry point: explicit source tool access precedes ordinary capabilities. */
    public GTFluidHandler attachedHandler(Level level, BlockPos targetPos, Direction side) {
        if (!level.hasChunkAt(targetPos)) return null;
        var target = level.getBlockEntity(targetPos);
        if (target == null || target.isRemoved()) return null;
        var tools = ProtocolSlot.FLUID_TOOL.find(target, side);
        if (tools != null) return tools.fluidToolHandler(side, spec.fillsTarget());
        return BlockCapabilities.fluidHandler(target, side);
    }

    public GTFluidHandler access(GTFluidHandler tank) {
        boolean fillingTarget = spec.fillsTarget();
        return new GTFluidHandler() {

            public int getTanks() {
                return tank.getTanks();
            }

            public FluidAmount getFluidInTank(int slot) {
                return tank.getFluidInTank(slot);
            }

            public int getTankCapacity(int slot) {
                return tank.getTankCapacity(slot);
            }

            public boolean isFluidValid(int slot, FluidAmount fluid) {
                return fillingTarget && accepts(fluid) && tank.isFluidValid(slot, fluid);
            }

            public int fill(FluidAmount fluid, FluidAction action) {
                return fillingTarget && accepts(fluid) ? tank.fill(fluid, action) : 0;
            }

            public FluidAmount drain(FluidAmount fluid, FluidAction action) {
                return !fillingTarget && accepts(fluid) ? tank.drain(fluid, action) : FluidAmount.EMPTY;
            }

            public FluidAmount drain(int amount, FluidAction action) {
                if (fillingTarget || amount <= 0) return FluidAmount.EMPTY;
                for (int i = 0; i < tank.getTanks(); i++) {
                    var fluid = tank.getFluidInTank(i);
                    if (!accepts(fluid)) continue;
                    var out = tank.drain(fluid.withAmount(Math.min(amount, fluid.amountInt())), action);
                    if (!out.isEmpty()) return out;
                }
                return FluidAmount.EMPTY;
            }
        };
    }
    /** Downward transfer currently uses 250 L by default, 1000 L lava or 144 L molten entries. */
    public static boolean pourBelow(Level level, BlockPos pos, GTFluidHandler source) {
        var below = pos.below();
        if (!level.hasChunkAt(below)) return false;
        var fluid = source.drain(Integer.MAX_VALUE, GTFluidHandler.FluidAction.SIMULATE);
        if (fluid.isEmpty()) return false;
        var distilled = GTFluids.still("DistW");
        boolean water = fluid.fluid().isSame(net.minecraft.world.level.material.Fluids.WATER)
                || (distilled != null && fluid.fluid().isSame(distilled.get()));
        var state = level.getBlockState(below);
        if (water
                && (state.is(net.minecraft.world.level.block.Blocks.CAULDRON)
                        || state.is(net.minecraft.world.level.block.Blocks.WATER_CAULDRON))) {
            int current = state.is(net.minecraft.world.level.block.Blocks.CAULDRON)
                    ? 0
                    : state.getValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL);
            int added = 0, amount = 0;
            for (int n = 3 - current; n > 0; n--) {
                int needed = (n * 1000 + 2) / 3;
                if (fluid.amount() >= needed) {
                    added = n;
                    amount = needed;
                    break;
                }
            }
            if (added == 0) return false;
            var drained = source.drain(fluid.withAmount(amount), GTFluidHandler.FluidAction.EXECUTE);
            if (drained.amount() != amount) return false;
            level.setBlockAndUpdate(
                    below,
                    net.minecraft.world.level.block.Blocks.WATER_CAULDRON
                            .defaultBlockState()
                            .setValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL, current + added));
            pourSound(level, pos, drained);
            return true;
        }
        var target = level.getBlockEntity(below);
        if (target == null) return false;
        var sink = BlockCapabilities.fluidHandler(target, Direction.UP);
        if (sink == null) return false;
        int limit = fluid.fluid().isSame(net.minecraft.world.level.material.Fluids.LAVA) ? 1000 : 250;
        // entryForFluid, not the FluidType key, keeps the GT6 metadata for the registered fluid.
        var entry = GTFluids.entryForFluid(fluid.fluid());
        if (!water
                && entry != null
                && gregtech.engine.fluid.FluidTexturePolicy.kind(entry)
                        == gregtech.engine.fluid.FluidTexturePolicy.Kind.MOLTEN) limit = 144;
        var transferred = FluidCompat.tryFluidTransfer(sink, source, limit, true);
        if (transferred.isEmpty()) return false;
        pourSound(level, pos, transferred);
        return true;
    }

    private static void pourSound(Level level, BlockPos pos, FluidAmount fluid) {
        var sound = FluidCompat.bucketSound(fluid, true);
        if (sound == null) sound = net.minecraft.sounds.SoundEvents.BUCKET_EMPTY;
        level.playSound(null, pos, sound, net.minecraft.sounds.SoundSource.BLOCKS, 1, 1);
    }
}
