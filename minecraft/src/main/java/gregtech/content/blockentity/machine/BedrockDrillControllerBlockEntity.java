package gregtech.content.blockentity.machine;

import gregtech.api.energy.EnergyType;
import gregtech.api.material.GTMaterial;
import gregtech.content.block.OreBlock;
import gregtech.content.block.OreHostStone;
import gregtech.content.block.machine.OriginalBedrockDrillControllerBlock;
import gregtech.content.block.stone.*;
import gregtech.content.blockentity.WithMachineEnergy;
import gregtech.content.data.*;
import gregtech.content.multiblock.OriginalMultiblockOutputRules;
import gregtech.content.registry.*;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.fluid.GTFluidTank;
import gregtech.engine.inventory.BlockContents;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.inventory.GTItemStackHandler;
import gregtech.engine.machine.EnergyBuffer;
import gregtech.engine.machine.EnergyView;
import gregtech.engine.machine.NativeMachinePorts;
import gregtech.engine.machine.runtime.PartContext;
import gregtech.engine.machine.runtime.SidedPort;
import gregtech.engine.multiblock.*;
import gregtech.engine.multiblock.tracking.PatternMatch;
import gregtech.engine.multiblock.tracking.StructureDefinition.ClaimPolicy;
import gregtech.engine.multiblock.tracking.StructureLink;
import gregtech.engine.multiblock.tracking.TrackedMultiblock;
import java.util.*;
import javax.annotation.Nullable;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Current bedrock drilling cycle: 32768 RU and 100 mB lubricant per produced item. */
public class BedrockDrillControllerBlockEntity extends MachineBlockEntity
        implements WithMachineEnergy.Receiver,
                WithMachineEnergy.Capacitor,
                MultiblockPortOwner,
                BlockContents,
                TrackedMultiblock {
    public static final long ENERGY_CAPACITY = gregtech.engine.multiblock.AdvancedControllerRules.DRILL_CAPACITY,
            WORK_ENERGY = gregtech.engine.multiblock.AdvancedControllerRules.DRILL_WORK;
    private final EnergyBuffer energy = new EnergyBuffer(context);
    private int stoneType = java.util.concurrent.ThreadLocalRandom.current().nextInt(StoneType.values().length + 2);
    private final StructureLink structure = installStructure(this);
    private final Output output = new Output(this);

    /** Already-mined stock survives a broken shell, but not removal of the drill. */
    static final class Output extends GTItemStackHandler {
        private final TrackedMultiblock owner;
        private final java.util.function.ToIntFunction<Output> pusher;
        private final java.util.function.Consumer<Output> dropper;
        private boolean pushing;
        private boolean dropPending;

        Output(TrackedMultiblock owner) {
            this(
                    owner,
                    stock -> StructureOutputs.items(owner, OriginalMultiblockOutputRules.DRILL_ITEMS, stock, 0),
                    stock -> BlockContents.drop(owner.trackedEntity(), stock));
        }

        Output(
                TrackedMultiblock owner,
                java.util.function.ToIntFunction<Output> pusher,
                java.util.function.Consumer<Output> dropper) {
            super(1);
            this.owner = Objects.requireNonNull(owner, "owner");
            this.pusher = Objects.requireNonNull(pusher, "pusher");
            this.dropper = Objects.requireNonNull(dropper, "dropper");
        }

        SidedPort<GTItemHandler> port(PartContext context) {
            // A temporary lock must not leave a neighbor caching an absent capability.
            return NativeMachinePorts.items(
                    () -> !pushing && context.canRead(), () -> !pushing && context.canMutate(), side -> this);
        }

        void push() {
            if (pushing || getStackInSlot(0).isEmpty()) return;
            pushing = true;
            try {
                pusher.applyAsInt(this);
            } finally {
                pushing = false;
                if (dropPending) {
                    dropPending = false;
                    drop();
                }
            }
        }

        void drop() {
            // The receiver can break the drill before returning its actual receipt.
            if (pushing) dropPending = true;
            else dropper.accept(this);
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return false;
        }

        @Override
        protected void onContentsChanged(int slot) {
            owner.trackedEntity().setChanged();
        }
    }

    private final GTFluidTank lubricant =
            new GTFluidTank(
                    16000,
                    stack -> GTFluids.still("Lubricant") != null
                            && stack.fluid() == GTFluids.still("Lubricant").get()) {

                @Override
                protected void onContentsChanged() {
                    setChanged();
                }
            };
    private final GTFluidHandler lubricantInput = new gregtech.engine.fluid.FluidPort(lubricant, true, false);

    public BedrockDrillControllerBlockEntity(BlockPos pos, BlockState state) {
        super(GTBlockEntities.BEDROCK_DRILL.get(), pos, state, StateFormat.FLAT);
        exposeFluids(side -> lubricant);
        exposeAlreadyGuardedItems(output.port(context));
    }

    public static MultiblockLayout.Role role(int x, int y, int z) {
        return MultiblockLayout.Role.valueOf(gregtech.engine.multiblock.AdvancedControllerRules.drillRole(x, y, z)
                .name());
    }

    public gregtech.engine.multiblock.tracking.StructureDefinition.Declarative createStructureDefinition() {
        return gregtech.content.multiblock.SpecialStructures.drill(this);
    }

    @Override
    public boolean acceptsTrackedPart(
            gregtech.content.multiblock.LargeMachineLayouts.Cell cell,
            net.minecraft.world.level.block.Block expected,
            net.minecraft.world.level.block.Block actual) {
        if (cell.part() == 18103 && !(getBlockState().getBlock() instanceof OriginalBedrockDrillControllerBlock))
            return actual == GTMultiblocks.DENSE_TITANIUM_WALL.get();
        return actual == expected;
    }

    @Override
    public boolean structurePartsValid() {
        return level != null && worldPosition.getY() - 5 >= level.getMinBuildHeight();
    }

    @Override
    public boolean applyStructure(PatternMatch match) {
        return structure.bind(match, ClaimPolicy.ATOMIC);
    }

    @Override
    public void applyIncompleteStructure(PatternMatch match) {
        structure.bindForTools(match);
    }

    @Override
    public void releaseStructureClaims() {
        structure.releaseClaims();
    }

    @Override
    public boolean isStructureOk() {
        return structure.formed();
    }

    @Override
    protected void tickServer(ServerLevel level) {
        // GT6 exports already-mined stock before checking the shell for another drilling cycle.
        output.push();
        if (!canMutate()
                || !isStructureOk()
                || energy.stored() < WORK_ENERGY
                || !output.getStackInSlot(0).isEmpty()
                || lubricant.getFluidAmount() < gregtech.engine.multiblock.AdvancedControllerRules.DRILL_LUBRICANT)
            return;
        ItemStack product = nextProduct();
        if (product.isEmpty() || !context.revalidate() || !isStructureOk()) return;
        if (energy.extract(WORK_ENERGY, false) != WORK_ENERGY) return;
        lubricant.drain(
                gregtech.engine.multiblock.AdvancedControllerRules.DRILL_LUBRICANT, GTFluidHandler.FluidAction.EXECUTE);
        output.setStackInSlot(0, product);
        setChanged();
    }

    private ItemStack nextProduct() {
        List<GTMaterial> deposit = drillingCandidates();
        if (deposit == null) return ItemStack.EMPTY;
        if (level.random.nextInt(1000) == 0) stoneType = level.random.nextInt(StoneType.values().length + 2);
        int selector = level.random.nextInt(128);
        if (selector < deposit.size()) {
            var material = deposit.get(selector);
            var byproducts = material.getByProducts();
            if (!byproducts.isEmpty() && level.random.nextInt(32) == 0)
                material = byproducts.get(level.random.nextInt(byproducts.size()));
            // Outputs a normal host-tagged OreBlock (placeable 2U ore) aligned with the active drill host rock.
            OreHostStone hostStone = hostStoneFor(level.dimension() == Level.NETHER, stoneType);
            ItemStack ore = OreBlock.stackFor(material, hostStone);
            if (!ore.isEmpty()) return ore;
            // Some mod byproducts have no registered GT ore block; keep the selected material.
            ItemStack rawOre = GTItems.getStack(MaterialPrefix.oreRaw, material);
            if (!rawOre.isEmpty()) return rawOre;
            ore = OreBlock.stackFor(deposit.get(selector), hostStone);
            return ore.isEmpty() ? GTItems.getStack(MaterialPrefix.oreRaw, deposit.get(selector)) : ore;
        }
        if (level.random.nextInt(1000) == 0) {
            var dust =
                    GTItems.getStack(MaterialPrefix.dust, gregtech.engine.material.GTMaterialRegistry.get("Bedrock"));
            if (!dust.isEmpty()) return dust;
        }
        if (level.dimension() == Level.NETHER) return new ItemStack(Blocks.NETHERRACK);
        if (stoneType < StoneType.values().length) {
            var block = GTBlocks.getStone(StoneType.values()[stoneType], StoneVariant.COBBLE);
            if (block != null) return new ItemStack(block);
        }
        return new ItemStack(stoneType % 2 == 0 ? Blocks.COBBLED_DEEPSLATE : Blocks.COBBLESTONE);
    }

    /** Host rock attached to the ore block produced by one drilling cycle. */
    static OreHostStone hostStoneFor(boolean nether, int stoneType) {
        return hostStoneFor(nether, stoneType, StoneType.values().length, i -> OreHostStone.of(StoneType.values()[i]));
    }

    static OreHostStone hostStoneFor(
            boolean nether, int stoneType, int gtStoneCount, java.util.function.IntFunction<OreHostStone> gtStoneHost) {
        if (nether) return OreHostStone.NETHERRACK;
        if (stoneType >= 0 && stoneType < gtStoneCount) return gtStoneHost.apply(stoneType);
        return stoneType % 2 == 0 ? OreHostStone.DEEPSLATE : OreHostStone.STONE;
    }

    /** Fresh weighted candidates for one cycle; null means a floor chunk is unavailable. */
    public List<GTMaterial> drillingCandidates() {
        if (level == null) return null;
        var deposit = new ArrayList<GTMaterial>();
        for (int x = -1; x <= 1; x++)
            for (int z = -1; z <= 1; z++) {
                BlockPos pos = worldPosition.offset(x, -5, z);
                if (!level.hasChunkAt(pos)) return null;
                BlockState state = level.getBlockState(pos);
                if (state.getBlock() instanceof OreBlock ore && OreBlock.isBedrockOre(state)) {
                    deposit.add(ore.material());
                    if (!ore.prefix().getName().equals("oreSmall")) deposit.add(ore.material());
                }
            }
        return List.copyOf(deposit);
    }

    @Override
    public void dropContents() {
        output.drop();
    }

    @Override
    public GTFluidHandler portFluids(MultiblockLayout.Role role) {
        return role == MultiblockLayout.Role.FLUID_INPUT ? lubricantInput : null;
    }

    @Override
    public Collection<EnergyType> portEnergyTypes(MultiblockLayout.Role role) {
        return role == MultiblockLayout.Role.ENERGY_INPUT ? List.of(GregTechTags.Energy.RU) : List.of();
    }

    @Override
    public long portEnergyInputRecommended(MultiblockLayout.Role role, EnergyType type) {
        return 2048;
    }

    @Override
    public long portEnergyInputMin(MultiblockLayout.Role role, EnergyType type) {
        return 1024;
    }

    @Override
    public long portEnergyInputMax(MultiblockLayout.Role role, EnergyType type) {
        return 4096;
    }

    @Override
    public long portEnergyStored(MultiblockLayout.Role role, EnergyType type) {
        return getEnergyStored(type, null);
    }

    @Override
    public long portEnergyCapacity(MultiblockLayout.Role role, EnergyType type) {
        return type == GregTechTags.Energy.RU ? ENERGY_CAPACITY : 0;
    }

    @Override
    public long injectPortEnergy(MultiblockLayout.Role role, EnergyType type, long size, long amount, boolean execute) {
        return role == MultiblockLayout.Role.ENERGY_INPUT ? doInject(type, null, size, amount, execute) : 0;
    }

    @Override
    public EnergyType energyType() {
        return GregTechTags.Energy.RU;
    }

    @Override
    public EnergyView energyStore() {
        return energy;
    }

    @Override
    public long getEnergySizeInputRecommended(EnergyType type, Direction side) {
        return 2048;
    }

    @Override
    public long getEnergySizeInputMin(EnergyType type, Direction side) {
        return 1024;
    }

    @Override
    public long getEnergySizeInputMax(EnergyType type, Direction side) {
        return 4096;
    }

    @Override
    public long getEnergyDemanded(EnergyType type, Direction side, long size) {
        if (type != GregTechTags.Energy.RU || size == Long.MIN_VALUE) return 0;
        long magnitude = Math.abs(size);
        return magnitude >= 1024 && magnitude <= 4096 ? 4096 : 0;
    }

    @Override
    public long doInject(EnergyType type, Direction side, long size, long amount, boolean execute) {
        if (type != energyType()
                || size == Long.MIN_VALUE
                || amount <= 0
                || !isStructureOk()
                || !permitsTransfer(execute)) return 0;
        size = Math.abs(size);
        if (size < 1024) return 0;
        var plan = gregtech.engine.energy.DirectMachinePowerRules.inject(
                energy.stored(), ENERGY_CAPACITY, 4096, size, amount, execute);
        if (plan.explode()) gregtech.engine.energy.MachineOverload.explode(this, 6);
        else if (execute && plan.accepted() > 0) return energy.receive(size, plan.accepted(), true);
        return plan.accepted();
    }

    // A drill may accept the entire final batch across the soft working threshold.
    @Override
    public long getEnergyCapacity(EnergyType type, Direction side) {
        return type == GregTechTags.Energy.RU ? ENERGY_CAPACITY : 0;
    }

    @Override
    protected void writeMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.writeMachine(tag, lookup);
        energy.save(tag, "gt.drill_energy");
        tag.putInt("gt.stone_type", stoneType);
        tag.put("gt.output", gregtech.bridge.stack.HandlerNbt.save(output, lookup));
        tag.put("gt.lubricant", gregtech.bridge.stack.NbtCompat.writeTank(lubricant, new CompoundTag(), lookup));
    }

    @Override
    protected void readMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.readMachine(tag, lookup);
        energy.load(tag, "gt.drill_energy");
        stoneType = Math.floorMod(tag.getInt("gt.stone_type"), StoneType.values().length + 2);
        if (tag.contains("gt.output", CompoundTag.TAG_COMPOUND))
            gregtech.bridge.stack.HandlerNbt.load(tag, "gt.output", output, lookup);
        else output.setSize(1);
        gregtech.bridge.stack.NbtCompat.readTank(lubricant, tag.getCompound("gt.lubricant"), lookup);
    }

    public void restorePersistentState(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        loadFromTag(tag, lookup);
    }
}
