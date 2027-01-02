package gregtech.content.data;

import gregtech.api.material.*;
import gregtech.content.block.OreBlock;
import gregtech.content.block.OreHostStone;
import gregtech.engine.material.ItemMaterialForms;
import gregtech.engine.prefix.BlockMaterialPrefix;
import java.util.Optional;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/** Resolves mining hardness, blast resistance, and harvest tiers for GT ore blocks. */
public final class OreHostPhysics {
    private OreHostPhysics() {}

    public static Optional<SourceOreHostPhysics.Params> params(BlockState state) {
        if (state == null || !(state.getBlock() instanceof OreBlock block)) return Optional.empty();
        var prefix = block.prefix();
        if (prefix != BlockMaterialPrefix.ore && prefix != BlockMaterialPrefix.oreSmall) return Optional.empty();
        var material = block.material().resolve();
        if (!material.isValid() || material.has(MaterialProperty.EXPLOSIVE)) return Optional.empty();

        var mode = prefix == BlockMaterialPrefix.oreSmall
                ? SourceOreHostPhysics.Mode.SMALL
                : SourceOreHostPhysics.Mode.NORMAL;
        return SourceOreHostPhysics.lookup(OreBlock.stoneOf(state).id(), mode, material.getToolQuality());
    }

    public static Optional<SourceOreHostPhysics.Params> itemParams(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return Optional.empty();
        var form = ItemMaterialForms.formOf(stack);
        if (form == null) return Optional.empty();
        var mode = switch (form.name()) {
            case "ore" -> SourceOreHostPhysics.Mode.NORMAL;
            case "oreSmall" -> SourceOreHostPhysics.Mode.SMALL;
            default -> null;
        };
        if (mode == null) return Optional.empty();
        var material = form.material().resolve();
        if (!material.isValid() || material.has(MaterialProperty.EXPLOSIVE)) return Optional.empty();
        var host = OreHostStone.find(form.hostId());
        return host == null
                ? Optional.empty()
                : SourceOreHostPhysics.lookup(host.id(), mode, material.getToolQuality());
    }
}
