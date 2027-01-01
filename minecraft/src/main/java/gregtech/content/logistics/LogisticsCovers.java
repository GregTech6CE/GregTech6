package gregtech.content.logistics;

import gregtech.content.block.machine.LogisticsWireBlock;
import gregtech.content.cover.CoverAdmission;
import gregtech.engine.transport.PipeConnections;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Shared face storage; installed stack data holds filters, priority and target quantity. */
public final class LogisticsCovers {
    private static final String NBT_PREFIX = "gt.logistics.cover.";
    private final BlockEntity owner;
    private final LogisticsHost host;
    private final ItemStack[] faces = {
        ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
        ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY
    };
    private final byte[] displaySignals = new byte[6];
    private final byte[] displayVisuals = new byte[6];

    public LogisticsCovers(BlockEntity owner, LogisticsHost host) {
        this.owner = owner;
        this.host = host;
    }

    @javax.annotation.Nullable
    public HolderLookup.Provider registries() {
        return owner.getLevel() == null ? null : owner.getLevel().registryAccess();
    }

    public ItemStack get(Direction face) {
        return faces[face.ordinal()];
    }

    public ItemStack active(Direction face) {
        var stack = get(face);
        return stack.isEmpty() || CoverAdmission.activeSide(owner, face) ? stack : ItemStack.EMPTY;
    }

    public int displaySignal(Direction face) {
        int signal = displaySignals[face.ordinal()] & 15;
        return signal == 0 || CoverAdmission.activeSide(owner, face) ? signal : 0;
    }

    public int displayVisual(Direction face) {
        return displayVisuals[face.ordinal()] & 255;
    }

    /** Update a CPU display only when the powered core scans this host, as in GT6. */
    public void setDisplay(Direction face, int used, int total) {
        var type = LogisticsCoverType.of(active(face));
        if (type == null || type.role() != LogisticsCoverType.Role.DISPLAY) return;
        int index = face.ordinal();
        byte signal = (byte) LogisticsCpuDisplay.signal(used, total);
        byte visual = (byte) LogisticsCpuDisplay.visual(used, total);
        if (displaySignals[index] == signal && displayVisuals[index] == visual) return;
        boolean signalChanged = displaySignals[index] != signal;
        displaySignals[index] = signal;
        displayVisuals[index] = visual;
        changed();
        if (signalChanged && owner.getLevel() != null && !owner.getLevel().isClientSide)
            owner.getLevel()
                    .updateNeighborsAt(
                            owner.getBlockPos(), owner.getBlockState().getBlock());
    }

    /** A bus fits a logistics host even on a disconnected face. A side query tests network connectivity. */
    public boolean canAttach(Direction face, ItemStack held) {
        return LogisticsCoverType.of(held) != null
                && host.canLogistics(null)
                && CoverAdmission.allowCovers(owner, face)
                && get(face).isEmpty()
                && (!(owner instanceof gregtech.content.cover.PanelCoverHost panels)
                        || panels.getCover(face).isEmpty());
    }

    public boolean attach(Direction face, ItemStack held) {
        if (!canAttach(face, held)) return false;
        faces[face.ordinal()] = held.copyWithCount(1);
        displaySignals[face.ordinal()] = 0;
        displayVisuals[face.ordinal()] = 0;
        // GT6 AbstractCoverAttachmentLogistics.onCoverPlaced disconnects the covered connector face.
        var state = owner.getBlockState();
        if (owner.getLevel() != null
                && state.getBlock() instanceof LogisticsWireBlock
                && state.getValue(PipeConnections.propFor(face))) {
            var neighborPos = owner.getBlockPos().relative(face);
            if (owner.getLevel().hasChunkAt(neighborPos)) {
                var neighbor = owner.getLevel().getBlockState(neighborPos);
                if (neighbor.getBlock() instanceof LogisticsWireBlock
                        && neighbor.getValue(PipeConnections.propFor(face.getOpposite())))
                    owner.getLevel()
                            .setBlockAndUpdate(
                                    neighborPos, neighbor.setValue(PipeConnections.propFor(face.getOpposite()), false));
            }
            owner.getLevel()
                    .setBlockAndUpdate(owner.getBlockPos(), state.setValue(PipeConnections.propFor(face), false));
        }
        changed();
        return true;
    }

    public ItemStack remove(Direction face) {
        ItemStack result = get(face);
        if (result.isEmpty()) return ItemStack.EMPTY;
        faces[face.ordinal()] = ItemStack.EMPTY;
        displaySignals[face.ordinal()] = 0;
        displayVisuals[face.ordinal()] = 0;
        changed();
        gregtech.content.cover.CoverWorldInteraction.removed(owner);
        gregtech.content.cover.CoverWorldInteraction.removalSound(owner, result);
        return gregtech.content.cover.CoverStackData.detached(result);
    }

    public void changed() {
        owner.setChanged();
        if (gregtech.content.cover.ComponentCoverFallback.uses(owner)) {
            ((gregtech.content.cover.FallbackCoverHost) owner).gregtechComponentStorage(true);
            gregtech.content.cover.ComponentCoverFallback.track(owner);
        }
        if (owner.getLevel() != null && !owner.getLevel().isClientSide)
            owner.getLevel().sendBlockUpdated(owner.getBlockPos(), owner.getBlockState(), owner.getBlockState(), 2);
    }

    public void save(CompoundTag tag, net.minecraft.core.HolderLookup.Provider lookup) {
        for (int faceIndex = 0; faceIndex < faces.length; faceIndex++)
            if (!faces[faceIndex].isEmpty()) {
                tag.put(NBT_PREFIX + faceIndex, gregtech.bridge.stack.NbtCompat.saveItem(faces[faceIndex], lookup));
                if (LogisticsCoverType.of(faces[faceIndex]) != null
                        && LogisticsCoverType.of(faces[faceIndex]).role() == LogisticsCoverType.Role.DISPLAY) {
                    tag.putByte(NBT_PREFIX + faceIndex + ".signal", displaySignals[faceIndex]);
                    tag.putByte(NBT_PREFIX + faceIndex + ".visual", displayVisuals[faceIndex]);
                }
            }
    }

    public void load(CompoundTag tag, net.minecraft.core.HolderLookup.Provider lookup) {
        for (int faceIndex = 0; faceIndex < faces.length; faceIndex++)
            faces[faceIndex] = tag.contains(NBT_PREFIX + faceIndex)
                    ? gregtech.bridge.stack.NbtCompat.readItem(tag.getCompound(NBT_PREFIX + faceIndex), lookup)
                    : ItemStack.EMPTY;
        for (int faceIndex = 0; faceIndex < faces.length; faceIndex++) {
            var type = LogisticsCoverType.of(faces[faceIndex]);
            boolean display = type != null && type.role() == LogisticsCoverType.Role.DISPLAY;
            displaySignals[faceIndex] =
                    (byte) (display ? Math.max(0, Math.min(15, tag.getByte(NBT_PREFIX + faceIndex + ".signal"))) : 0);
            displayVisuals[faceIndex] =
                    (byte) (display ? Math.max(0, Math.min(10, tag.getByte(NBT_PREFIX + faceIndex + ".visual"))) : 0);
        }
    }

    /** The dropped stacks are detached like a crowbar removal: face values reset, filters kept. */
    public void dropAll() {
        clear(true);
    }

    /** Clears every logistics cover face on whole-host removal without re-tracking or syncing a dying block. */
    public void clear(boolean emitDrops) {
        var drops = emitDrops ? faces.clone() : null;
        java.util.Arrays.fill(faces, ItemStack.EMPTY);
        java.util.Arrays.fill(displaySignals, (byte) 0);
        java.util.Arrays.fill(displayVisuals, (byte) 0);
        if (drops == null) return;
        for (var stack : drops)
            if (!stack.isEmpty())
                gregtech.content.cover.CoverDrops.dropCover(
                        owner, gregtech.content.cover.CoverStackData.detached(stack));
    }
}
