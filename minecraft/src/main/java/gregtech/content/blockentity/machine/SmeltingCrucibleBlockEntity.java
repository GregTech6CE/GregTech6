package gregtech.content.blockentity.machine;

import gregtech.api.energy.EnergyType;
import gregtech.api.machine.BlockFace;
import gregtech.api.material.GTValues;
import gregtech.bridge.platform.ModelValues;
import gregtech.bridge.stack.HandlerNbt;
import gregtech.bridge.stack.NbtCompat;
import gregtech.bridge.stack.StackCompat;
import gregtech.content.blockentity.WithMachineEnergy;
import gregtech.content.data.GregTechConstants;
import gregtech.content.data.GregTechTags;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.material.Materials;
import gregtech.content.registry.GTBlockEntities;
import gregtech.content.registry.GTItems;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.inventory.BlockContents;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.inventory.GTItemStackHandler;
import gregtech.engine.machine.CrucibleSpec;
import gregtech.engine.machine.InitialSmelteryDefinitions;
import gregtech.engine.machine.crucible.*;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import gregtech.util.GTEntityHelper;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Smelting crucible (GT6 {@code MultiTileEntitySmeltery}).
 * <p>
 * 16 material units of internal storage, one top cache slot, HU input on the bottom face.
 */
public class SmeltingCrucibleBlockEntity extends MachineBlockEntity
        implements WithMachineEnergy,
                BlockContents,
                gregtech.engine.machine.ITileEntityCrucible,
                gregtech.engine.fluid.MoltenMaterialStorage,
                gregtech.api.machine.HeatHandler,
                gregtech.api.sensor.WeightSensorSource,
                gregtech.api.sensor.CompressionSensorSource {
    @Override
    public boolean supportsCovers() {
        return false;
    }

    @Override
    public double weightKilograms(BlockFace side) {
        return totalContentMassKg();
    }

    @Override
    public long gibblValue(BlockFace side) {
        return gregtech.engine.machine.crucible.CrucibleMath.units(getCrucibleContentAmount(), GTValues.U9, 1000, true);
    }

    @Override
    public long gibblMaximum(BlockFace side) {
        return gregtech.engine.machine.crucible.CrucibleMath.units(maxMaterialAmount(), GTValues.U9, 1000, true);
    }

    /** Admitted in-crucible solid stack awaiting melting/hazard/reaction unpacking into {@code content}. */
    private static final class QueuedSolid {
        final ItemStack stack;
        final List<CrucibleMaterialStack> perItemParts;
        final long perItemUnits;
        final double perItemMassKg;

        QueuedSolid(
                ItemStack stack, List<CrucibleMaterialStack> perItemParts, long perItemUnits, double perItemMassKg) {
            this.stack = stack;
            this.perItemParts = perItemParts;
            this.perItemUnits = perItemUnits;
            this.perItemMassKg = perItemMassKg;
        }

        long totalUnits() {
            return Math.multiplyExact(perItemUnits, stack.getCount());
        }

        double totalMassKg() {
            return perItemMassKg * stack.getCount();
        }

        List<CrucibleMaterialStack> scaledParts(int count) {
            if (count == 1) return perItemParts;
            List<CrucibleMaterialStack> scaled = new ArrayList<>(perItemParts.size());
            for (CrucibleMaterialStack part : perItemParts) {
                scaled.add(CrucibleMaterialStack.of(part.material, Math.multiplyExact(part.amount, count)));
            }
            return scaled;
        }
    }

    private final List<CrucibleMaterialStack> content = new java.util.concurrent.CopyOnWriteArrayList<>();
    private final List<QueuedSolid> solidQueue = new java.util.concurrent.CopyOnWriteArrayList<>();
    private boolean pouring;
    /** Client-facing snapshot; renderers run on chunk-build threads and must not read {@code content}. */
    private byte displayedHeight;

    private int displayedMaterialId = -1;
    private boolean displayedMolten;
    /** Lightweight client-sync fields so block-entity updates never transmit the full solid queue. */
    private boolean clientSynced;

    private boolean clientHasCache;
    private ItemStack clientTopSolid = ItemStack.EMPTY;
    private int clientScrapMaterialId = -1;
    private final GTItemStackHandler cache = new GTItemStackHandler(1) {
        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }
    };
    private final GTItemHandler itemInput = new CrucibleAutomationInput(cache);
    private final GTFluidHandler moltenFluidHandler = new gregtech.engine.fluid.MoltenFluidHandler(this);

    private final gregtech.engine.machine.CrucibleSpec spec;
    private ThermalState thermal = new ThermalState(293, 293, 0, 100);
    private long lastFizzTick = Long.MIN_VALUE;

    public SmeltingCrucibleBlockEntity(BlockPos pos, BlockState state) {
        this(
                GTBlockEntities.SMELTING_CRUCIBLE.get(),
                pos,
                state,
                state.getBlock() instanceof gregtech.content.block.machine.SmeltingCrucibleBlock block
                        ? block.spec()
                        : InitialSmelteryDefinitions.ceramicCrucible());
    }

    public SmeltingCrucibleBlockEntity(BlockPos pos, BlockState state, CrucibleSpec spec) {
        this(GTBlockEntities.SMELTING_CRUCIBLE.get(), pos, state, spec);
    }

    protected SmeltingCrucibleBlockEntity(
            BlockEntityType<?> type, BlockPos pos, BlockState state, gregtech.engine.machine.CrucibleSpec spec) {
        super(type, pos, state, StateFormat.FLAT);
        exposeFluids(this::fluidPort);
        exposeItems(this::itemPort);
        this.spec = spec;
    }

    public gregtech.engine.machine.CrucibleSpec spec() {
        return spec;
    }

    protected long maxMaterialAmount() {
        return hazardProfile().capacity();
    }

    protected CrucibleHazards.Profile hazardProfile() {
        return CrucibleHazards.SMALL;
    }

    protected double thermalMassKg() {
        return spec.smeltingThermalMassKg();
    }

    public long getMeltDownLimitK() {
        return spec.meltDownTemperatureK();
    }

    protected GTItemStackHandler cacheHandler() {
        return cache;
    }

    protected AABB itemSuctionArea() {
        return new AABB(
                worldPosition.getX() + .125,
                worldPosition.getY() + .125,
                worldPosition.getZ() + .125,
                worldPosition.getX() + .875,
                worldPosition.getY() + 1,
                worldPosition.getZ() + .875);
    }

    protected long environmentTemperature() {
        return gregtech.content.blockentity.machine.SmelteryBlockEntityHelper.environmentTemperature(
                level, worldPosition);
    }

    protected void sync() {
        updateDisplayState();
        syncMachineToClient();
    }

    private void playFizz() {
        long tick = level.getGameTime();
        if (lastFizzTick == tick) return;
        lastFizzTick = tick;
        level.playSound(null, worldPosition, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.5F, 2.6F);
    }

    protected void meltdown() {
        playFizz();
        gregtech.content.blockentity.machine.SmelteryFireHelper.crucibleMeltdown(
                level, worldPosition, hazardProfile(), getTemperature());
    }

    /** GT6 {@code MultiTileEntitySmeltery.removedByPlayer}: a crucible at lava's melting point melts down. */
    public void meltDownOnBreak() {
        content.clear();
        solidQueue.clear();
        updateDisplayState();
        playFizz();
        gregtech.content.blockentity.machine.SmelteryFireHelper.crucibleMeltdown(
                level, worldPosition, hazardProfile(), getTemperature(), 1.0F);
        setChanged();
    }

    protected void addHeatEnergy(long units) {
        if (units > 0) {
            thermal = new ThermalState(
                    getTemperature(),
                    thermal.previousTemperatureK(),
                    Math.min(Long.MAX_VALUE - units, getEnergyBuffer()) + units,
                    thermal.cooldownTicks());
            setChanged();
        }
    }

    protected void removeHeatEnergy(long units) {
        if (units > 0) {
            thermal = new ThermalState(
                    getTemperature(),
                    thermal.previousTemperatureK(),
                    Math.max(0, getEnergyBuffer() - units),
                    thermal.cooldownTicks());
            setChanged();
        }
    }

    protected void coolWithoutStructure() {
        if (level == null || level.isClientSide) return;
        long environment = environmentTemperature(), before = getTemperature(), temp = before;
        if (level.getGameTime() % 10 == 0) {
            if (temp > environment) temp--;
            else if (temp < environment) temp++;
        }
        temp = Math.max(temp, Math.min(200, environment));
        if (temp != before) {
            thermal =
                    new ThermalState(temp, thermal.previousTemperatureK(), getEnergyBuffer(), thermal.cooldownTicks());
            sync();
        }
    }

    protected boolean takeMaterial(gregtech.api.material.GTMaterial material, long amount) {
        if (pouring
                || amount <= 0
                || content.stream()
                                .filter(s -> s.material.resolve() == material.resolve())
                                .mapToLong(s -> s.amount)
                                .sum()
                        < amount) return false;
        long remaining = amount;
        for (var stack : content) {
            if (stack.material.resolve() != material.resolve()) continue;
            long taken = Math.min(remaining, stack.amount);
            stack.amount -= taken;
            remaining -= taken;
            if (remaining == 0) break;
        }
        content.removeIf(s -> s.amount <= 0);
        sync();
        return true;
    }

    protected void reactWithAir(long amount) {
        if (pouring || amount <= 0) return;
        CrucibleMaterialStack.of(Materials.Air, amount).addToList(content);
        CrucibleReactions.react(content, getTemperature());
        content.removeIf(s -> s.material.resolve() == Materials.Air.resolve() || s.amount <= 0);
        sync();
    }

    public byte getDisplayedHeight() {
        return displayedHeight;
    }

    public gregtech.api.material.GTMaterial getDisplayedMaterial() {
        return displayedMaterialId > 0 ? gregtech.engine.material.GTMaterialRegistry.get(displayedMaterialId) : null;
    }

    public int getDisplayedMaterialId() {
        return displayedMaterialId;
    }

    public boolean isDisplayedMolten() {
        return displayedMolten;
    }

    /** Recompute the render snapshot on the thread that owns {@code content} and {@code solidQueue}. */
    private void updateDisplayState() {
        CrucibleMaterialStack lightest = null;
        CrucibleMaterialStack lightestSolid = null;
        long totalAmount = 0;
        for (CrucibleMaterialStack stack : content) {
            if (stack == null
                    || stack.material == Materials.Invalid
                    || stack.material == Materials.Air
                    || stack.amount <= 0) continue;
            if (lightest == null || stack.material.getDensity() < lightest.material.getDensity()) lightest = stack;
            if (getTemperature() < stack.material.getMeltingPoint()
                    && (lightestSolid == null || stack.material.getDensity() < lightestSolid.material.getDensity()))
                lightestSolid = stack;
            totalAmount += stack.amount;
        }
        for (QueuedSolid entry : solidQueue) {
            int count = entry.stack.getCount();
            if (count <= 0) continue;
            for (CrucibleMaterialStack part : entry.perItemParts) {
                if (part == null
                        || part.material == Materials.Invalid
                        || part.material == Materials.Air
                        || part.amount <= 0) continue;
                if (lightest == null || part.material.getDensity() < lightest.material.getDensity()) lightest = part;
                if (lightestSolid == null || part.material.getDensity() < lightestSolid.material.getDensity())
                    lightestSolid = part;
                totalAmount += Math.multiplyExact(part.amount, count);
            }
        }
        long scaledHeight = CrucibleMath.scale(totalAmount, maxMaterialAmount(), 255, false);
        if (totalAmount > 0 && scaledHeight == 0) scaledHeight = 1;
        displayedHeight = (byte) scaledHeight;
        if (totalAmount <= 0) {
            displayedMaterialId = -1;
            displayedMolten = false;
        } else if (lightestSolid != null) {
            displayedMaterialId = lightestSolid.material.getId();
            displayedMolten = false;
        } else if (lightest != null && getTemperature() >= lightest.material.getMeltingPoint()) {
            displayedMaterialId = lightest.material.getId();
            displayedMolten = true;
        } else {
            displayedMaterialId = -1;
            displayedMolten = false;
        }
    }

    public boolean isMeltDownWarning() {
        return getTemperature() + 100 > getMeltDownLimitK();
    }

    @Override
    protected ModelValues buildModelData() {
        return ModelValues.builder()
                .with(gregtech.client.CrucibleModelData.MELTDOWN, isMeltDownWarning())
                .build();
    }

    @Override
    protected void writeUpdateTag(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        updateDisplayState();
        tag.putBoolean("gt.crucible.sync", true);
        tag.putLong("gt.temperature", thermal.temperatureK());
        tag.putByte("gt.display.height", displayedHeight);
        tag.putInt("gt.display.material", displayedMaterialId);
        tag.putBoolean("gt.display.molten", displayedMolten);
        tag.putBoolean("gt.client.has_cache", !getCacheStack().isEmpty());
        QueuedSolid topSolid = peekTopSolid();
        if (topSolid != null) {
            tag.put("gt.client.top_solid", NbtCompat.saveItem(topSolid.stack.copyWithCount(1), lookup));
        }
        gregtech.api.material.GTMaterial lightestSolid = findLightestSolidMaterial();
        if (lightestSolid != null) {
            tag.putInt("gt.client.scrap_material", lightestSolid.getId());
        }
        saveAttachments(tag, lookup);
        gregtech.engine.multiblock.tracking.ClientFormedSync.write(this, tag);
    }

    @Override
    protected void readUpdateTag(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        if (tag.getBoolean("gt.crucible.sync")) {
            long temperature =
                    tag.contains("gt.temperature") ? tag.getLong("gt.temperature") : GregTechConstants.DEF_ENV_TEMP;
            thermal = new ThermalState(temperature, temperature, 0L, 100);
            displayedHeight = tag.getByte("gt.display.height");
            displayedMaterialId = tag.contains("gt.display.material") ? tag.getInt("gt.display.material") : -1;
            displayedMolten = tag.getBoolean("gt.display.molten");
            clientHasCache = tag.getBoolean("gt.client.has_cache");
            clientTopSolid = tag.contains("gt.client.top_solid", Tag.TAG_COMPOUND)
                    ? NbtCompat.readItem(tag.getCompound("gt.client.top_solid"), lookup)
                    : ItemStack.EMPTY;
            clientScrapMaterialId =
                    tag.contains("gt.client.scrap_material") ? tag.getInt("gt.client.scrap_material") : -1;
            clientSynced = true;
            loadAttachments(tag, lookup);
            if (this instanceof gregtech.engine.multiblock.tracking.TrackedMultiblock) {
                gregtech.engine.multiblock.tracking.ClientFormedSync.read(this, tag);
            }
        } else {
            super.readUpdateTag(tag, lookup);
        }
        if (level != null && level.isClientSide) {
            requestModelDataUpdate();
            gregtech.client.CrucibleClientSync.refreshHull(worldPosition);
        }
    }

    public long getTemperature() {
        return thermal.temperatureK();
    }

    @Override
    public long getMoltenCapacityUnits() {
        return maxMaterialAmount();
    }

    protected final boolean canTransferMaterial(boolean execute) {
        return !pouring && permitsWorldTransfer(execute);
    }

    @Override
    public int fillMoltenMaterial(
            gregtech.api.material.GTMaterial material, int requested, long incomingTemperature, boolean execute) {
        return fillMoltenMaterial(
                material,
                requested,
                incomingTemperature,
                execute,
                gregtech.engine.fluid.MoltenMaterialUnits.ratio(material));
    }

    @Override
    public int fillMoltenMaterial(
            gregtech.api.material.GTMaterial material,
            int requested,
            long incomingTemperature,
            boolean execute,
            gregtech.engine.fluid.MoltenMaterialUnits.Ratio ratio) {
        if (!canTransferMaterial(execute)) return 0;
        long contentCapacity = Math.max(0L, maxMaterialAmount() - queuedSolidUnits());
        int accepted = gregtech.engine.fluid.MoltenFluidPlans.fillAmount(
                content, contentCapacity, material, requested, incomingTemperature, ratio);
        if (accepted <= 0) return 0;
        var destination = execute
                ? content
                : new ArrayList<>(
                        content.stream().map(CrucibleMaterialStack::copy).toList());
        ThermalState mixed = CrucibleProcess.admit(
                destination,
                List.of(CrucibleMaterialStack.of(
                        material, gregtech.engine.fluid.MoltenFluidPlans.toUnits(accepted, ratio))),
                contentCapacity,
                thermalMassKg() + queuedSolidMassKg(),
                thermal,
                incomingTemperature);
        if (mixed == null) return 0;
        if (execute) {
            long previousTemp = thermal.temperatureK();
            thermal = mixed;
            settleHeatedSolids(thermal.temperatureK() > previousTemp);
            sync();
        }
        return accepted;
    }

    @Override
    public int drainMoltenMaterial(gregtech.api.material.GTMaterial material, int requested, boolean execute) {
        return drainMoltenMaterial(
                material, requested, execute, gregtech.engine.fluid.MoltenMaterialUnits.ratio(material));
    }

    @Override
    public int drainMoltenMaterial(
            gregtech.api.material.GTMaterial material,
            int requested,
            boolean execute,
            gregtech.engine.fluid.MoltenMaterialUnits.Ratio ratio) {
        if (!canTransferMaterial(execute)) return 0;
        int amount = gregtech.engine.fluid.MoltenFluidPlans.drainAmount(
                content, material, requested, getTemperature(), ratio);
        if (execute && amount > 0) {
            gregtech.engine.fluid.MoltenFluidPlans.remove(content, material, amount, ratio);
            sync();
        }
        return amount;
    }

    public long getEnergyBuffer() {
        return thermal.energyHU();
    }

    // ── HeatHandler: direct HU access into the signed buffer; the tick still owns conversion ──

    @Override
    public long heatStored() {
        return thermal.energyHU();
    }
    /** The crucible buffer is a long with no rated ceiling. */
    @Override
    public long heatCapacity() {
        return Long.MAX_VALUE;
    }

    @Override
    public long temperatureK() {
        return getTemperature();
    }

    @Override
    public long insertHeat(long signedHU, boolean simulate) {
        if (signedHU == 0 || signedHU == Long.MIN_VALUE) return 0;
        if ((!simulate && level == null) || !permitsTransfer(!simulate)) return 0;
        if (signedHU > 0) {
            long accepted = thermal.energyHU() < 0 ? signedHU : Math.min(signedHU, Long.MAX_VALUE - thermal.energyHU());
            if (!simulate && accepted > 0) addHeatEnergy(accepted);
            return accepted;
        }
        long removed = Math.min(Math.max(0, thermal.energyHU()), -signedHU);
        if (!simulate && removed > 0) removeHeatEnergy(removed);
        return -removed;
    }

    @Override
    public long extractHeat(long signedHU, boolean simulate) {
        return signedHU == Long.MIN_VALUE ? 0 : -insertHeat(-signedHU, simulate);
    }

    public List<CrucibleMaterialStack> getContentView() {
        return content.stream().map(CrucibleMaterialStack::copy).toList();
    }

    public List<ItemStack> getSolidQueueView() {
        return solidQueue.stream()
                .filter(entry -> !entry.stack.isEmpty())
                .map(entry -> entry.stack.copy())
                .toList();
    }

    private long queuedSolidUnits() {
        long total = 0;
        for (QueuedSolid entry : solidQueue) {
            if (!entry.stack.isEmpty()) total += entry.totalUnits();
        }
        return total;
    }

    private double queuedSolidMassKg() {
        double total = 0;
        for (QueuedSolid entry : solidQueue) {
            if (!entry.stack.isEmpty()) total += entry.totalMassKg();
        }
        return total;
    }

    private double totalContentMassKg() {
        return CrucibleMaterialStack.weight(content) + queuedSolidMassKg();
    }

    private double totalThermalMassKg() {
        return thermalMassKg() + totalContentMassKg();
    }

    private int solidQueueSignature() {
        int hash = solidQueue.size();
        for (QueuedSolid entry : solidQueue) {
            hash = 31 * hash + Item.getId(entry.stack.getItem());
            hash = 31 * hash + entry.stack.getCount();
        }
        return hash;
    }

    public int getDisplayFillPercent() {
        return (getDisplayedHeight() & 255) * 100 / 255;
    }

    /** GT6 {@code setBlockBounds2} pass 5 top Y in block space. */
    public float getContentFillMaxY() {
        int height = displayedHeight & 0xFF;
        return (2 / 16.0F) + height / 292.571428F;
    }

    public String formatContentSummary() {
        if (content.isEmpty()) return "empty";
        return content.stream()
                .map(stack -> displayUnits(stack.amount) + " " + stack.material.getDisplayNameFallback())
                .collect(java.util.stream.Collectors.joining(", "));
    }

    private static String displayUnits(long amount) {
        if (amount < 0) return "?.???";
        long digits = ((amount % GTValues.U) * 1000) / GTValues.U;
        return (amount / GTValues.U) + "." + (digits < 10 ? "00" : digits < 100 ? "0" : "") + digits;
    }

    public ItemStack getCacheStack() {
        return cache.getStackInSlot(0);
    }

    public long receiveHeat(Direction side, long size, long amount, boolean commit) {
        return doEnergyInjection(GregTechTags.Energy.HU, side, size, amount, commit);
    }

    public boolean addMaterialStacks(List<CrucibleMaterialStack> incoming, long incomingTemperature) {
        if (pouring) return false;
        long previousTemp = thermal.temperatureK();
        long contentCapacity = Math.max(0L, maxMaterialAmount() - queuedSolidUnits());
        ThermalState mixed = CrucibleProcess.admit(
                content,
                incoming,
                contentCapacity,
                thermalMassKg() + queuedSolidMassKg(),
                thermal,
                incomingTemperature);
        if (mixed == null) return false;
        thermal = mixed;
        settleHeatedSolids(thermal.temperatureK() > previousTemp);
        updateDisplayState();
        setChanged();
        return true;
    }

    private boolean admitFromCache(ItemStack stack, long incomingTemperature) {
        if (pouring || stack.isEmpty()) return false;
        ItemStack single = stack.copyWithCount(1);
        List<CrucibleMaterialStack> parts = CrucibleItemInput.parse(single);
        if (parts.isEmpty()) return false;
        long itemUnits = 0;
        try {
            for (CrucibleMaterialStack part : parts) {
                if (part == null || part.material == null || !part.material.isValid() || part.amount <= 0) return false;
                itemUnits = Math.addExact(itemUnits, part.amount);
            }
            if (Math.addExact(getCrucibleContentAmount(), itemUnits) > maxMaterialAmount()) return false;
            double incomingMass = CrucibleMaterialStack.weight(parts);
            long mixed = ThermalStep.mixTemperature(
                    thermal.temperatureK(), incomingTemperature, totalThermalMassKg(), incomingMass);
            if (!content.isEmpty() && thermal.temperatureK() > thermal.previousTemperatureK()) {
                thermal = CrucibleProcess.settleHeating(content, thermal);
            }
            thermal = new ThermalState(mixed, mixed, thermal.energyHU(), thermal.cooldownTicks());
            enqueueSolid(single, parts, itemUnits, incomingMass);
            setChanged();
            return true;
        } catch (IllegalArgumentException | ArithmeticException invalidInput) {
            return false;
        }
    }

    private void enqueueSolid(
            ItemStack single, List<CrucibleMaterialStack> parts, long perItemUnits, double perItemMassKg) {
        if (!solidQueue.isEmpty()) {
            QueuedSolid tail = solidQueue.get(solidQueue.size() - 1);
            if (!tail.stack.isEmpty()
                    && !tail.perItemParts.isEmpty()
                    && StackCompat.sameItem(tail.stack, single)
                    && tail.stack.getCount() < tail.stack.getMaxStackSize()) {
                tail.stack.grow(1);
                return;
            }
        }
        List<CrucibleMaterialStack> frozen =
                parts.stream().map(CrucibleMaterialStack::copy).toList();
        solidQueue.add(new QueuedSolid(single, frozen, perItemUnits, perItemMassKg));
    }

    private void settleHeatedSolids(boolean heated) {
        if (heated && !solidQueue.isEmpty()) {
            unpackDirectSolids(true);
        }
    }

    private void unpackDirectSolids(boolean meltingOnly) {
        if (solidQueue.isEmpty()) return;
        List<CrucibleMaterialStack> unpackedParts = new ArrayList<>();
        List<QueuedSolid> remaining = new ArrayList<>(solidQueue.size());
        boolean queueChanged = false;
        long temperature = getTemperature();
        for (QueuedSolid entry : solidQueue) {
            int count = entry.stack.getCount();
            if (count <= 0) {
                queueChanged = true;
                continue;
            }
            boolean ready = meltingOnly
                    ? CrucibleProcess.hasMeltedComponent(entry.perItemParts, temperature)
                    : CrucibleProcess.shouldUnpackDirectly(entry.perItemParts, temperature, spec.acidProof());
            if (ready) {
                unpackedParts.addAll(entry.scaledParts(count));
                queueChanged = true;
            } else {
                remaining.add(entry);
            }
        }
        if (!unpackedParts.isEmpty()) {
            thermal = CrucibleProcess.unpackSolid(content, unpackedParts, thermal);
        }
        if (queueChanged) {
            solidQueue.clear();
            solidQueue.addAll(remaining);
        }
    }

    private void unpackForReaction() {
        if (solidQueue.isEmpty()) return;
        List<CrucibleMaterialStack> queuedTotals = new ArrayList<>();
        for (QueuedSolid entry : solidQueue) {
            int count = entry.stack.getCount();
            if (count <= 0) continue;
            for (CrucibleMaterialStack part : entry.perItemParts) {
                CrucibleMaterialStack.of(part.material, Math.multiplyExact(part.amount, count))
                        .addToList(queuedTotals);
            }
        }
        var rawDeficit = CrucibleReactions.winningReactionDeficit(content, queuedTotals, getTemperature());
        if (rawDeficit.isEmpty()) return;
        var deficit = new java.util.HashMap<>(rawDeficit);
        List<CrucibleMaterialStack> unpackedParts = new ArrayList<>();
        List<QueuedSolid> remaining = new ArrayList<>(solidQueue.size());
        boolean queueChanged = false;
        for (QueuedSolid entry : solidQueue) {
            if (entry.stack.isEmpty()) {
                queueChanged = true;
                continue;
            }
            while (!deficit.isEmpty() && !entry.stack.isEmpty() && contributesToDeficit(entry, deficit)) {
                unpackedParts.addAll(entry.perItemParts);
                entry.stack.shrink(1);
                for (CrucibleMaterialStack part : entry.perItemParts) {
                    var material = part.material.resolve();
                    Long remainingDeficit = deficit.get(material);
                    if (remainingDeficit == null) continue;
                    long next = remainingDeficit - part.amount;
                    if (next <= 0) deficit.remove(material);
                    else deficit.put(material, next);
                }
            }
            if (entry.stack.isEmpty()) {
                queueChanged = true;
            } else {
                remaining.add(entry);
            }
        }
        if (!unpackedParts.isEmpty()) {
            thermal = CrucibleProcess.unpackSolid(content, unpackedParts, thermal);
        }
        if (queueChanged) {
            solidQueue.clear();
            solidQueue.addAll(remaining);
        }
    }

    private static boolean contributesToDeficit(
            QueuedSolid entry, java.util.Map<gregtech.api.material.GTMaterial, Long> deficit) {
        for (CrucibleMaterialStack part : entry.perItemParts) {
            if (deficit.getOrDefault(part.material.resolve(), 0L) > 0L) return true;
        }
        return false;
    }

    @Override
    protected void tickServer(ServerLevel level) {
        int before = content.hashCode();
        int beforeQueue = solidQueueSignature();
        byte previousHeight = displayedHeight;
        int previousMaterialId = displayedMaterialId;
        boolean previousMolten = displayedMolten;
        boolean previousWarning = isMeltDownWarning();
        boolean cacheWasEmpty = getCacheStack().isEmpty();
        if (getBlockState().getBlock() instanceof gregtech.content.block.machine.SmeltingCrucibleBlock) {
            long rain = gregtech.content.blockentity.machine.SmallCrucibleRain.amount(level, worldPosition);
            if (rain > 0)
                addMaterialStacks(List.of(CrucibleMaterialStack.of(Materials.Water, rain)), environmentTemperature());
        }

        if (getCacheStack().isEmpty()) {
            AABB area = itemSuctionArea();
            for (ItemEntity entity : level.getEntitiesOfClass(ItemEntity.class, area)) {
                if (entity.isRemoved() || entity.getItem().isEmpty()) continue;
                cache.setStackInSlot(0, entity.getItem().copy());
                entity.discard();
                break;
            }
        }
        ItemStack item = getCacheStack();
        if (!item.isEmpty() && admitFromCache(item, environmentTemperature())) {
            item.shrink(1);
            if (item.isEmpty()) cache.setStackInSlot(0, ItemStack.EMPTY);
        }
        unpackDirectSolids(false);
        unpackForReaction();
        var phase = CrucibleProcess.process(content, thermal, spec.acidProof());
        if (phase.fizzCount() > 0) playFizz();
        for (var vapor : phase.vapors())
            gregtech.content.blockentity.machine.SmelteryFireHelper.vaporize(
                    level, worldPosition, hazardProfile(), vapor);
        if (phase.explosiveAmount() > 0) {
            solidQueue.clear();
            int strength = CrucibleHazards.explosionPower(hazardProfile(), phase.explosiveAmount());
            gregtech.content.cover.CoverDrops.withoutDrops(this, () -> level.removeBlock(worldPosition, false));
            level.explode(
                    null,
                    worldPosition.getX(),
                    worldPosition.getY(),
                    worldPosition.getZ(),
                    strength,
                    net.minecraft.world.level.Level.ExplosionInteraction.BLOCK);
            return;
        }
        if (phase.acidDestroyedHull()) {
            solidQueue.clear();
            level.removeBlock(worldPosition, false);
            return;
        }
        thermal = ThermalStep.advance(thermal, environmentTemperature(), totalThermalMassKg());
        boolean heated = thermal.temperatureK() > thermal.previousTemperatureK();
        thermal = CrucibleProcess.settleHeating(content, thermal);
        settleHeatedSolids(heated);
        updateDisplayState();
        if (getTemperature() > getMeltDownLimitK()) {
            content.clear();
            solidQueue.clear();
            updateDisplayState();
            meltdown();
            return;
        }
        if (before != content.hashCode()
                || beforeQueue != solidQueueSignature()
                || displayedHeight != previousHeight
                || displayedMaterialId != previousMaterialId
                || displayedMolten != previousMolten
                || isMeltDownWarning() != previousWarning
                || cacheWasEmpty != getCacheStack().isEmpty()
                || level.getGameTime() % 20 == 0) sync();
        setChanged();
    }

    @Override
    public long getCrucibleTemperature() {
        return getTemperature();
    }

    @Override
    public long getCrucibleContentAmount() {
        return CrucibleMaterialStack.total(content) + queuedSolidUnits();
    }

    @Override
    public boolean fillMoldAtSide(gregtech.engine.machine.ITileEntityMold mold, int crucibleSide, int moldSide) {
        if (mold == null || !canTransferMaterial(true)) return false;
        // A mold can synchronously pull from this crucible again before returning its receipt.
        pouring = true;
        boolean transferred = false;
        try {
            for (var stack : content) {
                if (stack.amount <= 0 || getTemperature() < stack.material.getMeltingPoint()) continue;
                if (!SmelteryBlockEntityHelper.canPourInto(mold) || !context.revalidate()) break;
                long consumed = mold.fillMold(stack.material, stack.amount, getTemperature(), moldSide);
                if (consumed < 0 || consumed > stack.amount)
                    throw new IllegalStateException("Invalid mold receipt: " + consumed);
                if (consumed > 0) {
                    stack.amount -= consumed;
                    transferred = true;
                }
                if (!context.revalidate()) break;
            }
            return transferred;
        } finally {
            pouring = false;
            if (transferred) {
                content.removeIf(stack -> stack.amount <= 0);
                CrucibleMaterialStack.consolidate(content);
                if (canMutate()) sync();
            }
        }
    }

    public boolean use(Player player, InteractionHand hand, BlockHitResult hit) {
        if (hit.getDirection() != Direction.UP) return false;
        if (level.isClientSide) return canHandleUse(player, hand);
        return tryUse(player, hand, hit).consumesAction();
    }

    public boolean canHandleUse(Player player, InteractionHand hand) {
        return wouldHandleUse(player, hand);
    }

    /** Server-only interaction entry (via {@link gregtech.event.CrucibleInteractionHandler}). */
    public InteractionResult tryUse(Player player, InteractionHand hand, BlockHitResult hit) {
        if (level == null || level.isClientSide || !hit.getDirection().equals(Direction.UP)) {
            return InteractionResult.PASS;
        }

        ItemStack held = player.getItemInHand(hand);
        if (GTToolHelper.isCrucibleScrapeShovel(held)) {
            return scrapeSolidContent(player, hand, held);
        }

        if (GTToolHelper.matchesTool(held, GTToolType.PINCERS)) {
            return retrieveWithPincers(player, hand, held);
        }

        ItemStack cached = getCacheStack();
        if (!cached.isEmpty()) {
            if (!canHandTakeCache(player, hand)) return InteractionResult.PASS;
            giveItemPreferMainHand(player, cached.copy());
            cache.setStackInSlot(0, ItemStack.EMPTY);
            GTEntityHelper.applyTemperatureDamage(player, getTemperature(), 1.0F, 5.0F);
            sync();
            player.swing(hand, true);
            return InteractionResult.CONSUME;
        }

        QueuedSolid topSolid = peekTopSolid();
        if (topSolid != null) {
            if (!canHandTakeSolid(player, hand, topSolid.stack)) return InteractionResult.PASS;
            ItemStack one = popOneTopSolid();
            if (one.isEmpty()) return InteractionResult.PASS;
            giveScrapToPlayer(player, hand, one);
            GTEntityHelper.applyTemperatureDamage(player, getTemperature(), 1.0F, 5.0F);
            sync();
            player.swing(hand, true);
            return InteractionResult.CONSUME;
        }

        CrucibleMaterialStack lightest = findLightestSolidStack();
        if (lightest == null || !canHandScrape(player, hand, lightest.material)) return InteractionResult.PASS;
        return handScrapeSolidContent(player, hand);
    }

    private InteractionResult retrieveWithPincers(Player player, InteractionHand hand, ItemStack pincers) {
        ItemStack taken = takeWholeCachedOrTopSolid();
        if (taken.isEmpty()) return InteractionResult.PASS;
        giveItemPreferMainHand(player, taken);
        EquipmentSlot slot = hand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND;
        GTToolHelper.damageForUse(pincers, 1, player, slot);
        sync();
        player.swing(hand, true);
        return InteractionResult.CONSUME;
    }

    private ItemStack takeWholeCachedOrTopSolid() {
        ItemStack cached = getCacheStack();
        if (!cached.isEmpty()) {
            ItemStack taken = cached.copy();
            cache.setStackInSlot(0, ItemStack.EMPTY);
            return taken;
        }
        return popTopSolidStack();
    }

    @Nullable
    private QueuedSolid peekTopSolid() {
        for (int i = solidQueue.size() - 1; i >= 0; i--) {
            QueuedSolid entry = solidQueue.get(i);
            if (!entry.stack.isEmpty()) return entry;
        }
        return null;
    }

    private ItemStack popTopSolidStack() {
        for (int i = solidQueue.size() - 1; i >= 0; i--) {
            QueuedSolid entry = solidQueue.remove(i);
            if (!entry.stack.isEmpty()) return entry.stack.copy();
        }
        return ItemStack.EMPTY;
    }

    private ItemStack popOneTopSolid() {
        for (int i = solidQueue.size() - 1; i >= 0; i--) {
            QueuedSolid entry = solidQueue.get(i);
            if (entry.stack.isEmpty()) {
                solidQueue.remove(i);
                continue;
            }
            ItemStack single = entry.stack.copyWithCount(1);
            entry.stack.shrink(1);
            if (entry.stack.isEmpty()) solidQueue.remove(i);
            return single;
        }
        return ItemStack.EMPTY;
    }

    private static InteractionHand oppositeHand(InteractionHand hand) {
        return hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
    }

    /** Both hands must be empty so an empty main hand does not steal an off-hand tool click. */
    private boolean canHandTakeCache(Player player, InteractionHand hand) {
        return player.getItemInHand(hand).isEmpty()
                && player.getItemInHand(oppositeHand(hand)).isEmpty();
    }

    /** Both hands must be empty or hold matching stackable solid so an empty main hand yields to off-hand tools. */
    private boolean canHandTakeSolid(Player player, InteractionHand hand, ItemStack topSolid) {
        if (topSolid.isEmpty()) return false;
        return isHandAllowedForSolid(player.getItemInHand(hand), topSolid)
                && isHandAllowedForSolid(player.getItemInHand(oppositeHand(hand)), topSolid);
    }

    private static boolean isHandAllowedForSolid(ItemStack held, ItemStack topSolid) {
        return held.isEmpty() || (StackCompat.sameItem(held, topSolid) && held.getCount() < held.getMaxStackSize());
    }

    /**
     * GT6 {@code onBlockActivated3}: both hands must be empty or hold matching {@code scrapGt}.
     * Prevents either hand from stealing clicks when the other hand carries a tool or unrelated item.
     */
    private boolean canHandScrape(
            Player player, InteractionHand hand, @Nullable gregtech.api.material.GTMaterial lightestSolid) {
        if (lightestSolid == null) return false;
        return isHandAllowedForScrape(player.getItemInHand(hand), lightestSolid)
                && isHandAllowedForScrape(player.getItemInHand(oppositeHand(hand)), lightestSolid);
    }

    private static boolean isHandAllowedForScrape(ItemStack held, gregtech.api.material.GTMaterial lightestSolid) {
        return held.isEmpty() || isMatchingSolidScrap(held, lightestSolid);
    }

    /** GT6 {@code onBlockActivated3}: empty hand or matching {@code scrapGt} in the clicking hand. */
    private static boolean isMatchingSolidScrap(ItemStack held, gregtech.api.material.GTMaterial lightestSolid) {
        if (held.isEmpty()) {
            return false;
        }
        ItemStack expected = GTItems.getStack(MaterialPrefix.scrapGt, lightestSolid, 1);
        return !expected.isEmpty() && StackCompat.sameItem(held, expected) && held.getCount() < held.getMaxStackSize();
    }

    private boolean hasCacheForPrediction() {
        return clientSynced ? clientHasCache : !getCacheStack().isEmpty();
    }

    private ItemStack topSolidForPrediction() {
        if (clientSynced) return clientTopSolid;
        QueuedSolid top = peekTopSolid();
        return top == null ? ItemStack.EMPTY : top.stack;
    }

    @Nullable
    private gregtech.api.material.GTMaterial lightestSolidMaterialForPrediction() {
        if (clientSynced) {
            if (clientScrapMaterialId <= 0) return null;
            var material = gregtech.engine.material.GTMaterialRegistry.get(clientScrapMaterialId);
            return material.isValid() ? material : null;
        }
        return findLightestSolidMaterial();
    }

    @Nullable
    private gregtech.api.material.GTMaterial findLightestSolidMaterial() {
        gregtech.api.material.GTMaterial lightest = null;
        for (CrucibleMaterialStack stack : content) {
            if (stack == null || !stack.material.isValid() || stack.material == Materials.Air || stack.amount <= 0) {
                continue;
            }
            if (getTemperature() >= stack.material.getMeltingPoint()) {
                continue;
            }
            if (lightest == null || stack.material.getDensity() < lightest.getDensity()) {
                lightest = stack.material;
            }
        }
        return lightest;
    }

    private boolean wouldHandleUse(Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (GTToolHelper.isCrucibleScrapeShovel(held)) {
            return lightestSolidMaterialForPrediction() != null;
        }
        if (GTToolHelper.matchesTool(held, GTToolType.PINCERS)) {
            return hasCacheForPrediction() || !topSolidForPrediction().isEmpty();
        }
        if (hasCacheForPrediction()) {
            return canHandTakeCache(player, hand);
        }
        ItemStack topSolid = topSolidForPrediction();
        if (!topSolid.isEmpty()) {
            return canHandTakeSolid(player, hand, topSolid);
        }
        return canHandScrape(player, hand, lightestSolidMaterialForPrediction());
    }

    @Nullable
    private CrucibleMaterialStack findLightestSolidStack() {
        CrucibleMaterialStack.consolidate(content);
        CrucibleMaterialStack lightest = null;
        for (CrucibleMaterialStack stack : content) {
            if (stack == null || stack.material == Materials.Invalid || stack.amount <= 0) {
                continue;
            }
            if (getTemperature() >= stack.material.getMeltingPoint()) {
                continue;
            }
            if (lightest == null || stack.material.getDensity() < lightest.material.getDensity()) {
                lightest = stack;
            }
        }
        return lightest;
    }

    /** GT6 {@code onBlockActivated3} — empty hand, one {@code scrapGt} (U9), getTemperature() damage. */
    private InteractionResult handScrapeSolidContent(Player player, InteractionHand hand) {
        if (!extractOneSolidScrap(player, hand, true)) {
            return InteractionResult.PASS;
        }
        sync();
        player.swing(hand, true);
        return InteractionResult.CONSUME;
    }

    /** GT6 {@code onToolClick2} — same extraction as hand scrape, bulk stacks, then tool cost. */
    private InteractionResult scrapeSolidContent(Player player, InteractionHand hand, ItemStack tool) {
        CrucibleMaterialStack lightest = findLightestSolidStack();
        if (lightest == null) {
            return InteractionResult.PASS;
        }
        long scrapUnit = MaterialPrefix.scrapGt.getMaterialWeight();
        int maxStacks =
                lightest.amount < scrapUnit ? 1 : (int) Math.max(1L, Math.min(64L, lightest.amount / scrapUnit));
        int extracted = 0;
        for (int i = 0; i < maxStacks; i++) {
            if (!extractOneSolidScrap(player, hand, false)) {
                break;
            }
            extracted++;
        }
        if (extracted <= 0) {
            return InteractionResult.PASS;
        }
        ItemStack liveTool = player.getItemInHand(hand);
        if (!liveTool.isEmpty() && GTToolHelper.isCrucibleScrapeShovel(liveTool)) {
            GTToolHelper.damageCrucibleScrape(liveTool, extracted, player, hand);
        }
        sync();
        player.swing(hand, true);
        return InteractionResult.CONSUME;
    }

    /**
     * Remove one {@code scrapGt} unit from solid content and deliver it to the player.
     *
     * @return {@code true} if one scrap was taken (content changed or cleared)
     */
    private boolean extractOneSolidScrap(Player player, InteractionHand hand, boolean temperatureDamage) {
        CrucibleMaterialStack lightest = findLightestSolidStack();
        if (lightest == null) {
            return false;
        }

        long scrapUnit = MaterialPrefix.scrapGt.getMaterialWeight();
        if (lightest.amount < scrapUnit) {
            lightest.amount = 0;
            content.removeIf(stack -> stack == null || stack.amount <= 0);
            CrucibleMaterialStack.consolidate(content);
            if (temperatureDamage) {
                GTEntityHelper.applyTemperatureDamage(player, getTemperature(), 1.0F, 5.0F);
            }
            return true;
        }

        ItemStack output = GTItems.getStack(MaterialPrefix.scrapGt, lightest.material, 1);
        if (output.isEmpty()) {
            lightest.amount = 0;
            content.removeIf(stack -> stack == null || stack.amount <= 0);
            CrucibleMaterialStack.consolidate(content);
            if (temperatureDamage) {
                GTEntityHelper.applyTemperatureDamage(player, getTemperature(), 1.0F, 5.0F);
            }
            return true;
        }

        giveScrapToPlayer(player, hand, output);
        lightest.amount -= scrapUnit;
        content.removeIf(stack -> stack == null || stack.amount <= 0);
        CrucibleMaterialStack.consolidate(content);
        if (temperatureDamage) {
            GTEntityHelper.applyTemperatureDamage(player, getTemperature(), 1.0F, 5.0F);
        }
        return true;
    }

    /**
     * GT6 {@code onBlockActivated3} scrap delivery — stack on the clicking hand when it already
     * holds matching scrap; empty-hand clicks never fill the offhand.
     */
    private static void giveScrapToPlayer(Player player, InteractionHand hand, ItemStack scrap) {
        ItemStack clicked = player.getItemInHand(hand);
        if (!clicked.isEmpty()) {
            if (gregtech.bridge.stack.StackCompat.sameItem(clicked, scrap)
                    && clicked.getCount() < clicked.getMaxStackSize()) {
                clicked.grow(1);
                return;
            }
            if (!addToInventoryAvoidOffhand(player, scrap)) {
                player.drop(scrap, false);
            }
            return;
        }
        if (hand == InteractionHand.MAIN_HAND) {
            player.setItemInHand(InteractionHand.MAIN_HAND, scrap);
            return;
        }
        ItemStack main = player.getMainHandItem();
        if (main.isEmpty()) {
            player.setItemInHand(InteractionHand.MAIN_HAND, scrap);
            return;
        }
        if (gregtech.bridge.stack.StackCompat.sameItem(main, scrap) && main.getCount() < main.getMaxStackSize()) {
            main.grow(1);
            return;
        }
        if (!addToInventoryAvoidOffhand(player, scrap)) {
            player.drop(scrap, false);
        }
    }

    private static boolean addToInventoryAvoidOffhand(Player player, ItemStack stack) {
        return player.getInventory().add(stack);
    }

    private static void giveItemPreferMainHand(Player player, ItemStack stack) {
        ItemStack main = player.getMainHandItem();
        if (main.isEmpty()) {
            player.setItemInHand(InteractionHand.MAIN_HAND, stack);
            return;
        }
        if (gregtech.bridge.stack.StackCompat.sameItem(main, stack)
                && main.getCount() + stack.getCount() <= main.getMaxStackSize()) {
            main.grow(stack.getCount());
            player.setItemInHand(InteractionHand.MAIN_HAND, main);
            return;
        }
        player.addItem(stack);
        if (!stack.isEmpty()) player.drop(stack, false);
    }

    @Override
    public void dropContents() {
        BlockContents.drop(this, cache);
        if (!solidQueue.isEmpty()) {
            List<ItemStack> drops = new ArrayList<>(solidQueue.size());
            for (QueuedSolid entry : solidQueue) {
                if (!entry.stack.isEmpty()) drops.add(entry.stack.copy());
            }
            solidQueue.clear();
            for (ItemStack drop : drops) {
                BlockContents.drop(this, drop);
            }
        }
    }

    @Override
    protected void readMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        long temperature =
                tag.contains("gt.temperature") ? tag.getLong("gt.temperature") : GregTechConstants.DEF_ENV_TEMP;
        thermal = new ThermalState(
                temperature,
                tag.contains("gt.temperature.old") ? tag.getLong("gt.temperature.old") : temperature,
                tag.getLong("gt.energy.buffer"),
                tag.contains("gt.cooldown") ? tag.getInt("gt.cooldown") : 100);
        clientSynced = false;
        clientHasCache = false;
        clientTopSolid = ItemStack.EMPTY;
        clientScrapMaterialId = -1;
        ListTag list = tag.getList("gt.materials", Tag.TAG_COMPOUND);
        List<CrucibleMaterialStack> loadedContent = new ArrayList<>(list.size());
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            var material = gregtech.engine.material.StoredMaterial.readStackMaterial(entry);
            long amount = entry.getLong("amount");
            if (material.isValid() && amount > 0) loadedContent.add(CrucibleMaterialStack.of(material, amount));
        }
        content.clear();
        content.addAll(loadedContent);
        List<QueuedSolid> loadedSolids = new ArrayList<>();
        if (tag.contains("gt.solids", Tag.TAG_LIST)) {
            ListTag solids = tag.getList("gt.solids", Tag.TAG_COMPOUND);
            for (int i = 0; i < solids.size(); i++) {
                ItemStack loaded = NbtCompat.readItem(solids.getCompound(i), lookup);
                if (loaded.isEmpty()) continue;
                List<CrucibleMaterialStack> parts = CrucibleItemInput.parse(loaded.copyWithCount(1));
                long units = 0;
                boolean valid = !parts.isEmpty();
                if (valid) {
                    try {
                        for (CrucibleMaterialStack part : parts) {
                            if (part == null || part.material == null || !part.material.isValid() || part.amount <= 0) {
                                valid = false;
                                break;
                            }
                            units = Math.addExact(units, part.amount);
                        }
                    } catch (ArithmeticException overflow) {
                        valid = false;
                    }
                }
                List<CrucibleMaterialStack> frozen = valid && units > 0
                        ? parts.stream().map(CrucibleMaterialStack::copy).toList()
                        : List.of();
                long safeUnits = frozen.isEmpty() ? 0L : units;
                double mass = frozen.isEmpty() ? 0.0D : CrucibleMaterialStack.weight(frozen);
                int maxStack = Math.max(1, loaded.getMaxStackSize());
                int remaining = loaded.getCount();
                while (remaining > 0) {
                    int chunk = Math.min(remaining, maxStack);
                    loadedSolids.add(new QueuedSolid(loaded.copyWithCount(chunk), frozen, safeUnits, mass));
                    remaining -= chunk;
                }
            }
        }
        solidQueue.clear();
        solidQueue.addAll(loadedSolids);
        if (tag.contains("gt.cache")) HandlerNbt.load(cache, tag.getCompound("gt.cache"), lookup);
        else cache.setStackInSlot(0, ItemStack.EMPTY);
        updateDisplayState();
    }

    @Override
    protected void writeMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        tag.putInt("Meta", spec.gt6MetaId());
        tag.putLong("gt.temperature", thermal.temperatureK());
        tag.putLong("gt.temperature.old", thermal.previousTemperatureK());
        tag.putLong("gt.energy.buffer", thermal.energyHU());
        tag.putInt("gt.cooldown", thermal.cooldownTicks());
        tag.putBoolean("gt.meltdown", getTemperature() + 100 > getMeltDownLimitK());
        ListTag list = new ListTag();
        for (var stack : content) {
            CompoundTag entry = new CompoundTag();
            gregtech.engine.material.StoredMaterial.writeStack(entry, stack.material, stack.amount);
            list.add(entry);
        }
        tag.put("gt.materials", list);
        if (!solidQueue.isEmpty()) {
            ListTag solids = new ListTag();
            for (QueuedSolid entry : solidQueue) {
                if (entry.stack.isEmpty()) continue;
                solids.add(NbtCompat.saveItem(entry.stack, lookup));
            }
            tag.put("gt.solids", solids);
        }
        tag.put("gt.cache", gregtech.bridge.stack.HandlerNbt.save(cache, lookup));
    }

    @Override
    public boolean isEnergyAcceptingFrom(EnergyType type, @Nullable Direction side, boolean theoretical) {
        return gregtech.engine.machine.crucible.CrucibleEnergyRules.accepts(type);
    }

    @Override
    public boolean isEnergyType(EnergyType energyType, @Nullable Direction side, boolean emitting) {
        return !emitting && gregtech.engine.machine.crucible.CrucibleEnergyRules.accepts(energyType);
    }

    @Override
    public Collection<EnergyType> getEnergyTypes(@Nullable Direction side) {
        return gregtech.engine.machine.crucible.CrucibleEnergyRules.INPUTS;
    }

    @Override
    public boolean hasEnergySurface(@Nullable Direction side) {
        return true;
    }

    @Override
    public long getEnergySizeInputMin(EnergyType energyType, @Nullable Direction side) {
        return gregtech.engine.machine.crucible.CrucibleEnergyRules.accepts(energyType)
                ? CrucibleSpec.MIN_HU_PER_TICK
                : 0;
    }

    @Override
    public long getEnergySizeInputRecommended(EnergyType energyType, @Nullable Direction side) {
        return gregtech.engine.machine.crucible.CrucibleEnergyRules.accepts(energyType) ? 2048 : 0;
    }

    @Override
    public long getEnergySizeInputMax(EnergyType energyType, @Nullable Direction side) {
        return gregtech.engine.machine.crucible.CrucibleEnergyRules.accepts(energyType) ? Long.MAX_VALUE : 0;
    }

    @Override
    public long getEnergySizeOutputRecommended(EnergyType energyType, @Nullable Direction side) {
        return 0;
    }

    @Override
    public long getEnergyOffered(EnergyType energyType, @Nullable Direction side, long size) {
        return 0;
    }

    @Override
    public long getEnergyDemanded(EnergyType energyType, @Nullable Direction side, long size) {
        if (!gregtech.engine.machine.crucible.CrucibleEnergyRules.accepts(energyType)) {
            return 0;
        }
        return Long.MAX_VALUE;
    }

    @Override
    public long doInject(EnergyType energyType, @Nullable Direction side, long size, long amount, boolean doInject) {
        if (!gregtech.engine.machine.crucible.CrucibleEnergyRules.accepts(energyType) || amount <= 0) {
            return 0;
        }
        if (energyType == GregTechTags.Energy.KU) {
            if (doInject) {
                long air = gregtech.engine.machine.crucible.CrucibleEnergyRules.airAmount(
                        size, amount, Math.max(0, maxMaterialAmount() - getCrucibleContentAmount()));
                if (air > 0) addMaterialStacks(List.of(CrucibleMaterialStack.of(Materials.Air, air)), getTemperature());
            }
            return amount;
        }
        ThermalState received;
        try {
            received = ThermalStep.receive(
                    thermal,
                    energyType == GregTechTags.Energy.CU ? ThermalStep.EnergyKind.COOLING : ThermalStep.EnergyKind.HEAT,
                    size,
                    amount);
        } catch (IllegalArgumentException | ArithmeticException invalidPacket) {
            // Reject the entire packet count; simulated and actual acceptance must agree.
            return 0;
        }
        if (doInject) {
            thermal = received;
            setChanged();
        }
        return amount;
    }

    protected @Nullable GTItemHandler itemPort(@Nullable Direction side) {
        return side == Direction.UP ? itemInput : null;
    }

    protected @Nullable GTFluidHandler fluidPort(@Nullable Direction side) {
        return side == Direction.DOWN ? null : moltenFluidHandler;
    }

    public GTFluidHandler moltenFluidHandler() {
        return moltenFluidHandler;
    }
}
