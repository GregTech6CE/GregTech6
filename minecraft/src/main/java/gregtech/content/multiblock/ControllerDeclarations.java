package gregtech.content.multiblock;

import static gregtech.engine.mod.GregTechIdentity.REGISTRY_NAMESPACE;

import gregtech.content.blockentity.machine.*;
import gregtech.engine.addon.AddonMachines;
import gregtech.engine.machine.BasicMachineSpec;
import gregtech.engine.multiblock.ControllerBinding;
import gregtech.engine.multiblock.tracking.*;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Controller families bind their entity type and structure here; loaders only register the declaration. */
public final class ControllerDeclarations {
    private ControllerDeclarations() {}

    public static final ControllerBinding<CokeOvenControllerBlockEntity> COKE_OVEN = binding(
            REGISTRY_NAMESPACE,
            "coke_oven",
            "cokeoven",
            CokeOvenControllerBlockEntity.class,
            CokeOvenControllerBlockEntity::createStructureDefinition,
            () -> cells(OriginalCokeOvenRules.cells()));
    public static final ControllerBinding<CryoDistillationControllerBlockEntity> CRYO_DISTILLATION = binding(
            REGISTRY_NAMESPACE,
            "cryo_distillation",
            "cryodistillationtower",
            CryoDistillationControllerBlockEntity.class,
            CryoDistillationControllerBlockEntity::createStructureDefinition,
            ControllerDeclarations::distillation);
    public static final ControllerBinding<LargeHeatExchangerControllerBlockEntity> HEAT_EXCHANGER = fixed(
            "large_heat_exchanger",
            "heatexchanger",
            LargeHeatExchangerControllerBlockEntity.class,
            LargeHeatExchangerControllerBlockEntity::createStructureDefinition);
    public static final ControllerBinding<LogisticsCoreControllerBlockEntity> LOGISTICS = fixed(
            "logistics_core",
            "logisticscore",
            LogisticsCoreControllerBlockEntity.class,
            LogisticsCoreControllerBlockEntity::createStructureDefinition);
    public static final ControllerBinding<MultiblockTankControllerBlockEntity> TANK = fixed(
            "multiblock_tank",
            "tank",
            MultiblockTankControllerBlockEntity.class,
            MultiblockTankControllerBlockEntity::createStructureDefinition);
    public static final ControllerBinding<OriginalLargeBoilerControllerBlockEntity> BOILER = fixed(
            "original_large_boiler",
            "largeboiler",
            OriginalLargeBoilerControllerBlockEntity.class,
            OriginalLargeBoilerControllerBlockEntity::createStructureDefinition);
    public static final ControllerBinding<LargeTurbineControllerBlockEntity> STEAM_TURBINE = fixed(
            "large_turbine",
            "largeturbine",
            LargeTurbineControllerBlockEntity.class,
            LargeTurbineControllerBlockEntity::createStructureDefinition);
    public static final ControllerBinding<LargeDynamoControllerBlockEntity> DYNAMO = fixed(
            "large_dynamo",
            "largedynamo",
            LargeDynamoControllerBlockEntity.class,
            LargeDynamoControllerBlockEntity::createStructureDefinition);
    public static final ControllerBinding<LargeGasTurbineControllerBlockEntity> GAS_TURBINE = fixed(
            "large_gas_turbine",
            "largegasturbine",
            LargeGasTurbineControllerBlockEntity.class,
            LargeGasTurbineControllerBlockEntity::createStructureDefinition);
    public static final ControllerBinding<LargeCrucibleControllerBlockEntity> CRUCIBLE = fixed(
            "large_crucible",
            "largecrucible",
            LargeCrucibleControllerBlockEntity.class,
            LargeCrucibleControllerBlockEntity::createStructureDefinition);
    public static final ControllerBinding<VonDaGraaggControllerBlockEntity> VAN_DE_GRAAFF = fixed(
            "von_da_graagg",
            "vondagraagg",
            VonDaGraaggControllerBlockEntity.class,
            VonDaGraaggControllerBlockEntity::createStructureDefinition);
    public static final ControllerBinding<LightningRodControllerBlockEntity> LIGHTNING = fixed(
            "lightning_rod",
            "lightningrod",
            LightningRodControllerBlockEntity.class,
            LightningRodControllerBlockEntity::createStructureDefinition);
    public static final ControllerBinding<BedrockDrillControllerBlockEntity> DRILL = fixed(
            "bedrock_drill",
            "bedrockdrill",
            BedrockDrillControllerBlockEntity.class,
            BedrockDrillControllerBlockEntity::createStructureDefinition);

    private static LargeMachineLayouts.Layout cells(List<SharedLargeMachineLayouts.Cell> cells) {
        return new LargeMachineLayouts.Layout(LargeMachineLayouts.fromShared(cells), List.of());
    }

    private static LargeMachineLayouts.Layout distillation() {
        return cells(SharedDistillationTowerStructure.CELLS);
    }

    private static <E extends BlockEntity & TrackedMultiblock> ControllerBinding<E> binding(
            String namespace,
            String entity,
            String name,
            Class<E> type,
            Function<E, StructureDefinition.Declarative> factory,
            Supplier<LargeMachineLayouts.Layout> layout) {
        return new ControllerBinding<>(
                name, ResourceLocation.fromNamespaceAndPath(namespace, entity), type, factory, layout);
    }

    private static <E extends BlockEntity & TrackedMultiblock> ControllerBinding<E> fixed(
            String entity, String name, Class<E> type, Function<E, StructureDefinition.Declarative> factory) {
        return binding(REGISTRY_NAMESPACE, entity, name, type, factory, null);
    }

    public static MachineDefinition<BasicMachineSpec, ? extends BasicMachineBlockEntity> recipe(BasicMachineSpec spec) {
        String namespace = spec.namespace(), path = spec.id(), entity = "be_" + path;
        boolean builtIn = REGISTRY_NAMESPACE.equals(namespace);
        if (builtIn && spec.machineName().equals("fusionreactor"))
            return MachineDefinition.multiblock(
                    spec,
                    binding(
                            namespace,
                            entity,
                            "fusionreactor",
                            FusionReactorControllerBlockEntity.class,
                            FusionReactorControllerBlockEntity::createStructureDefinition,
                            () -> FusionStructure.LAYOUT),
                    FusionReactorControllerBlockEntity::new);
        if (builtIn && spec.machineName().equals("implosioncompressor"))
            return MachineDefinition.multiblock(
                    spec,
                    binding(
                            namespace,
                            entity,
                            "implosioncompressor",
                            ImplosionCompressorControllerBlockEntity.class,
                            ImplosionCompressorControllerBlockEntity::createStructureDefinition,
                            null),
                    ImplosionCompressorControllerBlockEntity::new);
        return switch (spec.controllerKind()) {
            case DISTILLATION ->
                MachineDefinition.multiblock(
                        spec,
                        binding(
                                namespace,
                                entity,
                                "distillationtower",
                                DistillationTowerControllerBlockEntity.class,
                                DistillationTowerControllerBlockEntity::createStructureDefinition,
                                ControllerDeclarations::distillation),
                        DistillationTowerControllerBlockEntity::new);
            case MATTER ->
                MachineDefinition.multiblock(
                        spec,
                        binding(
                                namespace,
                                entity,
                                "largemassfab",
                                MatterFabricatorBlockEntity.class,
                                MatterFabricatorBlockEntity::createStructureDefinition,
                                () -> LargeMachineLayouts.layout("largemassfab")),
                        MatterFabricatorBlockEntity::new);
            case LARGE_RECIPE -> {
                String name = builtIn
                        ? RecipeControllerFamilies.requireStructure(spec.machineName())
                        : requiredAddonStructure(namespace, path);
                yield MachineDefinition.multiblock(
                        spec,
                        binding(
                                namespace,
                                entity,
                                name,
                                LargeRecipeMachineBlockEntity.class,
                                LargeRecipeMachineBlockEntity::createLayoutDefinition,
                                () -> LargeMachineLayouts.layout(name)),
                        LargeRecipeMachineBlockEntity::new);
            }
            case BASIC ->
                MachineDefinition.single(
                        spec,
                        ResourceLocation.fromNamespaceAndPath(namespace, entity),
                        BasicMachineBlockEntity.class,
                        BasicMachineBlockEntity::new);
            case COMPACT_MATTER ->
                MachineDefinition.single(
                        spec,
                        ResourceLocation.fromNamespaceAndPath(namespace, entity),
                        CompactMatterFabricatorBlockEntity.class,
                        CompactMatterFabricatorBlockEntity::new);
        };
    }

    public static MachineDefinition<AddonMachines.AcceptedFuel, ? extends FuelGeneratorBlockEntity> fuel(
            AddonMachines.AcceptedFuel accepted) {
        String namespace = accepted.addonId(),
                path = accepted.declaration().casing().id();
        String entity = "be_" + path.replace('/', '_');
        if (!accepted.declaration().multi())
            return MachineDefinition.single(
                    accepted,
                    ResourceLocation.fromNamespaceAndPath(namespace, entity),
                    FuelGeneratorBlockEntity.class,
                    FuelGeneratorBlockEntity::new);
        String name = requiredAddonStructure(namespace, path);
        return MachineDefinition.multiblock(
                accepted,
                binding(
                        namespace,
                        entity,
                        name,
                        FuelTurbineBlockEntity.class,
                        FuelTurbineBlockEntity::createStructureDefinition,
                        () -> LargeMachineLayouts.layout(name)),
                FuelTurbineBlockEntity::new);
    }

    private static String requiredAddonStructure(String namespace, String path) {
        String name = AddonMachines.structureName(namespace, path);
        if (name == null)
            throw new IllegalStateException("Multiblock has no explicit structure binding: " + namespace + ":" + path);
        return name;
    }
}
