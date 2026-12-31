package gregtech.content.transport.fluid;

import static gregtech.engine.fluid.FluidHazard.ACID;
import static gregtech.engine.fluid.FluidHazard.GAS;
import static gregtech.engine.fluid.FluidHazard.MAGIC;
import static gregtech.engine.fluid.FluidHazard.PLASMA;

import gregtech.api.material.GTMaterial;
import gregtech.engine.fluid.FluidHazard;
import gregtech.engine.machine.PipeSpec;
import gregtech.engine.machine.TankSpec;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Shared fluid pipe ratings and ordinary tank definitions, preserving registration order.
 * Pipe ratings originate in GT6; tanks retain the saltnya catalog. Native hosts own
 * inventory, distribution and hazards. A matching rating does not imply matching behavior.
 */
public final class FluidTransportDefinitions {
    private FluidTransportDefinitions() {}

    private record FluidPipeMat(
            String idSuffix,
            GTMaterial material,
            long baseCapacity,
            Set<FluidHazard> protections,
            long maxTemperature,
            int flammability,
            boolean contactDamage) {}

    // GT6 Loader_MultiTileEntities: aContactDamage is independent of the pipe's temperature limit.
    private static final FluidPipeMat[] FLUID_PIPE_MATS = {
        new FluidPipeMat("wood", gregtech.content.material.generated.WoodMaterials.Wood, 50, Set.of(), 340, 150, true),
        new FluidPipeMat(
                "treated_wood",
                gregtech.content.material.generated.WoodMaterials.WoodTreated,
                75,
                Set.of(),
                340,
                150,
                true),
        new FluidPipeMat(
                "plastic",
                gregtech.content.material.generated.CompoundMaterials.Plastic,
                100,
                Set.of(GAS),
                370,
                0,
                true),
        new FluidPipeMat(
                "rubber", gregtech.content.material.generated.CompoundMaterials.Rubber, 100, Set.of(GAS), 350, 0, true),
        new FluidPipeMat(
                "copper", gregtech.content.material.generated.ElementMaterials.Copper, 100, Set.of(GAS), 0, 0, true),
        new FluidPipeMat(
                "aluminium",
                gregtech.content.material.generated.ElementMaterials.Aluminium,
                100,
                Set.of(GAS),
                0,
                0,
                false),
        new FluidPipeMat(
                "tin_alloy",
                gregtech.content.material.generated.CompoundMaterials.TinAlloy,
                125,
                Set.of(GAS),
                0,
                0,
                true),
        new FluidPipeMat(
                "bronze", gregtech.content.material.generated.CompoundMaterials.Bronze, 150, Set.of(GAS), 0, 0, true),
        new FluidPipeMat(
                "invar", gregtech.content.material.generated.CompoundMaterials.Invar, 200, Set.of(GAS), 0, 0, false),
        new FluidPipeMat(
                "steel", gregtech.content.material.generated.CompoundMaterials.Steel, 200, Set.of(GAS), 0, 0, true),
        new FluidPipeMat(
                "galvanized_steel",
                gregtech.content.material.generated.CompoundMaterials.SteelGalvanized,
                250,
                Set.of(GAS),
                0,
                0,
                true),
        new FluidPipeMat(
                "gold", gregtech.content.material.generated.ElementMaterials.Gold, 100, Set.of(GAS, ACID), 0, 0, true),
        new FluidPipeMat(
                "chrome",
                gregtech.content.material.generated.ElementMaterials.Chromium,
                200,
                Set.of(GAS, ACID),
                0,
                0,
                true),
        new FluidPipeMat(
                "stainless_steel",
                gregtech.content.material.generated.CompoundMaterials.StainlessSteel,
                250,
                Set.of(GAS, ACID),
                0,
                0,
                true),
        new FluidPipeMat(
                "vanadium_steel",
                gregtech.content.material.generated.CompoundMaterials.VanadiumSteel,
                400,
                Set.of(GAS, ACID),
                0,
                0,
                true),
        new FluidPipeMat(
                "tungsten_steel",
                gregtech.content.material.generated.CompoundMaterials.Tungstensteel,
                400,
                Set.of(GAS, MAGIC),
                0,
                0,
                true),
        new FluidPipeMat(
                "tungsten_carbide",
                gregtech.content.material.generated.CompoundMaterials.TungstenCarbide,
                450,
                Set.of(GAS, MAGIC),
                0,
                0,
                true),
        new FluidPipeMat(
                "palladium",
                gregtech.content.material.generated.ElementMaterials.Palladium,
                400,
                Set.of(GAS, MAGIC),
                0,
                0,
                true),
        new FluidPipeMat(
                "carbon", gregtech.content.material.generated.ElementMaterials.Carbon, 1000, Set.of(GAS), 0, 0, false),
        new FluidPipeMat(
                "tantalum_hafnium_carbide",
                gregtech.content.material.generated.CompoundMaterials.TantalumHafniumCarbide,
                300,
                Set.of(GAS, MAGIC),
                0,
                0,
                true),
        new FluidPipeMat(
                "titanium",
                gregtech.content.material.generated.ElementMaterials.Titanium,
                300,
                Set.of(GAS),
                0,
                0,
                true),
        new FluidPipeMat(
                "tungsten",
                gregtech.content.material.generated.ElementMaterials.Tungsten,
                350,
                Set.of(GAS, ACID, MAGIC),
                0,
                0,
                true),
        new FluidPipeMat(
                "efrine",
                gregtech.content.material.generated.CompoundMaterials.Efrine,
                250,
                Set.of(GAS, PLASMA, MAGIC),
                0,
                0,
                false),
        new FluidPipeMat(
                "netherite",
                gregtech.content.material.generated.CompoundMaterials.Netherite,
                300,
                Set.of(GAS, ACID, PLASMA, MAGIC),
                0,
                0,
                false),
        new FluidPipeMat(
                "iridium",
                gregtech.content.material.generated.ElementMaterials.Iridium,
                500,
                Set.of(GAS, ACID, MAGIC),
                0,
                0,
                true),
        new FluidPipeMat(
                "ironwood",
                gregtech.content.material.generated.CompoundMaterials.Ironwood,
                200,
                Set.of(GAS, MAGIC),
                0,
                0,
                false),
        new FluidPipeMat(
                "thaumium",
                gregtech.content.material.generated.CompoundMaterials.Thaumium,
                250,
                Set.of(GAS, ACID, MAGIC),
                0,
                0,
                false),
        new FluidPipeMat(
                "manasteel",
                gregtech.content.material.generated.CompoundMaterials.Manasteel,
                250,
                Set.of(GAS, ACID, MAGIC),
                0,
                0,
                false),
        new FluidPipeMat(
                "terrasteel",
                gregtech.content.material.generated.CompoundMaterials.Terrasteel,
                500,
                Set.of(GAS, ACID, MAGIC),
                0,
                0,
                false),
        new FluidPipeMat(
                "gaia_spirit",
                gregtech.content.material.generated.CompoundMaterials.GaiaSpirit,
                1000,
                Set.of(GAS, ACID, PLASMA, MAGIC),
                0,
                0,
                false),
        new FluidPipeMat(
                "adamantium",
                gregtech.content.material.generated.ElementMaterials.Adamantium,
                10000,
                Set.of(GAS, ACID, PLASMA, MAGIC),
                0,
                0,
                false),
    };

    private record WoodDef(String id, GTMaterial material, long capacity, Set<FluidHazard> protections) {}

    private static final WoodDef[] WOODS = {
        new WoodDef(
                "wood_barrel_treated", gregtech.content.material.generated.WoodMaterials.WoodTreated, 16000, Set.of()),
        new WoodDef(
                "wood_barrel_livingwood",
                gregtech.content.material.generated.WoodMaterials.Livingwood,
                16000,
                Set.of(MAGIC)),
        new WoodDef(
                "wood_barrel_dreamwood",
                gregtech.content.material.generated.WoodMaterials.Dreamwood,
                64000,
                Set.of(MAGIC)),
        new WoodDef(
                "wood_barrel_ironwood",
                gregtech.content.material.generated.CompoundMaterials.Ironwood,
                32000,
                Set.of(MAGIC)),
        new WoodDef(
                "wood_barrel_greatwood",
                gregtech.content.material.generated.WoodMaterials.Greatwood,
                16000,
                Set.of(MAGIC)),
        new WoodDef(
                "wood_barrel_silverwood",
                gregtech.content.material.generated.WoodMaterials.Silverwood,
                64000,
                Set.of(MAGIC)),
    };

    private record DrumDef(String id, GTMaterial material, long capacity, Set<FluidHazard> protections) {}

    private static final DrumDef[] DRUMS = {
        new DrumDef("drum_bronze", gregtech.content.material.generated.CompoundMaterials.Bronze, 64000, Set.of(GAS)),
        new DrumDef(
                "drum_efrine",
                gregtech.content.material.generated.CompoundMaterials.Efrine,
                64000,
                Set.of(GAS, ACID, PLASMA, MAGIC)),
        new DrumDef("drum_invar", gregtech.content.material.generated.CompoundMaterials.Invar, 64000, Set.of(GAS)),
        new DrumDef("drum_steel", gregtech.content.material.generated.CompoundMaterials.Steel, 64000, Set.of(GAS)),
        new DrumDef(
                "drum_stainless_steel",
                gregtech.content.material.generated.CompoundMaterials.StainlessSteel,
                64000,
                Set.of(GAS, ACID)),
        new DrumDef(
                "drum_thaumium",
                gregtech.content.material.generated.CompoundMaterials.Thaumium,
                64000,
                Set.of(GAS, ACID, MAGIC)),
        new DrumDef(
                "drum_manasteel",
                gregtech.content.material.generated.CompoundMaterials.Manasteel,
                64000,
                Set.of(GAS, ACID, MAGIC)),
        new DrumDef(
                "drum_titanium",
                gregtech.content.material.generated.ElementMaterials.Titanium,
                128000,
                Set.of(GAS, ACID, PLASMA)),
        new DrumDef(
                "drum_netherite",
                gregtech.content.material.generated.CompoundMaterials.Netherite,
                128000,
                Set.of(GAS, ACID, PLASMA, MAGIC)),
        new DrumDef(
                "drum_tungsten_steel",
                gregtech.content.material.generated.CompoundMaterials.Tungstensteel,
                256000,
                Set.of(GAS, ACID, PLASMA, MAGIC)),
        new DrumDef(
                "drum_tungsten",
                gregtech.content.material.generated.ElementMaterials.Tungsten,
                256000,
                Set.of(GAS, ACID, PLASMA, MAGIC)),
        new DrumDef(
                "drum_tantalum_hafnium_carbide",
                gregtech.content.material.generated.CompoundMaterials.TantalumHafniumCarbide,
                512000,
                Set.of(GAS, ACID, PLASMA, MAGIC)),
        new DrumDef(
                "drum_gaia_spirit",
                gregtech.content.material.generated.CompoundMaterials.GaiaSpirit,
                1024000,
                Set.of(GAS, ACID, PLASMA, MAGIC)),
        new DrumDef(
                "drum_adamantium",
                gregtech.content.material.generated.ElementMaterials.Adamantium,
                4096000,
                Set.of(GAS, ACID, PLASMA, MAGIC)),
    };

    /** Built-in suffixes, in registration order. Addon rows are not included. */
    public static List<String> builtinFluidSuffixes() {
        var suffixes = new ArrayList<String>();
        for (var family : FLUID_PIPE_MATS) suffixes.add(family.idSuffix());
        return List.copyOf(suffixes);
    }

    public static List<PipeSpec> pipes() {
        var result = new ArrayList<PipeSpec>();
        for (var family : FLUID_PIPE_MATS)
            for (var size : PipeSpec.PipeSize.values())
                result.add(PipeSpec.of(
                        "pipe_" + size.name().toLowerCase(Locale.ROOT) + "_" + family.idSuffix,
                        family.material,
                        size,
                        family.baseCapacity,
                        family.protections,
                        family.maxTemperature > 0
                                ? family.maxTemperature
                                : (long) (family.material.getMeltingPoint() * 1.25D),
                        family.flammability,
                        family.contactDamage));
        result.addAll(gregtech.engine.addon.AddonPipes.addonFluidSpecs());
        return List.copyOf(result);
    }

    /** GT6 registers {@code NBT_HARDNESS 1.0} for every fluid container; only the resistance varies with material. */
    private static final float FLUID_CONTAINER_HARDNESS = 1.0F;

    public static List<TankSpec> tanks() {
        var result = new ArrayList<TankSpec>();
        for (var cheap : CheapWoodBarrelCatalog.ENTRIES) result.add(cheap.spec());
        for (var wood : WOODS)
            result.add(TankSpec.of(
                    wood.id,
                    wood.material,
                    TankSpec.TankType.WOOD_BARREL,
                    wood.capacity,
                    wood.protections,
                    true,
                    FLUID_CONTAINER_HARDNESS,
                    3F));
        result.add(TankSpec.of(
                "plastic_canister",
                gregtech.content.material.generated.CompoundMaterials.Plastic,
                TankSpec.TankType.PLASTIC_CANISTER,
                32000,
                Set.of(GAS),
                false,
                FLUID_CONTAINER_HARDNESS,
                5F));
        for (var drum : DRUMS) {
            float resistance = drum.material.getToolDurability() > 0 ? 7F + drum.material.getToolQuality() * 1.5F : 6F;
            result.add(TankSpec.of(
                    drum.id,
                    drum.material,
                    TankSpec.TankType.METAL_DRUM,
                    drum.capacity,
                    drum.protections,
                    false,
                    FLUID_CONTAINER_HARDNESS,
                    resistance));
        }
        return List.copyOf(result);
    }
}
