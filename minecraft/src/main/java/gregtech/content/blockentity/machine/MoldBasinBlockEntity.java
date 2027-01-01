package gregtech.content.blockentity.machine;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.GTValues;
import gregtech.bridge.stack.NbtCompat;
import gregtech.content.block.machine.MoldBasinBlock;
import gregtech.content.data.GregTechConstants;
import gregtech.content.registry.GTBlockEntities;
import gregtech.engine.inventory.BlockContents;
import gregtech.engine.machine.CrucibleSpec;
import gregtech.engine.machine.ITileEntityCrucible;
import gregtech.engine.machine.crucible.CastingMaterials;
import gregtech.engine.machine.crucible.MoldCastingRules;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.MaterialUnification;
import gregtech.engine.prefix.BlockMaterialPrefix;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * Mold basin block entity (GT6 {@code MultiTileEntityBasin}).
 * <p>
 * Produces solid metal blocks when filled and cooled. Only accepts input from the top face.
 * Supports auto-input from adjacent crucibles and item pickup with pincers.
 */
public class MoldBasinBlockEntity extends MachineBlockEntity implements MoldAutomation.Access, BlockContents {
    @Override
    public boolean supportsCovers() {
        return false;
    }

    /** Current temperature (environment temperature when empty). */
    private long temperature = GregTechConstants.DEF_ENV_TEMP;

    /** Material currently in the basin. */
    @Nullable
    private GTMaterial contentMaterial = null;

    /** Amount of material in the basin (in units). */
    private long contentAmount = 0;

    /** Auto-pull directions bitmask. */
    private byte autoPullDirections = 0;

    /** Solidified output waiting for pickup (stays in container). */
    private ItemStack solidOutput = ItemStack.EMPTY;

    /** ARGB tint of the solidified material (for rendering). */
    private int solidOutputTint = 0xFFFFFFFF;

    private static final String NBT_TEMPERATURE = "gt.temperature";
    private static final String NBT_CONTENT_MATERIAL = "gt.content.material";
    private static final String NBT_CONTENT_AMOUNT = "gt.content.amount";
    private static final String NBT_AUTO_PULL = "gt.basin.auto_pull";
    private static final String NBT_SOLID_OUTPUT = "gt.basin.solid_output";
    private static final String NBT_SOLID_OUTPUT_TINT = "gt.basin.solid_tint";

    private final CrucibleSpec spec;

    public MoldBasinBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state, StateFormat.FLAT);
        MoldAutomation.install(this);
        this.spec = getSpecFromState(state);
    }

    public MoldBasinBlockEntity(BlockPos pos, BlockState state) {
        this(GTBlockEntities.MOLD_BASIN.get(), pos, state);
    }

    private static CrucibleSpec getSpecFromState(BlockState state) {
        Block block = state.getBlock();
        if (block instanceof MoldBasinBlock basinBlock) {
            return basinBlock.spec();
        }
        throw new IllegalStateException("MoldBasinBlockEntity placed on non-basin block: " + block);
    }

    @Override
    protected void tickServer(ServerLevel level) {
        // Clear empty content
        if (contentAmount <= 0) {
            contentMaterial = null;
        }

        // Auto-pull from adjacent crucibles
        boolean auto = autoPullDirections != 0 && contentMaterial == null && solidOutput.isEmpty();
        if (auto) {
            for (Direction side : Direction.values()) {
                if ((autoPullDirections & directionToBit(side)) != 0) {
                    if (!level.hasChunkAt(worldPosition.relative(side))) continue;
                    BlockEntity be = level.getBlockEntity(worldPosition.relative(side));
                    if (be instanceof ITileEntityCrucible crucible) {
                        boolean filled =
                                crucible.fillMoldAtSide(this, side.getOpposite().ordinal(), getInputSideFor(side));
                        if (!canMutate()) return;
                        if (filled) break;
                    }
                }
            }
        }

        // Check for meltdown
        if (contentMaterial != null && temperature > getMoldMaxTemperature()) {
            meltdown();
            return;
        }

        // Vaporize boiling content before cooling so material slightly above boiling point still boils off
        if (MoldCastingRules.shouldVaporize(contentMaterial, contentAmount, temperature)) {
            contentMaterial = null;
            contentAmount = 0;
            SmelteryBlockEntityHelper.vaporize(level, worldPosition);
            syncMachineToClient();
            return;
        }

        // Update temperature toward environment
        long envTemp = environmentTemperature();
        temperature = MoldCastingRules.cool(temperature, envTemp);

        // Even a partial charge, or one beneath a mold, becomes the solid material on cooling.
        if (contentMaterial != null && contentAmount > 0 && temperature < contentMaterial.getMeltingPoint()) {
            GTMaterial solidMaterial = CastingMaterials.solidifying(contentMaterial);
            if (solidMaterial != contentMaterial) {
                contentMaterial = solidMaterial;
                syncMachineToClient();
            }
        }
        // Check for solidification (only if no mold is above — mold handles shaped output)
        boolean hasMoldAbove = level != null && level.getBlockEntity(worldPosition.above()) instanceof MoldBlockEntity;
        if (!hasMoldAbove
                && contentMaterial != null
                && temperature < contentMaterial.getMeltingPoint()
                && contentAmount > 0) {
            solidify();
        }

        // Proximity burn
        if (contentMaterial != null && temperature > 350) {
            SmelteryFireHelper.proximityBurn(level, worldPosition, temperature);
        }

        setChanged();
    }

    private void solidify() {
        if (contentMaterial == null || contentAmount < getMoldRequiredMaterialUnits()) return;

        // Basin always produces OP.blockSolid (full block) — cools gradually
        GTMaterial solidMaterial = gregtech.engine.machine.crucible.CastingMaterials.solidifying(contentMaterial);
        ItemStack output = gregtech.engine.material.MaterialUnification.canonical(
                gregtech.engine.machine.crucible.CastingMaterials.block(BlockMaterialPrefix.blockSolid, solidMaterial));
        // An unavailable output must never erase the stored material.
        if (output.isEmpty()) return;
        long castingTemperature = temperature;
        consumeContent(getMoldRequiredMaterialUnits());
        // Solidifying is not instant cooling; automation still waits for a safe temperature.
        temperature = castingTemperature;
        solidOutputTint = solidMaterial.getColor() | 0xFF000000;
        storeOutputItem(output);
    }

    /** Store solidified output in container instead of auto-popping. */
    private void storeOutputItem(ItemStack stack) {
        if (solidOutput.isEmpty()) {
            solidOutput = stack;
        } else {
            spawnOutputItem(stack);
        }
        syncMachineToClient();
    }

    /** Get the stored solid output (for hopper/automation extraction). */
    @Override
    public ItemStack automaticOutput() {
        if (level == null || temperature >= SmelteryBlockEntityHelper.environmentTemperature(level, worldPosition) + 50)
            return ItemStack.EMPTY;
        if (!solidOutput.isEmpty()) return solidOutput.copy();
        if (contentMaterial == null
                || temperature >= contentMaterial.getMeltingPoint()
                || contentAmount < getMoldRequiredMaterialUnits()) return ItemStack.EMPTY;
        if (level.getBlockEntity(worldPosition.above()) instanceof MoldBlockEntity) return ItemStack.EMPTY;
        return gregtech.engine.material.MaterialUnification.canonical(
                gregtech.engine.machine.crucible.CastingMaterials.block(
                        BlockMaterialPrefix.blockSolid,
                        gregtech.engine.machine.crucible.CastingMaterials.solidifying(contentMaterial)));
    }

    @Override
    public ItemStack extractAutomaticOutput(int count, boolean simulate) {
        if (!permitsWorldTransfer(!simulate)) return ItemStack.EMPTY;
        if (count <= 0) return ItemStack.EMPTY;
        ItemStack output = automaticOutput();
        if (output.isEmpty()) return ItemStack.EMPTY;
        ItemStack extracted = output.copyWithCount(Math.min(count, output.getCount()));
        if (!simulate) {
            if (solidOutput.isEmpty()) {
                solidOutput = output;
                contentAmount -= getMoldRequiredMaterialUnits();
                if (contentAmount == 0) contentMaterial = null;
            }
            solidOutput.shrink(extracted.getCount());
            syncMachineToClient();
        }
        return extracted;
    }

    public ItemStack getSolidOutput() {
        return solidOutput;
    }

    /** Extract the stored solid output (returns the stack, clears internal storage). */
    public ItemStack extractSolidOutput() {
        ItemStack result = solidOutput;
        solidOutput = ItemStack.EMPTY;
        solidOutputTint = 0xFFFFFFFF;
        syncMachineToClient();
        return result;
    }

    public int getSolidOutputTint() {
        return solidOutputTint;
    }

    private void spawnOutputItem(ItemStack stack) {
        if (level == null) return;
        double x = worldPosition.getX() + 0.5;
        double y = worldPosition.getY() + 1.0; // Spawn above the basin
        double z = worldPosition.getZ() + 0.5;
        ItemEntity entity = new ItemEntity(level, x, y, z, stack);
        level.addFreshEntity(entity);
    }

    private void meltdown() {
        SmelteryBlockEntityHelper.meltdown(this);
        contentMaterial = null;
        contentAmount = 0;
    }

    private long environmentTemperature() {
        return SmelteryBlockEntityHelper.environmentTemperature(level, worldPosition);
    }

    /**
     * Toggle auto-input for a specific horizontal direction.
     */
    public boolean toggleAutoInput(Direction side) {
        if (side != Direction.UP && !side.getAxis().isHorizontal()) return false;
        autoPullDirections ^= directionToBit(side);
        return true;
    }

    /**
     * Pick up output item with pincers after solidification.
     * First checks for solidified output, then molten content (if cooled enough).
     * @param usingPincers whether player is using pincers (protects from hot solid damage)
     */
    public boolean tryPickupWithPincers(Player player, boolean usingPincers) {
        if (level == null || level.isClientSide) return false;

        long castingTemperature = temperature;
        ItemStack output;
        if (!solidOutput.isEmpty()) {
            output = extractSolidOutput();
        } else {
            if (contentMaterial == null || contentAmount < getMoldRequiredMaterialUnits()) return false;
            if (temperature >= contentMaterial.getMeltingPoint()) return false;
            GTMaterial solidMaterial = CastingMaterials.solidifying(contentMaterial);
            output = MaterialUnification.canonical(
                    CastingMaterials.block(BlockMaterialPrefix.blockSolid, solidMaterial));
            if (output.isEmpty()) return false;
            consumeContent(getMoldRequiredMaterialUnits());
        }

        if (!usingPincers) SmelteryBlockEntityHelper.applyHeatDamage(player, castingTemperature);
        if (!player.getInventory().add(output)) spawnOutputItem(output);
        return true;
    }

    /** Drop solidified content when block is removed; unsolidified liquid is discarded (GT6 MultiTileEntityBasin). */
    @Override
    public void dropContents() {
        if (level == null || level.isClientSide) return;
        var stored = solidOutput;
        var material = contentMaterial;
        long remaining = contentAmount;
        boolean solid = MoldCastingRules.isSolidified(material, remaining, temperature);
        solidOutput = ItemStack.EMPTY;
        solidOutputTint = 0xFFFFFFFF;
        contentMaterial = null;
        contentAmount = 0;

        if (!stored.isEmpty()) spawnOutputItem(stored);
        if (!solid) return;
        GTMaterial solidMaterial = CastingMaterials.solidifying(material);
        ItemStack output =
                MaterialUnification.canonical(CastingMaterials.block(BlockMaterialPrefix.blockSolid, solidMaterial));
        if (!output.isEmpty() && remaining >= getMoldRequiredMaterialUnits()) {
            spawnOutputItem(output);
            remaining -= getMoldRequiredMaterialUnits();
        }
        // Use registered smaller forms for the remainder, never round up to a block.
        for (var prefix : new gregtech.content.data.MaterialPrefix[] {
            gregtech.content.data.MaterialPrefix.ingot,
            gregtech.content.data.MaterialPrefix.dust,
            gregtech.content.data.MaterialPrefix.dustSmall,
            gregtech.content.data.MaterialPrefix.dustTiny,
            gregtech.content.data.MaterialPrefix.dustDiv72
        }) {
            long unit = prefix.getMaterialWeight();
            ItemStack remainder = gregtech.content.registry.GTItems.getStack(prefix, solidMaterial);
            if (unit <= 0 || remainder.isEmpty()) continue;
            while (remaining >= unit) {
                int count = (int) Math.min(remaining / unit, remainder.getMaxStackSize());
                spawnOutputItem(remainder.copyWithCount(count));
                remaining -= unit * count;
            }
        }
    }

    /**
     * Right-click pour: trigger a pour from adjacent crucible/crossing into this basin.
     */
    public InteractionResult tryPour(Player player) {
        if (level == null || level.isClientSide) return InteractionResult.PASS;
        if (contentMaterial != null || !solidOutput.isEmpty()) return InteractionResult.PASS;

        for (Direction side : Direction.values()) {
            if (!level.hasChunkAt(worldPosition.relative(side))) continue;
            BlockEntity be = level.getBlockEntity(worldPosition.relative(side));
            if (be instanceof ITileEntityCrucible crucible) {
                if (crucible.fillMoldAtSide(this, side.getOpposite().ordinal(), getInputSideFor(side))) {
                    syncMachineToClient();
                    return InteractionResult.CONSUME;
                }
            }
        }
        return InteractionResult.PASS;
    }

    /** Consume exactly one casting charge; preserve the remainder and its temperature. */
    public long consumeContent(long required) {
        long consumed = gregtech.engine.machine.crucible.MoldCastingRules.castingAmount(contentAmount, required);
        if (contentMaterial == null || consumed == 0) return 0;
        contentAmount -= consumed;
        if (contentAmount == 0) {
            contentMaterial = null;
            temperature = environmentTemperature();
        }
        syncMachineToClient();
        return consumed;
    }

    /** Clear content after meltdown or an explicit reset. */
    public void clearContent() {
        contentMaterial = null;
        contentAmount = 0;
        temperature = environmentTemperature();
        syncMachineToClient();
    }

    // === ITileEntityMold implementation ===

    @Override
    public boolean isMoldInputSide(int side) {
        // Basin only accepts input from the top face
        return side == Direction.UP.ordinal();
    }

    @Override
    public long getMoldMaxTemperature() {
        return spec.meltDownTemperatureK();
    }

    @Override
    public long getMoldRequiredMaterialUnits() {
        // Basin produces a solid block — requires 9 ingots worth (1 full block)
        return GTValues.U * 9;
    }

    @Override
    public long fillMold(GTMaterial material, long amount, long temp, int side) {
        return fillMold(material, amount, temp, side, true);
    }

    @Override
    public long fillMold(GTMaterial material, long amount, long temp, int side, boolean execute) {
        if (!permitsWorldTransfer(execute)) return 0;
        if (!isMoldInputSide(side)) return 0;
        long required = getMoldRequiredMaterialUnits();
        long accepted = MoldCastingRules.acceptedAmount(
                material, amount, required, spec().acidProof(), contentMaterial != null || !solidOutput.isEmpty());
        if (accepted <= 0) return 0;
        if (CastingMaterials.block(BlockMaterialPrefix.blockSolid, CastingMaterials.solidifying(material))
                .isEmpty()) {
            return 0;
        }
        if (!execute) return accepted;
        contentMaterial = material;
        contentAmount = accepted;
        this.temperature = temp;
        syncMachineToClient();
        return accepted;
    }

    @Override
    public long getMoldContentAmount() {
        return contentAmount;
    }

    @Override
    public GTMaterial getMoldContentMaterial() {
        return contentMaterial;
    }

    private int getInputSideFor(Direction direction) {
        return direction.ordinal();
    }

    private static byte directionToBit(Direction d) {
        return SmelteryBlockEntityHelper.directionToBit(d);
    }

    // === NBT ===

    @Override
    protected void readMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        temperature = tag.contains(NBT_TEMPERATURE) ? tag.getLong(NBT_TEMPERATURE) : GregTechConstants.DEF_ENV_TEMP;
        autoPullDirections = tag.contains(NBT_AUTO_PULL) ? tag.getByte(NBT_AUTO_PULL) : 0;
        GTMaterial loadedMaterial = readContentMaterial(tag);
        long loadedAmount = tag.contains(NBT_CONTENT_AMOUNT) ? Math.max(0L, tag.getLong(NBT_CONTENT_AMOUNT)) : 0L;
        if (loadedMaterial != null && loadedAmount > 0L) {
            contentMaterial = loadedMaterial;
            contentAmount = loadedAmount;
        } else {
            contentMaterial = null;
            contentAmount = 0L;
        }
        if (tag.contains("gt.basin.has_solid")) {
            if (tag.getBoolean("gt.basin.has_solid") && tag.contains(NBT_SOLID_OUTPUT)) {
                solidOutput = NbtCompat.readItem(tag.getCompound(NBT_SOLID_OUTPUT), lookup);
            } else {
                solidOutput = ItemStack.EMPTY;
            }
        } else if (tag.contains(NBT_SOLID_OUTPUT)) {
            solidOutput = NbtCompat.readItem(tag.getCompound(NBT_SOLID_OUTPUT), lookup);
        } else {
            solidOutput = ItemStack.EMPTY;
        }
        solidOutputTint = tag.contains(NBT_SOLID_OUTPUT_TINT) ? tag.getInt(NBT_SOLID_OUTPUT_TINT) : 0xFFFFFFFF;
    }

    @Override
    protected void writeMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        tag.putLong(NBT_TEMPERATURE, temperature);
        tag.putByte(NBT_AUTO_PULL, autoPullDirections);
        if (contentMaterial != null) {
            tag.putString(NBT_CONTENT_MATERIAL, contentMaterial.getName());
        }
        tag.putLong(NBT_CONTENT_AMOUNT, contentAmount);
        if (!solidOutput.isEmpty()) {
            tag.put(NBT_SOLID_OUTPUT, NbtCompat.saveItem(solidOutput, lookup));
        }
        tag.putInt(NBT_SOLID_OUTPUT_TINT, solidOutputTint);
    }

    @Override
    protected void writeUpdateTag(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        tag.putLong(NBT_TEMPERATURE, temperature);
        tag.putByte(NBT_AUTO_PULL, autoPullDirections);
        tag.putBoolean("gt.basin.has_content", contentMaterial != null);
        if (contentMaterial != null) {
            tag.putString(NBT_CONTENT_MATERIAL, contentMaterial.getName());
        }
        tag.putLong(NBT_CONTENT_AMOUNT, contentAmount);
        // Always write solid output info so client can detect clears
        tag.putBoolean("gt.basin.has_solid", !solidOutput.isEmpty());
        if (!solidOutput.isEmpty()) {
            tag.put(NBT_SOLID_OUTPUT, NbtCompat.saveItem(solidOutput, lookup));
        }
        tag.putInt(NBT_SOLID_OUTPUT_TINT, solidOutputTint);
    }

    @Override
    protected void readUpdateTag(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        if (tag.contains(NBT_TEMPERATURE)) temperature = tag.getLong(NBT_TEMPERATURE);
        if (tag.contains(NBT_AUTO_PULL)) autoPullDirections = tag.getByte(NBT_AUTO_PULL);
        if (tag.contains("gt.basin.has_content") || tag.contains(NBT_CONTENT_MATERIAL)) {
            GTMaterial loadedMaterial = readContentMaterial(tag);
            long loadedAmount =
                    tag.contains(NBT_CONTENT_AMOUNT) ? Math.max(0L, tag.getLong(NBT_CONTENT_AMOUNT)) : contentAmount;
            if (loadedMaterial != null && loadedAmount > 0L) {
                contentMaterial = loadedMaterial;
                contentAmount = loadedAmount;
            } else {
                contentMaterial = null;
                contentAmount = 0L;
            }
        } else if (tag.contains(NBT_CONTENT_AMOUNT)) {
            contentAmount = Math.max(0L, tag.getLong(NBT_CONTENT_AMOUNT));
        }
        if (tag.getBoolean("gt.basin.has_solid")) {
            if (tag.contains(NBT_SOLID_OUTPUT)) {
                solidOutput = NbtCompat.readItem(tag.getCompound(NBT_SOLID_OUTPUT), lookup);
            }
        } else {
            solidOutput = ItemStack.EMPTY;
        }
        solidOutputTint = tag.contains(NBT_SOLID_OUTPUT_TINT) ? tag.getInt(NBT_SOLID_OUTPUT_TINT) : 0xFFFFFFFF;
    }

    private static @Nullable GTMaterial readContentMaterial(CompoundTag tag) {
        if (tag.contains("gt.basin.has_content")) {
            if (!tag.getBoolean("gt.basin.has_content") || !tag.contains(NBT_CONTENT_MATERIAL)) return null;
        } else if (!tag.contains(NBT_CONTENT_MATERIAL)) {
            return null;
        }
        GTMaterial resolved = GTMaterialRegistry.get(tag.getString(NBT_CONTENT_MATERIAL));
        return resolved.isValid() ? resolved : null;
    }

    // Accessors
    public long getTemperature() {
        return temperature;
    }

    public CrucibleSpec spec() {
        return spec;
    }

    public byte getAutoPullDirections() {
        return autoPullDirections;
    }
}
