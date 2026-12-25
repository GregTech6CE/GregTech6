package gregtech.content.multiblock;

import gregtech.bridge.platform.Mc;
import gregtech.content.block.OreBlock;
import gregtech.engine.addon.AddonMachines;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.slf4j.Logger;

/** Block ids and tags named by addon layouts. Ids are resolved once registries exist. */
public final class PlainStructureBlocks {
    private static final Logger LOGGER = Mc.logger();
    private static volatile Map<String, Block> resolved = Map.of();
    private static final Set<String> EMPTY_TAG_WARNINGS = new HashSet<>();

    private PlainStructureBlocks() {}

    /** Fails startup when a declared block id is not registered. Tags wait until a structure check. */
    public static void resolve() {
        if (!AddonMachines.installed()) return;
        AddonMachines.requireKnownBlocks(name -> Mc.hasBlock(location(name)));
        var next = new HashMap<String, Block>();
        for (AddonMachines.PlainBlock block : AddonMachines.plainBlocks()) {
            if (block.name().startsWith("#")) continue;
            next.put(block.name(), Mc.block(location(block.name())));
        }
        resolved = Map.copyOf(next);
    }

    public static boolean matches(Level level, BlockPos pos, String plain, BlockState state) {
        if (plain.equals(SpecialStructures.BEDROCK_FLOOR)) return OreBlock.isBedrockFloor(state);
        if (plain.startsWith(SpecialStructures.FIXED_BLOCK)) {
            var id = location(plain.substring(SpecialStructures.FIXED_BLOCK.length()));
            return Mc.hasBlock(id) && state.is(Mc.block(id));
        }
        if (plain.equals("anyopaque")) return state.isSolidRender(level, pos);
        if (plain.startsWith("anyfluid")) {
            var fluid = state.getFluidState();
            if (fluid.isEmpty()) return false;
            int hash = plain.indexOf('#');
            if (hash < 0) return true;
            return fluid.is(TagKey.create(Registries.FLUID, location(plain.substring(hash + 1))));
        }
        if (plain.startsWith("#")) {
            TagKey<Block> tag = TagKey.create(Registries.BLOCK, location(plain.substring(1)));
            var registry = level.registryAccess().registryOrThrow(Registries.BLOCK);
            var holders = registry.getTag(tag);
            if (holders.isEmpty() || holders.get().size() == 0) {
                if (!level.isClientSide() && EMPTY_TAG_WARNINGS.add(plain))
                    LOGGER.warn("Structure tag {} has no blocks, so that cell cannot form", plain);
                return false;
            }
            return state.is(tag);
        }
        Block expected = resolved.get(plain);
        return expected != null && state.getBlock() == expected;
    }

    /**
     * The one concrete block a builder may place for this id, or {@code null} for cells that name
     * terrain, fluids or a tag rather than a single block. A {@code fixedblock#} cell resolves through
     * the block registry; addon ids resolve through {@link #resolve()}.
     */
    public static Block placeable(String plain) {
        if (plain.equals(SpecialStructures.BEDROCK_FLOOR)
                || plain.equals("anyopaque")
                || plain.startsWith("anyfluid")
                || plain.startsWith("#")) return null;
        if (plain.startsWith(SpecialStructures.FIXED_BLOCK)) {
            var id = location(plain.substring(SpecialStructures.FIXED_BLOCK.length()));
            return Mc.hasBlock(id) ? Mc.block(id) : null;
        }
        return resolved.get(plain);
    }

    /** The block shown in a structure preview. An empty tag uses a barrier until its members arrive. */
    public static Block preview(String plain) {
        if (plain.equals("anyopaque")) return Blocks.STONE;
        if (plain.startsWith("anyfluid")) return Blocks.WATER;
        if (plain.equals(SpecialStructures.BEDROCK_FLOOR)) return Blocks.BEDROCK;
        if (plain.startsWith(SpecialStructures.FIXED_BLOCK)) {
            Block fixed = placeable(plain);
            return fixed == null ? Blocks.BARRIER : fixed;
        }
        if (!plain.startsWith("#")) {
            Block block = resolved.get(plain);
            return block == null ? Blocks.BARRIER : block;
        }
        var holders = BuiltInRegistries.BLOCK.getTag(TagKey.create(Registries.BLOCK, location(plain.substring(1))));
        if (holders.isEmpty() || holders.get().size() == 0) return Blocks.BARRIER;
        Block chosen = null;
        String chosenId = null;
        for (Holder<Block> holder : holders.get()) {
            ResourceLocation id = Mc.blockId(holder.value());
            if (id == null) continue;
            String text = id.toString();
            if (chosenId == null || text.compareTo(chosenId) < 0) {
                chosenId = text;
                chosen = holder.value();
            }
        }
        return chosen == null ? Blocks.BARRIER : chosen;
    }

    private static ResourceLocation location(String value) {
        int colon = value.indexOf(':');
        return ResourceLocation.fromNamespaceAndPath(value.substring(0, colon), value.substring(colon + 1));
    }
}
