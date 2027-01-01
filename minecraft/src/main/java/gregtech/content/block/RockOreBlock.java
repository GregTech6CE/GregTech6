package gregtech.content.block;

import gregtech.api.material.GTMaterial;
import gregtech.content.worldgen.OreHarvest;
import gregtech.engine.material.GTMaterialRegistry;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;

/** The nine GT6 {@code BlockRockOres} variants generated as overworld layers and Nether quartz. */
public final class RockOreBlock extends IconSetBlock implements DenseOreBlock, BlockDrops.Dynamic {
    public record Spec(String material, int harvestLevel, float hardnessMultiplier, boolean flammable) {}

    private static final Map<String, Spec> SPECS = SpecialOreDefinitions.rocks().entrySet().stream()
            .collect(java.util.stream.Collectors.toUnmodifiableMap(
                    Map.Entry::getKey,
                    e -> new Spec(
                            e.getValue().material(),
                            e.getValue().harvestLevel(),
                            e.getValue().hardnessMultiplier(),
                            e.getValue().flammable())));

    public static Spec spec(String iconName) {
        return SPECS.get(iconName);
    }

    private final Spec spec;

    public RockOreBlock(Properties properties, String iconName, Spec spec) {
        super(properties, iconName);
        this.spec = spec;
    }

    public Spec oreSpec() {
        return spec;
    }

    public GTMaterial material() {
        return GTMaterialRegistry.get(spec.material());
    }

    /** GT6 drops two raw ores, or 2..(2N+3) with Fortune N. Silk Touch keeps the block. */
    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder builder) {
        return super.getDrops(state, withBlockDrops(builder, out -> {
            var raw = OreHarvest.denseDrop(state, material(), builder);
            if (!raw.isEmpty()) out.accept(raw);
        }));
    }

    /** GT6 rock ores have a one-in-eight chance to grant one XP. */
    @Override
    protected int onGetExpDrop(
            BlockState state,
            LevelReader level,
            RandomSource random,
            BlockPos pos,
            int fortuneLevel,
            int silkTouchLevel) {
        return silkTouchLevel == 0 && random.nextInt(8) == 0 ? 1 : 0;
    }

    @Override
    public int getFlammability(BlockState state, BlockGetter level, BlockPos pos, net.minecraft.core.Direction face) {
        return spec.flammable() ? 30 : 0;
    }

    @Override
    public int getFireSpreadSpeed(
            BlockState state, BlockGetter level, BlockPos pos, net.minecraft.core.Direction face) {
        return 0;
    }

    @Override
    public float getExplosionResistance(
            BlockState state, BlockGetter level, BlockPos pos, net.minecraft.world.level.Explosion explosion) {
        return net.minecraft.world.level.block.Blocks.STONE.getExplosionResistance();
    }
}
