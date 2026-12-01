package gregtech.content.block.tool;
import gregtech.content.block.GTBlock;
import gregtech.content.tool.FluidAttachmentSpec;
import gregtech.api.material.*;
import gregtech.engine.material.*;
import gregtech.content.registry.GTFluids;
import gregtech.engine.tool.ToolInteractions;
import gregtech.engine.fluid.FluidTransferAccess;
import gregtech.engine.fluid.FluidEndpoint;
import gregtech.engine.fluid.FluidTransfers;
import gregtech.engine.fluid.PendingFluidTransfers.Port;
import java.util.function.Supplier;
import java.util.function.Predicate;
import net.minecraft.core.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.phys.BlockHitResult;
//? if >=1.21.1 {

/*import net.neoforged.neoforge.fluids.*;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
*///?} else {
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.*;
import net.minecraftforge.fluids.capability.IFluidHandler;
//?}
/** Material-defined attachment; explicit source tool access precedes ordinary fluid capabilities. */
public class FluidAttachmentBlock extends GTBlock implements gregtech.engine.tool.ToolInteractionTarget {
    public static final net.minecraft.world.level.block.state.properties.DirectionProperty FACING =
            net.minecraft.world.level.block.state.properties.DirectionProperty.create("facing", d -> d != Direction.UP);
    private final java.util.EnumMap<Direction, net.minecraft.world.phys.shapes.VoxelShape> shapes = new java.util.EnumMap<>(Direction.class);
    private final FluidAttachmentSpec spec;

    @Override
    protected InteractionResult useBlock(BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (gregtech.engine.tool.ToolInteractions.use(state, level, pos, player, hand,
                hit)) return InteractionResult.sidedSuccess(level.isClientSide);
        var facing = state.getValue(FACING);
        var targetPos = pos.relative(facing);
        if (!level.hasChunkAt(targetPos)) return InteractionResult.PASS;
        var target = level.getBlockEntity(targetPos);
        if (target == null) return InteractionResult.PASS;
        var handler = attachedHandler(level, targetPos, facing.getOpposite());
        if (handler == null) return InteractionResult.PASS;
        var held = player.getItemInHand(hand);
        if (level.isClientSide) {
            // A display item only fills through filling shapes, regardless of game mode.
            if (held.getItem() instanceof gregtech.content.item.FluidDisplayItemLike)
                return spec.fillsTarget() ? InteractionResult.SUCCESS : InteractionResult.PASS;
            if (held.isEmpty() && spec.shape().equals("tap")) return InteractionResult.SUCCESS;
            return gregtech.engine.fluid.FluidContainerInteraction.clientResult(player, hand);
        }
        var tankAccess = access(handler);
        if (held.isEmpty() && spec.shape().equals("tap")) {
            var original = level.getBlockState(pos);
            Supplier<IFluidHandler> source = () -> {
                if (!level.hasChunkAt(pos) || level.getBlockState(pos) != original || !level.hasChunkAt(targetPos)
                        || target.isRemoved() || level.getBlockEntity(targetPos) != target) return null;
                var live = attachedHandler(level, targetPos, facing.getOpposite());
                return live == null ? null : access(live);
            };
            return pourBelow(level, pos, new Port(targetPos, facing.getOpposite()), source, this::accepts)
                    ? InteractionResult.CONSUME : InteractionResult.PASS;
        }
        return gregtech.engine.fluid.FluidContainerInteraction.use(player, hand, tankAccess)
                ? InteractionResult.CONSUME : InteractionResult.PASS;
    }

//? if >=1.21.1 {
    /*@Override
    public java.util.List<net.minecraft.world.item.ItemStack> getDrops(BlockState state,
            net.minecraft.world.level.storage.loot.LootParams.Builder builder) {
        return java.util.List.of(new net.minecraft.world.item.ItemStack(this));
    }
*///?}
    public FluidAttachmentBlock(FluidAttachmentSpec spec, Properties properties) {
        super(properties.noOcclusion());
        this.spec = spec;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
        var shape = net.minecraft.world.phys.shapes.Shapes.empty();
        for (int[] bounds : gregtech.content.tool.OriginalToolShapes.bounds(spec.shape()))
            shape = net.minecraft.world.phys.shapes.Shapes.or(
                    shape, box(bounds[0], bounds[1], bounds[2], bounds[3], bounds[4], bounds[5]));
        for (var direction : new Direction[]{Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST}) {
            shapes.put(direction, shape.optimize());
            var rotated = net.minecraft.world.phys.shapes.Shapes.empty();
            for (var bounds : shape.toAabbs())
                rotated = net.minecraft.world.phys.shapes.Shapes.or(rotated,
                        net.minecraft.world.phys.shapes.Shapes.box(
                                1 - bounds.maxZ, bounds.minY, bounds.minX, 1 - bounds.minZ, bounds.maxY, bounds.maxX));
            shape = rotated;
        }
        shapes.put(Direction.DOWN, net.minecraft.world.phys.shapes.Shapes.or(
                box(5, 2, 5, 11, 3, 11), box(6, 1, 6, 10, 2, 10), box(7, 0, 7, 9, 1, 9)));
    }

    @Override
    protected void createBlockStateDefinition(net.minecraft.world.level.block.state.StateDefinition.Builder<net.minecraft.world.level.block.Block,
            BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public net.minecraft.world.phys.shapes.VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos,
            net.minecraft.world.phys.shapes.CollisionContext context) {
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
    public gregtech.engine.tool.ToolInteractionSpec toolInteraction(BlockState state, net.minecraft.world.item.ItemStack tool) {
        return gregtech.engine.tool.GTToolHelper.isMachineWrench(tool) ? gregtech.engine.tool.ToolInteractionSpec.facing(FACING,
                spec.shape().equals("fluid_funnel") ? gregtech.engine.tool.MachineRotationType.ALL
                        : gregtech.engine.tool.MachineRotationType.HORIZONTAL) : null;
    }

    public FluidAttachmentSpec spec() {
        return spec;
    }

    @Override
    protected void appendTooltip(net.minecraft.world.item.ItemStack stack, @org.jetbrains.annotations.Nullable BlockGetter level,
            java.util.List<net.minecraft.network.chat.Component> lines, net.minecraft.world.item.TooltipFlag flag) {
        String key = spec.fillsTarget()
                ? (spec.acceptsGas() ? "tooltip.gt6ce.ui.attachment.fill_gas" : "tooltip.gt6ce.ui.attachment.fill_liquid")
                : (spec.acceptsGas() ? "gt.tooltip.nozzle.1" : "gt.tooltip.tap.1");
        lines.add(net.minecraft.network.chat.Component.translatable(key).withStyle(net.minecraft.ChatFormatting.GOLD));
        if (spec.shape().equals("tap"))
            lines.add(net.minecraft.network.chat.Component.translatable("tooltip.gt6ce.ui.attachment.pour").withStyle(net.minecraft.ChatFormatting.GOLD));
        if (spec.acidProof())
            lines.add(net.minecraft.network.chat.Component.translatable("gt.lang.proof.acid").withStyle(net.minecraft.ChatFormatting.GOLD));
        lines.add(net.minecraft.network.chat.Component.translatable("tooltip.gt6ce.machine.tool.wrench_facing").withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
    }

    public int tintRgb() {
        return spec.material().getColor();
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        if (!context.getClickedFace().getAxis().isHorizontal() && !(spec.shape().equals("fluid_funnel")
                && context.getClickedFace() == Direction.UP)) return null;
        // Original meshes lie against the named facing, i.e. facing points into the attached tank.
        return defaultBlockState().setValue(FACING, context.getClickedFace().getOpposite());
    }

    public boolean accepts(FluidStack fluid) {
        if (fluid.isEmpty()) return false;
        boolean gas = fluid.getFluid().getFluidType().isLighterThanAir(), acid = false;
        // entryForFluid, not the FluidType key, keeps the GT6 metadata for the registered fluid.
        var entry = GTFluids.entryForFluid(fluid.getFluid());
        if (entry != null) {
            gas |= entry.gas();
            if (entry.materialKey() != null) acid = GTMaterialRegistry.get(entry.materialKey()).resolve().has(MaterialProperty.ACID);
        }
        return gas == spec.acceptsGas() && (!acid || spec.acidProof());
    }

    /** Native attachment entry point: explicit source tool access precedes ordinary capabilities. */
    public IFluidHandler attachedHandler(Level level, BlockPos targetPos, Direction side) {
        if (!level.hasChunkAt(targetPos)) return null;
        var target = level.getBlockEntity(targetPos);
        if (target == null || target.isRemoved()) return null;
        if (target instanceof gregtech.engine.fluid.FluidToolTarget tools)
            return tools.fluidToolHandler(side, spec.fillsTarget());
//? if >=1.21.1 {
        /*return level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK, targetPos, side);
*///?} else {
        return target.getCapability(ForgeCapabilities.FLUID_HANDLER, side).orElse(null);
//?}
    }

    public IFluidHandler access(IFluidHandler tank) {
        boolean fillingTarget = spec.fillsTarget();
        return new FluidTransferAccess() {
            public Integer offerReserved(FluidStack fluid, java.util.function.ToIntFunction<FluidStack> accept) {
                return !fillingTarget && accepts(fluid) ? FluidTransferAccess.offerReserved(tank, fluid, accept) : Integer.valueOf(0);
            }

            public boolean permitsReservedOutput(FluidStack fluid) {
                return !fillingTarget && accepts(fluid) && FluidTransferAccess.permitsReservedOutput(tank, fluid);
            }

            public Integer receiveReserved(FluidStack fluid, java.util.function.IntFunction<FluidStack> supply) {
                return fillingTarget && accepts(fluid) ? FluidTransferAccess.receiveReserved(tank, fluid, supply) : Integer.valueOf(0);
            }


            public int getTanks() {
                return tank.getTanks();
            }

            public FluidStack getFluidInTank(int slot) {
                return tank.getFluidInTank(slot).copy();
            }

            public int getTankCapacity(int slot) {
                return tank.getTankCapacity(slot);
            }

            public boolean isFluidValid(int slot, FluidStack fluid) {
                return fillingTarget && accepts(fluid) && tank.isFluidValid(slot, fluid);
            }

            public int fill(FluidStack fluid, FluidAction action) {
                return fillingTarget && accepts(fluid) ? tank.fill(fluid, action) : 0;
            }

            public FluidStack drain(FluidStack fluid, FluidAction action) {
                return !fillingTarget && accepts(fluid) ? tank.drain(fluid, action) : FluidStack.EMPTY;
            }

            public FluidStack drain(int amount, FluidAction action) {
                if (fillingTarget || amount <= 0) return FluidStack.EMPTY;
                if (tank.getTanks() <= 0) {
                    var sample = tank.drain(amount, FluidAction.SIMULATE);
                    return accepts(sample) ? tank.drain(sample, action) : FluidStack.EMPTY;
                }
                for (int i = 0; i < tank.getTanks(); i++) {
                    var fluid = tank.getFluidInTank(i).copy();
                    if (!accepts(fluid)) continue;
                    fluid.setAmount(Math.min(amount, fluid.getAmount()));
                    var out = tank.drain(fluid, action);
                    if (!out.isEmpty()) return out;
                }
                return FluidStack.EMPTY;
            }
        };
    }
    /** Downward transfer currently uses 250 L by default, 1000 L lava or 144 L molten entries. */
    public static boolean pourBelow(Level level, BlockPos pos, IFluidHandler source) {
        return pourBelow(level, pos, new Port(pos, null), () -> source, fluid -> true);
    }

    private static boolean pourBelow(Level level, BlockPos pos, Port origin, Supplier<IFluidHandler> source,
            Predicate<FluidStack> permitted) {
        var below = pos.below();
        if (!level.hasChunkAt(below)) return false;
        var state = level.getBlockState(below);
        var cauldron = state.is(net.minecraft.world.level.block.Blocks.CAULDRON)
                || state.is(net.minecraft.world.level.block.Blocks.WATER_CAULDRON);
        var endpoint = FluidEndpoint.capture(level, below, Direction.UP);
        if (endpoint == null) return false;
        FluidStack[] delivered = {FluidStack.EMPTY};
        Supplier<IFluidHandler> target = cauldron ? () -> {
            if (!level.hasChunkAt(below) || level.getBlockState(below) != state) return null;
            return new IFluidHandler() {
                public int getTanks() { return 1; }
                public FluidStack getFluidInTank(int slot) { return FluidStack.EMPTY; }
                public int getTankCapacity(int slot) { return 1000; }
                public boolean isFluidValid(int slot, FluidStack fluid) { return water(fluid); }
                public FluidStack drain(int amount, FluidAction action) { return FluidStack.EMPTY; }
                public FluidStack drain(FluidStack fluid, FluidAction action) { return FluidStack.EMPTY; }

                public int fill(FluidStack fluid, FluidAction action) {
                    if (!water(fluid) || level.getBlockState(below) != state) return 0;
                    int current = state.is(net.minecraft.world.level.block.Blocks.CAULDRON) ? 0
                            : state.getValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL);
                    for (int layers = 3 - current; layers > 0; layers--) {
                        int needed = (layers * 1000 + 2) / 3;
                        if (fluid.getAmount() < needed) continue;
                        var filled = net.minecraft.world.level.block.Blocks.WATER_CAULDRON.defaultBlockState()
                                .setValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL, current + layers);
                        return !action.execute() || level.setBlockAndUpdate(below, filled) ? needed : 0;
                    }
                    return 0;
                }
            };
        } : () -> endpoint.owner() == null ? null : endpoint.resolve();
        int moved = FluidTransfers.moveFirst(level, origin, source, new Port(below, Direction.UP), target,
                fluid -> {
                    if (!permitted.test(fluid) || cauldron && !water(fluid)) return false;
                    delivered[0] = fluid;
                    return true;
                }, fluid -> cauldron || fluid.getFluid().isSame(net.minecraft.world.level.material.Fluids.LAVA)
                        ? 1000 : pourLimit(fluid), 1000);
        if (moved > 0) pourSound(level, pos, delivered[0]);
        return moved > 0;
    }

    private static boolean water(FluidStack fluid) {
        var distilled = GTFluids.still("DistW");
        return fluid.getFluid().isSame(net.minecraft.world.level.material.Fluids.WATER)
                || distilled != null && fluid.getFluid().isSame(distilled.get());
    }

    private static int pourLimit(FluidStack fluid) {
        var entry = GTFluids.entryForFluid(fluid.getFluid());
        return !water(fluid) && entry != null && gregtech.engine.fluid.FluidTexturePolicy.kind(entry)
                == gregtech.engine.fluid.FluidTexturePolicy.Kind.MOLTEN ? 144 : 250;
    }

    private static void pourSound(Level level, BlockPos pos, FluidStack fluid) {
        var sound = gregtech.engine.fluid.FluidCompat.bucketSound(fluid, true);
        if (sound == null) sound = net.minecraft.sounds.SoundEvents.BUCKET_EMPTY;
        level.playSound(null, pos, sound, net.minecraft.sounds.SoundSource.BLOCKS, 1, 1);
    }
}
