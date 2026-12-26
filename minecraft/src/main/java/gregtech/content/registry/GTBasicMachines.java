package gregtech.content.registry;

import gregtech.content.block.machine.BasicMachineBlock;
import gregtech.content.block.machine.BasicMachineItem;
import gregtech.content.block.machine.MultiblockControllerBlock;
import gregtech.content.blockentity.machine.BasicMachineBlockEntity;
import gregtech.content.machine.BasicMachineDefinitions;
import gregtech.content.multiblock.ControllerDeclarations;
import gregtech.engine.machine.BasicMachineSpec;
import gregtech.engine.machine.MachineControllerKind;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;

/** Shared registration for the original basic machines and their addon extensions. */
public final class GTBasicMachines {
    private GTBasicMachines() {}

    private static final List<RegisteredBlock<BasicMachineBlock>> ALL = new ArrayList<>();
    private static final List<RegisteredBlockEntity<BasicMachineBlockEntity>> TYPES = new ArrayList<>();

    public static List<RegisteredBlock<BasicMachineBlock>> all() {
        return List.copyOf(ALL);
    }

    public static List<RegisteredBlockEntity<BasicMachineBlockEntity>> types() {
        return List.copyOf(TYPES);
    }

    public static void registerAll(ContentRegistrar registrar) {
        for (BasicMachineSpec spec : BasicMachineDefinitions.specifications()) {
            var definition = ControllerDeclarations.recipe(spec);
            RegisteredBlock<BasicMachineBlock> block = MultiblockRegistration.register(
                    definition.<BasicMachineBlock>declare(
                            spec.namespace(),
                            spec.id(),
                            () -> spec.controllerKind() == MachineControllerKind.DISTILLATION
                                    ? new MultiblockControllerBlock(definition, properties(spec))
                                    : new BasicMachineBlock(definition, properties(spec))),
                    (path, factory) -> registrar.block(
                            spec.namespace(),
                            path,
                            factory,
                            bare -> new BasicMachineItem(bare, new Item.Properties().stacksTo(16))));
            ALL.add(block);
            var type = registrar.<BasicMachineBlockEntity>blockEntity(
                    spec.namespace(), definition.entityId().getPath(), () -> {
                        var registeredBlock = block.get();
                        var built = BlockEntityType.Builder.of(registeredBlock::newBlockEntity, registeredBlock)
                                .build(null);
                        registeredBlock.setBeTypeSupplier(() -> built);
                        return built;
                    });
            TYPES.add(type);
        }
        FuelGeneratorRegistration.register(registrar);
    }

    private static BlockBehaviour.Properties properties(BasicMachineSpec spec) {
        return BlockBehaviour.Properties.of()
                .mapColor(MapColor.METAL)
                .strength(spec.hardness(), spec.blastResistance())
                .requiresCorrectToolForDrops();
    }
}
