package gregtech.content.block;

import gregtech.api.material.GTMaterial;
import gregtech.bridge.block.GTFallingBlock;
import gregtech.engine.material.GTMaterialRegistry;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;

/** GT6 {@code BlockSands}: three falling black sands that keep their block when mined. */
public final class BlackSandBlock extends GTFallingBlock {
    public record Spec(String material, int dustColor) {}

    private static final Map<String, Spec> SPECS = BlackSandDefinitions.SPECS.entrySet().stream()
            .collect(java.util.stream.Collectors.toUnmodifiableMap(
                    Map.Entry::getKey,
                    e -> new Spec(e.getValue().material(), e.getValue().dustColor())));

    public static Spec spec(String iconName) {
        return SPECS.get(iconName);
    }

    private final Spec spec;

    public BlackSandBlock(Properties properties, Spec spec) {
        super(properties);
        this.spec = spec;
    }

    @Override
    public int getDustColor(BlockState state, BlockGetter level, BlockPos pos) {
        return spec.dustColor();
    }

    public GTMaterial material() {
        return GTMaterialRegistry.get(spec.material());
    }

    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder builder) {
        return List.of(new ItemStack(this));
    }

    @Override
    public float getExplosionResistance(
            BlockState state, BlockGetter level, BlockPos pos, net.minecraft.world.level.Explosion explosion) {
        return net.minecraft.world.level.block.Blocks.SAND.getExplosionResistance();
    }
}
