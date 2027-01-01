package gregtech.content.registry;

import static gregtech.engine.mod.GregTechIdentity.REGISTRY_NAMESPACE;

import gregtech.content.block.energy.CreativeEnergyBlock;
import gregtech.content.block.energy.CreativeEnergyBlockItem;
import gregtech.engine.energy.CreativeEnergySpec;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

/** Registration catalog for the 9 GT6CE Creative Infinite Energy Producers. */
public final class GTCreativeEnergy {
    private static final Map<CreativeEnergySpec, RegisteredBlock<CreativeEnergyBlock>> BY_SPEC =
            new EnumMap<>(CreativeEnergySpec.class);

    private GTCreativeEnergy() {}

    public static void registerAll(ContentRegistrar registrar) {
        for (CreativeEnergySpec spec : CreativeEnergySpec.values()) {
            RegisteredBlock<CreativeEnergyBlock> holder = registrar.block(
                    REGISTRY_NAMESPACE,
                    spec.id(),
                    () -> new CreativeEnergyBlock(spec, CreativeEnergyBlock.defaultProperties(spec)),
                    block -> new CreativeEnergyBlockItem(block, new Item.Properties().stacksTo(64)));
            BY_SPEC.put(spec, holder);
        }
    }

    public static RegisteredBlock<CreativeEnergyBlock> get(CreativeEnergySpec spec) {
        return BY_SPEC.get(spec);
    }

    public static Collection<RegisteredBlock<CreativeEnergyBlock>> all() {
        return Collections.unmodifiableCollection(BY_SPEC.values());
    }

    public static Block[] allBlocks() {
        return BY_SPEC.values().stream().map(RegisteredBlock::get).toArray(Block[]::new);
    }
}
