package gregtech.content.worldgen.center;

import gregtech.content.block.misc.CFoamSlabBlock;
import gregtech.content.block.misc.ConcreteBlock;
import gregtech.content.block.misc.RoadStripeRailBlock;
import gregtech.content.block.stone.StoneVariant;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EndPortalFrameBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.phys.AABB;

/** Native adapter for origin layouts. Block writes stay in this chunk; reads may inspect loaded neighbours. */
public final class NativeOriginWorld implements OriginWorld {

    private record StateKey(String id, int metadata, int side) {}

    private final WorldGenLevel level;
    private final ChunkPos chunk;
    private final int height;
    private final Map<StateKey, BlockState> states = new HashMap<>();
    private final Map<String, Boolean> waterBiomes = new HashMap<>();
    private final Map<Long, OriginWorld.Biome> biomeSamples = new HashMap<>();

    public NativeOriginWorld(WorldGenLevel level, ChunkPos chunk, int height) {
        this.level = level;
        this.chunk = chunk;
        this.height = height;
    }

    @Override
    public int minY() {
        return level.getMinBuildHeight();
    }

    @Override
    public boolean canWrite(int x, int y, int z) {
        return (x >> 4) == chunk.x && (z >> 4) == chunk.z && !level.isOutsideBuildHeight(y);
    }

    @Override
    public OriginWorld.Block getBlock(int x, int y, int z) {
        if (level.isOutsideBuildHeight(y) || !level.hasChunk(x >> 4, z >> 4)) return OriginSupport.NB;
        BlockPos pos = new BlockPos(x, y, z);
        BlockState state = level.getBlockState(pos);
        return new OriginWorld.Block(
                BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString(),
                -1,
                state.isSolidRender(level, pos),
                !state.getFluidState().isEmpty(),
                roadWood(state),
                state.is(BlockTags.LEAVES),
                state.getFluidState().is(FluidTags.WATER));
    }
    /** Material-like road obstruction classification, not a replacement for log identity.
     * These extensible vanilla tags cover common wooden components; they do not exhaust
     * every legacy Material.wood block (for example arbitrary modded wooden machines).
     */
    private static boolean roadWood(BlockState state) {
        return state.is(BlockTags.LOGS)
                || state.is(BlockTags.PLANKS)
                || state.is(BlockTags.WOODEN_FENCES)
                || state.is(BlockTags.WOODEN_SLABS)
                || state.is(BlockTags.WOODEN_STAIRS)
                || state.is(BlockTags.WOODEN_DOORS)
                || state.is(BlockTags.WOODEN_TRAPDOORS)
                || state.is(BlockTags.WOODEN_BUTTONS)
                || state.is(BlockTags.WOODEN_PRESSURE_PLATES);
    }

    private static ResourceLocation id(String value) {
        return ResourceLocation.parse(value);
    }

    private BlockState state(StateKey key) {
        String blockId = key.side >= 0
                ? (key.id.equals("gt6ce:glass_glow") ? "gt6ce:glass_glow_slab" : "gt6ce:cfoam_slab")
                : key.id;
        if (blockId.equals("source:river")) return net.minecraft.world.level.block.Blocks.WATER.defaultBlockState();
        if (blockId.equals("source:sands"))
            blockId = "gt6ce:" + gregtech.content.block.BlackSandDefinitions.IDS.get(key.metadata % 3);
        if (blockId.equals("source:diggables"))
            blockId = "gt6ce:"
                    + new String[] {"mud", "clay_brown", "turf", "clay_red", "clay_yellow", "clay_blue", "clay_white"}
                            [key.metadata];
        if (blockId.equals("source:glowtus"))
            blockId = "gt6ce:glowtus_" + DyeColor.byId(15 - key.metadata).getName();
        if (blockId.equals("source:flower"))
            blockId = "minecraft:"
                    + new String[] {
                                "poppy",
                                "blue_orchid",
                                "allium",
                                "azure_bluet",
                                "red_tulip",
                                "orange_tulip",
                                "white_tulip",
                                "pink_tulip",
                                "oxeye_daisy"
                            }
                            [key.metadata % 9];
        if (blockId.equals("minecraft:short_grass") && !BuiltInRegistries.BLOCK.containsKey(id(blockId)))
            blockId = "minecraft:grass";
        if (blockId.equals("minecraft:sand") && key.metadata == 1) blockId = "minecraft:red_sand";
        if (blockId.equals("minecraft:dirt") && key.metadata == 2) blockId = "minecraft:podzol";
        if (blockId.startsWith("gt6ce:stone_"))
            blockId += "_" + StoneVariant.byMeta(key.metadata).registrySuffix();
        if (blockId.equals("source:stained_terracotta"))
            blockId = "minecraft:" + DyeColor.byId(15 - key.metadata).getName() + "_terracotta";
        if (blockId.equals("minecraft:sandstone"))
            blockId = switch (key.metadata) {
                case 1 -> "minecraft:chiseled_sandstone";
                case 2 -> "minecraft:cut_sandstone";
                default -> blockId;
            };
        ResourceLocation location = id(blockId);
        if (!BuiltInRegistries.BLOCK.containsKey(location))
            throw new IllegalStateException("Missing original origin block: " + blockId);
        BlockState state = BuiltInRegistries.BLOCK.get(location).defaultBlockState();
        if (state.is(net.minecraft.world.level.block.Blocks.SNOW))
            state = state.setValue(net.minecraft.world.level.block.SnowLayerBlock.LAYERS, key.metadata + 1);
        if (state.hasProperty(ConcreteBlock.COLOR)
                || state.getBlock() instanceof gregtech.content.block.misc.FixedConstructionColor)
            state = gregtech.content.block.misc.FixedConstructionColor.recolor(state, DyeColor.byId(15 - key.metadata));
        if (key.side >= 0) state = state.setValue(CFoamSlabBlock.FACING, Direction.from3DDataValue(key.side));
        if (state.getBlock() instanceof RoadStripeRailBlock)
            state = state.setValue(
                            RoadStripeRailBlock.SHAPE,
                            (key.metadata & 1) == 0 ? RailShape.NORTH_SOUTH : RailShape.EAST_WEST)
                    .setValue(RoadStripeRailBlock.REFLECTOR, (key.metadata & 8) != 0);
        if (state.is(Blocks.END_PORTAL_FRAME))
            state = state.setValue(
                            EndPortalFrameBlock.FACING,
                            switch (key.metadata & 3) {
                                case 0 -> Direction.SOUTH;
                                case 1 -> Direction.WEST;
                                case 2 -> Direction.NORTH;
                                default -> Direction.EAST;
                            })
                    .setValue(EndPortalFrameBlock.HAS_EYE, (key.metadata & 4) != 0);
        return state;
    }

    @Override
    public boolean setBlock(int x, int y, int z, OriginWorld.Block block, int metadata, int flags) {
        if (!canWrite(x, y, z)) return false;
        BlockState state =
                states.computeIfAbsent(new StateKey(block.id(), metadata & 15, block.slabSide()), this::state);
        // Source flags 0 suppress physics. Send clients the result without breaking incomplete neighbours.
        return level.setBlock(new BlockPos(x, y, z), state, flags == 0 ? 2 : flags);
    }

    @Override
    public OriginWorld.Biome getBiomeGenForCoords(int x, int z) {
        long key = ChunkPos.asLong(x >> 2, z >> 2);
        return biomeSamples.computeIfAbsent(key, ignored -> sampleBiome(x, z));
    }

    private OriginWorld.Biome sampleBiome(int x, int z) {
        var server = level.getLevel();
        // Road signs query biomes 4096 blocks away. Query the biome source, never those chunks.
        var holder = server.getChunkSource()
                .getGenerator()
                .getBiomeSource()
                .getNoiseBiome(
                        x >> 2,
                        height >> 2,
                        z >> 2,
                        server.getChunkSource().randomState().sampler());
        String name = holder.unwrapKey().map(key -> key.location().toString()).orElse("minecraft:plains");
        boolean water = holder.is(BiomeTags.IS_OCEAN) || holder.is(BiomeTags.IS_BEACH) || holder.is(BiomeTags.IS_RIVER);
        // Original CS.BIOMES_INFINITE_WATER also recognises these named mod biomes.
        String path = name.substring(name.indexOf(':') + 1);
        water |= OriginBiomeNames.water(path);
        waterBiomes.put(name, water);
        String[] words = path.split("_");
        for (int i = 0; i < words.length; i++)
            if (!words[i].isEmpty())
                words[i] = words[i].substring(0, 1).toUpperCase(Locale.ROOT) + words[i].substring(1);
        return new OriginWorld.Biome(name, String.join(" ", words));
    }

    @Override
    public boolean isInfiniteWaterBiome(String name) {
        return waterBiomes.getOrDefault(name, false);
    }

    private void onServer(Runnable action) {
        var server = level.getLevel().getServer();
        if (server.isSameThread()) action.run();
        else server.execute(action);
    }

    @Override
    public void setSpawnLocation(int x, int y, int z) {
        onServer(() -> level.getLevel().setDefaultSpawnPos(new BlockPos(x, y, z), 0));
    }

    @Override
    public void sign(int x, int y, int z, int side, int flags, String... lines) {
        if (!canWrite(x, y, z)) return;
        BlockPos pos = new BlockPos(x, y, z);
        level.setBlock(
                pos,
                Blocks.OAK_WALL_SIGN
                        .defaultBlockState()
                        .setValue(WallSignBlock.FACING, Direction.from3DDataValue(side)),
                2);
        if (level.getBlockEntity(pos) instanceof SignBlockEntity sign) {
            var text = sign.getFrontText();
            for (int i = 0; i < Math.min(4, lines.length); i++) text = text.setMessage(i, Component.literal(lines[i]));
            // Proto-chunk block entities have no Level yet; setText sends a live world update.
            CompoundTag tag = gregtech.bridge.stack.NbtCompat.saveWithoutMetadata(sign, level.registryAccess());
            tag.put(
                    "front_text",
                    net.minecraft.world.level.block.entity.SignText.DIRECT_CODEC
                            .encodeStart(gregtech.bridge.stack.NbtCompat.nbtOps(level.registryAccess()), text)
                            .result()
                            .orElseThrow(() -> new IllegalStateException("Cannot encode generated road sign")));
            gregtech.bridge.stack.NbtCompat.loadBlockEntityWithComponents(sign, tag, level.registryAccess());
            sign.setChanged();
        }
    }

    @Override
    public void beacon(int x, int y, int z, String primary, String secondary) {
        if (!setBlock(x, y, z, OriginSupport.Blocks.beacon, 0, 2)) return;
        if (level.getBlockEntity(new BlockPos(x, y, z)) instanceof BeaconBlockEntity beacon) {
            CompoundTag tag = gregtech.bridge.stack.NbtCompat.saveWithoutMetadata(beacon, level.registryAccess());
            gregtech.bridge.effect.MobEffectCompat.writeBeaconEffects(tag, primary, secondary);
            gregtech.bridge.stack.NbtCompat.loadBlockEntityWithComponents(beacon, tag, level.registryAccess());
            beacon.setChanged();
        }
    }

    @Override
    public void clearNonPlayerEntities(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        AABB box = new AABB(
                Math.max(minX, chunk.getMinBlockX()),
                minY,
                Math.max(minZ, chunk.getMinBlockZ()),
                Math.min(maxX, chunk.getMinBlockX() + 16),
                maxY,
                Math.min(maxZ, chunk.getMinBlockZ() + 16));
        onServer(() -> level.getLevel()
                .getEntitiesOfClass(LivingEntity.class, box, entity -> !(entity instanceof Player))
                .forEach(LivingEntity::discard));
    }

    @Override
    public int maxY() {
        return level.getMaxBuildHeight();
    }

    @Override
    public void biome(OriginWorld.Chunk planChunk, String name) {
        var key = net.minecraft.resources.ResourceKey.create(
                net.minecraft.core.registries.Registries.BIOME, id("minecraft:" + name));
        var biome = level.registryAccess()
                .registryOrThrow(net.minecraft.core.registries.Registries.BIOME)
                .getHolderOrThrow(key);
        level.getChunk(chunk.x, chunk.z)
                .fillBiomesFromNoise(
                        (x, y, z, sampler) -> biome,
                        level.getLevel().getChunkSource().randomState().sampler());
    }

    @Override
    public void tree(int x, int y, int z, int wood, int treeHeight, java.util.Random random) {
        var log = switch (wood) {
            case 1 -> Blocks.SPRUCE_LOG;
            case 2 -> Blocks.BIRCH_LOG;
            case 3 -> Blocks.JUNGLE_LOG;
            default -> Blocks.OAK_LOG;
        };
        var leaves = switch (wood) {
            case 1 -> Blocks.SPRUCE_LEAVES;
            case 2 -> Blocks.BIRCH_LEAVES;
            case 3 -> Blocks.JUNGLE_LEAVES;
            default -> Blocks.OAK_LEAVES;
        };
        for (int yy = y + treeHeight - 3; yy <= y + treeHeight; yy++) {
            int offset = yy - (y + treeHeight), radius = 1 - offset / 2;
            for (int xx = x - radius; xx <= x + radius; xx++)
                for (int zz = z - radius; zz <= z + radius; zz++) {
                    if (Math.abs(xx - x) == radius
                            && Math.abs(zz - z) == radius
                            && (random.nextInt(2) == 0 || offset == 0)) continue;
                    if (canWrite(xx, yy, zz)) level.setBlock(new BlockPos(xx, yy, zz), leaves.defaultBlockState(), 2);
                }
        }
        for (int yy = y; yy < y + treeHeight; yy++)
            if (canWrite(x, yy, z)) level.setBlock(new BlockPos(x, yy, z), log.defaultBlockState(), 2);
    }

    @Override
    public void litter(int x, int y, int z, int legacyId, boolean flint) {
        if (!canWrite(x, y, z)) return;
        var pos = new BlockPos(x, y, z);
        if (legacyId == 32756)
            level.setBlock(pos, gregtech.content.registry.GTBlocks.TWIGS.get().defaultBlockState(), 2);
        else
            gregtech.content.worldgen.GTRockPlacement.place(
                    level, pos, flint ? null : "Stone", flint ? "minecraft:flint" : null, false);
    }

    @Override
    public void tile(int x, int y, int z, int legacyId, String data) {
        NativeOriginFacilities.place(this, level, x, y, z, legacyId, data);
    }

    @Override
    public void drain(int x, int y, int z, int side) {
        if (!canWrite(x, y, z)) return;
        if (level.getBlockEntity(new BlockPos(x, y, z)) instanceof gregtech.content.cover.PanelCoverHost host)
            host.attachCover(
                    Direction.from3DDataValue(side),
                    new net.minecraft.world.item.ItemStack(BuiltInRegistries.ITEM.get(id("gt6ce:drain"))));
    }
}
