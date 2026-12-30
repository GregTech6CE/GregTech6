package gregtech.content.blockentity.machine;

import gregtech.api.energy.EnergyType;
import gregtech.api.material.GTMaterial;
import gregtech.api.material.GTValues;
import gregtech.api.material.MaterialProperty;
import gregtech.bridge.fluid.FluidCompat;
import gregtech.bridge.stack.StackCompat;
import gregtech.content.block.machine.LargeCrucibleControllerBlock;
import gregtech.content.data.GregTechTags;
import gregtech.content.data.RegisteredFluids;
import gregtech.content.material.Materials;
import gregtech.content.multiblock.LargeCrucibleSpecs;
import gregtech.content.registry.GTBlockEntities;
import gregtech.content.registry.GTFluids;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.fluid.MoltenFluidHandler;
import gregtech.engine.fluid.MoltenMaterialUnits;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.machine.crucible.CrucibleMaterialStack;
import gregtech.engine.multiblock.MultiblockLayout;
import gregtech.engine.multiblock.PartBindings;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

/** GT6 MultiTileEntityCrucible: 3x3x3 open vessel, per-material wall, shared smelting engine. */
public final class LargeCrucibleControllerBlockEntity extends SmeltingCrucibleBlockEntity
        implements gregtech.engine.multiblock.CrucibleStructureOwner,
                gregtech.engine.multiblock.tracking.TrackedMultiblock {
    private final LargeCrucibleSpecs.Variant variant;
    private final PartBindings<BlockPos, MultiblockLayout.Role> bindings = new PartBindings<>();
    private final gregtech.engine.multiblock.tracking.StructureDefinition.Declarative definition =
            gregtech.engine.multiblock.tracking.FixedStructures.declarative(this, this::structureCells, List.of());
    private final GTFluidHandler fluids = new MoltenPort();
    private final GTItemHandler itemInput = new GTItemHandler() {
        @Override
        public int getSlots() {
            return 1;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return slot == 0 ? cacheHandler().getStackInSlot(0).copy() : ItemStack.EMPTY;
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return slot == 0 ? cacheHandler().insertItem(0, stack, simulate) : stack;
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return ItemStack.EMPTY;
        }

        @Override
        public int getSlotLimit(int slot) {
            return slot == 0 ? 64 : 0;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return slot == 0 && cacheHandler().isItemValid(0, stack);
        }
    };

    public LargeCrucibleControllerBlockEntity(BlockPos pos, BlockState state) {
        super(GTBlockEntities.LARGE_CRUCIBLE.get(), pos, state, variantOf(state).crucible());
        this.variant = variantOf(state);
    }

    private static LargeCrucibleSpecs.Variant variantOf(BlockState state) {
        return state.getBlock() instanceof LargeCrucibleControllerBlock block
                ? block.variant()
                : LargeCrucibleSpecs.LEGACY;
    }

    public LargeCrucibleSpecs.Variant variant() {
        return variant;
    }

    @Override
    public long getMeltDownLimitK() {
        return gregtech.content.multiblock.OriginalLargeCrucibleParameters.meltDownTemperatureK(
                variant.material().getMeltingPoint());
    }

    @Override
    protected gregtech.engine.machine.crucible.CrucibleHazards.Profile hazardProfile() {
        return gregtech.engine.machine.crucible.CrucibleHazards.LARGE;
    }

    @Override
    protected AABB itemSuctionArea() {
        return new AABB(
                worldPosition.getX() - 0.5D,
                worldPosition.getY() + 0.125D,
                worldPosition.getZ() - 0.5D,
                worldPosition.getX() + 1.5D,
                worldPosition.getY() + 3.125D,
                worldPosition.getZ() + 1.5D);
    }

    private void release(BlockPos pos) {
        if (level != null
                && level.hasChunkAt(pos)
                && level.getBlockEntity(pos) instanceof MultiblockPortBlockEntity port) port.release(worldPosition);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && !level.isClientSide) gregtech.engine.multiblock.tracking.StructureTracking.attach(this);
    }

    @Override
    public void onChunkUnloaded() {
        gregtech.engine.multiblock.tracking.StructureTracking.onChunkUnloaded(this);
        super.onChunkUnloaded();
    }

    @Override
    public void setRemoved() {
        if (!gregtech.engine.multiblock.tracking.StructureTracking.unloading(this)) bindings.clear(this::release);
        gregtech.engine.multiblock.tracking.StructureTracking.onRemoved(this);
        super.setRemoved();
    }

    public boolean isFormedForRendering() {
        var state = getBlockState();
        var property = gregtech.content.block.machine.MultiblockPortBlock.CRUCIBLE_FORMED;
        return state.hasProperty(property) && state.getValue(property);
    }

    public gregtech.engine.multiblock.tracking.StructureDefinition.Declarative createStructureDefinition() {
        return definition;
    }

    private List<gregtech.engine.multiblock.tracking.CompiledPattern.FixedCell> structureCells(Direction front) {
        var defs = gregtech.content.multiblock.SharedLargeCrucibleStructure.CELLS;
        int wall = variant.wallId() < 0 ? 18000 : variant.wallId();
        var cells = new java.util.ArrayList<gregtech.engine.multiblock.tracking.CompiledPattern.FixedCell>(defs.size());
        for (var cell : defs) {
            // The source flags these cells air without changing their role; the pattern must declare AIR.
            var role = cell.air()
                    ? MultiblockLayout.Role.AIR
                    : MultiblockLayout.Role.valueOf(cell.role().name());
            var spec = new gregtech.content.multiblock.LargeMachineLayouts.Cell(
                    cell.x(), cell.y(), cell.z(), cell.air() ? 0 : wall, role);
            cells.add(new gregtech.engine.multiblock.tracking.CompiledPattern.FixedCell(
                    cell.x(), cell.y(), cell.z(), spec));
        }
        return cells;
    }

    @Override
    public boolean applyStructure(gregtech.engine.multiblock.tracking.PatternMatch match) {
        if (level == null || isRemoved()) return false;
        var parts = new LinkedHashMap<BlockPos, MultiblockLayout.Role>();
        for (var fixed : match.fixedCells()) {
            var cell = fixed.cell();
            if (cell.role() != MultiblockLayout.Role.AIR) parts.put(fixed.pos(), cell.role());
        }
        return gregtech.engine.multiblock.tracking.StructureClaims.update(
                        this,
                        bindings,
                        parts,
                        position -> level.getBlockEntity(position) instanceof MultiblockPortBlockEntity port
                                && port.canBind(worldPosition),
                        (position, role) ->
                                ((MultiblockPortBlockEntity) level.getBlockEntity(position)).bind(worldPosition, role),
                        this::release)
                != gregtech.engine.multiblock.tracking.StructureClaims.Result.FAILED;
    }

    @Override
    public void releaseStructureClaims() {
        bindings.clear(this::release);
        gregtech.engine.multiblock.tracking.StructureClaims.cleared(this);
    }

    private boolean structureFormed;

    private boolean structureOk() {
        return structureFormed;
    }

    @Override
    public void structureFormedChanged(boolean formed) {
        structureFormed = formed;
        if (level == null || level.isClientSide || isRemoved()) return;
        var property = gregtech.content.block.machine.MultiblockPortBlock.CRUCIBLE_FORMED;
        var state = level.getBlockState(worldPosition);
        if (state.hasProperty(property) && state.getValue(property) != formed)
            level.setBlock(worldPosition, state.setValue(property, formed), 3);
    }

    @Override
    public boolean isStructureOk() {
        return gregtech.engine.multiblock.tracking.StructureTracking.query(this);
    }
    // Overrides IForgeBlockEntity#getRenderBoundingBox on 1.20.1; called by LargeCrucibleRenderer on 1.21.1.
    public AABB getRenderBoundingBox() {
        return new AABB(
                worldPosition.getX() - 1,
                worldPosition.getY(),
                worldPosition.getZ() - 1,
                worldPosition.getX() + 2,
                worldPosition.getY() + 3,
                worldPosition.getZ() + 2);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, LargeCrucibleControllerBlockEntity be) {
        if (level.isClientSide) return;
        if (be.structureOk()) {
            be.collectRainwater();
            be.tickServer();
        } else be.coolWithoutStructure();
    }

    /** GT6 fills an open, formed crucible every 600 server ticks during warm rain. */
    private void collectRainwater() {
        if (level == null || level.getGameTime() % 600 != 10 || !level.isRainingAt(worldPosition.above())) return;
        var climate = level.getBiome(worldPosition).value().getModifiedClimateSettings();
        float downfall = climate.downfall();
        if (downfall <= 0 || climate.temperature() < 0.2F) return;
        long units = (GTValues.U / 100) * Math.max(1L, (long) (downfall * 100));
        if (level.isThundering()) units *= 2;
        addMaterialStacks(
                List.of(CrucibleMaterialStack.of(Materials.Water, units)),
                SmelteryBlockEntityHelper.environmentTemperature(level, worldPosition));
    }

    @Override
    public GTItemHandler portItems(MultiblockLayout.Role role) {
        return role == MultiblockLayout.Role.ITEM_FLUID_IO ? itemInput : null;
    }

    @Override
    public GTFluidHandler portFluids(MultiblockLayout.Role role) {
        return role == MultiblockLayout.Role.ITEM_FLUID_IO ? fluids : null;
    }

    @Override
    public Collection<EnergyType> portEnergyTypes(MultiblockLayout.Role role) {
        return role == MultiblockLayout.Role.ENERGY_INPUT
                ? List.of(GregTechTags.Energy.HU, GregTechTags.Energy.KU, GregTechTags.Energy.CU)
                : List.of();
    }

    @Override
    public long portEnergyInputRecommended(MultiblockLayout.Role role, EnergyType type) {
        return role == MultiblockLayout.Role.ENERGY_INPUT && accepts(type) ? 2048 : 0;
    }

    @Override
    public long portEnergyInputMin(MultiblockLayout.Role role, EnergyType type) {
        return accepts(type) ? 1 : 0;
    }

    @Override
    public long portEnergyInputMax(MultiblockLayout.Role role, EnergyType type) {
        return accepts(type) ? Long.MAX_VALUE : 0;
    }

    @Override
    public long portEnergyStored(MultiblockLayout.Role role, EnergyType type) {
        return type == GregTechTags.Energy.HU ? getEnergyBuffer() : 0;
    }

    @Override
    public long portEnergyCapacity(MultiblockLayout.Role role, EnergyType type) {
        return accepts(type) ? Long.MAX_VALUE : 0;
    }

    @Override
    public long injectPortEnergy(MultiblockLayout.Role role, EnergyType type, long size, long amount, boolean execute) {
        return role == MultiblockLayout.Role.ENERGY_INPUT ? doInject(type, null, size, amount, execute) : 0;
    }

    private static boolean accepts(EnergyType type) {
        return type == GregTechTags.Energy.HU || type == GregTechTags.Energy.KU || type == GregTechTags.Energy.CU;
    }

    @Override
    public boolean isEnergyType(EnergyType type, @Nullable Direction side, boolean emitting) {
        return !emitting && accepts(type);
    }

    @Override
    public Collection<EnergyType> getEnergyTypes(@Nullable Direction side) {
        return List.of(GregTechTags.Energy.HU, GregTechTags.Energy.KU, GregTechTags.Energy.CU);
    }

    @Override
    public boolean isEnergyAcceptingFrom(EnergyType type, @Nullable Direction side, boolean theoretical) {
        return accepts(type) && (side == Direction.DOWN || side == null) && (theoretical || isStructureOk());
    }

    @Override
    public boolean hasEnergySurface(@Nullable Direction side) {
        return side == Direction.DOWN;
    }

    @Override
    public long getEnergySizeInputMin(EnergyType type, @Nullable Direction side) {
        return accepts(type) ? 1 : 0;
    }

    @Override
    public long getEnergySizeInputRecommended(EnergyType type, @Nullable Direction side) {
        return accepts(type) ? 2048 : 0;
    }

    @Override
    public long getEnergySizeInputMax(EnergyType type, @Nullable Direction side) {
        return accepts(type) ? Long.MAX_VALUE : 0;
    }

    @Override
    public long getEnergyDemanded(EnergyType type, @Nullable Direction side, long size) {
        return accepts(type) && size > 0 ? Long.MAX_VALUE - getEnergyBuffer() : 0;
    }

    @Override
    public long getEnergyStored(EnergyType type, @Nullable Direction side) {
        return type == GregTechTags.Energy.HU ? getEnergyBuffer() : 0;
    }

    @Override
    public long getEnergyCapacity(EnergyType type, @Nullable Direction side) {
        return accepts(type) ? Long.MAX_VALUE : 0;
    }

    @Override
    public long doInject(EnergyType type, @Nullable Direction side, long size, long amount, boolean execute) {
        if (!accepts(type) || size <= 0 || amount <= 0 || !isStructureOk()) return 0;
        if (execute) {
            long units = size > Long.MAX_VALUE / amount ? Long.MAX_VALUE : size * amount;
            if (type == GregTechTags.Energy.KU) {
                if (level != null && level.getBlockState(worldPosition.above(3)).isAir()) {
                    long room = Math.max(0, maxMaterialAmount() - getCrucibleContentAmount());
                    long air = java.math.BigInteger.valueOf(units)
                            .multiply(java.math.BigInteger.valueOf(GTValues.U))
                            .divide(java.math.BigInteger.valueOf(1000))
                            .min(java.math.BigInteger.valueOf(room))
                            .longValue();
                    reactWithAir(air);
                }
            } else if (type == GregTechTags.Energy.CU) {
                removeHeatEnergy(units);
            } else {
                addHeatEnergy(units);
            }
        }
        return amount;
    }

    @Override
    protected @Nullable GTFluidHandler getFluidCapability(@Nullable Direction side) {
        return fluids;
    }

    @Override
    protected @Nullable GTItemHandler getItemCapability(@Nullable Direction side) {
        return itemInput;
    }

    /** GT6 top ring's phase-aware fluid bridge, sharing absolute crucible material units. */
    private final class MoltenPort implements GTFluidHandler {
        private record Layer(GTMaterial material, FluidAmount available, MoltenMaterialUnits.Ratio ratio) {}

        /** A sub-mB residue stays in the vessel but cannot cover another drainable layer. */
        private @Nullable Layer lightestDrainable() {
            Layer top = null;
            for (var stack : getContentView()) {
                GTMaterial material = stack.material;
                if (stack.amount <= 0 || getTemperature() < material.getMeltingPoint()) continue;
                if (top != null && material.getDensity() >= top.material().getDensity()) continue;
                FluidAmount fluid = liquidOf(material);
                if (fluid == null) continue;
                var ratio = MoltenFluidHandler.ratio(material, fluid);
                int available = ratio.millibuckets(stack.amount);
                if (available > 0) top = new Layer(material, fluid.withAmount(available), ratio);
            }
            return top;
        }

        private FluidAmount liquidOf(GTMaterial material) {
            FluidAmount generated = GTFluids.amount("GenMolten_" + material.getName(), 1);
            if (validLiquid(material, generated)) return generated;
            for (var entry : RegisteredFluids.all().entrySet()) {
                if (entry.getValue().gas()) continue;
                if (gregtech.engine.fluid.FluidVisualPolicy.material(entry.getValue())
                                .resolve()
                        != material.resolve()) continue;
                FluidAmount found = GTFluids.amount(entry.getKey(), 1);
                if (validLiquid(material, found)) return found;
            }
            return null;
        }

        private boolean validLiquid(GTMaterial material, FluidAmount fluid) {
            if (fluid == null || fluid.isEmpty()) return false;
            var entry = GTFluids.entryForFluid(fluid.fluid());
            return entry != null
                    && !entry.gas()
                    && gregtech.engine.fluid.FluidVisualPolicy.material(entry).resolve() == material.resolve();
        }

        @Override
        public int getTanks() {
            return 1;
        }

        @Override
        public FluidAmount getFluidInTank(int tank) {
            if (tank != 0) return FluidAmount.EMPTY;
            Layer top = lightestDrainable();
            return top == null ? FluidAmount.EMPTY : top.available();
        }

        @Override
        public int getTankCapacity(int tank) {
            if (tank != 0) return 0;
            FluidAmount displayed = getFluidInTank(0);
            GTMaterial material = displayed.isEmpty()
                    ? null
                    : gregtech.engine.fluid.FluidVisualPolicy.material(GTFluids.entryForFluid(displayed.fluid()));
            return MoltenFluidHandler.reportedCapacity(maxMaterialAmount(), material, displayed);
        }

        @Override
        public boolean isFluidValid(int tank, FluidAmount stack) {
            if (tank != 0 || stack.isEmpty()) return false;
            var entry = GTFluids.entryForFluid(stack.fluid());
            if (entry == null || entry.gas()) return false;
            GTMaterial material = gregtech.engine.fluid.FluidVisualPolicy.material(entry);
            return material.isValid() && (variant.acidProof() || !material.has(MaterialProperty.ACID));
        }

        @Override
        public int fill(FluidAmount resource, FluidAction action) {
            if (!isStructureOk() || !isFluidValid(0, resource)) return 0;
            GTMaterial material =
                    gregtech.engine.fluid.FluidVisualPolicy.material(GTFluids.entryForFluid(resource.fluid()));
            long units = gregtech.engine.fluid.MoltenFluidPlans.toUnits(
                    resource.amountInt(), MoltenFluidHandler.ratio(material, resource));
            if (units > maxMaterialAmount() - getCrucibleContentAmount()) return 0;
            if (action.execute()) {
                long fluidTemperature = FluidCompat.temperature(resource);
                addMaterialStacks(
                        List.of(CrucibleMaterialStack.of(material, units)),
                        Math.max(fluidTemperature, material.getMeltingPoint() + 25L));
            }
            return resource.amountInt();
        }

        @Override
        public FluidAmount drain(FluidAmount resource, FluidAction action) {
            return drain(resource.amountInt(), resource, action);
        }

        @Override
        public FluidAmount drain(int amount, FluidAction action) {
            return drain(amount, null, action);
        }

        private FluidAmount drain(int amount, @Nullable FluidAmount requested, FluidAction action) {
            if (!isStructureOk() || amount <= 0) return FluidAmount.EMPTY;
            Layer top = lightestDrainable();
            if (top == null || (requested != null && !StackCompat.sameFluid(top.available(), requested)))
                return FluidAmount.EMPTY;
            int drained = Math.min(amount, top.available().amountInt());
            if (action.execute()) takeMaterial(top.material(), top.ratio().toUnits(drained));
            return top.available().withAmount(drained);
        }
    }
}
