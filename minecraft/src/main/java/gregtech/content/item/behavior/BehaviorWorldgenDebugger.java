package gregtech.content.item.behavior;

import gregtech.content.item.behavior.ItemBehaviors.Outcome;
import gregtech.content.worldgen.GTOreBlockResolver;
import gregtech.platform.Mc;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/** GT6's worldgen wand, restricted to stripping common terrain from one loaded chunk. */
public final class BehaviorWorldgenDebugger {

    /** First layer swept by the original GT6 tool. */
    public static final int MIN_Y = BehaviorChunkEraser.MIN_Y;

    /** Last layer swept by the original GT6 tool. */
    public static final int MAX_Y = BehaviorChunkEraser.MAX_Y;

    private static final TagKey<Block> C_ORES = TagKey.create(Registries.BLOCK, Mc.id("c", "ores"));
    private static final TagKey<Block> FORGE_ORES = TagKey.create(Registries.BLOCK, Mc.id("forge", "ores"));
    private static final TagKey<Block> C_STONES = TagKey.create(Registries.BLOCK, Mc.id("c", "stones"));
    private static final TagKey<Block> FORGE_STONE = TagKey.create(Registries.BLOCK, Mc.id("forge", "stone"));
    private static final List<TagKey<Block>> MODDED_NATURAL_STONES = List.of(
            C_STONES,
            FORGE_STONE,
            TagKey.create(Registries.BLOCK, Mc.id("create", "stone_types/veridium")),
            TagKey.create(Registries.BLOCK, Mc.id("create", "stone_types/asurine")),
            TagKey.create(Registries.BLOCK, Mc.id("create", "stone_types/crimsite")),
            TagKey.create(Registries.BLOCK, Mc.id("create", "stone_types/limestone")),
            TagKey.create(Registries.BLOCK, Mc.id("create", "stone_types/ochrum")),
            TagKey.create(Registries.BLOCK, Mc.id("create", "stone_types/scoria")),
            TagKey.create(Registries.BLOCK, Mc.id("create", "stone_types/scorchia")));

    private BehaviorWorldgenDebugger() {}

    /** Strips common terrain within the inclusive Y range and returns the number of removed blocks. */
    public static int eraseExceptOres(Level level, int chunkX, int chunkZ, int minY, int maxY) {
        if (!(level instanceof ServerLevel server)) return 0;
        int lowY = Math.max(minY, level.getMinBuildHeight());
        int highY = Math.min(maxY, level.getMaxBuildHeight() - 1);
        if (lowY > highY) return 0;

        var chunk = server.getChunkSource().getChunkNow(chunkX, chunkZ);
        if (chunk == null) return 0;

        ChunkPos pos = chunk.getPos();
        var bounds = new BoundingBox(
                pos.getMinBlockX(), lowY, pos.getMinBlockZ(), pos.getMaxBlockX(), highY, pos.getMaxBlockZ());
        var structures = server.structureManager().startsForStructure(pos, structure -> true).stream()
                .flatMap(start -> start.getPieces().stream())
                .map(piece -> piece.getBoundingBox())
                .filter(bounds::intersects)
                .toList();

        var cursor = new BlockPos.MutableBlockPos();
        int erased = 0;
        for (int x = pos.getMinBlockX(); x <= pos.getMaxBlockX(); x++) {
            for (int z = pos.getMinBlockZ(); z <= pos.getMaxBlockZ(); z++) {
                cursor.set(x, lowY, z);
                for (int y = lowY; y <= highY; y++) {
                    cursor.setY(y);
                    if (!isObscuringTerrain(chunk.getBlockState(cursor)) || insideStructure(structures, cursor))
                        continue;
                    // Keep surface markers and attachments in place when their support is removed.
                    if (level.setBlock(
                            cursor.immutable(),
                            Blocks.AIR.defaultBlockState(),
                            Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE)) {
                        erased++;
                    }
                }
            }
        }
        return erased;
    }

    private static boolean insideStructure(List<BoundingBox> structures, BlockPos pos) {
        for (BoundingBox bounds : structures) {
            if (bounds.isInside(pos)) return true;
        }
        return false;
    }

    static boolean isObscuringTerrain(BlockState state) {
        if (state.isAir()
                || state.hasBlockEntity()
                || state.is(Blocks.BEDROCK)
                || GTOreBlockResolver.oreMaterialOf(state.getBlock()) != null
                || state.is(C_ORES)
                || state.is(FORGE_ORES)) return false;
        if (GTOreBlockResolver.isBaseRock(state)
                || state.is(BlockTags.DIRT)
                || state.is(BlockTags.SAND)
                || state.is(BlockTags.TERRACOTTA)
                || state.is(BlockTags.STONE_ORE_REPLACEABLES)
                || state.is(BlockTags.DEEPSLATE_ORE_REPLACEABLES)
                || state.is(BlockTags.OVERWORLD_CARVER_REPLACEABLES)
                || state.is(BlockTags.SNOW)
                || state.is(BlockTags.ICE)
                || state.is(Blocks.GRAVEL)
                || state.is(Blocks.CLAY)
                || state.is(Blocks.MUD)
                || state.is(Blocks.PACKED_MUD)
                || state.is(Blocks.MOSS_BLOCK)
                || state.is(Blocks.SMOOTH_BASALT)
                || state.is(Blocks.CALCITE)
                || state.is(Blocks.DRIPSTONE_BLOCK)
                || state.is(Blocks.POINTED_DRIPSTONE)
                || state.is(Blocks.BASALT)
                || state.is(Blocks.BLACKSTONE)
                || state.is(Blocks.SANDSTONE)
                || state.is(Blocks.RED_SANDSTONE)
                || state.liquid()) return true;
        for (TagKey<Block> tag : MODDED_NATURAL_STONES) {
            if (state.is(tag)) return true;
        }
        return false;
    }

    /** Uses the dimension's build limits, leaving its bottom layer in place. */
    public static Outcome useOn(
            Level level,
            BlockPos pos,
            Direction side,
            @Nullable Player player,
            ItemStack stack,
            float hitX,
            float hitY,
            float hitZ) {
        if (level.isClientSide || player == null || !player.isCreative() || !player.hasPermissions(2))
            return Outcome.refused(stack);
        eraseExceptOres(
                level, pos.getX() >> 4, pos.getZ() >> 4, level.getMinBuildHeight() + 1, level.getMaxBuildHeight() - 1);
        return Outcome.acted(stack);
    }
}
