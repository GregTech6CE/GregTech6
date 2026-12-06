package gregtech.content.block;

import gregtech.api.material.GTMaterial;
import gregtech.content.worldgen.OreHarvest;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.MaterialPresentation;
import gregtech.engine.mod.GregTechIdentity;
import gregtech.engine.prefix.BlockMaterialPrefix;
import gregtech.engine.stack.StackData;
import java.util.Collections;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.HitResult;
import org.jetbrains.annotations.Nullable;

/**
 * Ore blocks (plain and small variants) that are always breakable and droppable
 * regardless of block tag membership. Mining speed still respects the tool quality.
 *
 * <p>The background ("host") rock an ore generated in lives in the {@link #STONE} block
 * <em>state</em> property, so one registered ore block per material still renders with any stone
 * background (GT6 had one block per stone variant instead). The state replaces the per-ore block
 * entity: that was ~497 entities per chunk and 1.8M in a 3.6k-chunk session (~0.3–0.5 GB), so the
 * port creates none.
 *
 * <p>Drops and pick-block carry the host rock on the item ({@code BlockStateTag} / {@code BLOCK_STATE};
 * {@link #stoneOfStack} still reads legacy {@code BlockEntityTag}) and {@link #getStateForPlacement}
 * puts it back on placement.
 *
 * <p><b>No block entity, on purpose — this class deliberately does not implement
 * {@code net.minecraft.world.level.block.EntityBlock}</b>, which is what {@code Block#hasBlockEntity()}
 * reports:
 * <ul>
 *   <li>worldgen writes a {@code DUMMY} placeholder tag for every block whose state has a block entity
 *       (vanilla {@code WorldGenRegion}), so an {@code EntityBlock} ore would carry one per
 *       placed block, and promoting it through a {@code newBlockEntity} that returns {@code null} logs
 *       {@code "Tried to load a block entity … but failed"} for each of them;</li>
 *   <li>{@code Level#getBlockEntity(BlockPos)} asks for an <em>immediate</em> creation
 *       ({@code LevelChunk}), so any block with {@code hasBlockEntity()} grows a fresh entity on
 *       the first lookup — exactly what the block-state property removes.</li>
 * </ul>
 *
 * <p>Worlds generated with the older block-entity format are still handled: the {@code gt6ce:ore} block-entity type stays
 * registered on 1.20.1, so the chunk loader creates the entity from its saved tag, sets its level
 * ({@code LevelChunk}) and calls {@code OreBlockEntity#onLoad()}, which folds the stone into this
 * block's {@link #STONE} property before the entity is dropped — {@code LevelChunk#setBlockEntity}
 * refuses to store it because the ore state no longer accepts a block entity.
 */
public class OreBlock extends Block implements MaterialBlockLike {
    /** The host rock of this ore — {@link OreHostStone#STONE} unless worldgen placed it elsewhere. */
    public static final EnumProperty<OreHostStone> STONE = OreHostStone.property();

    private final BlockMaterialPrefix prefix;
    private final GTMaterial material;

    public OreBlock(Properties properties, BlockMaterialPrefix prefix, GTMaterial material) {
        super(properties);
        this.prefix = prefix;
        this.material = material;
        registerDefaultState(defaultBlockState().setValue(STONE, OreHostStone.STONE));
    }

    /** Ore presentation follows the host state, not the shared registered ore block. */
    @Override
    public net.minecraft.world.level.block.SoundType getSoundType(BlockState state, LevelReader level,
            BlockPos pos, @Nullable net.minecraft.world.entity.Entity entity) {
        return switch (stoneOf(state)) {
            case SAND, RED_SAND -> net.minecraft.world.level.block.SoundType.SAND;
            case GRAVEL, MUD -> net.minecraft.world.level.block.SoundType.GRAVEL;
            default -> super.getSoundType(state, level, pos, entity);
        };
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(STONE);
    }

    /** The state of this ore with the given host rock — what the worldgen placement path writes. */
    public BlockState stateFor(OreHostStone stone) {
        return defaultBlockState().setValue(STONE, stone == null ? OreHostStone.STONE : stone);
    }

    /** The host rock of a state; any state that is not an ore block reads as {@link OreHostStone#STONE}. */
    public static OreHostStone stoneOf(@Nullable BlockState state) {
        return state != null && state.hasProperty(STONE) ? state.getValue(STONE) : OreHostStone.STONE;
    }

    /** GT6 bedrock deposits: embedded in bedrock, so unbreakable and dropping nothing. */
    public static boolean isBedrockOre(@Nullable BlockState state) {
        return stoneOf(state).isBedrock();
    }

    public static boolean isBedrockFloor(BlockState state) {
        return state.is(Blocks.BEDROCK) || state.getBlock() instanceof OreBlock && isBedrockOre(state);
    }

    @Override
    public BlockMaterialPrefix prefix() { return prefix; }

    @Override
    public GTMaterial material() { return material; }

    @Override
    public String getDescriptionId() {
        return "block." + GregTechIdentity.REGISTRY_NAMESPACE + "." + prefix.getRegistryName();
    }

    @Override
    public MutableComponent getName() {
        return Component.translatable(getDescriptionId(), MaterialPresentation.name(material));
    }

    /** True for the {@code oreSmall} prefix variant. */
    public boolean isSmall() {
        return "oreSmall".equals(prefix.getName());
    }

    @Override
//? if >=1.21.1 {
    /*public int getExpDrop(BlockState state, net.minecraft.world.level.LevelAccessor level, BlockPos pos,
                          net.minecraft.world.level.block.entity.BlockEntity blockEntity,
                          net.minecraft.world.entity.Entity breaker, ItemStack tool) {
        RandomSource random = level.getRandom();
        boolean silkTouch = OreHarvest.from(level, tool).silkTouch();
*///?} else {
    public int getExpDrop(BlockState state, LevelReader level, RandomSource random, BlockPos pos,
                          int fortuneLevel, int silkTouchLevel) {
        boolean silkTouch = silkTouchLevel > 0;
//?}
        return OreDropPolicy.expDrop(isSmall(), stoneOf(state), silkTouch, random::nextInt);
    }

    /**
     * Copies the host rock onto an item stack via {@code BlockStateTag} / {@code BLOCK_STATE}.
     * Writes no {@code BlockEntityTag} because ore blocks carry no block entity and must stay
     * eligible for material recovery; {@link #stoneOfStack} still reads legacy {@code BlockEntityTag}.
     */
    public static ItemStack withStone(ItemStack stack, @Nullable BlockState state) {
        OreHostStone stone = stoneOf(state);
        if (stone == OreHostStone.STONE) return stack;
        gregtech.engine.stack.BlockStateData.with(stack, STONE.getName(), stone.id());
        return stack;
    }

    /** Normal ore block item carrying the given host rock, or {@link ItemStack#EMPTY} if unregistered. */
    public static ItemStack stackFor(@Nullable GTMaterial material, OreHostStone stone) {
        if (material == null) return ItemStack.EMPTY;
        var registered = gregtech.content.registry.GTBlocks.getObject(
                BlockMaterialPrefix.ore, material.resolve());
        if (registered == null || !registered.isPresent() || !(registered.get() instanceof OreBlock ore))
            return ItemStack.EMPTY;
        return withStone(new ItemStack(ore), ore.stateFor(stone));
    }

    /**
     * Recipe-viewer identity of an ore item: the host rock id written by {@link #withStone}.
     * Keeps sediment-host stacks from sharing uses with plain stone ores.
     */
    public static String viewerSubtype(ItemStack stack) {
        return stoneOfStack(stack).id();
    }

    /** The host rock an ore item carries: {@code BlockStateTag} first, then the legacy {@code BlockEntityTag}. */
    public static OreHostStone stoneOfStack(ItemStack stack) {
        String stone = gregtech.engine.stack.BlockStateData.getProperty(stack, STONE.getName());
        if (stone != null) return OreHostStone.byId(stone);
        CompoundTag data = StackData.read(stack);
        if (data != null) {
            CompoundTag stateTag = data.getCompound("BlockStateTag");
            if (stateTag.contains(STONE.getName())) return OreHostStone.byId(stateTag.getString(STONE.getName()));
            CompoundTag entityTag = data.getCompound("BlockEntityTag");
            if (entityTag.contains("stone")) return OreHostStone.byId(entityTag.getString("stone"));
        }
        return OreHostStone.STONE;
    }

    /** Placing an ore item puts the host rock it carries back into the state. */
    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return stateFor(stoneOfStack(context.getItemInHand()));
    }

    /** Loose sediment ores fall without changing the ore's material or host state. */
    public static boolean falls(BlockState state) {
        return state.getBlock() instanceof OreBlock && stoneOf(state).isSediment();
    }

    /** Use vanilla scheduled falling ticks; solid rock hosts remain anchored. */
    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moving) {
        super.onPlace(state, level, pos, old, moving);
        if (falls(state)) level.scheduleTick(pos, this, 2);
    }

    @Override
    public BlockState updateShape(BlockState state, Direction side, BlockState adjacent,
                                  net.minecraft.world.level.LevelAccessor level, BlockPos pos, BlockPos adjacentPos) {
        if (falls(state)) level.scheduleTick(pos, this, 2);
        return super.updateShape(state, side, adjacent, level, pos, adjacentPos);
    }

    @Override
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (falls(state) && pos.getY() >= level.getMinBuildHeight()
                && FallingBlock.isFree(level.getBlockState(pos.below()))) {
            FallingBlockEntity.fall(level, pos, state);
        }
    }

    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder builder) {
        OreHostStone host = stoneOf(state);
        if (host.isBedrock()) return Collections.emptyList();
        OreHarvest harvest = OreHarvest.from(builder);
        return switch (OreDropPolicy.dropKind(isSmall(), host, harvest.silkTouch())) {
            case NONE -> Collections.emptyList();
            case SMALL_ORE -> {
                var origin = builder.getOptionalParameter(LootContextParams.ORIGIN);
                BlockPos pos = origin == null ? BlockPos.ZERO : BlockPos.containing(origin);
                // GT6 Drops_SmallOre's secondary drop is the host rock's dust, but its argument is not
                // always the rock itself (gravel and sandstone drop stone/sand dust); mud has none.
                String dust = host.smallOreDustMaterial();
                yield SmallOreDrops.drops(
                        material,
                        pos,
                        harvest.fortune(),
                        harvest.silkTouch(),
                        dust == null ? null : GTMaterialRegistry.get(dust));
            }
            case SELF_BLOCK -> Collections.singletonList(withStone(new ItemStack(this), state));
            case RAW_ORE -> {
                var raw = gregtech.content.registry.GTItems.getStack(
                        gregtech.content.data.MaterialPrefix.oreRaw,
                        material,
                        OreDropPolicy.rawOreCount(harvest.fortune(), builder.getLevel().random::nextInt));
                yield raw.isEmpty() ? Collections.emptyList() : Collections.singletonList(raw);
            }
        };
    }

    @Override
    public float getExplosionResistance(BlockState state, BlockGetter level, BlockPos pos,
                                        net.minecraft.world.level.Explosion explosion) {
        if (isBedrockOre(state)) return 3600000.0F;
        var source = gregtech.content.data.OreHostPhysics.params(state);
        return source.isPresent() ? source.get().resistance() : super.getExplosionResistance(state, level, pos, explosion);
    }

    @Override
//? if >=1.21.1 {
    /*public ItemStack getCloneItemStack(BlockState state, HitResult target, net.minecraft.world.level.LevelReader level, BlockPos pos, Player player) {
*///?} else {
    public ItemStack getCloneItemStack(BlockState state, HitResult target, BlockGetter level, BlockPos pos, Player player) {
//?}
        return withStone(new ItemStack(this), state);
    }

    @Override
    public float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        if (isBedrockOre(state)) return 0.0F;
        return super.getDestroyProgress(state, player, level, pos);
    }
}
