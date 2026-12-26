package gregtech.testcompat;

import javax.annotation.Nullable;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * Test-only block-entity persistence and client-sync helpers across Forge 1.20.1 and NeoForge 1.21.1.
 */
public final class TestSyncCompat {
    private TestSyncCompat() {}

    /** Round-trip through vanilla's full load path using a caller-supplied tag to observe reads. */
    @Nullable
    public static BlockEntity reload(BlockEntity be, CompoundTag tag, HolderLookup.Provider lookup) {
//? if >=1.21.1 {
        /*tag.merge(be.saveWithFullMetadata(lookup));
        return BlockEntity.loadStatic(be.getBlockPos(), be.getBlockState(), tag, lookup);
*///?} else {
        tag.merge(be.saveWithFullMetadata());
        return BlockEntity.loadStatic(be.getBlockPos(), be.getBlockState(), tag);
//?}
    }

    /** Applies an update packet to {@code be} with a {@code null} network connection. */
    public static void onDataPacket(
            BlockEntity be, ClientboundBlockEntityDataPacket packet, HolderLookup.Provider lookup) {
        onDataPacket(be, null, packet, lookup);
    }

//? if >=1.21.1 {
    /*public static void handleUpdateTag(BlockEntity be, CompoundTag tag, HolderLookup.Provider lookup) {
        be.handleUpdateTag(tag, lookup);
    }

    public static void onDataPacket(
            BlockEntity be,
            @Nullable Connection connection,
            ClientboundBlockEntityDataPacket packet,
            HolderLookup.Provider lookup) {
        be.onDataPacket(connection, packet, lookup);
    }
*///?} else {
    /** Applies a chunk update tag to {@code be}. */
    public static void handleUpdateTag(BlockEntity be, CompoundTag tag, HolderLookup.Provider lookup) {
        be.handleUpdateTag(tag);
    }

    /** Applies an update packet to {@code be}. */
    public static void onDataPacket(
            BlockEntity be,
            @Nullable Connection connection,
            ClientboundBlockEntityDataPacket packet,
            HolderLookup.Provider lookup) {
        be.onDataPacket(connection, packet);
    }
//?}
}
