package gregtech.content.registry;

import static gregtech.engine.mod.GregTechIdentity.REGISTRY_NAMESPACE;

import gregtech.api.machine.*;
import gregtech.bridge.item.TooltipItem;
import gregtech.content.block.machine.EngineBlock;
import gregtech.content.blockentity.machine.*;
import gregtech.content.energy.EngineCatalog;
import gregtech.content.multiblock.MachineDefinition;
import gregtech.engine.machine.*;
import java.util.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;

public final class GTEngines {
    private GTEngines() {}

    private static final List<RegisteredBlock<EngineBlock>> ALL = new ArrayList<>();

    public static List<RegisteredBlock<EngineBlock>> all() {
        return List.copyOf(ALL);
    }

    public static void registerAll(ContentRegistrar registrar) {
        for (EngineSpec spec : EngineCatalog.all()) {
            MachineSpec itemSpec = new MachineSpec(
                    spec.id(),
                    spec.materialName(),
                    spec.tintRgb(),
                    10000,
                    spec.outputRate(),
                    "engines/" + spec.type().textureFolder(),
                    spec.hardness(),
                    spec.blastResistance());
            boolean wood = spec instanceof RotationEngineSpec rotation
                    && rotation.material() == gregtech.content.material.generated.WoodMaterials.WoodTreated;
            var definition = definition(spec);
            var block = registrar.block(
                    REGISTRY_NAMESPACE,
                    itemSpec.id(),
                    () -> {
                        var props = BlockBehaviour.Properties.of()
                                .mapColor(wood ? MapColor.WOOD : MapColor.METAL)
                                .strength(itemSpec.hardness(), itemSpec.blastResistance())
                                .requiresCorrectToolForDrops();
                        if (wood) props.sound(SoundType.WOOD);
                        return spec.type() == EngineType.ROTATION || spec.type() == EngineType.DIESEL
                                ? new EngineBlock(definition, itemSpec, props)
                                : new gregtech.content.block.machine.WaterloggedEngineBlock(
                                        definition, itemSpec, props);
                    },
                    bare -> new EngineItem(bare, new net.minecraft.world.item.Item.Properties().stacksTo(16)));
            ALL.add(block);
            registrar.blockEntity(REGISTRY_NAMESPACE, definition.entityId().getPath(), () -> {
                var engine = block.get();
                var type = BlockEntityType.Builder.of(engine::newBlockEntity, engine)
                        .build(null);
                engine.setBeTypeSupplier(() -> type);
                return type;
            });
        }
    }

    private static MachineDefinition<? extends EngineSpec, ? extends EngineBaseBlockEntity> definition(
            EngineSpec spec) {
        var id = ResourceLocation.fromNamespaceAndPath(REGISTRY_NAMESPACE, "be_" + spec.id());
        return switch (spec.type()) {
            case ELECTRIC ->
                MachineDefinition.single(
                        (ElectricEngineSpec) spec, id, PistonEngineBlockEntity.class, PistonEngineBlockEntity::new);
            case FLUX ->
                MachineDefinition.single(
                        (FluxEngineSpec) spec, id, PistonEngineBlockEntity.class, PistonEngineBlockEntity::new);
            case STEAM ->
                MachineDefinition.single(
                        (SteamEngineData) spec,
                        id,
                        KineticSteamEngineBlockEntity.class,
                        KineticSteamEngineBlockEntity::new);
            case ROTATION ->
                MachineDefinition.single(
                        (RotationEngineSpec) spec,
                        id,
                        KineticRotationEngineBlockEntity.class,
                        KineticRotationEngineBlockEntity::new);
            case DIESEL ->
                MachineDefinition.single(
                        (DieselEngineSpec) spec,
                        id,
                        KineticDieselEngineBlockEntity.class,
                        KineticDieselEngineBlockEntity::new);
        };
    }

    private static final class EngineItem extends BlockItem implements TooltipItem {
        EngineItem(EngineBlock block, Properties p) {
            super(block, p);
        }

        @Override
        public void appendTooltip(
                net.minecraft.world.item.ItemStack stack,
                @javax.annotation.Nullable net.minecraft.world.level.Level level,
                List<net.minecraft.network.chat.Component> lines,
                net.minecraft.world.item.TooltipFlag flag) {
            gregtech.client.EngineTooltips.appendEngine((EngineBlock) getBlock(), lines);
        }
    }
}
