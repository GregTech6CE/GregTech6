package gregtech.content.material;

import static org.junit.jupiter.api.Assertions.*;

import gregtech.api.addon.worldgen.OreVeinDeclaration;
import gregtech.api.internal.material.PublishedMaterial;
import gregtech.api.material.CrushingMaterialHelper;
import gregtech.api.material.GTValues;
import gregtech.api.material.GregTechMaterials;
import gregtech.api.material.MaterialKey;
import gregtech.api.material.MaterialProperty;
import gregtech.api.material.OreProcessingMaterialHelper;
import gregtech.api.material.PulverizationMaterialHelper;
import gregtech.api.material.process.MaterialTarget;
import gregtech.api.material.process.OreProcessingRule;
import gregtech.api.material.property.MaterialProperties;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.data.generated.MaterialForms;
import gregtech.content.fluid.FluidDefinitions;
import gregtech.content.storage.ItemBarrelCatalog;
import gregtech.content.tool.AnvilVariantCatalog;
import gregtech.content.worldgen.GTBedrockOres;
import gregtech.content.worldgen.OreSourceCatalog;
import gregtech.engine.fluid.MaterialFluidUnits;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.MaterialInfoRegistry;
import gregtech.engine.material.MaterialItemDefinitions;
import gregtech.engine.material.MaterialProcessingFlag;
import gregtech.engine.prefix.BlockPrefixRegistry;
import java.util.List;
import org.junit.jupiter.api.Test;

class MaterialCatalogTest {
    @Test
    void catalogPublishesMaterialTableMassInNucleons() {
        MaterialTestFixture.ensureInitialized();
        var iron = GregTechMaterials.catalog().find(new MaterialKey("Iron")).orElseThrow();
        assertEquals(56L, iron.property(MaterialProperties.MASS).orElseThrow());
    }

    @Test
    void gasAndLiquidElementsDoNotGenerateSolidForms() {
        MaterialTestFixture.ensureInitialized();
        for (String name : List.of(
                "Argon",
                "Bromine",
                "Chlorine",
                "Deuterium",
                "Fluorine",
                "Helium",
                "Helium3",
                "Hydrogen",
                "Krypton",
                "Neon",
                "Nitrogen",
                "Oxygen",
                "Radon",
                "Tritium",
                "Xenon")) {
            var material = GTMaterialRegistry.get(name);
            assertTrue(material.isValid(), name);
            assertFalse(MaterialPrefix.dust.isValidFor(material), name);
            assertFalse(MaterialPrefix.scrapGt.isValidFor(material), name);
        }
        assertFalse(MaterialPrefix.crushed.isValidFor(GTMaterialRegistry.get("Fluorine")));
        assertTrue(MaterialPrefix.dust.isValidFor(GTMaterialRegistry.get("Iron")));
        assertFalse(MaterialPrefix.crushed.isValidFor(GTMaterialRegistry.get("Iron")));
        assertTrue(MaterialPrefix.oreRaw.isValidFor(GTMaterialRegistry.get("Iron")));
        assertTrue(MaterialPrefix.crushed.isValidFor(GTMaterialRegistry.get("Hematite")));
    }

    @Test
    void builtInOreInputsAndStorageFollowOreFormsWhileStoneKeepsRocks() {
        MaterialTestFixture.ensureInitialized();
        var rawBlock = BlockPrefixRegistry.byName("blockRaw");
        for (var material : GTMaterialRegistry.sortedMaterials()) {
            if (!GTMaterialRegistry.isCoreMaterial(material) || material.resolve() != material) continue;
            String name = material.getName();
            boolean ore = MaterialForms.has(material, "ORES");
            boolean oreProcessing = ore || MaterialForms.has(material, "ORE_PROCESSING");
            boolean rawBlockExpected = ore || MaterialForms.has(material, "blockRaw");
            boolean crushedExpected = oreProcessing
                    && !MaterialInfoRegistry.hasProcessingFlag(material, MaterialProcessingFlag.NO_CRUSHED_FORMS);
            assertEquals(oreProcessing, MaterialInfoRegistry.hasOreInput(material), name);
            assertEquals(rawBlockExpected, rawBlock.isValidFor(material), name);
            assertEquals(crushedExpected, MaterialPrefix.crushed.isValidFor(material), name);
            assertEquals(crushedExpected, MaterialPrefix.crushedPurified.isValidFor(material), name);
            assertEquals(crushedExpected, MaterialPrefix.crushedCentrifuged.isValidFor(material), name);
            assertEquals(
                    oreProcessing || material.has(MaterialProperty.STONE),
                    MaterialPrefix.rockGt.isValidFor(material),
                    name);
        }
        var iron = GTMaterialRegistry.get("Iron");
        assertTrue(MaterialForms.has(iron, "ORES"));
        assertTrue(rawBlock.isValidFor(iron));
        assertTrue(MaterialInfoRegistry.hasOreInput(iron));
        assertFalse(MaterialPrefix.crushed.isValidFor(iron));
        var aluminium = GTMaterialRegistry.get("Aluminium");
        assertFalse(MaterialForms.has(aluminium, "ORES"));
        assertTrue(MaterialForms.has(aluminium, "ORE_PROCESSING"));
        assertTrue(rawBlock.isValidFor(aluminium));
        assertFalse(MaterialPrefix.crushed.isValidFor(aluminium));
        for (String clay : List.of("Bentonite", "ClayBrown", "Clay", "Palygorskite")) {
            var material = GTMaterialRegistry.get(clay);
            assertFalse(MaterialForms.has(material, "ORES"), clay);
            assertTrue(MaterialForms.has(material, "ORE_PROCESSING"), clay);
            assertFalse(rawBlock.isValidFor(material), clay);
            assertTrue(MaterialPrefix.crushedPurifiedTiny.isValidFor(material), clay);
            assertTrue(MaterialPrefix.crushedCentrifugedTiny.isValidFor(material), clay);
        }
        assertTrue(MaterialInfoRegistry.hasOreInput(GTMaterialRegistry.get("Hematite")));
        for (String name : List.of("Steel", "Brass", "Bronze", "Sand", "RedSand", "Wood", "Flint")) {
            var material = GTMaterialRegistry.get(name);
            assertFalse(MaterialInfoRegistry.hasOreInput(material), name);
            assertTrue(MaterialPrefix.dust.isValidFor(material), name);
        }
    }

    @Test
    void liquidAcidsAndContainerOnlyMaterialsDoNotGenerateSolids() {
        MaterialTestFixture.ensureInitialized();
        for (String name : List.of(
                "AquaRegia",
                "BlackVitriol",
                "BlueVitriol",
                "ChloroauricAcid",
                "ChloroplatinicAcid",
                "CyanVitriol",
                "DisulfuricAcid",
                "GrayVitriol",
                "GreenVitriol",
                "HexafluorosilicicAcid",
                "NitricAcid",
                "PinkVitriol",
                "RedVitriol",
                "StannicChloride",
                "SulfuricAcid",
                "TitaniumTetrachloride",
                "VitriolOfClay",
                "WhiteVitriol",
                "Gravitonium",
                "NitroCarbon")) {
            var material = GTMaterialRegistry.get(name);
            assertTrue(MaterialForms.has(material, "CONTAINERS"), name);
            assertFalse(MaterialPrefix.dust.isValidFor(material), name);
            assertFalse(MaterialPrefix.gem.isValidFor(material), name);
            assertFalse(MaterialPrefix.scrapGt.isValidFor(material), name);
            assertFalse(material.has(MaterialProperty.MAGICAL), name);
        }
        for (String name : List.of("BlackVitriol", "HexafluorosilicicAcid")) {
            var acid = GTMaterialRegistry.get(name);
            assertTrue(acid.has(MaterialProperty.ACID), name);
            assertTrue(acid.has(MaterialProperty.ELECTROLYSER), name);
            assertTrue(MaterialForms.has(acid, "LIQUID"), name);
        }
        var nc = GTMaterialRegistry.get("NitroCarbon");
        assertTrue(nc.has(MaterialProperty.EXPLOSIVE));
        assertTrue(nc.has(MaterialProperty.FLAMMABLE));
        assertTrue(MaterialPrefix.dust.isValidFor(GTMaterialRegistry.get("Mercury")));
    }

    @Test
    void nonOreProcessingTraitsMatchSourceFamilies() {
        MaterialTestFixture.ensureInitialized();
        for (String name : List.of("MeatRaw", "MeatCooked", "MeatRotten", "FishRaw", "FishCooked", "FishRotten")) {
            var material = GTMaterialRegistry.get(name);
            assertTrue(MaterialInfoRegistry.hasProcessingFlag(material, MaterialProcessingFlag.FOOD), name);
            assertTrue(MaterialInfoRegistry.hasProcessingFlag(material, MaterialProcessingFlag.MORTAR), name);
        }
        for (String name : List.of("Steeleaf")) {
            var material = GTMaterialRegistry.get(name);
            assertTrue(material.has(MaterialProperty.MAGICAL), name);
            assertTrue(material.has(MaterialProperty.ALLOY), name);
            assertFalse(material.has(MaterialProperty.WOOD), name);
        }
        for (String name : List.of("Plastic", "Rubber", "Teflon", "PVC", "Leather", "Bark"))
            assertTrue(GTMaterialRegistry.get(name).has(MaterialProperty.FLAMMABLE), name);
        assertTrue(GTMaterialRegistry.get("Flint").has(MaterialProperty.STONE));
        assertTrue(GTMaterialRegistry.get("Obsidian").has(MaterialProperty.UNBURNABLE));
        assertTrue(GTMaterialRegistry.get("FierySteel").has(MaterialProperty.UNBURNABLE));
    }

    @Test
    void obsidianKeepsStoneFormsWithoutOreProcessing() {
        MaterialTestFixture.ensureInitialized();
        var obsidian = GTMaterialRegistry.get("Obsidian");
        assertTrue(obsidian.isValid());
        assertTrue(obsidian.has(MaterialProperty.STONE));
        assertFalse(MaterialPrefix.crushed.isValidFor(obsidian));
        assertFalse(MaterialPrefix.rawOreChunk.isValidFor(obsidian));
        assertFalse(MaterialPrefix.lens.isValidFor(obsidian));
        assertTrue(MaterialPrefix.rockGt.isValidFor(obsidian));
        assertTrue(MaterialPrefix.dust.isValidFor(obsidian));
        assertTrue(MaterialPrefix.plate.isValidFor(obsidian));
        assertTrue(MaterialPrefix.stick.isValidFor(obsidian));
        assertTrue(MaterialPrefix.toolHeadPickaxe.isValidFor(obsidian));
    }

    @Test
    void tungstenSinteredPulverizesToTungsten() {
        MaterialTestFixture.ensureInitialized();
        var sintered = GTMaterialRegistry.get("TungstenSintered");
        assertTrue(sintered.isValid());
        assertFalse(MaterialPrefix.dust.isValidFor(sintered));
        assertEquals(
                new MaterialTarget(new MaterialKey("Tungsten"), GTValues.U),
                PulverizationMaterialHelper.target(new MaterialKey("TungstenSintered"))
                        .orElseThrow());
    }

    @Test
    void magneticMetalsDoNotGenerateOreProcessingForms() {
        MaterialTestFixture.ensureInitialized();
        for (String name : List.of("IronMagnetic", "SteelMagnetic", "NeodymiumMagnetic")) {
            var material = GTMaterialRegistry.get(name);
            assertTrue(material.isValid(), name);
            assertFalse(MaterialPrefix.crushed.isValidFor(material), name);
            assertFalse(MaterialPrefix.crushedPurified.isValidFor(material), name);
            assertFalse(MaterialPrefix.crushedCentrifuged.isValidFor(material), name);
            assertFalse(MaterialPrefix.oreRaw.isValidFor(material), name);
            assertFalse(MaterialPrefix.rockGt.isValidFor(material), name);
            assertTrue(MaterialPrefix.ingot.isValidFor(material), name);
        }
        assertFalse(MaterialPrefix.crushed.isValidFor(GTMaterialRegistry.get("Iron")));
        assertTrue(MaterialPrefix.oreRaw.isValidFor(GTMaterialRegistry.get("Iron")));
        assertTrue(MaterialPrefix.crushed.isValidFor(GTMaterialRegistry.get("Hematite")));
    }

    @Test
    void prismarineHasNoGeneratedItemsOrBlocks() {
        MaterialTestFixture.ensureInitialized();
        assertFalse(GTMaterialRegistry.get("PrismarineDark").isValid());
        assertFalse(GTMaterialRegistry.get("PrismarineLight").isValid());
        assertEquals(9219, GTMaterialRegistry.get("Prismarine").getId());
        assertFalse(GTMaterialRegistry.get("PrismarineCrystal").isValid());
        var material = GTMaterialRegistry.get("Prismarine");
        assertTrue(
                GregTechMaterials.catalog().find(new MaterialKey("Prismarine")).isPresent());
        assertTrue(MaterialForms.of(material).isEmpty());
        for (var prefix : MaterialItemDefinitions.candidatePrefixes())
            assertFalse(prefix.isValidFor(material), prefix.getName());
        for (var prefix : BlockPrefixRegistry.all()) assertFalse(prefix.isValidFor(material), prefix.getName());
    }

    @Test
    void sourceStoneFamilyIsBrittleButGypsumIsNot() {
        MaterialTestFixture.ensureInitialized();
        for (String name : List.of(
                "Stone",
                "Concrete",
                "Netherrack",
                "NetherBrick",
                "Endstone",
                "Bluestone",
                "SkyStone",
                "Shale",
                "Komatiite",
                "Pumice",
                "Basalt",
                "Marble",
                "Limestone",
                "Greenschist",
                "Blueschist",
                "Kimberlite",
                "Quartzite",
                "Andesite",
                "Diorite",
                "Chert",
                "Dacite",
                "Slate",
                "Deepslate",
                "Granite",
                "GraniteBlack",
                "GraniteRed",
                "Blackstone",
                "Salt")) {
            var material = GTMaterialRegistry.get(name);
            assertTrue(material.isValid(), name);
            assertTrue(MaterialInfoRegistry.hasProcessingFlag(material, MaterialProcessingFlag.BRITTLE), name);
        }
        assertFalse(MaterialInfoRegistry.hasProcessingFlag(
                GTMaterialRegistry.get("Gypsum"), MaterialProcessingFlag.BRITTLE));
    }

    @Test
    void materialHelpersReadPublishedRulesByCanonicalKey() {
        MaterialTestFixture.ensureInitialized();
        var iron = GregTechMaterials.catalog().resolve("Fe").orElseThrow();
        assertEquals(new MaterialKey("Iron"), iron);
        assertEquals(
                new MaterialTarget(new MaterialKey("Hematite"), GTValues.U),
                CrushingMaterialHelper.target(iron).orElseThrow());
        assertEquals(
                new MaterialTarget(iron, GTValues.U),
                PulverizationMaterialHelper.target(iron).orElseThrow());
        assertEquals(new OreProcessingRule(List.of(), 3, 1), OreProcessingMaterialHelper.rule(iron));
    }

    @Test
    void reviewedRecipeFactsAreFullyProjectedIntoMaterialDeclarations() {
        var declarations = MaterialDefinitions.declarations();
        assertEquals(
                14, processCount(declarations, gregtech.content.material.SpecialProcessMethods.AQUA_REGIA_LEACHING));
        assertTrue(processCount(
                        declarations,
                        gregtech.content.material.SpecialProcessMethods.HYDROCHLORIC_ACID_MANGANESE_LEACHING)
                > 1);
    }

    @Test
    void materialPublicationReusesTheFrozenHostProcessIndex() {
        MaterialTestFixture.ensureInitialized();
        var iron = GregTechMaterials.find("Iron").orElseThrow();
        assertSame(iron, GregTechMaterials.find("Fe").orElseThrow());
        assertSame(
                MaterialInfoRegistry.processes(iron.key()),
                assertInstanceOf(PublishedMaterial.class, iron).processIndex());
    }

    @Test
    void specialMethodsAreIndexedByIdAndPreservePublicationOrder() {
        MaterialTestFixture.ensureInitialized();
        var catalog = GregTechMaterials.catalog();
        assertEquals(
                List.of(
                        SpecialProcessMethods.SULFURIC_ACID_LEACHING,
                        SpecialProcessMethods.AQUA_REGIA_LEACHING,
                        SpecialProcessMethods.HYDROFLUORIC_ACID_LEACHING,
                        SpecialProcessMethods.HYDROCHLORIC_ACID_MANGANESE_LEACHING),
                catalog.specialProcesses().stream()
                        .map(method -> method.process())
                        .toList());
        for (var method : catalog.specialProcesses())
            assertSame(method, catalog.specialProcess(method.process().id()).orElseThrow());
        assertTrue(catalog.specialProcess(new gregtech.api.material.DataKey("example", "missing"))
                .isEmpty());
        assertThrows(
                UnsupportedOperationException.class,
                () -> catalog.specialProcesses().clear());
    }

    @Test
    void legacyCrossModMaterialsAreRetiredWithTheirMoltenFluids() {
        MaterialTestFixture.ensureInitialized();
        FluidDefinitions.prepare();
        for (int id : new int[] {
            8223, 8239, 8278, 8289, 8290, 8296, 8297, 8393, 8395, 8396, 8397, 8399, 8464, 8465, 8467, 8468, 8470, 8516,
            8521, 8697, 8698, 8702, 8717, 8720, 8721, 8722, 8726, 8727, 8730, 8735, 8799, 8800
        }) assertFalse(GTMaterialRegistry.get(id).isValid(), "Retired cross-mod material " + id);
        var catalog = gregtech.content.data.FluidCatalog.all();
        for (String id : List.of(
                "molten.manasteel",
                "molten.terrasteel",
                "molten.elvenelementium",
                "molten.gaiaspirit",
                "molten.fireleaf",
                "molten.flamascussteel",
                "molten.waxplant",
                "molten.cosmicneutronium",
                "molten.crystalmatrix",
                "molten.cyanite",
                "molten.alumite",
                "molten.conductiveiron",
                "molten.electricalsteel",
                "molten.vibrantalloy")) {
            assertTrue(
                    catalog.values().stream()
                            .noneMatch(fluid -> fluid.registryName().equals(id)),
                    id);
        }
        var soularium = GTMaterialRegistry.get(8732);
        assertTrue(soularium.isValid(), "Soularium must stay registered");
        assertEquals("Soularium", soularium.getName());
        assertTrue(
                catalog.values().stream().anyMatch(fluid -> fluid.registryName().equals("molten.soularium")),
                "molten.soularium must stay registered");
        assertEquals(15.0f, soularium.getToolSpeed());
        assertEquals(128L, soularium.getToolDurability());
        assertEquals(2, soularium.getToolQuality());
        assertTrue(
                gregtech.content.recipe.generated.GTEnchantmentTable.MATERIALS.stream()
                        .anyMatch(entry -> entry.material().equals("Soularium")
                                && entry.entries().stream()
                                        .anyMatch(e -> e.kind().equals("Tools")
                                                && e.enchantment().equals("fortune")
                                                && e.level() == 2)),
                "Soularium Fortune II tool enchantment must stay registered");
        for (String retained : List.of(
                "Silicon",
                "WoodTreated",
                "Constantan",
                "Salt",
                "Germanium",
                "PinkDiamond",
                "WoodDead",
                "NetherizedDiamond",
                "Soularium",
                "CertusQuartz",
                "ChargedCertusQuartz",
                "Fluix",
                "SkyStone",
                "Thaumium",
                "EnderiumBase",
                "RedstoneAlloy",
                "Ironwood",
                "Knightmetal",
                "FierySteel",
                "Steeleaf",
                "Nikolite",
                "BlueAlloy",
                "ElectrotineAlloy",
                "NikolineAlloy",
                "EnergiumCyan",
                "Chocolate",
                "Cinnamon",
                "Cinnamonwood",
                "OliveOil",
                "Rye",
                "Cheese")) assertTrue(GTMaterialRegistry.get(retained).isValid(), retained);
        for (String fluid : List.of("FieryBlood", "FieryTears", "GenMolten_FierySteel", "GenMolten_WaxBee"))
            assertNotNull(gregtech.content.data.FluidCatalog.get(fluid), fluid);
    }

    @Test
    void standaloneMaterialsAndDeviceCatalogsResolveWithoutLegacyMods() {
        MaterialTestFixture.ensureInitialized();
        FluidDefinitions.prepare();
        verifyCanonicalFluids();
        verifyAlloyMeltingAndMoltenTemperature();
        assertTrue(MaterialInfoRegistry.hasProcessingFlag(
                GTMaterialRegistry.get("Copper"), MaterialProcessingFlag.FURNACE));
        assertFalse(
                MaterialInfoRegistry.hasProcessingFlag(GTMaterialRegistry.get("Iron"), MaterialProcessingFlag.FURNACE));
        assertTrue(MaterialInfoRegistry.hasProcessingFlag(
                GTMaterialRegistry.get("NetherQuartz"), MaterialProcessingFlag.BLACKLISTED_SMELTER));
        assertTrue(MaterialInfoRegistry.hasProcessingFlag(
                GTMaterialRegistry.get("Netherrack"), MaterialProcessingFlag.FURNACE));
        assertTrue(MaterialInfoRegistry.hasProcessingFlag(
                GTMaterialRegistry.get("Netherrack"), MaterialProcessingFlag.BLACKLISTED_SMELTER));
        assertTrue(MaterialInfoRegistry.hasProcessingFlag(
                GTMaterialRegistry.get("WoodTreated"), MaterialProcessingFlag.COATED));
        assertFalse(
                MaterialInfoRegistry.hasProcessingFlag(GTMaterialRegistry.get("Iron"), MaterialProcessingFlag.COATED));
        assertTrue(MaterialInfoRegistry.hasProcessingFlag(
                GTMaterialRegistry.get("IronMagnetic"), MaterialProcessingFlag.LAYERED));
        assertFalse(
                MaterialInfoRegistry.hasProcessingFlag(GTMaterialRegistry.get("Iron"), MaterialProcessingFlag.LAYERED));
        assertTrue(
                MaterialInfoRegistry.hasProcessingFlag(GTMaterialRegistry.get("Copper"), MaterialProcessingFlag.SOFT));
        assertFalse(
                MaterialInfoRegistry.hasProcessingFlag(GTMaterialRegistry.get("Steel"), MaterialProcessingFlag.SOFT));
        assertTrue(MaterialInfoRegistry.hasProcessingFlag(
                GTMaterialRegistry.get("Plastic"), MaterialProcessingFlag.EXTRUDABLE_SIMPLE));
        assertTrue(MaterialInfoRegistry.hasProcessingFlag(
                GTMaterialRegistry.get("Tin"), MaterialProcessingFlag.EXTRUDABLE_SIMPLE));
        assertFalse(MaterialInfoRegistry.hasProcessingFlag(
                GTMaterialRegistry.get("DuraniumElemental"), MaterialProcessingFlag.EXTRUDABLE_SIMPLE));
        assertFalse(MaterialInfoRegistry.hasProcessingFlag(
                GTMaterialRegistry.get("Sugar"), MaterialProcessingFlag.EXTRUDABLE_SIMPLE));
        assertTrue(MaterialInfoRegistry.hasProcessingFlag(
                GTMaterialRegistry.get("Copper"), MaterialProcessingFlag.MORTAR));
        assertTrue(MaterialInfoRegistry.hasProcessingFlag(
                GTMaterialRegistry.get("Gold"), MaterialProcessingFlag.WASH_MERCURY));
        assertTrue(MaterialInfoRegistry.hasProcessingFlag(
                GTMaterialRegistry.get("Copper"), MaterialProcessingFlag.WASH_PERSULFATE));
        assertTrue(MaterialInfoRegistry.hasProcessingFlag(
                GTMaterialRegistry.get("Titanium"), MaterialProcessingFlag.WASH_FIRESTONE));
        assertFalse(MaterialInfoRegistry.hasOreInput(GTMaterialRegistry.get("Wood")));
        assertTrue(MaterialInfoRegistry.hasOreInput(GTMaterialRegistry.get("Iron")));
        assertTrue(MaterialInfoRegistry.isCrushedFormExcluded(GTMaterialRegistry.get("Iron"), MaterialPrefix.crushed));
        assertFalse(
                MaterialInfoRegistry.isCrushedFormExcluded(GTMaterialRegistry.get("Copper"), MaterialPrefix.crushed));
        assertTrue(MaterialInfoRegistry.hasProcessingFlag(
                GTMaterialRegistry.get("Diamond"), MaterialProcessingFlag.GRADED_GEM));
        assertFalse(MaterialInfoRegistry.hasProcessingFlag(
                GTMaterialRegistry.get("Lapis"), MaterialProcessingFlag.GRADED_GEM));
        assertTrue(MaterialInfoRegistry.hasProcessingFlag(
                GTMaterialRegistry.get("Ice"), MaterialProcessingFlag.NO_COMPRESSOR_GEM_PLATE));
        assertTrue(
                MaterialInfoRegistry.hasProcessingFlag(GTMaterialRegistry.get("Coal"), MaterialProcessingFlag.BRITTLE));
        assertTrue(MaterialInfoRegistry.hasProcessingFlag(
                GTMaterialRegistry.get("Granite"), MaterialProcessingFlag.BRITTLE));
        assertTrue(MaterialInfoRegistry.hasProcessingFlag(
                GTMaterialRegistry.get("GraniteBlack"), MaterialProcessingFlag.BRITTLE));
        assertTrue(MaterialInfoRegistry.hasProcessingFlag(
                GTMaterialRegistry.get("GraniteRed"), MaterialProcessingFlag.BRITTLE));
        assertFalse(
                MaterialInfoRegistry.hasProcessingFlag(GTMaterialRegistry.get("Iron"), MaterialProcessingFlag.BRITTLE));
        assertTrue(
                MaterialInfoRegistry.hasProcessingFlag(GTMaterialRegistry.get("Sugar"), MaterialProcessingFlag.FOOD));
        assertFalse(
                MaterialInfoRegistry.hasProcessingFlag(GTMaterialRegistry.get("Iron"), MaterialProcessingFlag.FOOD));
        assertTrue(MaterialInfoRegistry.hasProcessingFlag(
                GTMaterialRegistry.get("Apatite"), MaterialProcessingFlag.CRYSTALLISABLE));
        assertFalse(MaterialInfoRegistry.hasProcessingFlag(
                GTMaterialRegistry.get("Copper"), MaterialProcessingFlag.CRYSTALLISABLE));
        assertTrue(MaterialInfoRegistry.hasProcessingFlag(
                GTMaterialRegistry.get("Rubber"), MaterialProcessingFlag.BOUNCY));
        assertTrue(MaterialInfoRegistry.hasProcessingFlag(
                GTMaterialRegistry.get("Rubber"), MaterialProcessingFlag.STRETCHY));
        assertFalse(MaterialInfoRegistry.hasProcessingFlag(
                GTMaterialRegistry.get("Plastic"), MaterialProcessingFlag.STRETCHY));
        assertTrue(MaterialInfoRegistry.hasProcessingFlag(
                GTMaterialRegistry.get("MeatRotten"), MaterialProcessingFlag.MEAT));
        assertTrue(MaterialInfoRegistry.hasProcessingFlag(
                GTMaterialRegistry.get("MeatRotten"), MaterialProcessingFlag.ROTTEN));
        assertFalse(MaterialInfoRegistry.hasProcessingFlag(
                GTMaterialRegistry.get("MeatRaw"), MaterialProcessingFlag.ROTTEN));
        assertTrue(MaterialInfoRegistry.hasProcessingFlag(
                GTMaterialRegistry.get("NetherQuartz"), MaterialProcessingFlag.QUARTZ));
        assertFalse(
                MaterialInfoRegistry.hasProcessingFlag(GTMaterialRegistry.get("Iron"), MaterialProcessingFlag.QUARTZ));
        assertEquals(GTMaterialRegistry.get("Stone"), GenerificationTargets.target(GTMaterialRegistry.get("Marble")));
        assertEquals(GTMaterialRegistry.get("Plastic"), GenerificationTargets.target(GTMaterialRegistry.get("PVC")));
        assertEquals(
                GTMaterialRegistry.get("Iron"), GenerificationTargets.target(GTMaterialRegistry.get("IronMagnetic")));
        assertNull(GenerificationTargets.target(GTMaterialRegistry.get("Iron")));
        for (String keyName : java.util.List.of("Copper", "Rubber", "MeatRotten", "Marble")) {
            assertTrue(GregTechMaterials.find(keyName).orElseThrow().processKeys().stream()
                    .map(key -> key.id().path())
                    .noneMatch(path -> path.equals("furnace")
                            || path.equals("blacklisted_smelter")
                            || path.equals("coated")
                            || path.equals("layered")
                            || path.equals("soft")
                            || path.equals("extrudable_simple")
                            || path.equals("mortar")
                            || path.equals("wash_mercury")
                            || path.equals("wash_persulfate")
                            || path.equals("wash_firestone")
                            || path.equals("no_ore_input")
                            || path.equals("no_crushed_forms")
                            || path.equals("graded_gem")
                            || path.equals("no_compressor_gem_plate")
                            || path.equals("brittle")
                            || path.equals("food")
                            || path.equals("crystallisable")
                            || path.equals("bouncy")
                            || path.equals("stretchy")
                            || path.equals("meat")
                            || path.equals("rotten")
                            || path.equals("quartz")
                            || path.equals("generification_target")
                            || path.startsWith("source_")));
        }
        for (String smithable : java.util.List.of(
                "TritaniumElemental", "DuraniumElemental", "Naquadah", "NaquadahEnriched", "Naquadria")) {
            assertTrue(
                    GTMaterialRegistry.get(smithable).has(gregtech.api.material.MaterialProperty.SMITHABLE), smithable);
        }
        assertFalse(GTMaterialRegistry.get("Graphene").has(gregtech.api.material.MaterialProperty.SMITHABLE));
        assertEquals(LensRoles.Color.WHITE, LensRoles.color(GTMaterialRegistry.get("Diamond")));
        assertTrue(LensRoles.materials(LensRoles.Color.RED).contains(GTMaterialRegistry.get("Ruby")));
        assertNull(LensRoles.color(GTMaterialRegistry.get("Iron")));
        var aquaRegia = MaterialFluidUnits.explicit("AquaRegia", "liquid").orElseThrow();
        assertTrue(
                GregTechMaterials.find("Gold")
                        .orElseThrow()
                        .processes(SpecialProcessMethods.AQUA_REGIA_LEACHING)
                        .stream()
                        .anyMatch(rule ->
                                rule.value() instanceof gregtech.api.material.process.SpecialProcessValue.Target));
        assertTrue(
                GregTechMaterials.find("AquaRegia")
                        .orElseThrow()
                        .processes(SpecialProcessMethods.AQUA_REGIA_LEACHING)
                        .stream()
                        .anyMatch(rule ->
                                rule.value() instanceof gregtech.api.material.process.SpecialProcessValue.Reagent));
        assertEquals("GenLiquid_AquaRegia", aquaRegia.fluidField());
        assertEquals(1000, aquaRegia.referenceMillibuckets());
        for (var phase : gregtech.content.material.catalog.SpecialProcessData.Phase.values()) {
            assertTrue(
                    MaterialFluidUnits.explicit(
                                    phase.material(), phase.state().name().toLowerCase(java.util.Locale.ROOT))
                            .isPresent(),
                    phase.name());
        }
        assertTrue(MaterialForms.has(GTMaterialRegistry.get("Carbon14"), "MOLTEN"));
        assertNotNull(gregtech.content.data.FluidCatalog.get("GenMolten_Carbon14"));
        assertTrue(GTMaterialRegistry.get("Iron").has(gregtech.api.material.MaterialProperty.MAGNETIC));
        assertTrue(GTMaterialRegistry.get("Magnetite").has(gregtech.api.material.MaterialProperty.MAGNETIC));
        assertTrue(MaterialInfoRegistry.hasProcessingFlag(
                GTMaterialRegistry.get("Lithium6"), MaterialProcessingFlag.FURNACE));
        assertTrue(MaterialInfoRegistry.hasProcessingFlag(
                GTMaterialRegistry.get("HydratedCoal"), MaterialProcessingFlag.FURNACE));
        assertTrue(MaterialInfoRegistry.hasProcessingFlag(
                GTMaterialRegistry.get("Diamond"), MaterialProcessingFlag.DATA_PRIORITY_GEM));
        assertTrue(MaterialInfoRegistry.hasProcessingFlag(
                GTMaterialRegistry.get("Sulfur"), MaterialProcessingFlag.DATA_PRIORITY_DUST));
        assertTrue(MaterialInfoRegistry.hasProcessingFlag(
                GTMaterialRegistry.get("Silicon"), MaterialProcessingFlag.DATA_PRIORITY_PLATE_GEM));
        assertTrue(gregtech.content.data.MaterialPrefix.dust.isScannable());
        assertTrue(gregtech.content.data.MaterialPrefix.dust.isSimplifiable());
        assertTrue(gregtech.content.data.MaterialPrefix.minecartWheels.isScannable());
        assertTrue(gregtech.content.data.MaterialPrefix.minecartWheels.isSimplifiable());
        assertTrue(gregtech.content.data.MaterialPrefix.wireFine.isSimplifiable());
        assertTrue(gregtech.content.data.MaterialPrefix.railGt.isSimplifiable());
        assertFalse(gregtech.content.data.MaterialPrefix.oreRaw.isScannable());
        assertFalse(gregtech.content.data.MaterialPrefix.oreRaw.isSimplifiable());
        assertEquals(
                67L,
                gregtech.engine.prefix.PrefixRegistry.all().stream()
                        .filter(gregtech.content.data.MaterialPrefix::isScannable)
                        .count());
        assertEquals(
                63L,
                gregtech.engine.prefix.PrefixRegistry.all().stream()
                        .filter(gregtech.content.data.MaterialPrefix::isSimplifiable)
                        .count());
        assertTrue(gregtech.content.recipe.GenerifyingRules.simplifiable("blockDust"));
        assertFalse(gregtech.content.recipe.GenerifyingRules.simplifiable("blockRaw"));
        assertTrue(gregtech.content.energy.WireCatalog.specifications().stream()
                .anyMatch(wire -> wire.material() == Materials.Gold && wire.insulated() && wire.size() == 4));
        for (int id : new int[] {
            1190, 1200, 2390, 8004, 8005, 8106, 8198, 8199, 8202, 8213, 8227, 8228, 8243, 8244, 8246, 8279, 8317, 8322,
            8350, 8351, 8352, 8353, 8354, 8355, 8356, 8357, 8358, 8362, 8363, 8364, 8373, 8388, 8394, 8398, 8411, 8414,
            8422, 8463, 8466, 8469, 8509, 8512, 8513, 8523, 8525, 8526, 8527, 8606, 8613, 8637, 8639, 8642, 8649, 8650,
            8654, 8678, 8683, 8688, 8690, 8691, 8692, 8693, 8694, 8695, 8696, 8701, 8711, 8718, 8725, 8728, 8731, 8736,
            8753, 8754, 8755, 8757, 8766, 8769, 8770, 8771, 8776, 8791, 8792, 8794, 8795, 8801, 8805, 8806, 8807, 8808,
            8809, 8810, 8811, 8812, 8813, 9110, 9172, 9173, 9178, 9181, 9182, 9183, 9191, 9244, 9245, 9249, 9250, 9251,
            9252, 9253, 9254, 9255, 9256, 9257, 9258, 9259, 9260, 9262, 9263, 9264, 9265, 9266, 9267, 9268, 9269, 9270,
            9320, 9324, 9325, 9326, 9327, 9328, 9331, 9332, 9333, 9337, 9338, 9339, 9340, 9341, 9358, 9371, 9406, 9704,
            9706, 9707, 9708, 9714, 9716, 9717, 9718, 9719, 9778, 9786, 9787, 9788, 9789, 9795, 9797, 9798, 9799, 9807,
            9887
        }) assertTrue(!GTMaterialRegistry.get(id).isValid(), "Retired material " + id);
        for (int i = 0; i < 16; i++) {
            var dye = gregtech.content.data.ImportedMaterialData.DATA.DYE_MATERIALS[i];
            assertEquals(8250 + i, dye.getId());
            assertTrue(dye.getName().startsWith("Dye"));
            assertTrue(!GTMaterialRegistry.get(9500 + i).isValid());
            assertFalse(MaterialInfoRegistry.hasProcessingFlag(dye, MaterialProcessingFlag.FURNACE));
        }
        for (String retained : java.util.List.of(
                "Adamantine",
                "TitaniumIridium",
                "Duranium",
                "Trinium",
                "Naquadah",
                "TritaniumElemental",
                "Tritanium",
                "Efrine",
                "Firestone")) assertTrue(GTMaterialRegistry.get(retained).isValid(), retained);
        for (int id : new int[] {1250, 8752, 9204, 9205, 9206, 9207, 9208, 9209})
            assertTrue(GTMaterialRegistry.get(id).isValid(), "Restored Tritanium material " + id);
        assertSame(GTMaterialRegistry.get("Tn"), GTMaterialRegistry.get(1250), "Tn alias");
        for (String name : new String[] {
            "Iron",
            "Amethyst",
            "Apatite",
            "Honey",
            "Ethanol",
            "Maple",
            "Willow",
            "BlueMahoe",
            "WoodDead",
            "Cherrywood",
            "WoodTreated"
        }) assertTrue(GTMaterialRegistry.get(name).isValid(), name);
        for (var barrel : ItemBarrelCatalog.ALL) {
            assertTrue(GTMaterialRegistry.get(barrel.material()).isValid(), barrel.id());
        }
        for (var anvil : AnvilVariantCatalog.ALL)
            assertTrue(GTMaterialRegistry.get(anvil.material()).isValid(), anvil.id());
    }

    /** Generated molten fluids carry the material's final melting point, including clamped alloys. */
    private static void verifyAlloyMeltingAndMoltenTemperature() {
        for (var expected : java.util.Map.of("ArsenicBronze", 1357, "ArsenicCopper", 1070, "HSSE", 2367)
                .entrySet()) {
            var material = GTMaterialRegistry.get(expected.getKey());
            assertEquals(expected.getValue(), material.getMeltingPoint(), expected.getKey());
            var molten = gregtech.content.data.FluidCatalog.get("GenMolten_" + expected.getKey());
            assertNotNull(molten, expected.getKey());
            assertEquals(expected.getValue(), molten.temperature(), expected.getKey());
        }
    }

    private static void verifyCanonicalFluids() {
        var catalog = gregtech.content.data.FluidCatalog.all();
        for (String name : java.util.List.of("Brass", "Zinc", "Calcite")) {
            var molten = gregtech.content.data.FluidCatalog.get("GenMolten_" + name);
            assertNotNull(molten, name);
            assertEquals(GTMaterialRegistry.get(name).getMeltingPoint(), molten.temperature(), name);
            assertEquals(10, molten.luminosity(), name);
            assertEquals(
                    1L,
                    catalog.values().stream()
                            .filter(fluid ->
                                    fluid.registryName().equals("molten." + name.toLowerCase(java.util.Locale.ROOT)))
                            .count(),
                    name);
        }
        for (var pair : java.util.Map.of("WaterDistilled", "DistW", "Ethanol", "BioEthanol", "OliveOil", "Oil_Olive")
                .entrySet()) {
            assertEquals(
                    gregtech.content.data.FluidCatalog.get(pair.getValue()),
                    gregtech.content.data.FluidCatalog.get("GenLiquid_" + pair.getKey()));
            assertEquals(
                    gregtech.content.data.FluidCatalog.get(pair.getValue()),
                    gregtech.content.data.FluidCatalog.get("GenGas_" + pair.getKey()));
        }
        for (String id : java.util.List.of(
                "ic2uumatter",
                "uuamplifier",
                "waterdistilled",
                "ethanol",
                "oliveoil",
                "for.honey",
                "grc.honey",
                "ic2biomass",
                "volcanic_lava_fluid",
                "swampwater",
                "stagnantwater",
                "molten.lava",
                "pyrotheum",
                "cryotheum",
                "petrotheum",
                "aerotheum",
                "mana",
                "water",
                "riverwater",
                "seawater",
                "heliumplasma",
                "nitrogenplasma",
                "freshwater",
                "molten.al2o3",
                "molten.cryolite",
                "molten.lithiumchloride",
                "molten.lithiumchlorate",
                "molten.aluminiumfluoride")) {
            assertTrue(
                    catalog.values().stream()
                            .noneMatch(fluid -> fluid.registryName().equals(id)),
                    id);
        }
        assertNull(gregtech.content.data.FluidCatalog.get("Water"));
        assertEquals(
                "watergeothermal",
                gregtech.content.data.FluidCatalog.get("Water_Geothermal").registryName());
        assertNotNull(gregtech.content.worldgen.FluidSprings.byFluid("gt6ce:watergeothermal"));
        assertTrue(gregtech.content.data.FluidCatalog.get("Lava").usesVanillaFluid());
        assertEquals(
                gregtech.content.data.FluidCatalog.FluidTextureMode.DEDICATED,
                gregtech.content.data.FluidCatalog.get("Lava_Pahoehoe").textureMode());
        assertNotNull(gregtech.content.data.FluidCatalog.get("MatterNeutral"));
        assertNotNull(gregtech.content.data.FluidCatalog.get("MatterCharged"));
        // Loader_Fluids creates mercury as a built-in ordinary simple liquid. GT6's metal factory
        // does not set MOLTEN, so the generated molten ID is retired and GenLiquid_Mercury aliases it.
        var mercuryLiquid = gregtech.content.data.FluidCatalog.get("Mercury");
        assertNotNull(mercuryLiquid);
        assertSame(gregtech.content.data.FluidCatalog.Mercury, mercuryLiquid);
        assertSame(mercuryLiquid, gregtech.content.data.FluidCatalog.get("GenLiquid_Mercury"));
        assertEquals("Mercury", gregtech.content.data.FluidCatalog.canonicalField("GenLiquid_Mercury"));
        assertTrue(gregtech.content.data.FluidCatalog.isBuiltInDefinition(mercuryLiquid));
        assertEquals("mercury", mercuryLiquid.registryName());
        assertEquals("Mercury", mercuryLiquid.materialKey());
        assertTrue(mercuryLiquid.hasFlag(gregtech.content.data.FluidCatalog.FluidFlags.LIQUID));
        assertTrue(mercuryLiquid.hasFlag(gregtech.content.data.FluidCatalog.FluidFlags.SIMPLE));
        assertNull(gregtech.content.data.FluidCatalog.get("GenMolten_Mercury"));
        // SIMPLE is explicit opt-in matching GT6 FL/Loader_Fluids rather than a default on all entries.
        for (String field : java.util.List.of(
                "Oxygen",
                "Steam",
                "DistW",
                "Lubricant",
                "Glue",
                "Mercury",
                "Sluice",
                "Lava",
                "Dragon_Breath",
                "GenMolten_Chocolate",
                "GenMolten_Wax")) {
            var entry = gregtech.content.data.FluidCatalog.get(field);
            assertNotNull(entry, field);
            assertTrue(
                    entry.hasFlag(gregtech.content.data.FluidCatalog.FluidFlags.SIMPLE),
                    field + " should carry SIMPLE");
        }
        for (String field : java.util.List.of(
                "Error",
                "MatterNeutral",
                "MatterCharged",
                "NitroFuel",
                "Mcguffium",
                "Nitrogen",
                "Hydrogen",
                "Helium",
                "Ethylene",
                "Hot_Helium",
                "CFoam",
                "CFoam_Dyed_White",
                "Hot_Molten_Sodium",
                "Blaze",
                "FieryBlood",
                "FieryTears",
                "Ender",
                "Redstone",
                "Plastic",
                "GenMolten_Iron")) {
            var entry = gregtech.content.data.FluidCatalog.get(field);
            assertNotNull(entry, field);
            assertFalse(
                    entry.hasFlag(gregtech.content.data.FluidCatalog.FluidFlags.SIMPLE),
                    field + " must not carry SIMPLE");
        }
        for (String field :
                java.util.List.of("Sap_Rainbow", "Blaze", "FieryBlood", "FieryTears", "Ender", "Dragon_Breath")) {
            var entry = gregtech.content.data.FluidCatalog.get(field);
            assertNotNull(entry, field);
            assertTrue(
                    entry.hasFlag(gregtech.content.data.FluidCatalog.FluidFlags.MAGIC), field + " should carry MAGIC");
        }
        var tanksById = gregtech.content.transport.fluid.FluidTransportDefinitions.tanks().stream()
                .collect(java.util.stream.Collectors.toMap(
                        gregtech.engine.machine.TankSpec::id, java.util.function.Function.identity()));
        var gas = gregtech.engine.fluid.FluidHazard.GAS;
        var acid = gregtech.engine.fluid.FluidHazard.ACID;
        var plasma = gregtech.engine.fluid.FluidHazard.PLASMA;
        var magic = gregtech.engine.fluid.FluidHazard.MAGIC;
        java.util.Map<String, java.util.Set<gregtech.engine.fluid.FluidHazard>> expectedProtections =
                java.util.Map.ofEntries(
                        java.util.Map.entry("wood_barrel", java.util.Set.of()),
                        java.util.Map.entry("wood_barrel_bismuth", java.util.Set.of()),
                        java.util.Map.entry("wood_barrel_bronze", java.util.Set.of()),
                        java.util.Map.entry("wood_barrel_brass", java.util.Set.of()),
                        java.util.Map.entry("wood_barrel_treated", java.util.Set.of()),
                        java.util.Map.entry("wood_barrel_ironwood", java.util.Set.of(magic)),
                        java.util.Map.entry("plastic_canister", java.util.Set.of(gas)),
                        java.util.Map.entry("drum_bronze", java.util.Set.of(gas)),
                        java.util.Map.entry("drum_invar", java.util.Set.of(gas)),
                        java.util.Map.entry("drum_steel", java.util.Set.of(gas)),
                        java.util.Map.entry("drum_stainless_steel", java.util.Set.of(gas, acid)),
                        java.util.Map.entry("drum_efrine", java.util.Set.of(gas, plasma, magic)),
                        java.util.Map.entry("drum_thaumium", java.util.Set.of(gas, acid, magic)),
                        java.util.Map.entry("drum_titanium", java.util.Set.of(gas)),
                        java.util.Map.entry("drum_netherite", java.util.Set.of(gas, acid, plasma, magic)),
                        java.util.Map.entry("drum_tungsten_steel", java.util.Set.of(gas, magic)),
                        java.util.Map.entry("drum_tungsten", java.util.Set.of(gas, acid, magic)),
                        java.util.Map.entry("drum_tantalum_hafnium_carbide", java.util.Set.of(gas, magic)),
                        java.util.Map.entry("drum_adamantium", java.util.Set.of(gas, acid, plasma, magic)));
        assertEquals(expectedProtections.keySet(), tanksById.keySet(), "tank catalog IDs");
        for (var entry : expectedProtections.entrySet()) {
            var spec = tanksById.get(entry.getKey());
            assertNotNull(spec, entry.getKey());
            assertEquals(entry.getValue(), spec.protections(), entry.getKey() + " protections");
        }
        assertEquals(340L, tanksById.get("wood_barrel").maxTemperature(), "cheap wood barrel max temp");
        assertEquals(340L, tanksById.get("wood_barrel_treated").maxTemperature(), "treated wood barrel max temp");
        assertEquals(370L, tanksById.get("plastic_canister").maxTemperature(), "plastic canister max temp");
        assertEquals(
                (long) (tanksById.get("wood_barrel_ironwood").material().getMeltingPoint() * 1.25D),
                tanksById.get("wood_barrel_ironwood").maxTemperature(),
                "ironwood barrel max temp");
        // MT.Hg.liquid(U, T) is one material unit; the drink rows are 250 mB portions.
        assertEquals(144, gregtech.content.food.GTBottles.amountOf("mercury_bottle"));
        assertEquals(250, gregtech.content.food.GTBottles.amountOf("soda"));
        assertTrue(!GTMaterialRegistry.get(9884).isValid());
        assertTrue(!GTMaterialRegistry.get(9885).isValid());
    }

    @Test
    void netherBedrockOresKeepOnlyTheRetainedMaterials() {
        MaterialTestFixture.ensureInitialized();
        var nether = OreSourceCatalog.current()
                .bedrockOres(OreVeinDeclaration.NETHER, OreSourceCatalog.Geology.WITHOUT_VANILLA_ORES);
        var names = nether.stream().map(GTBedrockOres.BedrockOre::name).toList();
        assertEquals(java.util.List.of("glowstone", "netherquartz", "ancientdebris", "efrine", "firestone"), names);
        assertSame(Materials.Efrine, nether.get(3).material());
        assertSame(Materials.Firestone, nether.get(4).material());
        assertTrue(!GTMaterialRegistry.get(8456).isValid());
        assertTrue(!GTMaterialRegistry.get(8457).isValid());
    }

    @Test
    void overworldDerivedBedrockOresKeepHistoricalDeposits() {
        MaterialTestFixture.ensureInitialized();
        var deposits = OreSourceCatalog.current()
                .bedrockOres(OreVeinDeclaration.OVERWORLD, OreSourceCatalog.Geology.WITH_VANILLA_ORES);
        var names = new java.util.HashSet<String>();
        for (var deposit : deposits) assertTrue(names.add(deposit.name()));
        assertTrue(names.containsAll(java.util.List.of(
                "hematite",
                "sphalerite",
                "pentlandite",
                "bauxite",
                "cassiterite",
                "chalcopyrite",
                "gold_a",
                "gold_b",
                "chromite")));
    }

    @Test
    void sourceBlockHarvestPropertiesKeepAuditedToolsAndLevels() {
        MaterialTestFixture.ensureInitialized();
        var crucible = gregtech.content.data.SourceBlockProperties.block("smelting_crucible_ad")
                .orElseThrow();
        assertEquals("pickaxe", crucible.tool());
        assertEquals(GTMaterialRegistry.get("Ad").getToolQuality(), crucible.level());
        assertTrue(!crucible.handHarvestable());

        var mold = gregtech.content.data.SourceBlockProperties.block("mold_ad").orElseThrow();
        assertEquals("pickaxe", mold.tool());
        assertTrue(mold.handHarvestable());

        var mixer =
                gregtech.content.data.SourceBlockProperties.basic("mixer", 1).orElseThrow();
        assertEquals("wrench", mixer.tool());
        assertEquals(GTMaterialRegistry.get("Bronze").getToolQuality(), mixer.level());
        assertTrue(!mixer.handHarvestable());

        var hopper = gregtech.content.data.SourceBlockProperties.block("hopper_titanium")
                .orElseThrow();
        assertEquals("wrench", hopper.tool());
        assertEquals(0, hopper.level());

        var mortar = gregtech.content.data.SourceBlockProperties.block("mortar_block")
                .orElseThrow();
        assertEquals(0, mortar.level());
        assertTrue(mortar.handHarvestable());

        assertEquals(1, GTMaterialRegistry.get("Basalt").getToolQuality());
        assertEquals(0, gregtech.content.block.stone.StoneType.SLATE.harvestLevel());
    }

    @Test
    void nonPartMaterialsDoNotGeneratePartsOrUnrequestedFineWires() {
        MaterialTestFixture.ensureInitialized();
        var partPrefixes = List.of(
                MaterialPrefix.gearGt,
                MaterialPrefix.gearGtSmall,
                MaterialPrefix.rotor,
                MaterialPrefix.ring,
                MaterialPrefix.chain,
                MaterialPrefix.spring,
                MaterialPrefix.springSmall,
                MaterialPrefix.itemCasing,
                MaterialPrefix.minecartWheels);
        for (String name : List.of(
                "Redstone",
                "Glowstone",
                "Nikolite",
                "Lapis",
                "Apatite",
                "Fluorite",
                "RedFluorite",
                "Salt",
                "Gypsum",
                "Bluestone",
                "Tuff",
                "MudBrick",
                "RedNetherBrick",
                "Purpur",
                "Zinc",
                "Lithium",
                "Silicon",
                "BatteryAlloy",
                "NiobiumTitanium",
                "RedAlloy",
                "SolderingAlloy")) {
            var material = GTMaterialRegistry.get(name);
            assertTrue(material.isValid(), name);
            assertFalse(MaterialForms.has(material, "PARTS"), name);
            for (var prefix : partPrefixes) {
                assertFalse(prefix.isValidFor(material), name + " should not generate " + prefix.getName());
            }
        }
        for (String name :
                List.of("Zinc", "Lithium", "Silicon", "BatteryAlloy", "NiobiumTitanium", "Wax", "WaxBee", "Fluorite")) {
            var material = GTMaterialRegistry.get(name);
            assertFalse(MaterialPrefix.wireFine.isValidFor(material), name + " should not generate wireFine");
        }
        for (String name :
                List.of("RedAlloy", "BlueAlloy", "ElectrotineAlloy", "SolderingAlloy", "Copper", "Iron", "Steel")) {
            var material = GTMaterialRegistry.get(name);
            assertTrue(MaterialPrefix.wireFine.isValidFor(material), name + " should keep wireFine");
        }
    }

    @Test
    void brittleMaterialsDoNotGenerateSpringsUnlessElastic() {
        MaterialTestFixture.ensureInitialized();
        for (String name : List.of(
                "Glass",
                "Obsidian",
                "Stone",
                "Flint",
                "Blaze",
                "Blizz",
                "Basalz",
                "Blitz",
                "Breeze",
                "Wax",
                "WaxBee",
                "WaxParaffin",
                "NetherQuartz",
                "CertusQuartz",
                "Firestone",
                "Carborundum",
                "Ice",
                "EnderPearl",
                "NetherStar",
                "Graphite",
                "GraniteRed")) {
            var material = GTMaterialRegistry.get(name);
            assertTrue(material.isValid(), name);
            assertTrue(MaterialInfoRegistry.hasProcessingFlag(material, MaterialProcessingFlag.BRITTLE), name);
            assertTrue(MaterialPrefix.gearGt.isValidFor(material), name + " should keep non-spring PARTS");
            assertFalse(MaterialPrefix.spring.isValidFor(material), name + " should not generate spring");
            assertFalse(MaterialPrefix.springSmall.isValidFor(material), name + " should not generate springSmall");
        }
        for (String name : List.of(
                "SiliconDioxide",
                "Ashes",
                "DarkAshes",
                "Nikolite",
                "RedFluorite",
                "ClayBrick",
                "Sylvite",
                "Phosphate",
                "SodiumNitrate",
                "PotassiumNitrate",
                "IodineSalt")) {
            var material = GTMaterialRegistry.get(name);
            assertTrue(MaterialInfoRegistry.hasProcessingFlag(material, MaterialProcessingFlag.BRITTLE), name);
        }
        for (String name : List.of(
                "Iron", "Steel", "Copper", "Bronze", "StainlessSteel", "Rubber", "Plastic", "Wood", "Diamond")) {
            var material = GTMaterialRegistry.get(name);
            assertTrue(MaterialPrefix.spring.isValidFor(material), name + " should generate spring");
            assertTrue(MaterialPrefix.springSmall.isValidFor(material), name + " should generate springSmall");
        }
    }

    @Test
    void arrowsRequireArrowToolHeadOrEmpty() {
        MaterialTestFixture.ensureInitialized();
        for (String name : List.of(
                "Redstone",
                "Glowstone",
                "Lapis",
                "Zinc",
                "Lithium",
                "Sulfur",
                "Phosphor",
                "Salt",
                "Superconductor",
                "Tuff")) {
            var material = GTMaterialRegistry.get(name);
            assertTrue(material.isValid(), name);
            assertFalse(MaterialPrefix.toolHeadArrow.isValidFor(material), name);
            assertFalse(MaterialPrefix.arrowGtWood.isValidFor(material), name);
            assertFalse(MaterialPrefix.arrowGtPlastic.isValidFor(material), name);
        }
        for (String name : List.of("Iron", "Steel", "Diamond", "Ruby", "Wood", "Plastic", "NetherQuartz")) {
            var material = GTMaterialRegistry.get(name);
            assertTrue(material.isValid(), name);
            assertTrue(MaterialPrefix.toolHeadArrow.isValidFor(material), name);
            assertTrue(MaterialPrefix.arrowGtWood.isValidFor(material), name);
            assertTrue(MaterialPrefix.arrowGtPlastic.isValidFor(material), name);
        }
        assertTrue(MaterialPrefix.arrowGtWood.isValidFor(Materials.Empty));
        assertTrue(MaterialPrefix.arrowGtPlastic.isValidFor(Materials.Empty));
        assertFalse(MaterialPrefix.toolHeadArrow.isValidFor(Materials.Empty));
    }

    @Test
    void gemPickaxeHeadsRequireFlawedGemAndToolHead1OrEmpty() {
        MaterialTestFixture.ensureInitialized();
        for (String name : List.of(
                "Redstone",
                "Glowstone",
                "Nikolite",
                "Realgar",
                "Cinnabar",
                "EnergiumRed",
                "EnergiumCyan",
                "Salt",
                "Sylvite",
                "IodineSalt",
                "Coal",
                "Lapis",
                "Flint",
                "EnderPearl",
                "NetherQuartz",
                "Vibranium")) {
            var material = GTMaterialRegistry.get(name);
            assertTrue(material.isValid(), name);
            assertFalse(
                    MaterialPrefix.toolHeadPickaxeGem.isValidFor(material),
                    name + " should not generate toolHeadPickaxeGem");
        }
        for (String name : List.of(
                "Diamond",
                "Emerald",
                "Ruby",
                "Jade",
                "Amber",
                "Glass",
                "NetherStar",
                "Zircon",
                "Zirconium",
                "Ice",
                "Firestone")) {
            var material = GTMaterialRegistry.get(name);
            assertTrue(material.isValid(), name);
            assertTrue(
                    MaterialPrefix.toolHeadPickaxeGem.isValidFor(material),
                    name + " should generate toolHeadPickaxeGem");
        }
        assertTrue(MaterialPrefix.toolHeadPickaxeGem.isValidFor(Materials.Empty));
    }

    @Test
    void constructionPickaxeAndDoubleAxeRequireMachineToolHeads() {
        MaterialTestFixture.ensureInitialized();
        var tier2Only = List.of(
                MaterialPrefix.toolHeadConstructionPickaxe,
                MaterialPrefix.toolHeadAxeDouble,
                MaterialPrefix.toolHeadRawAxeDouble);
        for (String name : List.of(
                "Wood",
                "Stone",
                "Flint",
                "Glass",
                "Ice",
                "Rubber",
                "Plastic",
                "Bone",
                "Blaze",
                "NetherQuartz",
                "CertusQuartz",
                "Sculk")) {
            var material = GTMaterialRegistry.get(name);
            assertTrue(material.isValid(), name);
            assertEquals(1, material.getToolTypes(), name);
            assertTrue(MaterialPrefix.toolHeadPickaxe.isValidFor(material), name);
            assertTrue(MaterialPrefix.toolHeadAxe.isValidFor(material), name);
            for (var prefix : tier2Only) {
                assertFalse(prefix.isValidFor(material), name + " should not generate " + prefix.getName());
            }
        }
        for (String name : List.of("Iron", "Steel", "Bronze", "Diamond", "Ruby", "EnderPearl", "Firestone")) {
            var material = GTMaterialRegistry.get(name);
            assertTrue(material.isValid(), name);
            assertTrue(material.getToolTypes() >= 2, name);
            for (var prefix : tier2Only) {
                assertTrue(prefix.isValidFor(material), name + " should generate " + prefix.getName());
            }
        }
    }

    @Test
    void gradedGemsFollowTransparentCrystalNonPearlRuleAndForcedOverrides() {
        MaterialTestFixture.ensureInitialized();
        var allGraded = List.of(
                MaterialPrefix.gemChipped,
                MaterialPrefix.gemFlawed,
                MaterialPrefix.gemFlawless,
                MaterialPrefix.gemExquisite,
                MaterialPrefix.gemLegendary);
        var upperGraded = List.of(MaterialPrefix.gemFlawless, MaterialPrefix.gemExquisite, MaterialPrefix.gemLegendary);

        for (String name : List.of(
                "Diamond",
                "Emerald",
                "Ruby",
                "Sapphire",
                "Amethyst",
                "Amber",
                "Jade",
                "Glass",
                "NetherStar",
                "Redstone",
                "Glowstone",
                "Nikolite",
                "Realgar",
                "Cinnabar",
                "EnergiumRed",
                "EnergiumCyan",
                "Zircon",
                "Zirconium")) {
            var material = GTMaterialRegistry.get(name);
            assertTrue(material.isValid(), name);
            assertTrue(MaterialPrefix.gem.isValidFor(material), name);
            for (var prefix : allGraded) {
                assertTrue(prefix.isValidFor(material), name + " should generate " + prefix.getName());
            }
        }
        for (String name : List.of(
                "Coal",
                "Charcoal",
                "Flint",
                "Lapis",
                "Lazurite",
                "Sodalite",
                "Apatite",
                "EnderPearl",
                "EnderEye",
                "NetherQuartz",
                "CertusQuartz",
                "Fluorite",
                "RedFluorite",
                "Sulfur",
                "Phosphor",
                "Vibranium",
                "NetherizedDiamond",
                "Proustite",
                "Pyrargyrite")) {
            var material = GTMaterialRegistry.get(name);
            assertTrue(material.isValid(), name);
            assertTrue(MaterialPrefix.gem.isValidFor(material), name);
            for (var prefix : allGraded) {
                assertFalse(prefix.isValidFor(material), name + " should not generate " + prefix.getName());
            }
        }
        for (String name : List.of("Ice", "Firestone", "Salt", "Sylvite", "IodineSalt")) {
            var material = GTMaterialRegistry.get(name);
            assertTrue(material.isValid(), name);
            assertTrue(MaterialPrefix.gem.isValidFor(material), name);
            assertTrue(MaterialPrefix.gemChipped.isValidFor(material), name);
            assertTrue(MaterialPrefix.gemFlawed.isValidFor(material), name);
            for (var prefix : upperGraded) {
                assertFalse(prefix.isValidFor(material), name + " should not generate " + prefix.getName());
            }
        }
        var sugar = GTMaterialRegistry.get("Sugar");
        assertTrue(MaterialPrefix.gemChipped.isValidFor(sugar));
        assertFalse(MaterialPrefix.gem.isValidFor(sugar));
        assertFalse(MaterialPrefix.gemFlawed.isValidFor(sugar));
        for (var prefix : upperGraded) {
            assertFalse(prefix.isValidFor(sugar), "Sugar should not generate " + prefix.getName());
        }
        var tantalum = GTMaterialRegistry.get("Tantalum");
        assertTrue(MaterialPrefix.gem.isValidFor(tantalum));
        for (var prefix : allGraded) {
            assertFalse(prefix.isValidFor(tantalum), "Tantalum should not generate " + prefix.getName());
        }
    }

    @Test
    void builtinMaterialFormsMatchGt6ParityAfterSpuriousFormCleanup() {
        MaterialTestFixture.ensureInitialized();
        var plateAndStick =
                List.of(MaterialPrefix.plate, MaterialPrefix.stick, MaterialPrefix.bolt, MaterialPrefix.screw);
        for (String name : List.of(
                "Alumina", "Salt", "MeatRaw", "Cheese", "Chocolate", "SoylentGreen", "Ashes", "DyeLime", "Cinnamon")) {
            var material = GTMaterialRegistry.get(name);
            assertTrue(material.isValid(), name);
            for (var prefix : plateAndStick) {
                assertFalse(prefix.isValidFor(material), name + " should not generate " + prefix.getName());
            }
        }
        for (String name : List.of("Ashes", "DyeLime", "Cinnamon")) {
            var material = GTMaterialRegistry.get(name);
            assertFalse(MaterialPrefix.foil.isValidFor(material), name);
            assertFalse(MaterialPrefix.bulletGtSmall.isValidFor(material), name);
        }

        var asbestos = GTMaterialRegistry.get("Asbestos");
        assertTrue(MaterialPrefix.plate.isValidFor(asbestos));
        for (var prefix : List.of(MaterialPrefix.stick, MaterialPrefix.bolt, MaterialPrefix.screw)) {
            assertFalse(prefix.isValidFor(asbestos), "Asbestos should not generate " + prefix.getName());
        }
        for (String name : List.of("Wax", "WaxBee", "WaxParaffin")) {
            var material = GTMaterialRegistry.get(name);
            assertTrue(MaterialPrefix.plate.isValidFor(material), name);
            assertTrue(MaterialPrefix.foil.isValidFor(material), name);
            assertTrue(MaterialPrefix.ingot.isValidFor(material), name);
            for (var prefix : List.of(MaterialPrefix.stick, MaterialPrefix.bolt, MaterialPrefix.screw)) {
                assertFalse(prefix.isValidFor(material), name + " should not generate " + prefix.getName());
            }
        }

        for (String name : List.of(
                "Flint",
                "Lapis",
                "Lazurite",
                "Apatite",
                "Fluorite",
                "RedFluorite",
                "Phosphorus",
                "RedPhosphorus",
                "Monazite",
                "Azurite",
                "Eudialyte")) {
            var material = GTMaterialRegistry.get(name);
            assertTrue(material.isValid(), name);
            assertFalse(MaterialPrefix.lens.isValidFor(material), name + " should not generate lens");
        }
        for (String name : List.of("Diamond", "Ruby", "Glass", "Ice")) {
            var material = GTMaterialRegistry.get(name);
            assertTrue(MaterialPrefix.lens.isValidFor(material), name + " should keep lens");
        }

        var titaniumIridium = GTMaterialRegistry.get("TitaniumIridium");
        assertFalse(MaterialPrefix.railGt.isValidFor(titaniumIridium));
        assertTrue(MaterialPrefix.toolHeadArrow.isValidFor(titaniumIridium));
        assertTrue(MaterialPrefix.arrowGtWood.isValidFor(titaniumIridium));
        assertTrue(MaterialForms.has(titaniumIridium, "ARMORS"));
        assertTrue(MaterialForms.has(titaniumIridium, "INGOTS_HOT"));
        assertTrue(MaterialForms.has(titaniumIridium, "PLANTS"));

        var graphene = GTMaterialRegistry.get("Graphene");
        assertTrue(MaterialPrefix.plate.isValidFor(graphene));
        assertTrue(MaterialPrefix.foil.isValidFor(graphene));
        assertTrue(MaterialPrefix.stick.isValidFor(graphene));
        assertTrue(MaterialPrefix.wireFine.isValidFor(graphene));
        for (var prefix : List.of(
                MaterialPrefix.dust,
                MaterialPrefix.ingot,
                MaterialPrefix.ingotDouble,
                MaterialPrefix.plateDouble,
                MaterialPrefix.plateDense)) {
            assertFalse(prefix.isValidFor(graphene), "Graphene should not generate " + prefix.getName());
        }

        var clayBrick = GTMaterialRegistry.get("ClayBrick");
        assertFalse(MaterialPrefix.dust.isValidFor(clayBrick));
        assertEquals(
                new MaterialTarget(new MaterialKey("Ceramic"), GTValues.U),
                PulverizationMaterialHelper.target(new MaterialKey("ClayBrick")).orElseThrow());
        var leather = GTMaterialRegistry.get("Leather");
        assertFalse(MaterialPrefix.dust.isValidFor(leather));
        assertTrue(
                PulverizationMaterialHelper.target(new MaterialKey("Leather")).isEmpty());

        var constructionFoam = GTMaterialRegistry.get("ConstructionFoam");
        assertTrue(constructionFoam.has(MaterialProperty.STONE));
        assertTrue(MaterialPrefix.rockGt.isValidFor(constructionFoam));
    }

    @Test
    void builtinPropertiesAndProcessingFlagsMatchGt6Parity() {
        MaterialTestFixture.ensureInitialized();
        for (String name : List.of(
                "Granite",
                "GraniteRed",
                "GraniteBlack",
                "Apatite",
                "Phosphorite",
                "Lazurite",
                "Sodalite",
                "Monazite",
                "Azurite")) {
            assertFalse(GTMaterialRegistry.get(name).has(MaterialProperty.MAGICAL), name);
        }
        for (String name : List.of("Adamantium", "Blaze", "EnderEye", "NetherStar", "Firestone", "Thaumium")) {
            assertTrue(GTMaterialRegistry.get(name).has(MaterialProperty.MAGICAL), name);
        }

        for (String name : List.of("Granite", "GraniteRed", "GraniteBlack", "ConstructionFoam")) {
            assertTrue(GTMaterialRegistry.get(name).has(MaterialProperty.STONE), name);
        }

        for (String name : List.of("Hafnium", "Phosphorus", "Glyceryl", "Fuel", "Diesel", "Petrol")) {
            var material = GTMaterialRegistry.get(name);
            assertTrue(material.has(MaterialProperty.FLAMMABLE), name);
            assertTrue(material.has(MaterialProperty.EXPLOSIVE), name);
        }
        for (String name : List.of("NaquadahEnriched", "Naquadria")) {
            assertTrue(GTMaterialRegistry.get(name).has(MaterialProperty.EXPLOSIVE), name);
        }
        for (String name : List.of(
                "Tungsten",
                "Blaze",
                "NetherStar",
                "Netherite",
                "AncientDebris",
                "Basalt",
                "Bedrock",
                "Netherrack",
                "Crimsonwood",
                "Warpedwood",
                "Rainbowood")) {
            assertTrue(GTMaterialRegistry.get(name).has(MaterialProperty.UNBURNABLE), name);
        }
        for (String name : List.of("Netherrack", "Crimsonwood", "Warpedwood", "Rainbowood")) {
            assertFalse(GTMaterialRegistry.get(name).has(MaterialProperty.FLAMMABLE), name);
        }

        for (String name : List.of("Boron", "Silicon", "Germanium", "Arsenic", "Antimony", "Tellurium", "Astatine")) {
            var material = GTMaterialRegistry.get(name);
            assertTrue(material.has(MaterialProperty.METALLOID), name);
            assertFalse(material.has(MaterialProperty.METAL), name);
        }
        for (String name : List.of("Hydrogen", "Carbon", "Oxygen", "Sulfur", "Phosphor", "Chlorine", "Helium")) {
            assertTrue(GTMaterialRegistry.get(name).has(MaterialProperty.NONMETAL), name);
        }

        for (String name : List.of(
                "Carborundum",
                "AnnealedCopper",
                "WroughtIron",
                "IronMagnetic",
                "AncientDebris",
                "Efrine",
                "Adamantine")) {
            assertFalse(GTMaterialRegistry.get(name).has(MaterialProperty.ELEMENT), name);
        }
        for (String name : List.of("Carborundum", "AnnealedCopper", "WroughtIron")) {
            assertTrue(GTMaterialRegistry.get(name).has(MaterialProperty.ALLOY), name);
        }
        assertFalse(GTMaterialRegistry.get("Graphene").has(MaterialProperty.ALLOY));

        for (String name : List.of(
                "Salt",
                "Wheat",
                "Rye",
                "Potato",
                "Cheese",
                "Chocolate",
                "Cinnamon",
                "Milk",
                "Honey",
                "Water",
                "WaterDistilled")) {
            assertTrue(
                    MaterialInfoRegistry.hasProcessingFlag(GTMaterialRegistry.get(name), MaterialProcessingFlag.FOOD),
                    name);
        }
        for (String name : List.of("SiliconDioxide", "Nikolite", "Firestone", "RedFluorite")) {
            assertTrue(
                    MaterialInfoRegistry.hasProcessingFlag(
                            GTMaterialRegistry.get(name), MaterialProcessingFlag.CRYSTALLISABLE),
                    name);
        }
    }

    private static long processCount(
            java.util.List<gregtech.engine.material.MaterialDefinition.Declaration> declarations,
            gregtech.api.material.process.MaterialProcessKey<?> key) {
        return declarations.stream()
                .filter(declaration -> !declaration.info().processes().find(key).isEmpty())
                .count();
    }
}
