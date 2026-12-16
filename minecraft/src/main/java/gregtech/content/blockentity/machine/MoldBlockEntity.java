package gregtech.content.blockentity.machine;

import gregtech.api.machine.BlockFace;

import gregtech.engine.machine.CrucibleSpec;
import gregtech.engine.machine.crucible.CastingMaterials;
import gregtech.engine.machine.crucible.MoldCastingRules;
import gregtech.engine.machine.crucible.MoldShapes;
import gregtech.engine.machine.ITileEntityCrucible;
import gregtech.engine.machine.ITileEntityMold;
import gregtech.api.material.GTMaterial;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.MaterialUnification;
import gregtech.engine.prefix.BlockMaterialPrefix;
import gregtech.engine.stack.NbtCompat;
import gregtech.content.block.machine.MoldBlock;
import gregtech.content.block.machine.MoldItemData;
import gregtech.content.data.GregTechConstants;
import gregtech.content.registry.GTBlockEntities;
import gregtech.content.registry.GTItems;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;


/**
 * Mold block entity (GT6 {@code MultiTileEntityMold}).
 * <p>
 * Supports: chisel shape selection (5x5 grid), auto-input from crucibles, redstone control,
 * soft hammer reset, and pincers item pickup.
 */
public class MoldBlockEntity extends gregtech.content.blockentity.GTEnergyBlockEntity implements MoldAutomation.Access, gregtech.api.sensor.TemperatureSource {

    private final CrucibleSpec spec;

    /** 5x5 cavity bitmask — starts empty (all cells solid). Chisel sets bits to carve cavities. GT6: bit=1 means cavity. */
    private int moldShape = 0;

    /** Auto-pull directions bitmask (sides from which to auto-pull material). */
    private byte autoPullDirections = 0;

    /** Redstone control mode: requires redstone signal to auto-pull. */
    private boolean useRedstone = false;

    private final MoldAutomation[] automation = new MoldAutomation[7];
    public MoldAutomation automation(@Nullable Direction side) {
        int index = side == null ? 6 : side.ordinal();
        if (automation[index] == null) automation[index] = new MoldAutomation(this, side);
        return automation[index];
    }
//? if <1.21.1 {
    private java.util.List<net.minecraftforge.common.util.LazyOptional<MoldAutomation>> automationCaps = createAutomationCaps();
    private java.util.List<net.minecraftforge.common.util.LazyOptional<MoldAutomation>> createAutomationCaps() {
        return java.util.stream.IntStream.range(0, 7).mapToObj(index ->
                net.minecraftforge.common.util.LazyOptional.of(() -> automation(index == 6 ? null : Direction.from3DDataValue(index)))).toList();
    }
    @Override public <T> net.minecraftforge.common.util.LazyOptional<T> getCapability(
            net.minecraftforge.common.capabilities.Capability<T> capability, @Nullable Direction side) {
        if (capability == net.minecraftforge.common.capabilities.ForgeCapabilities.ITEM_HANDLER
                || capability == net.minecraftforge.common.capabilities.ForgeCapabilities.FLUID_HANDLER)
            return automationCaps.get(side == null ? 6 : side.ordinal()).cast();
        return super.getCapability(capability, side);
    }
    @Override public void invalidateCaps() {
        super.invalidateCaps();
        automationCaps.forEach(net.minecraftforge.common.util.LazyOptional::invalidate);
    }
    @Override public void reviveCaps() {
        super.reviveCaps();
        automationCaps = createAutomationCaps();
    }
//?}

    /** Current temperature (environment temperature when empty). */
    private long temperature = GregTechConstants.DEF_ENV_TEMP;

    /** Material currently in the mold. */
    @Nullable
    private GTMaterial contentMaterial = null;

    /** Amount of material in the mold (in units). */
    private long contentAmount = 0;

    /** Whether the content has solidified (stays visible at 2px height). */
    private boolean contentSolidified = false;

    /** Maximum output slots exposed by a 5x5 multi-cavity mold (at most 6 separate cavities fit). */
    public static final int MAX_OUTPUT_SLOTS = 6;

    /** Solidified output items waiting for pickup/extraction (materialized on partial automated extraction). */
    private final NonNullList<ItemStack> solidOutputs = NonNullList.withSize(MAX_OUTPUT_SLOTS, ItemStack.EMPTY);

    private static final String NBT_SHAPE = "gt.mold.shape";
    private static final String NBT_AUTO_PULL = "gt.mold.auto_pull";
    private static final String NBT_USE_REDSTONE = "gt.mold.use_redstone";
    private static final String NBT_TEMPERATURE = "gt.temperature";
    private static final String NBT_CONTENT_MATERIAL = "gt.content.material";
    private static final String NBT_CONTENT_AMOUNT = "gt.content.amount";
    private static final String NBT_CONTENT_SOLIDIFIED = "gt.content.solidified";
    private static final String NBT_SOLID_OUTPUT = "gt.mold.solid_output";
    private static final String NBT_SOLID_OUTPUTS = "gt.mold.solid_outputs";

    public MoldBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        this.spec = getSpecFromState(state);
    }

    public MoldBlockEntity(BlockPos pos, BlockState state) {
        this(GTBlockEntities.MOLD.get(), pos, state);
    }

    private static CrucibleSpec getSpecFromState(BlockState state) {
        Block block = state.getBlock();
        if (block instanceof MoldBlock moldBlock) {
            return moldBlock.spec();
        }
        throw new IllegalStateException("MoldBlockEntity placed on non-mold block: " + block);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, MoldBlockEntity be) {
        if (!level.isClientSide) {
            be.tickServer();
        }
    }

    private void tickServer() {
        // Clear empty content
        if (contentAmount <= 0 && contentMaterial != null) {
            contentMaterial = null;
            contentSolidified = false;
        }

        // Auto-pull from adjacent crucibles
        boolean auto = autoPullDirections != 0 && contentMaterial == null && !hasSolidOutput();
        if (auto) {
            boolean needsRedstone = useRedstone && !hasRedstoneIncoming();
            if (!needsRedstone) {
                for (Direction side : Direction.values()) {
                    if ((autoPullDirections & directionToBit(side)) != 0) {
                        BlockEntity be = level.getBlockEntity(worldPosition.relative(side));
                        if (be instanceof ITileEntityCrucible crucible) {
                            if (crucible.fillMoldAtSide(this, side.getOpposite().ordinal(), getInputSideFor(side))) {
                                break;
                            }
                        }
                    }
                }
            }
        }

        // Check for meltdown
        long effectiveTemp = temperature;
        GTMaterial effectiveMat = contentMaterial;
        MoldBasinBlockEntity basin = getBasinBelow();
        if (basin != null && effectiveMat == null) {
            effectiveMat = basin.getMoldContentMaterial();
            effectiveTemp = basin.getTemperature();
        }
        if (effectiveMat != null && effectiveTemp > getMoldMaxTemperature()) {
            meltdown();
            if (basin != null && effectiveMat == basin.getMoldContentMaterial()) {
                basin.clearContent();
            }
            return;
        }

        // Vaporize boiling content before cooling so material slightly above boiling point still boils off
        if (MoldCastingRules.shouldVaporize(contentMaterial, contentAmount, temperature)) {
            vaporizeContent();
            return;
        }

        // Update temperature toward environment
        long envTemp = environmentTemperature();
        temperature = MoldCastingRules.cool(temperature, envTemp);

        // Check for solidification / remelting state sync
        if (contentMaterial != null && contentAmount > 0) {
            if (temperature < contentMaterial.getMeltingPoint()) {
                solidify();
            } else if (contentSolidified) {
                contentSolidified = false;
                syncToClient();
            }
        } else if (contentMaterial == null && !hasSolidOutput() && basin != null) {
            GTMaterial basinMat = basin.getMoldContentMaterial();
            if (basinMat != null && basin.getMoldContentAmount() > 0
                    && basin.getTemperature() < basinMat.getMeltingPoint()) {
                solidifyFromBasin(basin);
            }
        }

        // Proximity burn — damage nearby entities when content is hot
        long burnSourceTemp = contentMaterial != null ? temperature : 0;
        if (burnSourceTemp == 0 && basin != null) {
            GTMaterial basinMat = basin.getMoldContentMaterial();
            if (basinMat != null && basin.getMoldContentAmount() > 0) {
                burnSourceTemp = basin.getTemperature();
            }
        }
        if (burnSourceTemp > 350) {
            SmelteryFireHelper.proximityBurn(level, worldPosition, burnSourceTemp);
        }

        setChanged();
    }

    private void vaporizeContent() {
        contentMaterial = null;
        contentAmount = 0;
        contentSolidified = false;
        SmelteryBlockEntityHelper.vaporize(level, worldPosition);
        setChanged();
        syncToClient();
    }

    private void solidify() {
        if (contentMaterial == null || contentAmount <= 0) return;
        // GT6 converts the stored material as it freezes, not only the extracted item.
        // Also normalize older saves whose solidified flag still carries the liquid source.
        GTMaterial solidMaterial = CastingMaterials.solidifying(contentMaterial);
        if (contentSolidified && contentMaterial == solidMaterial) return;
        contentMaterial = solidMaterial;
        // Mark as solidified — content stays visible in mold at 2px height, cools gradually
        contentSolidified = true;
        syncToClient();
    }

    private void spawnOutputItem(ItemStack stack) {
        if (level == null) return;
        double x = worldPosition.getX() + 0.5;
        double y = worldPosition.getY() + 0.5;
        double z = worldPosition.getZ() + 0.5;
        ItemEntity entity = new ItemEntity(level, x, y, z, stack);
        level.addFreshEntity(entity);
    }

    public MoldShapes.CastingPlan getCastingPlan() {
        return MoldShapes.plan(moldShape);
    }

    public boolean hasSolidOutput() {
        for (ItemStack stack : solidOutputs) {
            if (!stack.isEmpty()) return true;
        }
        return false;
    }

    /** Copy of all non-empty stored solid outputs (for UI/Jade inspection). */
    public List<ItemStack> getSolidOutputs() {
        List<ItemStack> outputs = new ArrayList<>();
        for (ItemStack stack : solidOutputs) {
            if (!stack.isEmpty()) outputs.add(stack.copy());
        }
        return List.copyOf(outputs);
    }

    @Override public int automaticOutputSlots() { return MAX_OUTPUT_SLOTS; }

    @Override public ItemStack automaticOutput() { return automaticOutput(0); }

    @Override public ItemStack automaticOutput(int slot) {
        if (slot < 0 || slot >= MAX_OUTPUT_SLOTS || level == null
                || temperature >= SmelteryBlockEntityHelper.environmentTemperature(level, worldPosition) + 50)
            return ItemStack.EMPTY;
        if (hasSolidOutput()) return solidOutputs.get(slot).copy();
        long required = getMoldRequiredMaterialUnits();
        if (contentMaterial == null || required <= 0 || temperature >= contentMaterial.getMeltingPoint()
                || contentAmount < required) return ItemStack.EMPTY;
        List<ItemStack> outputs = castingOutputs(contentMaterial);
        return slot < outputs.size() ? outputs.get(slot).copy() : ItemStack.EMPTY;
    }

    /** Resolves all planned outputs for {@code molten}; empty if any planned cavity has no valid item. */
    private List<ItemStack> castingOutputs(@Nullable GTMaterial molten) {
        if (molten == null) return List.of();
        MoldShapes.CastingPlan plan = getCastingPlan();
        if (plan.isEmpty()) return List.of();
        GTMaterial material = CastingMaterials.solidifying(molten);
        if (material == null || !material.isValid()) return List.of();
        List<ItemStack> outputs = new ArrayList<>();
        for (MoldShapes.Entry entry : plan.outputs()) {
            if (entry.count() <= 0) return List.of();
            MoldShapes.Recipe recipe = entry.recipe();
            ItemStack base = recipe.blockSolid()
                    ? CastingMaterials.block(BlockMaterialPrefix.blockSolid, material)
                    : GTItems.getStack(recipe.itemPrefix(), material);
            base = MaterialUnification.canonical(base);
            if (base.isEmpty()) return List.of();
            int maxStack = Math.max(1, base.getMaxStackSize());
            int remaining = entry.count();
            while (remaining > 0) {
                int part = Math.min(remaining, maxStack);
                outputs.add(base.copyWithCount(part));
                remaining -= part;
            }
        }
        return outputs;
    }

    @Override public ItemStack extractAutomaticOutput(int count, boolean simulate) {
        return extractAutomaticOutput(0, count, simulate);
    }

    @Override public ItemStack extractAutomaticOutput(int slot, int count, boolean simulate) {
        if (slot < 0 || slot >= MAX_OUTPUT_SLOTS || count <= 0) return ItemStack.EMPTY;
        ItemStack output = automaticOutput(slot);
        if (output.isEmpty()) return ItemStack.EMPTY;
        ItemStack extracted = output.copyWithCount(Math.min(count, output.getCount()));
        if (!simulate) {
            if (!hasSolidOutput()) {
                List<ItemStack> outputs = castingOutputs(contentMaterial);
                for (int i = 0; i < outputs.size() && i < MAX_OUTPUT_SLOTS; i++) {
                    solidOutputs.set(i, outputs.get(i));
                }
                for (int i = MAX_OUTPUT_SLOTS; i < outputs.size(); i++) {
                    spawnOutputItem(outputs.get(i));
                }
                contentAmount = Math.max(0L, contentAmount - getMoldRequiredMaterialUnits());
                if (contentAmount <= 0) contentMaterial = null;
                contentSolidified = false;
            }
            ItemStack stored = solidOutputs.get(slot);
            stored.shrink(extracted.getCount());
            if (stored.isEmpty()) solidOutputs.set(slot, ItemStack.EMPTY);
            setChanged();
            syncToClient();
        }
        return extracted;
    }

    /** First stored solid output (preserved for single-stack callers). */
    public ItemStack getSolidOutput() {
        for (ItemStack stack : solidOutputs) {
            if (!stack.isEmpty()) return stack;
        }
        return ItemStack.EMPTY;
    }

    /** Extract all stored solid outputs and clear internal storage. */
    public List<ItemStack> extractSolidOutputs() {
        List<ItemStack> results = new ArrayList<>();
        for (int i = 0; i < solidOutputs.size(); i++) {
            ItemStack stack = solidOutputs.get(i);
            if (!stack.isEmpty()) {
                results.add(stack);
                solidOutputs.set(i, ItemStack.EMPTY);
            }
        }
        if (!results.isEmpty()) {
            setChanged();
            syncToClient();
        }
        return results;
    }

    private void solidifyFromBasin(MoldBasinBlockEntity basin) {
        if (basin == null || contentMaterial != null || hasSolidOutput()) return;
        GTMaterial basinMat = basin.getMoldContentMaterial();
        long required = getMoldRequiredMaterialUnits();
        if (!MoldCastingRules.canCast(basinMat)
                || MoldCastingRules.castingAmount(basin.getMoldContentAmount(), required) == 0) return;
        if (castingOutputs(basinMat).isEmpty()) return;

        // Produce shaped output from basin content + mold shape — cools gradually
        contentMaterial = CastingMaterials.solidifying(basinMat);
        contentAmount = required;
        contentSolidified = true;
        temperature = basin.getTemperature();
        basin.consumeContent(required);
        syncToClient();
    }

    @Nullable
    private MoldBasinBlockEntity getBasinBelow() {
        if (level == null) return null;
        BlockEntity be = level.getBlockEntity(worldPosition.below());
        return be instanceof MoldBasinBlockEntity basin ? basin : null;
    }

    private void meltdown() {
        SmelteryBlockEntityHelper.meltdown(level, worldPosition);
        contentMaterial = null;
        contentAmount = 0;
        contentSolidified = false;
    }

    private boolean hasRedstoneIncoming() {
        if (level == null) return false;
        return level.hasNeighborSignal(worldPosition);
    }

    private long environmentTemperature() {
        return SmelteryBlockEntityHelper.environmentTemperature(level, worldPosition);
    }

    @Nullable
    public Object getMoldRecipePrefix() {
        MoldShapes.Recipe recipe = MoldShapes.recipe(moldShape);
        return recipe == null ? null : recipe.blockSolid() ? BlockMaterialPrefix.blockSolid : recipe.itemPrefix();
    }

    /**
     * GT6 chisel shape selection on the 5x5 top surface. Carves an untouched cell; an already
     * carved cell is a no-op so the caller neither plays the sound nor damages the chisel.
     */
    public boolean trySelectShape(Player player, InteractionHand hand, double hitX, double hitZ) {
        if (contentMaterial != null || hasSolidOutput()) return false;
        if (hitX < 2 / 16.0D || hitX > 14 / 16.0D) return false;
        if (hitZ < 2 / 16.0D || hitZ > 14 / 16.0D) return false;

        int gridX = (int) ((hitX - 2 / 16.0D) / (12.0 / 16.0 / 5.0));
        int gridZ = (int) ((hitZ - 2 / 16.0D) / (12.0 / 16.0 / 5.0));
        gridX = Math.max(0, Math.min(4, gridX));
        gridZ = Math.max(0, Math.min(4, gridZ));

        int bit = 1 << (gridX * 5 + gridZ);
        // GT6: bit=1 = carved away, bit=0 = solid. Re-chiseling a carved cell reports no change.
        if ((moldShape & bit) != 0) return false;
        moldShape |= bit;
        setChanged();
        syncToClient();
        return true;
    }

    /**
     * Right-click pour: trigger a pour from adjacent crucible/crossing into this mold.
     * GT6 behavior: empty mold + adjacent crucible/crossing → right-click triggers fillMoldAtSide.
     */
    public InteractionResult tryPour(Player player) {
        return tryPour(player, Direction.UP);
    }

    /** A central top click searches horizontal neighbors; an edge selects that neighbor. */
    public InteractionResult tryPour(Player player, Direction selectedSide) {
        if (level == null || level.isClientSide) return InteractionResult.PASS;
        if (contentMaterial != null || hasSolidOutput()) return InteractionResult.PASS;

        // GT6 MultiTileEntityMold.onBlockActivated3 only requests horizontal inputs.
        for (Direction side : Direction.Plane.HORIZONTAL) {
            if (selectedSide.getAxis().isHorizontal() && side != selectedSide) continue;
            if (!level.hasChunkAt(worldPosition.relative(side))) continue;
            BlockEntity be = level.getBlockEntity(worldPosition.relative(side));
            if (be instanceof ITileEntityCrucible crucible) {
                if (crucible.fillMoldAtSide(this, side.getOpposite().ordinal(), getInputSideFor(side))) {
                    syncToClient();
                    return InteractionResult.CONSUME;
                }
            }
        }
        // Also try direct pour from basin below (if basin has content from a connected source)
        MoldBasinBlockEntity basin = getBasinBelow();
        if (basin != null) {
            BlockEntity be = level.getBlockEntity(worldPosition.below());
            // The basin IS the mold below, no further action needed here
        }
        return InteractionResult.PASS;
    }

    /**
     * Toggle auto-input for a specific horizontal direction.
     */
    public boolean toggleAutoInput(Direction side) {
        if (!side.getAxis().isHorizontal()) return false;
        byte bit = directionToBit(side);
        autoPullDirections ^= bit;
        setChanged();
        syncToClient();
        return true;
    }

    /**
     * Toggle redstone control mode (when clicking top face).
     */
    public void toggleRedstoneControl() {
        useRedstone = !useRedstone;
        setChanged();
        syncToClient();
    }

    /**
     * Reset all settings (soft hammer).
     */
    public void resetSettings() {
        useRedstone = false;
        autoPullDirections = 0;
        setChanged();
        syncToClient();
    }

    /**
     * Pick up output item with pincers / empty hand.
     * First checks for solidified output, then molten content (if cooled enough).
     * When stacked on a basin, picks up from the basin using the mold's shape.
     * @param usingPincers whether player is using pincers (protects from hot solid damage)
     */
    public boolean tryPickupWithPincers(Player player, boolean usingPincers) {
        if (level == null || level.isClientSide) return false;

        // Check for already-materialized solid outputs first
        if (hasSolidOutput()) {
            if (!usingPincers) {
                SmelteryBlockEntityHelper.applyHeatDamage(player, temperature);
            }
            deliverOutputsToPlayer(player, extractSolidOutputs());
            playPickupSound();
            return true;
        }

        // Pickup solidified content from mold or basin below
        MoldBasinBlockEntity basin = getBasinBelow();
        if (contentMaterial != null && contentAmount > 0 && contentSolidified) {
            long required = getMoldRequiredMaterialUnits();
            if (required <= 0 || contentAmount < required || temperature >= contentMaterial.getMeltingPoint()) {
                return false;
            }
            List<ItemStack> outputs = castingOutputs(contentMaterial);
            if (outputs.isEmpty()) return false;
            // Heat damage: apply once if solid is above skin-burn temperature and no pincers
            if (!usingPincers) {
                SmelteryBlockEntityHelper.applyHeatDamage(player, temperature);
            }
            deliverOutputsToPlayer(player, outputs);
            contentMaterial = null;
            contentAmount = 0;
            contentSolidified = false;
            temperature = environmentTemperature();
            setChanged();
            syncToClient();
            playPickupSound();
            return true;
        }
        if (contentMaterial == null && basin != null) {
            return tryPickupFromBasin(player, basin, usingPincers);
        }
        return false;
    }

    private void deliverOutputsToPlayer(Player player, List<ItemStack> outputs) {
        for (ItemStack output : outputs) {
            if (output.isEmpty()) continue;
            if (!player.getInventory().add(output)) {
                spawnOutputItem(output);
            }
        }
    }

    private void playPickupSound() {
        level.playSound(null, worldPosition, SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.3F, 1.0F);
    }

    private boolean tryPickupFromBasin(Player player, MoldBasinBlockEntity basin, boolean usingPincers) {
        GTMaterial basinMat = basin.getMoldContentMaterial();
        long required = getMoldRequiredMaterialUnits();
        if (!MoldCastingRules.canCast(basinMat)
                || MoldCastingRules.castingAmount(basin.getMoldContentAmount(), required) == 0) return false;
        if (basin.getTemperature() >= basinMat.getMeltingPoint()) return false;

        List<ItemStack> outputs = castingOutputs(basinMat);
        if (outputs.isEmpty()) return false;

        if (!usingPincers) {
            SmelteryBlockEntityHelper.applyHeatDamage(player, basin.getTemperature());
        }
        if (basin.consumeContent(required) != required) return false;
        deliverOutputsToPlayer(player, outputs);
        playPickupSound();
        return true;
    }

    /** Drop solidified outputs when block is removed; unsolidified liquid is discarded (GT6 MultiTileEntityMold). */
    public void dropContent() {
        if (level == null || level.isClientSide) return;
        // Drop already-materialized solidified outputs first
        for (int i = 0; i < solidOutputs.size(); i++) {
            ItemStack stack = solidOutputs.get(i);
            if (!stack.isEmpty()) {
                spawnOutputItem(stack.copy());
                solidOutputs.set(i, ItemStack.EMPTY);
            }
        }
        if (contentMaterial == null || contentAmount <= 0) return;
        if (MoldCastingRules.canDropSolidContent(
                contentMaterial, contentAmount, getMoldRequiredMaterialUnits(), temperature, contentSolidified)) {
            for (ItemStack output : castingOutputs(contentMaterial)) {
                if (!output.isEmpty()) {
                    spawnOutputItem(output);
                }
            }
        }
        contentMaterial = null;
        contentAmount = 0;
        contentSolidified = false;
    }

    // === ITileEntityMold implementation ===

    @Override
    public boolean isMoldInputSide(int side) {
        Direction d = Direction.from3DDataValue(side);
        return d != null && (d == Direction.UP || d.getAxis().isHorizontal());
    }

    @Override
    public long getMoldMaxTemperature() {
        return spec().meltDownTemperatureK();
    }

    @Override
    public long getMoldRequiredMaterialUnits() {
        return MoldShapes.requiredMaterialUnits(moldShape);
    }

    @Override
    public long fillMold(GTMaterial material, long amount, long temperature, int side) {
        return fillMold(material, amount, temperature, side, true);
    }

    @Override
    public long fillMold(GTMaterial material, long amount, long temperature, int side, boolean execute) {
        if (!MoldCastingRules.canCast(material)) return 0;
        if (!isMoldInputSide(side)) return 0;
        // GT6: acid melts reject non-acid-proof molds
        if (!spec().acidProof() && material.resolve().has(gregtech.api.material.MaterialProperty.ACID)) return 0;

        // Mold-basin stacking: redirect fill to basin below if present
        MoldBasinBlockEntity basin = getBasinBelow();
        if (basin != null) {
            return basin.fillMold(material, amount, temperature, Direction.UP.ordinal(), execute);
        }

        if (contentMaterial != null || hasSolidOutput()) return 0; // Already filled or solid output unextracted
        if (castingOutputs(material).isEmpty()) return 0;

        long required = getMoldRequiredMaterialUnits();
        long accepted = MoldCastingRules.acceptedAmount(
                material, amount, required, spec().acidProof(), contentMaterial != null || hasSolidOutput());
        if (accepted > 0) {
            if (!execute) return accepted;
            contentMaterial = material;
            contentAmount = accepted;
            contentSolidified = false;
            this.temperature = temperature;
            syncToClient();
            return accepted;
        }
        return 0;
    }

    @Override
    public long getMoldContentAmount() {
        if (contentAmount > 0) return contentAmount;
        MoldBasinBlockEntity basin = getBasinBelow();
        return basin != null ? basin.getMoldContentAmount() : 0;
    }

    @Override
    public GTMaterial getMoldContentMaterial() {
        if (contentMaterial != null) return contentMaterial;
        MoldBasinBlockEntity basin = getBasinBelow();
        return basin != null ? basin.getMoldContentMaterial() : null;
    }

    private int getInputSideFor(Direction direction) {
        return direction.ordinal();
    }

    private static byte directionToBit(Direction d) {
        return SmelteryBlockEntityHelper.directionToBit(d);
    }

    // === NBT ===

    @Override
    protected void loadData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.loadData(tag, lookup);
        moldShape = tag.contains(NBT_SHAPE) ? tag.getInt(NBT_SHAPE) : 0;
        autoPullDirections = tag.contains(NBT_AUTO_PULL) ? tag.getByte(NBT_AUTO_PULL) : 0;
        useRedstone = tag.getBoolean(NBT_USE_REDSTONE);
        temperature = tag.contains(NBT_TEMPERATURE) ? tag.getLong(NBT_TEMPERATURE) : GregTechConstants.DEF_ENV_TEMP;
        if (tag.contains("gt.mold.has_content")) {
            if (tag.getBoolean("gt.mold.has_content") && tag.contains(NBT_CONTENT_MATERIAL)) {
                contentMaterial = GTMaterialRegistry.get(tag.getString(NBT_CONTENT_MATERIAL));
            } else {
                contentMaterial = null;
            }
        } else if (tag.contains(NBT_CONTENT_MATERIAL)) {
            contentMaterial = GTMaterialRegistry.get(tag.getString(NBT_CONTENT_MATERIAL));
        } else {
            contentMaterial = null;
        }
        contentAmount = tag.contains(NBT_CONTENT_AMOUNT) ? tag.getLong(NBT_CONTENT_AMOUNT) : 0;
        contentSolidified = tag.getBoolean(NBT_CONTENT_SOLIDIFIED);
        loadSolidOutputs(tag, lookup, false);
    }

    @Override
    protected void saveData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.saveData(tag, lookup);
        tag.putInt(NBT_SHAPE, moldShape);
        tag.putByte(NBT_AUTO_PULL, autoPullDirections);
        tag.putBoolean(NBT_USE_REDSTONE, useRedstone);
        tag.putLong(NBT_TEMPERATURE, temperature);
        if (contentMaterial != null) {
            tag.putString(NBT_CONTENT_MATERIAL, contentMaterial.getName());
        }
        tag.putLong(NBT_CONTENT_AMOUNT, contentAmount);
        tag.putBoolean(NBT_CONTENT_SOLIDIFIED, contentSolidified);
        saveSolidOutputs(tag, lookup);
    }

    @Override
    protected void writeUpdateTag(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.writeUpdateTag(tag, lookup);
        tag.putInt(NBT_SHAPE, moldShape);
        tag.putBoolean(NBT_USE_REDSTONE, useRedstone);
        tag.putByte(NBT_AUTO_PULL, autoPullDirections);
        tag.putLong(NBT_TEMPERATURE, temperature);
        tag.putBoolean("gt.mold.has_content", contentMaterial != null);
        if (contentMaterial != null) {
            tag.putString(NBT_CONTENT_MATERIAL, contentMaterial.getName());
        }
        tag.putLong(NBT_CONTENT_AMOUNT, contentAmount);
        tag.putBoolean(NBT_CONTENT_SOLIDIFIED, contentSolidified);
        tag.putBoolean("gt.mold.has_solid", hasSolidOutput());
        saveSolidOutputs(tag, lookup);
    }

    @Override
    protected void readUpdateTag(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.readUpdateTag(tag, lookup);
        if (tag.contains(NBT_SHAPE)) moldShape = tag.getInt(NBT_SHAPE);
        if (tag.contains(NBT_AUTO_PULL)) autoPullDirections = tag.getByte(NBT_AUTO_PULL);
        if (tag.contains(NBT_USE_REDSTONE)) useRedstone = tag.getBoolean(NBT_USE_REDSTONE);
        if (tag.contains(NBT_TEMPERATURE)) temperature = tag.getLong(NBT_TEMPERATURE);
        if (tag.contains("gt.mold.has_content")) {
            if (tag.getBoolean("gt.mold.has_content") && tag.contains(NBT_CONTENT_MATERIAL)) {
                contentMaterial = GTMaterialRegistry.get(tag.getString(NBT_CONTENT_MATERIAL));
            } else {
                contentMaterial = null;
            }
        } else if (tag.contains(NBT_CONTENT_MATERIAL)) {
            contentMaterial = GTMaterialRegistry.get(tag.getString(NBT_CONTENT_MATERIAL));
        }
        if (tag.contains(NBT_CONTENT_AMOUNT)) contentAmount = tag.getLong(NBT_CONTENT_AMOUNT);
        if (tag.contains(NBT_CONTENT_SOLIDIFIED)) contentSolidified = tag.getBoolean(NBT_CONTENT_SOLIDIFIED);
        loadSolidOutputs(tag, lookup, true);
    }

    private void saveSolidOutputs(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        ListTag list = new ListTag();
        for (int i = 0; i < solidOutputs.size(); i++) {
            ItemStack stack = solidOutputs.get(i);
            if (!stack.isEmpty()) {
                CompoundTag entry = new CompoundTag();
                entry.putByte("Slot", (byte) i);
                entry.put("Item", NbtCompat.saveItem(stack, lookup));
                list.add(entry);
            }
        }
        if (!list.isEmpty()) {
            tag.put(NBT_SOLID_OUTPUTS, list);
        }
    }

    private void loadSolidOutputs(CompoundTag tag, @Nullable HolderLookup.Provider lookup, boolean partialUpdate) {
        if (tag.contains(NBT_SOLID_OUTPUTS, Tag.TAG_LIST)) {
            clearSolidOutputs();
            ListTag list = tag.getList(NBT_SOLID_OUTPUTS, Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag entry = list.getCompound(i);
                int slot = entry.getByte("Slot") & 0xFF;
                if (slot < solidOutputs.size() && entry.contains("Item", Tag.TAG_COMPOUND)) {
                    ItemStack stack = NbtCompat.readItem(entry.getCompound("Item"), lookup);
                    if (!stack.isEmpty()) {
                        solidOutputs.set(slot, stack);
                    }
                }
            }
            return;
        }
        if (tag.contains("gt.mold.has_solid")) {
            clearSolidOutputs();
            if (tag.getBoolean("gt.mold.has_solid") && tag.contains(NBT_SOLID_OUTPUT, Tag.TAG_COMPOUND)) {
                solidOutputs.set(0, NbtCompat.readItem(tag.getCompound(NBT_SOLID_OUTPUT), lookup));
            }
            return;
        }
        if (tag.contains(NBT_SOLID_OUTPUT, Tag.TAG_COMPOUND)) {
            clearSolidOutputs();
            solidOutputs.set(0, NbtCompat.readItem(tag.getCompound(NBT_SOLID_OUTPUT), lookup));
        } else if (!partialUpdate) {
            clearSolidOutputs();
        }
    }

    private void clearSolidOutputs() {
        for (int i = 0; i < solidOutputs.size(); i++) {
            solidOutputs.set(i, ItemStack.EMPTY);
        }
    }

    @Override protected void syncToClient() {
        SmelteryBlockEntityHelper.syncToClient(this);
    }

    @Override public boolean isEnergyType(gregtech.content.data.GregTechTags.Tag type, Direction side, boolean emitting) {
        return !emitting && type == gregtech.content.data.GregTechTags.Energy.CU;
    }

    @Override public java.util.Collection<gregtech.content.data.GregTechTags.Tag> getEnergyTypes(Direction side) {
        return java.util.List.of(gregtech.content.data.GregTechTags.Energy.CU);
    }

    @Override public long getEnergySizeInputMin(gregtech.content.data.GregTechTags.Tag type, Direction side) { return 16; }
    @Override public long getEnergySizeInputRecommended(gregtech.content.data.GregTechTags.Tag type, Direction side) { return 2048; }
    @Override public long getEnergySizeInputMax(gregtech.content.data.GregTechTags.Tag type, Direction side) { return Long.MAX_VALUE; }
    @Override public long getEnergySizeOutputRecommended(gregtech.content.data.GregTechTags.Tag type, Direction side) { return 0; }
    @Override public long getEnergyOffered(gregtech.content.data.GregTechTags.Tag type, Direction side, long size) { return 0; }
    @Override public long getEnergyDemanded(gregtech.content.data.GregTechTags.Tag type, Direction side, long size) {
        return isEnergyType(type, side, false) ? Math.max(0, temperature - 200) : 0;
    }

    @Override public long doInject(gregtech.content.data.GregTechTags.Tag type, Direction side, long size, long amount, boolean execute) {
        if (!isEnergyType(type, side, false) || size == 0 || size == Long.MIN_VALUE || amount <= 0) return 0;
        if (execute) {
            long packet = Math.abs(size);
            long cooling = amount > Long.MAX_VALUE / packet ? Long.MAX_VALUE : packet * amount;
            temperature = Math.max(1, temperature - Math.min(temperature, cooling));
            setChanged();
        }
        return amount;
    }

    /** GT6's workshop chooses each prepared mould from the registered casting recipes. */
    public static int randomDungeonShape(net.minecraft.util.RandomSource random) {
        int[] shapes = MoldShapes.recipes().keySet().stream().mapToInt(Integer::intValue).sorted().toArray();
        return shapes.length == 0 ? 0 : shapes[random.nextInt(shapes.length)];
    }

    /** Initialise a newly generated dungeon mould with an actual castable cavity. */
    public boolean setDungeonShape(int shape) {
        if (shape != 0 && !MoldShapes.recipes().containsKey(shape)) return false;
        if (contentAmount != 0 || hasSolidOutput()) return false;
        moldShape = shape;
        syncToClient();
        return true;
    }

    /** Applies item-carried cavity shape on the client placement frame before server sync arrives. */
    public void previewClientMoldShape(ItemStack stack) {
        if (level == null || !level.isClientSide) return;
        // Read only the cavity mask; loadData would also import crucible content,
        // temperature, auto-pull, and redstone flags from the item.
        int shape = MoldItemData.shape(stack);
        if (shape == 0 || moldShape == shape) return;
        moldShape = shape;
        requestModelDataUpdate();
        BlockState state = getBlockState();
        level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
    }

    // Accessors for interaction handler
    public int getMoldShape() { return moldShape; }
    public boolean isContentSolidified() { return contentSolidified; }
    public boolean isUseRedstone() { return useRedstone; }
    public byte getAutoPullDirections() { return autoPullDirections; }
    @Override public long temperatureK(BlockFace side) { return getTemperature(); }
    @Override public long maximumK(BlockFace side) { return getMoldMaxTemperature(); }
    public long getTemperature() { return temperature; }
    public CrucibleSpec spec() { return spec; }
}
