package gregtech.content.material.catalog;

import gregtech.api.material.MaterialProperty;
import gregtech.api.material.MaterialTextureSet;
import gregtech.engine.material.MaterialDefinition;
import gregtech.engine.material.MaterialInfoDefinition;
import gregtech.engine.material.MaterialProcessingFlag;
import java.util.ArrayList;
import java.util.List;

/** Canonical declarations migrated from the GT6 MT/TD import and the port's explicit corrections.
 * Historical extraction tools are unavailable; these declarations are maintained directly.
 * Intrinsic facts only: recipe sources and world-generation remain owned by their providers. */
public final class ElementMaterials {
    private ElementMaterials() {}

    public static List<MaterialDefinition.Declaration> definitions() {
        var result = new ArrayList<MaterialDefinition.Declaration>();
        part0(result);
        part1(result);
        part2(result);
        part3(result);
        part4(result);
        part5(result);
        part6(result);
        part7(result);
        part8(result);
        part9(result);
        part10(result);
        return List.copyOf(result);
    }

    private static void part0(List<MaterialDefinition.Declaration> result) {
        result.add(MaterialDefinition.builder(890, "Actinium")
                .displayName("Actinium")
                .color(0x7D7101)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(1323)
                .boilingPointKelvin(3471)
                .density(10.07F)
                .chemicalFormula("Ac")
                .atomicProperties(89, 89, 136, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE)
                .localName("Ac")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("Ac")
                .build());
        result.add(MaterialDefinition.builder(2220, "Adamantium")
                .displayName("Adamantium")
                .color(0xFFFFFF)
                .texture(MaterialTextureSet.SHINY)
                .meltingPointKelvin(5225)
                .boilingPointKelvin(14528)
                .density(13.356248F)
                .chemicalFormula("Ad")
                .atomicProperties(222, 222, 580, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.DUST,
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM,
                        MaterialProperty.MAGNETIC)
                .properties(MaterialProperty.MOLTEN)
                .localName("Ad")
                .source("gt6ce", "GregTech 6 Community Edition")
                .tools(3, 10.0F, 5120L, 5)
                .crushing("Adamantine", 648648000L)
                .multipliers(2, 1)
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MACHINE_CASINGS",
                        "MACHINE_TOOL_HEADS",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "RAILS",
                        "STICKS",
                        "TOOL_HEADS",
                        "WIRES",
                        "round",
                        "toolHeadArrow",
                        "toolHeadHammer")
                .aliases("Ad")
                .processingFlags(MaterialProcessingFlag.NO_CRUSHED_FORMS, MaterialProcessingFlag.THERMAL_MOLTEN)
                .build());
        result.add(MaterialDefinition.builder(130, "Aluminium")
                .displayName("Aluminium")
                .color(0x80C8F0)
                .texture(MaterialTextureSet.COPPER)
                .meltingPointKelvin(933)
                .boilingPointKelvin(2792)
                .density(2.698F)
                .chemicalFormula("Al")
                .atomicProperties(13, 13, 13, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.DUST,
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM)
                .processingFlags(
                        MaterialProcessingFlag.EXTRUDABLE_SIMPLE,
                        MaterialProcessingFlag.FURNACE,
                        MaterialProcessingFlag.MORTAR,
                        MaterialProcessingFlag.NO_CRUSHED_FORMS,
                        MaterialProcessingFlag.SOFT,
                        MaterialProcessingFlag.THERMAL_MOLTEN)
                .localName("Al")
                .source("TConstruct", "Tinkers Construct")
                .tools(2, 10.0F, 128L, 2)
                .crushing("Alumina", 648648000L)
                .multipliers(2, 1)
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MACHINE_CASINGS",
                        "MACHINE_TOOL_HEADS",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "RAILS",
                        "STICKS",
                        "TOOL_HEADS",
                        "WIRES",
                        "round",
                        "toolHeadArrow",
                        "toolHeadHammer")
                .aliases("Al")
                .build());
        result.add(MaterialDefinition.builder(950, "Americium")
                .displayName("Americium")
                .color(0xC8C801)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(1449)
                .boilingPointKelvin(2880)
                .density(13.69F)
                .chemicalFormula("Am")
                .atomicProperties(95, 95, 150, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE)
                .localName("Am")
                .tools(3, 4.0F, 256L, 2)
                .byproducts("Lead", "Radium", "RareEarth")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MACHINE_CASINGS",
                        "MACHINE_TOOL_HEADS",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "TOOL_HEADS",
                        "WIRES",
                        "round",
                        "toolHeadArrow",
                        "toolHeadHammer")
                .aliases("Am")
                .build());
        result.add(MaterialDefinition.builder(951, "Americium241")
                .displayName("Americium-241")
                .color(0xD2D2D2)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(1449)
                .boilingPointKelvin(2880)
                .density(13.69F)
                .chemicalFormula("Am-241")
                .atomicProperties(95, 95, 146, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE)
                .localName("Am-241")
                .tools(3, 4.0F, 256L, 2)
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MACHINE_CASINGS",
                        "MACHINE_TOOL_HEADS",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "TOOL_HEADS",
                        "WIRES",
                        "round",
                        "toolHeadArrow",
                        "toolHeadHammer")
                .aliases("Am_241")
                .build());
        result.add(MaterialDefinition.builder(952, "Americium242")
                .displayName("Americium-242")
                .color(0xD2D2D2)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(1449)
                .boilingPointKelvin(2880)
                .density(13.69F)
                .chemicalFormula("Am-242")
                .atomicProperties(95, 95, 147, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE)
                .localName("Am-242")
                .tools(3, 4.0F, 256L, 2)
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MACHINE_CASINGS",
                        "MACHINE_TOOL_HEADS",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "TOOL_HEADS",
                        "WIRES",
                        "round",
                        "toolHeadArrow",
                        "toolHeadHammer")
                .aliases("Am_242")
                .build());
        result.add(MaterialDefinition.builder(8744, "AncientDebris")
                .displayName("Ancient Debris")
                .color(0x6E505A)
                .texture(MaterialTextureSet.SPACE)
                .meltingPointKelvin(2011)
                .boilingPointKelvin(3334)
                .density(1.0F)
                .atomicProperties(0, 0, 0, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.MAGNETIC)
                .localName("Ancient")
                .source("netheriteplus", "Netherite Plus")
                .tools(0, 1.0F, 16L, 3)
                .byproducts("Soulsand", "Efrine", "Huebnerite", "Firestone")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .processingFlags(MaterialProcessingFlag.THERMAL_MOLTEN, MaterialProcessingFlag.WASH_MERCURY)
                .build());
        result.add(MaterialDefinition.builder(510, "Antimony")
                .displayName("Antimony")
                .color(0xDCDCF0)
                .texture(MaterialTextureSet.COPPER)
                .meltingPointKelvin(903)
                .boilingPointKelvin(1860)
                .density(6.685F)
                .chemicalFormula("Sb")
                .atomicProperties(51, 51, 70, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM)
                .processingFlags(
                        MaterialProcessingFlag.EXTRUDABLE_SIMPLE,
                        MaterialProcessingFlag.FURNACE,
                        MaterialProcessingFlag.MORTAR,
                        MaterialProcessingFlag.SOFT,
                        MaterialProcessingFlag.THERMAL_MOLTEN)
                .localName("Sb")
                .byproducts("Zinc", "Realgar", "Cinnabar", "Galena", "Arsenopyrite", "Pyrite", "Barite", "Calcite")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MACHINE_CASINGS",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("Sb")
                .build());
        result.add(MaterialDefinition.builder(180, "Argon")
                .displayName("Argon")
                .color(0x00FF00)
                .texture(MaterialTextureSet.SHINY)
                .meltingPointKelvin(83)
                .boilingPointKelvin(87)
                .density(0.0017837F)
                .chemicalFormula("Ar")
                .atomicProperties(18, 18, 22, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT, MaterialProperty.GAS, MaterialProperty.LIQUID, MaterialProperty.UUM)
                .localName("Ar")
                .forms("CONTAINERS_GAS", "GASES")
                .aliases("Ar")
                .build());
        result.add(MaterialDefinition.builder(330, "Arsenic")
                .displayName("Arsenic")
                .color(0x676756)
                .texture(MaterialTextureSet.SHINY)
                .meltingPointKelvin(887)
                .boilingPointKelvin(1090)
                .density(5.776F)
                .chemicalFormula("As")
                .atomicProperties(33, 33, 42, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM)
                .processingFlags(
                        MaterialProcessingFlag.EXTRUDABLE_SIMPLE,
                        MaterialProcessingFlag.FURNACE,
                        MaterialProcessingFlag.MORTAR,
                        MaterialProcessingFlag.THERMAL_MOLTEN)
                .localName("As")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("As")
                .build());
        result.add(MaterialDefinition.builder(850, "Astatine")
                .displayName("Astatine")
                .color(0x212121)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(575)
                .boilingPointKelvin(610)
                .density(7.0F)
                .chemicalFormula("At")
                .atomicProperties(85, 85, 124, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE)
                .processingFlags(
                        MaterialProcessingFlag.EXTRUDABLE_SIMPLE,
                        MaterialProcessingFlag.FURNACE,
                        MaterialProcessingFlag.MORTAR,
                        MaterialProcessingFlag.THERMAL_MOLTEN)
                .localName("At")
                .forms(
                        "ARMORS",
                        "CONTAINERS_GAS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "GASES",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("At")
                .build());
        result.add(MaterialDefinition.builder(560, "Barium")
                .displayName("Barium")
                .color(0x83824C)
                .texture(MaterialTextureSet.METALLIC)
                .meltingPointKelvin(1000)
                .boilingPointKelvin(2170)
                .density(3.594F)
                .chemicalFormula("Ba")
                .atomicProperties(56, 56, 81, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM)
                .processingFlags(
                        MaterialProcessingFlag.EXTRUDABLE_SIMPLE,
                        MaterialProcessingFlag.FURNACE,
                        MaterialProcessingFlag.MORTAR,
                        MaterialProcessingFlag.THERMAL_MOLTEN)
                .localName("Ba")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("Ba")
                .build());
        result.add(MaterialDefinition.builder(970, "Berkelium")
                .displayName("Berkelium")
                .color(0x619801)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(1259)
                .boilingPointKelvin(2900)
                .density(14.79F)
                .atomicProperties(97, 97, 152, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE)
                .localName("Bk")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("Bk")
                .build());
        result.add(MaterialDefinition.builder(40, "Beryllium")
                .displayName("Beryllium")
                .color(0x64B464)
                .texture(MaterialTextureSet.METALLIC)
                .meltingPointKelvin(1560)
                .boilingPointKelvin(2742)
                .density(1.85F)
                .chemicalFormula("Be")
                .atomicProperties(4, 4, 5, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM)
                .localName("Be")
                .source("gt6ce", "GregTech 6 Community Edition")
                .tools(2, 14.0F, 64L, 2)
                .byproducts(
                        "Alumina", "Emerald", "Aquamarine", "Morganite", "Goshenite", "Bixbite", "Heliodor", "Maxixe")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MACHINE_CASINGS",
                        "MACHINE_TOOL_HEADS",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "TOOL_HEADS",
                        "WIRES",
                        "round",
                        "toolHeadArrow",
                        "toolHeadHammer")
                .aliases("Be")
                .processingFlags(MaterialProcessingFlag.MORTAR, MaterialProcessingFlag.THERMAL_MOLTEN)
                .build());
        result.add(MaterialDefinition.builder(41, "Beryllium7")
                .displayName("Beryllium-7")
                .color(0x6EBE6E)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(1560)
                .boilingPointKelvin(2742)
                .density(1.85F)
                .chemicalFormula("Be-7")
                .atomicProperties(4, 4, 3, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE)
                .localName("Be-7")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("Be_7")
                .processingFlags(MaterialProcessingFlag.THERMAL_MOLTEN)
                .build());
    }

    private static void part1(List<MaterialDefinition.Declaration> result) {
        result.add(MaterialDefinition.builder(42, "Beryllium8")
                .displayName("Beryllium-8")
                .color(0x6EC86E)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(1560)
                .boilingPointKelvin(2742)
                .density(1.85F)
                .chemicalFormula("Be-8")
                .atomicProperties(4, 4, 4, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE)
                .localName("Be-8")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("Be_8")
                .processingFlags(MaterialProcessingFlag.THERMAL_MOLTEN)
                .build());
        result.add(MaterialDefinition.builder(9840, "Biomass")
                .displayName("Biomass")
                .color(0x00FF00)
                .texture(MaterialTextureSet.FINE)
                .meltingPointKelvin(200)
                .boilingPointKelvin(400)
                .density(1.0F)
                .atomicProperties(43, 43, 55, 0)
                .alpha(255)
                .properties(MaterialProperty.GAS, MaterialProperty.LIQUID)
                .localName("BioMass")
                .source("Forestry", "Forestry")
                .forms("CONTAINERS", "CONTAINERS_FLUID", "LIQUID", "PLANTS")
                .build());
        result.add(MaterialDefinition.builder(830, "Bismuth")
                .displayName("Bismuth")
                .color(0x64A0A0)
                .texture(MaterialTextureSet.COPPER)
                .meltingPointKelvin(544)
                .boilingPointKelvin(1837)
                .density(9.807F)
                .chemicalFormula("Bi")
                .atomicProperties(83, 83, 125, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.MAGNETIC)
                .processingFlags(
                        MaterialProcessingFlag.EXTRUDABLE_SIMPLE,
                        MaterialProcessingFlag.FURNACE,
                        MaterialProcessingFlag.MORTAR,
                        MaterialProcessingFlag.THERMAL_MOLTEN)
                .localName("Bi")
                .source("terrafirmacraft", "TerraFirmaCraft")
                .tools(2, 6.0F, 64L, 1)
                .byproducts("Russellite", "Galena", "Kesterite")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MACHINE_CASINGS",
                        "MACHINE_TOOL_HEADS",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "TOOL_HEADS",
                        "WIRES",
                        "round",
                        "toolHeadArrow",
                        "toolHeadHammer")
                .aliases("Bi")
                .build());
        result.add(MaterialDefinition.builder(1070, "Bohrium")
                .displayName("Bohrium")
                .color(0x6BA302)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(1000)
                .boilingPointKelvin(3000)
                .density(37.1F)
                .atomicProperties(107, 107, 163, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE)
                .processingFlags(
                        MaterialProcessingFlag.FURNACE,
                        MaterialProcessingFlag.EXTRUDABLE_SIMPLE,
                        MaterialProcessingFlag.MORTAR)
                .localName("Bh")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("Bh")
                .build());
        result.add(MaterialDefinition.builder(50, "Boron")
                .displayName("Boron")
                .color(0xFAFAFA)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(2349)
                .boilingPointKelvin(4200)
                .density(2.34F)
                .chemicalFormula("B")
                .atomicProperties(5, 5, 5, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM)
                .localName("B")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("B")
                .processingFlags(MaterialProcessingFlag.THERMAL_MOLTEN)
                .build());
        result.add(MaterialDefinition.builder(51, "Boron11")
                .displayName("Boron-11")
                .color(0xF0F0F0)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(2349)
                .boilingPointKelvin(4200)
                .density(2.34F)
                .chemicalFormula("B-11")
                .atomicProperties(5, 5, 6, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE)
                .localName("B-11")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("B_11")
                .processingFlags(MaterialProcessingFlag.THERMAL_MOLTEN)
                .build());
        result.add(MaterialDefinition.builder(350, "Bromine")
                .displayName("Bromine")
                .color(0x500A0A)
                .texture(MaterialTextureSet.FINE)
                .meltingPointKelvin(265)
                .boilingPointKelvin(332)
                .density(3.122F)
                .chemicalFormula("Br")
                .atomicProperties(35, 35, 45, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.GAS,
                        MaterialProperty.LIQUID,
                        MaterialProperty.MELTING,
                        MaterialProperty.UUM)
                .localName("Br")
                .forms("CONTAINERS_FLUID", "GASES")
                .aliases("Br")
                .build());
        result.add(MaterialDefinition.builder(480, "Cadmium")
                .displayName("Cadmium")
                .color(0x32323C)
                .texture(MaterialTextureSet.SHINY)
                .meltingPointKelvin(594)
                .boilingPointKelvin(1040)
                .density(8.69F)
                .chemicalFormula("Cd")
                .atomicProperties(48, 48, 64, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM)
                .processingFlags(
                        MaterialProcessingFlag.FURNACE,
                        MaterialProcessingFlag.EXTRUDABLE_SIMPLE,
                        MaterialProcessingFlag.MORTAR)
                .localName("Cd")
                .byproducts("Chalcopyrite", "Sphalerite", "Selenium")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("Cd")
                .build());
        result.add(MaterialDefinition.builder(550, "Caesium")
                .displayName("Caesium")
                .color(0x80620B)
                .texture(MaterialTextureSet.SHINY)
                .meltingPointKelvin(301)
                .boilingPointKelvin(944)
                .density(1.873F)
                .chemicalFormula("Cs")
                .atomicProperties(55, 55, 77, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM)
                .processingFlags(
                        MaterialProcessingFlag.EXTRUDABLE_SIMPLE,
                        MaterialProcessingFlag.FURNACE,
                        MaterialProcessingFlag.MORTAR,
                        MaterialProcessingFlag.THERMAL_MOLTEN)
                .localName("Cs")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("Cs")
                .build());
        result.add(MaterialDefinition.builder(200, "Calcium")
                .displayName("Calcium")
                .color(0xFFF5F5)
                .texture(MaterialTextureSet.METALLIC)
                .meltingPointKelvin(1115)
                .boilingPointKelvin(1757)
                .density(1.54F)
                .chemicalFormula("Ca")
                .atomicProperties(20, 20, 20, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM)
                .processingFlags(
                        MaterialProcessingFlag.EXTRUDABLE_SIMPLE,
                        MaterialProcessingFlag.FURNACE,
                        MaterialProcessingFlag.MORTAR,
                        MaterialProcessingFlag.THERMAL_MOLTEN)
                .localName("Ca")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("Ca")
                .build());
        result.add(MaterialDefinition.builder(980, "Californium")
                .displayName("Californium")
                .color(0x629901)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(1173)
                .boilingPointKelvin(1743)
                .density(15.1F)
                .atomicProperties(98, 98, 153, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE)
                .processingFlags(
                        MaterialProcessingFlag.FURNACE,
                        MaterialProcessingFlag.EXTRUDABLE_SIMPLE,
                        MaterialProcessingFlag.MORTAR)
                .localName("Cf")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("Cf")
                .build());
        result.add(MaterialDefinition.builder(60, "Carbon")
                .displayName("Carbon")
                .color(0x141414)
                .texture(MaterialTextureSet.FINE)
                .meltingPointKelvin(3800)
                .boilingPointKelvin(4300)
                .density(2.267F)
                .chemicalFormula("C")
                .atomicProperties(6, 6, 6, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.FLAMMABLE,
                        MaterialProperty.MELTING,
                        MaterialProperty.UUM)
                .properties(MaterialProperty.MOLTEN)
                .localName("C")
                .fuel(800L, "", 0L)
                .forms("DUSTS", "MOLTEN", "ORES", "PLANTS", "STICKS")
                .aliases("C")
                .processingFlags(MaterialProcessingFlag.MORTAR, MaterialProcessingFlag.THERMAL_MOLTEN)
                .build());
        result.add(MaterialDefinition.builder(61, "Carbon13")
                .displayName("Carbon-13")
                .color(0x191919)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(3800)
                .boilingPointKelvin(4300)
                .density(2.267F)
                .chemicalFormula("C-13")
                .atomicProperties(6, 6, 7, 0)
                .alpha(255)
                .properties(MaterialProperty.ELEMENT, MaterialProperty.FLAMMABLE, MaterialProperty.MELTING)
                .properties(MaterialProperty.MOLTEN)
                .localName("C-13")
                .fuel(800L, "", 0L)
                .forms("DUSTS", "MOLTEN", "ORES", "PLANTS")
                .aliases("C_13")
                .processingFlags(MaterialProcessingFlag.THERMAL_MOLTEN)
                .build());
        result.add(MaterialDefinition.builder(62, "Carbon14")
                .displayName("Carbon-14")
                .color(0x1E1E1E)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(3800)
                .boilingPointKelvin(4300)
                .density(2.267F)
                .chemicalFormula("C-14")
                .atomicProperties(6, 6, 8, 0)
                .alpha(255)
                .properties(MaterialProperty.ELEMENT, MaterialProperty.FLAMMABLE, MaterialProperty.MELTING)
                .localName("C-14")
                .fuel(800L, "", 0L)
                .forms("DUSTS", "MOLTEN", "ORES", "PLANTS")
                .aliases("C_14")
                .processingFlags(MaterialProcessingFlag.THERMAL_MOLTEN)
                .build());
        result.add(MaterialDefinition.builder(580, "Cerium")
                .displayName("Cerium")
                .color(0xFFFFBE)
                .texture(MaterialTextureSet.SHINY)
                .meltingPointKelvin(1068)
                .boilingPointKelvin(3716)
                .density(6.77F)
                .chemicalFormula("Ce")
                .atomicProperties(58, 58, 82, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM)
                .processingFlags(
                        MaterialProcessingFlag.FURNACE,
                        MaterialProcessingFlag.EXTRUDABLE_SIMPLE,
                        MaterialProcessingFlag.MORTAR)
                .localName("Ce")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("Ce")
                .build());
    }

    private static void part2(List<MaterialDefinition.Declaration> result) {
        result.add(MaterialDefinition.builder(170, "Chlorine")
                .displayName("Chlorine")
                .color(0x00F0FF)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(171)
                .boilingPointKelvin(239)
                .density(0.003214F)
                .chemicalFormula("Cl")
                .atomicProperties(17, 17, 18, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT, MaterialProperty.GAS, MaterialProperty.LIQUID, MaterialProperty.UUM)
                .localName("Cl")
                .forms("CONTAINERS_FLUID", "GASES")
                .aliases("Cl")
                .build());
        result.add(MaterialDefinition.builder(240, "Chromium")
                .displayName("Chromium")
                .color(0xFFE6E6)
                .texture(MaterialTextureSet.SHINY)
                .meltingPointKelvin(2180)
                .boilingPointKelvin(2944)
                .density(7.15F)
                .chemicalFormula("Cr")
                .atomicProperties(24, 24, 28, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM)
                .localName("Cr")
                .tools(3, 11.0F, 256L, 3)
                .byproducts("Chromite", "Hematite", "MagnesiumCarbonate")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MACHINE_CASINGS",
                        "MACHINE_TOOL_HEADS",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "TOOL_HEADS",
                        "WIRES",
                        "round",
                        "toolHeadArrow",
                        "toolHeadHammer")
                .aliases("Cr")
                .processingFlags(MaterialProcessingFlag.THERMAL_MOLTEN, MaterialProcessingFlag.WASH_FIRESTONE)
                .build());
        result.add(MaterialDefinition.builder(270, "Cobalt")
                .displayName("Cobalt")
                .color(0x5050FA)
                .texture(MaterialTextureSet.METALLIC)
                .meltingPointKelvin(1768)
                .boilingPointKelvin(3200)
                .density(8.86F)
                .chemicalFormula("Co")
                .atomicProperties(27, 27, 32, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM,
                        MaterialProperty.MAGNETIC)
                .localName("Co")
                .source("TConstruct", "Tinkers Construct")
                .tools(3, 5.0F, 256L, 3)
                .byproducts("Cobaltite", "Realgar", "OrangeFluorite", "Pentlandite", "YellowLimonite")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MACHINE_CASINGS",
                        "MACHINE_TOOL_HEADS",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "TOOL_HEADS",
                        "WIRES",
                        "round",
                        "toolHeadArrow",
                        "toolHeadHammer")
                .aliases("Co")
                .processingFlags(
                        MaterialProcessingFlag.MORTAR,
                        MaterialProcessingFlag.THERMAL_MOLTEN,
                        MaterialProcessingFlag.WASH_PERSULFATE)
                .build());
        result.add(MaterialDefinition.builder(278, "Cobalt60")
                .displayName("Cobalt-60")
                .color(0x5A5AFA)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(1768)
                .boilingPointKelvin(3200)
                .density(8.86F)
                .chemicalFormula("Co-60")
                .atomicProperties(27, 27, 33, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.MAGNETIC)
                .localName("Co-60")
                .tools(3, 5.0F, 256L, 3)
                .byproducts("Cobaltite", "Realgar", "OrangeFluorite", "Pentlandite", "YellowLimonite")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MACHINE_CASINGS",
                        "MACHINE_TOOL_HEADS",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "TOOL_HEADS",
                        "WIRES",
                        "round",
                        "toolHeadArrow",
                        "toolHeadHammer")
                .aliases("Co_60")
                .processingFlags(MaterialProcessingFlag.MORTAR, MaterialProcessingFlag.WASH_PERSULFATE)
                .build());
        result.add(MaterialDefinition.builder(1120, "Copernicium")
                .displayName("Copernicium")
                .color(0x70AD96)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(150)
                .boilingPointKelvin(357)
                .density(23.7F)
                .atomicProperties(112, 112, 173, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE)
                .processingFlags(
                        MaterialProcessingFlag.FURNACE,
                        MaterialProcessingFlag.EXTRUDABLE_SIMPLE,
                        MaterialProcessingFlag.MORTAR)
                .localName("Cn")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("Cn")
                .build());
        result.add(MaterialDefinition.builder(290, "Copper")
                .displayName("Copper")
                .color(0xFF825A)
                .texture(MaterialTextureSet.COPPER)
                .meltingPointKelvin(1357)
                .boilingPointKelvin(2835)
                .density(8.96F)
                .chemicalFormula("Cu")
                .atomicProperties(29, 29, 34, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM)
                .processingFlags(
                        MaterialProcessingFlag.EXTRUDABLE_SIMPLE,
                        MaterialProcessingFlag.FURNACE,
                        MaterialProcessingFlag.MORTAR,
                        MaterialProcessingFlag.SOFT,
                        MaterialProcessingFlag.THERMAL_MOLTEN,
                        MaterialProcessingFlag.WASH_PERSULFATE)
                .localName("Cu")
                .source("minecraft", "Minecraft")
                .tools(2, 4.0F, 64L, 0)
                .byproducts("Cobaltite", "Gold", "Nickel", "Malachite", "Arsenic")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MACHINE_CASINGS",
                        "MACHINE_TOOL_HEADS",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "RAILS",
                        "STICKS",
                        "TOOL_HEADS",
                        "WIRES",
                        "round",
                        "toolHeadArrow")
                .aliases("Cu")
                .build());
        result.add(MaterialDefinition.builder(9870, "Creosote")
                .displayName("Creosote Oil")
                .color(0x804000)
                .texture(MaterialTextureSet.FINE)
                .meltingPointKelvin(100)
                .boilingPointKelvin(400)
                .density(1.0F)
                .atomicProperties(43, 43, 55, 0)
                .alpha(255)
                .properties(MaterialProperty.GAS, MaterialProperty.LIQUID)
                .localName("Creosote Oil")
                .source("Railcraft", "Railcraft")
                .forms("CONTAINERS", "CONTAINERS_FLUID", "LIQUID", "PLANTS")
                .build());
        result.add(MaterialDefinition.builder(960, "Curium")
                .displayName("Curium")
                .color(0x609901)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(1613)
                .boilingPointKelvin(3383)
                .density(13.51F)
                .atomicProperties(96, 96, 153, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE)
                .localName("Cm")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("Cm")
                .build());
        result.add(MaterialDefinition.builder(1100, "Darmstadtium")
                .displayName("Darmstadtium")
                .color(0x6EAB02)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(1000)
                .boilingPointKelvin(3000)
                .density(34.8F)
                .atomicProperties(110, 110, 171, 0)
                .alpha(255)
                .properties(MaterialProperty.ELEMENT)
                .localName("Ds")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "round")
                .aliases("Ds")
                .build());
        result.add(MaterialDefinition.builder(11, "Deuterium")
                .displayName("Deuterium")
                .color(0xFFFF00)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(14)
                .boilingPointKelvin(20)
                .density(8.988E-5F)
                .chemicalFormula("D")
                .atomicProperties(1, 1, 1, 0)
                .alpha(255)
                .properties(MaterialProperty.ELEMENT, MaterialProperty.GAS, MaterialProperty.LIQUID)
                .localName("D")
                .forms("CONTAINERS_GAS", "GASES")
                .aliases("D")
                .build());
        result.add(MaterialDefinition.builder(1050, "Dubnium")
                .displayName("Dubnium")
                .color(0x69A302)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(1000)
                .boilingPointKelvin(3000)
                .density(29.3F)
                .atomicProperties(105, 105, 163, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE)
                .processingFlags(
                        MaterialProcessingFlag.FURNACE,
                        MaterialProcessingFlag.EXTRUDABLE_SIMPLE,
                        MaterialProcessingFlag.MORTAR)
                .localName("Db")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("Db")
                .build());
        result.add(MaterialDefinition.builder(1450, "DuraniumElemental")
                .displayName("DuraniumElemental")
                .color(0x4BAFAF)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(1200)
                .boilingPointKelvin(2491)
                .density(20.0F)
                .chemicalFormula("Dn")
                .atomicProperties(145, 145, 190, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.UUM,
                        MaterialProperty.SMITHABLE)
                .localName("Dn")
                .source("gt6ce", "GregTech 6 Community Edition")
                .byproducts("TritaniumDioxide", "Trinium")
                .forms("DUSTS", "MOLTEN", "ORES", "PLANTS")
                .aliases("Dn")
                .processingFlags(MaterialProcessingFlag.EXTRUDABLE_SIMPLE, MaterialProcessingFlag.THERMAL_MOLTEN)
                .build());
        result.add(MaterialDefinition.builder(660, "Dysprosium")
                .displayName("Dysprosium")
                .color(0x426000)
                .texture(MaterialTextureSet.METALLIC)
                .meltingPointKelvin(1680)
                .boilingPointKelvin(2840)
                .density(8.55F)
                .atomicProperties(66, 66, 96, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM)
                .localName("Dy")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("Dy")
                .build());
        result.add(MaterialDefinition.builder(990, "Einsteinium")
                .displayName("Einsteinium")
                .color(0x639901)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(1133)
                .boilingPointKelvin(1269)
                .density(8.84F)
                .atomicProperties(99, 99, 153, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE)
                .processingFlags(
                        MaterialProcessingFlag.FURNACE,
                        MaterialProcessingFlag.EXTRUDABLE_SIMPLE,
                        MaterialProcessingFlag.MORTAR)
                .localName("Es")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("Es")
                .build());
        result.add(MaterialDefinition.builder(680, "Erbium")
                .displayName("Erbium")
                .color(0x446300)
                .texture(MaterialTextureSet.METALLIC)
                .meltingPointKelvin(1802)
                .boilingPointKelvin(3141)
                .density(9.066F)
                .atomicProperties(68, 68, 99, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM)
                .localName("Er")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("Er")
                .build());
    }

    private static void part3(List<MaterialDefinition.Declaration> result) {
        result.add(MaterialDefinition.builder(630, "Europium")
                .displayName("Europium")
                .color(0x3F5800)
                .texture(MaterialTextureSet.METALLIC)
                .meltingPointKelvin(1099)
                .boilingPointKelvin(1802)
                .density(5.243F)
                .atomicProperties(63, 63, 88, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM)
                .processingFlags(
                        MaterialProcessingFlag.FURNACE,
                        MaterialProcessingFlag.EXTRUDABLE_SIMPLE,
                        MaterialProcessingFlag.MORTAR)
                .localName("Eu")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("Eu")
                .build());
        result.add(MaterialDefinition.builder(1170, "Farnsium")
                .displayName("Farnsium")
                .color(0x3C4650)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(673)
                .boilingPointKelvin(823)
                .density(7.2F)
                .chemicalFormula("Fa")
                .atomicProperties(117, 117, 177, 0)
                .alpha(255)
                .properties(MaterialProperty.ELEMENT)
                .localName("Fa")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "round")
                .aliases("Fa")
                .build());
        result.add(MaterialDefinition.builder(1000, "Fermium")
                .displayName("Fermium")
                .color(0x649D00)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(1125)
                .boilingPointKelvin(3000)
                .density(0.0F)
                .atomicProperties(100, 100, 157, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE)
                .processingFlags(
                        MaterialProcessingFlag.FURNACE,
                        MaterialProcessingFlag.EXTRUDABLE_SIMPLE,
                        MaterialProcessingFlag.MORTAR)
                .localName("Fm")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("Fm")
                .build());
        result.add(MaterialDefinition.builder(1140, "Flerovium")
                .displayName("Flerovium")
                .color(0x72AF03)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(340)
                .boilingPointKelvin(420)
                .density(14.0F)
                .atomicProperties(114, 114, 175, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE)
                .processingFlags(
                        MaterialProcessingFlag.FURNACE,
                        MaterialProcessingFlag.EXTRUDABLE_SIMPLE,
                        MaterialProcessingFlag.MORTAR)
                .localName("Fl")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("Fl")
                .build());
        result.add(MaterialDefinition.builder(1148, "Flerovium298")
                .displayName("Flerovium-298")
                .color(0x72B802)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(340)
                .boilingPointKelvin(420)
                .density(14.0F)
                .atomicProperties(114, 114, 184, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE)
                .processingFlags(
                        MaterialProcessingFlag.FURNACE,
                        MaterialProcessingFlag.EXTRUDABLE_SIMPLE,
                        MaterialProcessingFlag.MORTAR)
                .localName("Fl-298")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("Fl_298")
                .build());
        result.add(MaterialDefinition.builder(90, "Fluorine")
                .displayName("Fluorine")
                .color(0x40C000)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(53)
                .boilingPointKelvin(85)
                .density(0.001696F)
                .chemicalFormula("F")
                .atomicProperties(9, 9, 9, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT, MaterialProperty.GAS, MaterialProperty.LIQUID, MaterialProperty.UUM)
                .localName("F")
                .source("RotaryCraft", "RotaryCraft")
                .crushing("Fluorite", 648648000L)
                .multipliers(2, 1)
                .forms("CONTAINERS_GAS", "GASES")
                .aliases("F")
                .processingFlags(MaterialProcessingFlag.NO_ORE_INPUT, MaterialProcessingFlag.NO_CRUSHED_FORMS)
                .build());
        result.add(MaterialDefinition.builder(870, "Francium")
                .displayName("Francium")
                .color(0x578601)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(300)
                .boilingPointKelvin(950)
                .density(1.87F)
                .atomicProperties(87, 87, 134, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE)
                .processingFlags(
                        MaterialProcessingFlag.EXTRUDABLE_SIMPLE,
                        MaterialProcessingFlag.FURNACE,
                        MaterialProcessingFlag.MORTAR,
                        MaterialProcessingFlag.THERMAL_MOLTEN)
                .localName("Fr")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("Fr")
                .build());
        result.add(MaterialDefinition.builder(9860, "Fuel")
                .displayName("Fuel")
                .color(0xFFFF00)
                .texture(MaterialTextureSet.FINE)
                .meltingPointKelvin(100)
                .boilingPointKelvin(400)
                .density(1.0F)
                .atomicProperties(43, 43, 55, 0)
                .alpha(255)
                .properties(MaterialProperty.GAS, MaterialProperty.LIQUID)
                .localName("FuelOil")
                .source("BuildCraft|Core", "BuildCraft")
                .forms("CONTAINERS", "CONTAINERS_FLUID", "LIQUID", "PLANTS")
                .build());
        result.add(MaterialDefinition.builder(640, "Gadolinium")
                .displayName("Gadolinium")
                .color(0x405D00)
                .texture(MaterialTextureSet.METALLIC)
                .meltingPointKelvin(1585)
                .boilingPointKelvin(3546)
                .density(7.895F)
                .atomicProperties(64, 64, 93, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM)
                .localName("Gd")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("Gd")
                .build());
        result.add(MaterialDefinition.builder(310, "Gallium")
                .displayName("Gallium")
                .color(0xDCDCFF)
                .texture(MaterialTextureSet.COPPER)
                .meltingPointKelvin(302)
                .boilingPointKelvin(2477)
                .density(5.907F)
                .chemicalFormula("Ga")
                .atomicProperties(31, 31, 39, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM)
                .processingFlags(
                        MaterialProcessingFlag.FURNACE,
                        MaterialProcessingFlag.EXTRUDABLE_SIMPLE,
                        MaterialProcessingFlag.MORTAR,
                        MaterialProcessingFlag.BRITTLE)
                .localName("Ga")
                .byproducts("Zinc", "Selenium")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("Ga")
                .build());
        result.add(MaterialDefinition.builder(320, "Germanium")
                .displayName("Germanium")
                .color(0xD4D4D4)
                .texture(MaterialTextureSet.COPPER)
                .meltingPointKelvin(1211)
                .boilingPointKelvin(3106)
                .density(5.323F)
                .chemicalFormula("Ge")
                .atomicProperties(32, 32, 40, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.DUST,
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM)
                .processingFlags(
                        MaterialProcessingFlag.EXTRUDABLE_SIMPLE,
                        MaterialProcessingFlag.FURNACE,
                        MaterialProcessingFlag.MORTAR,
                        MaterialProcessingFlag.THERMAL_MOLTEN)
                .localName("Ge")
                .source("Mekanism", "Mekanism")
                .tools(2, 6.0F, 256L, 2)
                .byproducts("Hematite", "Tin", "Chromite")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MACHINE_CASINGS",
                        "MACHINE_TOOL_HEADS",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "TOOL_HEADS",
                        "WIRES",
                        "bouleGt",
                        "plateGem",
                        "round",
                        "toolHeadArrow",
                        "toolHeadHammer")
                .aliases("Ge")
                .build());
        result.add(MaterialDefinition.builder(790, "Gold")
                .displayName("Gold")
                .color(0xFFE650)
                .texture(MaterialTextureSet.SHINY)
                .meltingPointKelvin(1337)
                .boilingPointKelvin(3129)
                .density(19.282F)
                .chemicalFormula("Au")
                .atomicProperties(79, 79, 117, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.DUST,
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM)
                .localName("Au")
                .source("minecraft", "Minecraft")
                .tools(3, 12.5F, 64L, 2)
                .byproducts("Copper", "Nickel", "Cinnabar")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MACHINE_CASINGS",
                        "MACHINE_TOOL_HEADS",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "RAILS",
                        "STICKS",
                        "TOOL_HEADS",
                        "WIRES",
                        "round",
                        "toolHeadArrow",
                        "toolHeadHammer")
                .aliases("Au")
                .processingFlags(
                        MaterialProcessingFlag.MORTAR,
                        MaterialProcessingFlag.SOFT,
                        MaterialProcessingFlag.THERMAL_MOLTEN,
                        MaterialProcessingFlag.WASH_MERCURY)
                .build());
        result.add(MaterialDefinition.builder(791, "Gold198")
                .displayName("Gold-198")
                .color(0xFFE650)
                .texture(MaterialTextureSet.SHINY)
                .meltingPointKelvin(1337)
                .boilingPointKelvin(3129)
                .density(19.282F)
                .chemicalFormula("Au-198")
                .atomicProperties(79, 79, 119, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE)
                .localName("Au-198")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("Au_198")
                .processingFlags(
                        MaterialProcessingFlag.SOFT,
                        MaterialProcessingFlag.THERMAL_MOLTEN,
                        MaterialProcessingFlag.WASH_MERCURY)
                .build());
        result.add(MaterialDefinition.builder(3720, "Gravitonium")
                .displayName("Gravitonium")
                .color(0x003200)
                .texture(MaterialTextureSet.SHINY)
                .meltingPointKelvin(112)
                .boilingPointKelvin(1275)
                .density(1768.8667F)
                .chemicalFormula("Gt")
                .atomicProperties(372, 372, 1330, 0)
                .alpha(255)
                .properties(MaterialProperty.ELEMENT, MaterialProperty.UUM)
                .localName("Gt")
                .forms("CONTAINERS", "PLANTS")
                .aliases("Gt")
                .build());
        result.add(MaterialDefinition.builder(720, "Hafnium")
                .displayName("Hafnium")
                .color(0x8C8C96)
                .texture(MaterialTextureSet.COPPER)
                .meltingPointKelvin(2506)
                .boilingPointKelvin(4876)
                .density(13.31F)
                .chemicalFormula("Hf")
                .atomicProperties(72, 72, 106, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM)
                .localName("Hf")
                .byproducts("Zircon")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("Hf")
                .processingFlags(MaterialProcessingFlag.WASH_FIRESTONE)
                .build());
    }

    private static void part4(List<MaterialDefinition.Declaration> result) {
        result.add(MaterialDefinition.builder(1080, "Hassium")
                .displayName("Hassium")
                .color(0x6CA902)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(1000)
                .boilingPointKelvin(3000)
                .density(40.7F)
                .atomicProperties(108, 108, 169, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE)
                .processingFlags(
                        MaterialProcessingFlag.FURNACE,
                        MaterialProcessingFlag.EXTRUDABLE_SIMPLE,
                        MaterialProcessingFlag.MORTAR)
                .localName("Hs")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("Hs")
                .build());
        result.add(MaterialDefinition.builder(20, "Helium")
                .displayName("Helium")
                .color(0xFFFF78)
                .texture(MaterialTextureSet.SHINY)
                .meltingPointKelvin(1)
                .boilingPointKelvin(4)
                .density(1.785E-4F)
                .chemicalFormula("He")
                .atomicProperties(2, 2, 2, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT, MaterialProperty.GAS, MaterialProperty.LIQUID, MaterialProperty.UUM)
                .localName("He")
                .forms("CONTAINERS_GAS", "GASES")
                .aliases("He")
                .build());
        result.add(MaterialDefinition.builder(21, "Helium3")
                .displayName("Helium-3")
                .color(0xFFFF8C)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(1)
                .boilingPointKelvin(4)
                .density(1.785E-4F)
                .chemicalFormula("He-3")
                .atomicProperties(2, 2, 1, 0)
                .alpha(255)
                .properties(MaterialProperty.ELEMENT, MaterialProperty.GAS, MaterialProperty.LIQUID)
                .localName("He-3")
                .forms("CONTAINERS_GAS", "GASES")
                .aliases("He_3")
                .build());
        result.add(MaterialDefinition.builder(670, "Holmium")
                .displayName("Holmium")
                .color(0xC4969F)
                .texture(MaterialTextureSet.METALLIC)
                .meltingPointKelvin(1734)
                .boilingPointKelvin(2993)
                .density(8.795F)
                .chemicalFormula("Ho")
                .atomicProperties(67, 67, 97, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM,
                        MaterialProperty.MAGNETIC)
                .localName("Ho")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("Ho")
                .build());
        result.add(MaterialDefinition.builder(10, "Hydrogen")
                .displayName("Hydrogen")
                .color(0x0000FF)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(14)
                .boilingPointKelvin(20)
                .density(8.988E-5F)
                .chemicalFormula("H")
                .atomicProperties(1, 1, 0, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT, MaterialProperty.GAS, MaterialProperty.LIQUID, MaterialProperty.UUM)
                .localName("H")
                .forms("CONTAINERS_GAS", "GASES")
                .aliases("H")
                .build());
        result.add(MaterialDefinition.builder(490, "Indium")
                .displayName("Indium")
                .color(0x400080)
                .texture(MaterialTextureSet.SHINY)
                .meltingPointKelvin(429)
                .boilingPointKelvin(2345)
                .density(7.31F)
                .chemicalFormula("In")
                .atomicProperties(49, 49, 65, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM)
                .processingFlags(
                        MaterialProcessingFlag.FURNACE,
                        MaterialProcessingFlag.EXTRUDABLE_SIMPLE,
                        MaterialProcessingFlag.MORTAR)
                .localName("In")
                .source("ReactorCraft", "ReactorCraft")
                .byproducts("Selenium")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("In")
                .build());
        result.add(MaterialDefinition.builder(530, "Iodine")
                .displayName("Iodine")
                .color(0xFFF0F0)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(386)
                .boilingPointKelvin(457)
                .density(4.93F)
                .chemicalFormula("I")
                .atomicProperties(53, 53, 74, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT, MaterialProperty.GAS, MaterialProperty.LIQUID, MaterialProperty.UUM)
                .localName("I")
                .source("Forestry", "Forestry")
                .forms("DUSTS", "GASES", "GEMS", "ORES", "PLANTS", "PROJECTILES")
                .aliases("I")
                .build());
        result.add(MaterialDefinition.builder(770, "Iridium")
                .displayName("Iridium")
                .color(0xF0F0F5)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(2719)
                .boilingPointKelvin(4701)
                .density(22.56F)
                .chemicalFormula("Ir")
                .atomicProperties(77, 77, 115, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM)
                .localName("Ir")
                .source("IC2", "IndustrialCraft 2")
                .tools(3, 6.0F, 5120L, 4)
                .byproducts("Platinum", "OsmiumElemental", "Rhodium")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MACHINE_CASINGS",
                        "MACHINE_TOOL_HEADS",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "TOOL_HEADS",
                        "WIRES",
                        "round",
                        "toolHeadArrow",
                        "toolHeadHammer")
                .aliases("Ir")
                .processingFlags(MaterialProcessingFlag.THERMAL_MOLTEN)
                .build());
        result.add(MaterialDefinition.builder(260, "Iron")
                .displayName("Iron")
                .color(0xC8C8C8)
                .texture(MaterialTextureSet.METALLIC)
                .meltingPointKelvin(1811)
                .boilingPointKelvin(3134)
                .density(7.874F)
                .chemicalFormula("Fe")
                .atomicProperties(26, 26, 30, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.NEVER_FURNACE,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM,
                        MaterialProperty.MAGNETIC)
                .localName("Fe")
                .source("minecraft", "Minecraft")
                .tools(3, 6.0F, 256L, 2)
                .crushing("Hematite", 648648000L)
                .multipliers(3, 1)
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MACHINE_CASINGS",
                        "MACHINE_TOOL_HEADS",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "RAILS",
                        "STICKS",
                        "TOOL_HEADS",
                        "WIRES",
                        "round",
                        "toolHeadArrow",
                        "toolHeadHammer")
                .aliases("Fe")
                .processingFlags(
                        MaterialProcessingFlag.MORTAR,
                        MaterialProcessingFlag.NO_CRUSHED_FORMS,
                        MaterialProcessingFlag.THERMAL_MOLTEN)
                .build());
        result.add(MaterialDefinition.builder(360, "Krypton")
                .displayName("Krypton")
                .color(0x80FF80)
                .texture(MaterialTextureSet.DIAMOND)
                .meltingPointKelvin(115)
                .boilingPointKelvin(119)
                .density(0.003733F)
                .chemicalFormula("Kr")
                .atomicProperties(36, 36, 48, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT, MaterialProperty.GAS, MaterialProperty.LIQUID, MaterialProperty.UUM)
                .localName("Kr")
                .forms("CONTAINERS_GAS", "GASES")
                .aliases("Kr")
                .build());
        result.add(MaterialDefinition.builder(570, "Lanthanium")
                .displayName("Lanthanium")
                .color(0x5D7575)
                .texture(MaterialTextureSet.METALLIC)
                .meltingPointKelvin(1193)
                .boilingPointKelvin(3737)
                .density(6.145F)
                .chemicalFormula("La")
                .atomicProperties(57, 57, 81, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM)
                .processingFlags(
                        MaterialProcessingFlag.FURNACE,
                        MaterialProcessingFlag.EXTRUDABLE_SIMPLE,
                        MaterialProcessingFlag.MORTAR)
                .localName("La")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("La")
                .build());
        result.add(MaterialDefinition.builder(1030, "Lawrencium")
                .displayName("Lawrencium")
                .color(0x679F00)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(1900)
                .boilingPointKelvin(3000)
                .density(0.0F)
                .atomicProperties(103, 103, 159, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE)
                .localName("Lr")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("Lr")
                .build());
        result.add(MaterialDefinition.builder(820, "Lead")
                .displayName("Lead")
                .color(0x3C286E)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(600)
                .boilingPointKelvin(2022)
                .density(11.342F)
                .chemicalFormula("Pb")
                .atomicProperties(82, 82, 125, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM)
                .processingFlags(
                        MaterialProcessingFlag.EXTRUDABLE_SIMPLE,
                        MaterialProcessingFlag.FURNACE,
                        MaterialProcessingFlag.MORTAR,
                        MaterialProcessingFlag.SOFT,
                        MaterialProcessingFlag.THERMAL_MOLTEN)
                .localName("Pb")
                .source("factorization", "Factorization")
                .tools(2, 8.0F, 64L, 1)
                .byproducts("Silver", "Sulfur")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MACHINE_CASINGS",
                        "MACHINE_TOOL_HEADS",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "TOOL_HEADS",
                        "WIRES",
                        "round",
                        "toolHeadArrow",
                        "toolHeadHammer")
                .aliases("Pb")
                .build());
        result.add(MaterialDefinition.builder(30, "Lithium")
                .displayName("Lithium")
                .color(0xE1DCFF)
                .texture(MaterialTextureSet.ROUGH)
                .meltingPointKelvin(453)
                .boilingPointKelvin(1560)
                .density(0.534F)
                .chemicalFormula("Li")
                .atomicProperties(3, 3, 4, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM)
                .processingFlags(
                        MaterialProcessingFlag.EXTRUDABLE_SIMPLE,
                        MaterialProcessingFlag.FURNACE,
                        MaterialProcessingFlag.MORTAR,
                        MaterialProcessingFlag.THERMAL_MOLTEN,
                        MaterialProcessingFlag.WASH_MERCURY)
                .localName("Li")
                .source("gt6ce", "GregTech 6 Community Edition")
                .fuel(2000L, "", 0L)
                .byproducts("LithiumChloride")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("Li")
                .build());
        result.add(MaterialDefinition.builder(31, "Lithium6")
                .displayName("Lithium-6")
                .color(0xE6E1FF)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(453)
                .boilingPointKelvin(1560)
                .density(0.534F)
                .chemicalFormula("Li-6")
                .atomicProperties(3, 3, 3, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE)
                .processingFlags(
                        MaterialProcessingFlag.EXTRUDABLE_SIMPLE,
                        MaterialProcessingFlag.FURNACE,
                        MaterialProcessingFlag.MORTAR,
                        MaterialProcessingFlag.THERMAL_MOLTEN,
                        MaterialProcessingFlag.WASH_MERCURY)
                .localName("Li-6")
                .fuel(2000L, "", 0L)
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("Li_6")
                .build());
    }

    private static void part5(List<MaterialDefinition.Declaration> result) {
        result.add(MaterialDefinition.builder(1160, "Livermorium")
                .displayName("Livermorium")
                .color(0x74B102)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(708)
                .boilingPointKelvin(1085)
                .density(12.9F)
                .atomicProperties(116, 116, 177, 0)
                .alpha(255)
                .properties(MaterialProperty.ELEMENT)
                .localName("Lv")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "round")
                .aliases("Lv")
                .build());
        result.add(MaterialDefinition.builder(710, "Lutetium")
                .displayName("Lutetium")
                .color(0x476700)
                .texture(MaterialTextureSet.METALLIC)
                .meltingPointKelvin(1925)
                .boilingPointKelvin(3675)
                .density(9.84F)
                .atomicProperties(71, 71, 103, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM)
                .localName("Lu")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("Lu")
                .build());
        result.add(MaterialDefinition.builder(120, "Magnesium")
                .displayName("Magnesium")
                .color(0xFFC8C8)
                .texture(MaterialTextureSet.COPPER)
                .meltingPointKelvin(923)
                .boilingPointKelvin(1363)
                .density(1.738F)
                .chemicalFormula("Mg")
                .atomicProperties(12, 12, 12, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.FLAMMABLE,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM)
                .processingFlags(
                        MaterialProcessingFlag.EXTRUDABLE_SIMPLE,
                        MaterialProcessingFlag.FURNACE,
                        MaterialProcessingFlag.MORTAR,
                        MaterialProcessingFlag.THERMAL_MOLTEN)
                .localName("Mg")
                .fuel(800L, "", 0L)
                .byproducts("Peridot", "MagnesiumCarbonate")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("Mg")
                .build());
        result.add(MaterialDefinition.builder(250, "Manganese")
                .displayName("Manganese")
                .color(0xFAFAFA)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(1519)
                .boilingPointKelvin(2334)
                .density(7.44F)
                .chemicalFormula("Mn")
                .atomicProperties(25, 25, 30, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM,
                        MaterialProperty.MAGNETIC)
                .localName("Mn")
                .tools(3, 7.0F, 256L, 2)
                .byproducts("Pyrolusite", "Hematite", "Chromite")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MACHINE_CASINGS",
                        "MACHINE_TOOL_HEADS",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "TOOL_HEADS",
                        "WIRES",
                        "round",
                        "toolHeadArrow",
                        "toolHeadHammer")
                .aliases("Mn")
                .processingFlags(MaterialProcessingFlag.THERMAL_MOLTEN)
                .build());
        result.add(MaterialDefinition.builder(1090, "Meitnerium")
                .displayName("Meitnerium")
                .color(0x6DA702)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(1000)
                .boilingPointKelvin(3000)
                .density(37.4F)
                .atomicProperties(109, 109, 167, 0)
                .alpha(255)
                .properties(MaterialProperty.ELEMENT)
                .localName("Mt")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "round")
                .aliases("Mt")
                .build());
        result.add(MaterialDefinition.builder(1010, "Mendelevium")
                .displayName("Mendelevium")
                .color(0x659D00)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(1100)
                .boilingPointKelvin(3000)
                .density(0.0F)
                .atomicProperties(101, 101, 157, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE)
                .processingFlags(
                        MaterialProcessingFlag.FURNACE,
                        MaterialProcessingFlag.EXTRUDABLE_SIMPLE,
                        MaterialProcessingFlag.MORTAR)
                .localName("Md")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("Md")
                .build());
        result.add(MaterialDefinition.builder(800, "Mercury")
                .displayName("Mercury")
                .color(0xE6DCDC)
                .texture(MaterialTextureSet.COPPER)
                .meltingPointKelvin(234)
                .boilingPointKelvin(629)
                .density(13.5336F)
                .chemicalFormula("Hg")
                .atomicProperties(80, 80, 120, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM)
                .processingFlags(
                        MaterialProcessingFlag.FURNACE,
                        MaterialProcessingFlag.EXTRUDABLE_SIMPLE,
                        MaterialProcessingFlag.MORTAR)
                .liquid()
                .localName("Hg")
                .source("Thaumcraft", "Thaumcraft")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "LIQUID",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("Hg")
                .build());
        result.add(MaterialDefinition.builder(420, "Molybdenum")
                .displayName("Molybdenum")
                .color(0xB4B4DC)
                .texture(MaterialTextureSet.COPPER)
                .meltingPointKelvin(2896)
                .boilingPointKelvin(4912)
                .density(10.22F)
                .chemicalFormula("Mo")
                .atomicProperties(42, 42, 53, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM)
                .localName("Mo")
                .tools(3, 7.0F, 512L, 2)
                .byproducts("Powellite", "Scheelite", "Rhenium", "Wulfenite", "OsmiumElemental")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MACHINE_CASINGS",
                        "MACHINE_TOOL_HEADS",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "TOOL_HEADS",
                        "WIRES",
                        "round",
                        "toolHeadArrow",
                        "toolHeadHammer")
                .aliases("Mo")
                .processingFlags(MaterialProcessingFlag.THERMAL_MOLTEN, MaterialProcessingFlag.WASH_FIRESTONE)
                .build());
        result.add(MaterialDefinition.builder(1150, "Moscovium")
                .displayName("Moscovium")
                .color(0x73AE02)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(700)
                .boilingPointKelvin(1400)
                .density(13.5F)
                .atomicProperties(115, 115, 174, 0)
                .alpha(255)
                .properties(MaterialProperty.ELEMENT)
                .localName("Mc")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "round")
                .aliases("Mc")
                .build());
        result.add(MaterialDefinition.builder(1740, "Naquadah")
                .displayName("Naquadah")
                .color(0x323232)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(1500)
                .boilingPointKelvin(3000)
                .density(21.0F)
                .chemicalFormula("Nq")
                .atomicProperties(174, 174, 352, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.UUM,
                        MaterialProperty.SMITHABLE)
                .localName("Nq")
                .source("gt6ce", "GregTech 6 Community Edition")
                .tools(3, 6.0F, 1280L, 4)
                .byproducts("DuraniumHexachloride", "TritaniumHexafluoride")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MACHINE_CASINGS",
                        "MACHINE_TOOL_HEADS",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "TOOL_HEADS",
                        "WIRES",
                        "round",
                        "toolHeadArrow",
                        "toolHeadHammer")
                .aliases("Nq")
                .processingFlags(MaterialProcessingFlag.THERMAL_MOLTEN)
                .build());
        result.add(MaterialDefinition.builder(1741, "NaquadahEnriched")
                .displayName("Naquadah-Enriched")
                .color(0x3C3C3C)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(1500)
                .boilingPointKelvin(3000)
                .density(22.0F)
                .chemicalFormula("Nq-528")
                .atomicProperties(174, 174, 354, 0)
                .alpha(255)
                .properties(MaterialProperty.ELEMENT, MaterialProperty.MELTING, MaterialProperty.SMITHABLE)
                .localName("Nq-528")
                .source("gt6ce", "GregTech 6 Community Edition")
                .tools(3, 6.0F, 1280L, 4)
                .crushing("Naquadah", 648648000L)
                .byproducts("Naquadah", "DuraniumHexafluoride")
                .multipliers(2, 1)
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MACHINE_CASINGS",
                        "MACHINE_TOOL_HEADS",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "TOOL_HEADS",
                        "WIRES",
                        "round",
                        "toolHeadArrow",
                        "toolHeadHammer")
                .aliases("Nq_528")
                .processingFlags(MaterialProcessingFlag.THERMAL_MOLTEN)
                .build());
        result.add(MaterialDefinition.builder(1742, "Naquadria")
                .displayName("Naquadria")
                .color(0x1E1E1E)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(1500)
                .boilingPointKelvin(3000)
                .density(20.0F)
                .chemicalFormula("Nq-522")
                .atomicProperties(174, 174, 348, 0)
                .alpha(255)
                .properties(MaterialProperty.ELEMENT, MaterialProperty.MELTING, MaterialProperty.SMITHABLE)
                .localName("Nq-522")
                .source("gt6ce", "GregTech 6 Community Edition")
                .tools(3, 1.0F, 512L, 4)
                .crushing("Naquadah", 648648000L)
                .byproducts("Naquadah", "TritaniumHexafluoride")
                .multipliers(4, 1)
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MACHINE_CASINGS",
                        "MACHINE_TOOL_HEADS",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "TOOL_HEADS",
                        "WIRES",
                        "round",
                        "toolHeadArrow",
                        "toolHeadHammer")
                .aliases("Nq_522")
                .processingFlags(MaterialProcessingFlag.THERMAL_MOLTEN)
                .build());
        result.add(MaterialDefinition.builder(600, "Neodymium")
                .displayName("Neodymium")
                .color(0x646464)
                .texture(MaterialTextureSet.SHINY)
                .meltingPointKelvin(1297)
                .boilingPointKelvin(3347)
                .density(7.007F)
                .chemicalFormula("Nd")
                .atomicProperties(60, 60, 84, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM,
                        MaterialProperty.MAGNETIC)
                .localName("Nd")
                .source("hbm", "HBM's Nuclear Tech Mod")
                .tools(3, 6.0F, 512L, 3)
                .byproducts("Monazite", "RareEarth")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MACHINE_CASINGS",
                        "MACHINE_TOOL_HEADS",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "TOOL_HEADS",
                        "WIRES",
                        "round",
                        "toolHeadArrow",
                        "toolHeadHammer")
                .aliases("Nd")
                .processingFlags(MaterialProcessingFlag.THERMAL_MOLTEN)
                .build());
        result.add(MaterialDefinition.builder(100, "Neon")
                .displayName("Neon")
                .color(0xFAB4B4)
                .texture(MaterialTextureSet.SHINY)
                .meltingPointKelvin(24)
                .boilingPointKelvin(27)
                .density(8.999E-4F)
                .chemicalFormula("Ne")
                .atomicProperties(10, 10, 10, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT, MaterialProperty.GAS, MaterialProperty.LIQUID, MaterialProperty.UUM)
                .localName("Ne")
                .forms("CONTAINERS_GAS", "GASES")
                .aliases("Ne")
                .build());
        result.add(MaterialDefinition.builder(930, "Neptunium")
                .displayName("Neptunium")
                .color(0x4E5A4E)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(917)
                .boilingPointKelvin(4273)
                .density(20.45F)
                .chemicalFormula("Np")
                .atomicProperties(93, 93, 144, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE)
                .processingFlags(
                        MaterialProcessingFlag.FURNACE,
                        MaterialProcessingFlag.EXTRUDABLE_SIMPLE,
                        MaterialProcessingFlag.MORTAR)
                .localName("Np")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("Np")
                .build());
    }

    private static void part6(List<MaterialDefinition.Declaration> result) {
        result.add(MaterialDefinition.builder(280, "Nickel")
                .displayName("Nickel")
                .color(0xFAFAC8)
                .texture(MaterialTextureSet.METALLIC)
                .meltingPointKelvin(1728)
                .boilingPointKelvin(3186)
                .density(8.912F)
                .chemicalFormula("Ni")
                .atomicProperties(28, 28, 30, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM,
                        MaterialProperty.MAGNETIC)
                .localName("Ni")
                .source("ThermalExpansion", "Thermal Expansion")
                .tools(2, 6.0F, 64L, 2)
                .byproducts("Cobaltite", "Cooperite", "Hematite", "Pentlandite")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MACHINE_CASINGS",
                        "MACHINE_TOOL_HEADS",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "TOOL_HEADS",
                        "WIRES",
                        "round",
                        "toolHeadArrow",
                        "toolHeadHammer")
                .aliases("Ni")
                .processingFlags(
                        MaterialProcessingFlag.MORTAR,
                        MaterialProcessingFlag.THERMAL_MOLTEN,
                        MaterialProcessingFlag.WASH_PERSULFATE)
                .build());
        result.add(MaterialDefinition.builder(1130, "Nihonium")
                .displayName("Nihonium")
                .color(0x71AB02)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(700)
                .boilingPointKelvin(1400)
                .density(16.0F)
                .atomicProperties(113, 113, 171, 0)
                .alpha(255)
                .properties(MaterialProperty.ELEMENT)
                .localName("Nh")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "round")
                .aliases("Nh")
                .build());
        result.add(MaterialDefinition.builder(410, "Niobium")
                .displayName("Niobium")
                .color(0xBEB4C8)
                .texture(MaterialTextureSet.METALLIC)
                .meltingPointKelvin(2750)
                .boilingPointKelvin(5017)
                .density(8.57F)
                .chemicalFormula("Nb")
                .atomicProperties(41, 41, 53, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM)
                .localName("Nb")
                .source("hbm", "HBM's Nuclear Tech Mod")
                .crushing("Columbite", 648648000L)
                .multipliers(2, 1)
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("Nb")
                .processingFlags(MaterialProcessingFlag.WASH_FIRESTONE, MaterialProcessingFlag.NO_CRUSHED_FORMS)
                .build());
        result.add(MaterialDefinition.builder(70, "Nitrogen")
                .displayName("Nitrogen")
                .color(0x0096C8)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(63)
                .boilingPointKelvin(77)
                .density(0.0012506F)
                .chemicalFormula("N")
                .atomicProperties(7, 7, 7, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT, MaterialProperty.GAS, MaterialProperty.LIQUID, MaterialProperty.UUM)
                .localName("N")
                .forms("CONTAINERS_GAS", "GASES")
                .aliases("N")
                .build());
        result.add(MaterialDefinition.builder(1020, "Nobelium")
                .displayName("Nobelium")
                .color(0x669D00)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(1100)
                .boilingPointKelvin(3000)
                .density(0.0F)
                .atomicProperties(102, 102, 157, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE)
                .processingFlags(
                        MaterialProcessingFlag.FURNACE,
                        MaterialProcessingFlag.EXTRUDABLE_SIMPLE,
                        MaterialProcessingFlag.MORTAR)
                .localName("No")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("No")
                .build());
        result.add(MaterialDefinition.builder(1180, "Oganesson")
                .displayName("Oganesson")
                .color(0x76B002)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(258)
                .boilingPointKelvin(263)
                .density(5.0F)
                .atomicProperties(118, 118, 176, 0)
                .alpha(255)
                .properties(MaterialProperty.ELEMENT)
                .localName("Og")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "round")
                .aliases("Og")
                .build());
        result.add(MaterialDefinition.builder(760, "OsmiumElemental")
                .displayName("Osmium")
                .color(0x3232FF)
                .texture(MaterialTextureSet.METALLIC)
                .meltingPointKelvin(3306)
                .boilingPointKelvin(5285)
                .density(22.61F)
                .chemicalFormula("Os")
                .atomicProperties(76, 76, 114, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM)
                .localName("Os")
                .tools(3, 16.0F, 1280L, 4)
                .byproducts("Iridium", "Platinum", "Ruthenium")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MACHINE_CASINGS",
                        "MACHINE_TOOL_HEADS",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "RAILS",
                        "STICKS",
                        "TOOL_HEADS",
                        "WIRES",
                        "round",
                        "toolHeadArrow",
                        "toolHeadHammer")
                .aliases("Os", "Osmium")
                .processingFlags(MaterialProcessingFlag.THERMAL_MOLTEN)
                .build());
        result.add(MaterialDefinition.builder(80, "Oxygen")
                .displayName("Oxygen")
                .color(0x0064C8)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(54)
                .boilingPointKelvin(90)
                .density(0.001429F)
                .chemicalFormula("O")
                .atomicProperties(8, 8, 8, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT, MaterialProperty.GAS, MaterialProperty.LIQUID, MaterialProperty.UUM)
                .localName("O")
                .forms("CONTAINERS_GAS", "GASES")
                .aliases("O")
                .build());
        result.add(MaterialDefinition.builder(460, "Palladium")
                .displayName("Palladium")
                .color(0x808080)
                .texture(MaterialTextureSet.SHINY)
                .meltingPointKelvin(1828)
                .boilingPointKelvin(3236)
                .density(12.02F)
                .chemicalFormula("Pd")
                .atomicProperties(46, 46, 60, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.DUST,
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM)
                .localName("Pd")
                .tools(3, 8.0F, 512L, 2)
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MACHINE_CASINGS",
                        "MACHINE_TOOL_HEADS",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "TOOL_HEADS",
                        "WIRES",
                        "round",
                        "toolHeadArrow",
                        "toolHeadHammer")
                .aliases("Pd")
                .build());
        result.add(MaterialDefinition.builder(9864, "Petrol")
                .displayName("Petrol")
                .color(0xFF0000)
                .texture(MaterialTextureSet.FINE)
                .meltingPointKelvin(100)
                .boilingPointKelvin(400)
                .density(1.0F)
                .atomicProperties(43, 43, 55, 0)
                .alpha(255)
                .properties(MaterialProperty.GAS, MaterialProperty.LIQUID)
                .localName("Gasoline")
                .forms("CONTAINERS", "CONTAINERS_FLUID", "LIQUID", "PLANTS")
                .build());
        result.add(MaterialDefinition.builder(150, "Phosphor")
                .displayName("Phosphor")
                .color(0xFFFF00)
                .texture(MaterialTextureSet.FINE)
                .meltingPointKelvin(317)
                .boilingPointKelvin(550)
                .density(1.82F)
                .chemicalFormula("P")
                .atomicProperties(15, 15, 15, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.EXPLOSIVE,
                        MaterialProperty.FLAMMABLE,
                        MaterialProperty.UUM)
                .localName("P")
                .fuel(1000L, "", 0L)
                .byproducts("Phosphorus", "Apatite", "YellowFluorite", "Phosphate", "RedPhosphorus", "WhitePhosphorus")
                .forms("DUSTS", "GEMS", "ORES", "PLANTS", "PROJECTILES")
                .aliases("P")
                .processingFlags(MaterialProcessingFlag.MORTAR, MaterialProcessingFlag.BRITTLE)
                .build());
        result.add(MaterialDefinition.builder(780, "Platinum")
                .displayName("Platinum")
                .color(0x64B4FA)
                .texture(MaterialTextureSet.SHINY)
                .meltingPointKelvin(2041)
                .boilingPointKelvin(4098)
                .density(21.46F)
                .chemicalFormula("Pt")
                .atomicProperties(78, 78, 117, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM)
                .localName("Pt")
                .source("ThermalExpansion", "Thermal Expansion")
                .tools(3, 15.0F, 64L, 2)
                .byproducts("Nickel", "Iridium", "Palladium")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MACHINE_CASINGS",
                        "MACHINE_TOOL_HEADS",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "RAILS",
                        "STICKS",
                        "TOOL_HEADS",
                        "WIRES",
                        "round",
                        "toolHeadArrow",
                        "toolHeadHammer")
                .aliases("Pt")
                .processingFlags(
                        MaterialProcessingFlag.MORTAR,
                        MaterialProcessingFlag.THERMAL_MOLTEN,
                        MaterialProcessingFlag.WASH_MERCURY)
                .build());
        result.add(MaterialDefinition.builder(940, "Plutonium")
                .displayName("Plutonium")
                .color(0xF03232)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(912)
                .boilingPointKelvin(3501)
                .density(19.84F)
                .chemicalFormula("Pu")
                .atomicProperties(94, 94, 150, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE)
                .processingFlags(
                        MaterialProcessingFlag.FURNACE,
                        MaterialProcessingFlag.EXTRUDABLE_SIMPLE,
                        MaterialProcessingFlag.MORTAR)
                .localName("Pu")
                .source("IC2", "IndustrialCraft 2")
                .tools(3, 6.0F, 512L, 3)
                .byproducts("Lead", "Radium", "RareEarth")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MACHINE_CASINGS",
                        "MACHINE_TOOL_HEADS",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "TOOL_HEADS",
                        "WIRES",
                        "round",
                        "toolHeadArrow",
                        "toolHeadHammer")
                .aliases("Pu")
                .build());
        result.add(MaterialDefinition.builder(946, "Plutonium238")
                .displayName("Plutonium-238")
                .color(0xFA1E1E)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(912)
                .boilingPointKelvin(3501)
                .density(19.84F)
                .chemicalFormula("Pu-238")
                .atomicProperties(94, 94, 144, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE)
                .processingFlags(
                        MaterialProcessingFlag.FURNACE,
                        MaterialProcessingFlag.EXTRUDABLE_SIMPLE,
                        MaterialProcessingFlag.MORTAR)
                .localName("Pu-238")
                .source("hbm", "HBM's Nuclear Tech Mod")
                .tools(3, 6.0F, 512L, 3)
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MACHINE_CASINGS",
                        "MACHINE_TOOL_HEADS",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "TOOL_HEADS",
                        "WIRES",
                        "round",
                        "toolHeadArrow",
                        "toolHeadHammer")
                .aliases("Pu_238")
                .build());
        result.add(MaterialDefinition.builder(947, "Plutonium239")
                .displayName("Plutonium-239")
                .color(0xEB3232)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(912)
                .boilingPointKelvin(3501)
                .density(19.84F)
                .chemicalFormula("Pu-239")
                .atomicProperties(94, 94, 145, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE)
                .processingFlags(
                        MaterialProcessingFlag.FURNACE,
                        MaterialProcessingFlag.EXTRUDABLE_SIMPLE,
                        MaterialProcessingFlag.MORTAR)
                .localName("Pu-239")
                .tools(3, 6.0F, 512L, 3)
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MACHINE_CASINGS",
                        "MACHINE_TOOL_HEADS",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "TOOL_HEADS",
                        "WIRES",
                        "round",
                        "toolHeadArrow",
                        "toolHeadHammer")
                .aliases("Pu_239")
                .build());
    }

    private static void part7(List<MaterialDefinition.Declaration> result) {
        result.add(MaterialDefinition.builder(942, "Plutonium240")
                .displayName("Plutonium-240")
                .color(0xEB1E1E)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(912)
                .boilingPointKelvin(3501)
                .density(19.84F)
                .chemicalFormula("Pu-240")
                .atomicProperties(94, 94, 146, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE)
                .processingFlags(
                        MaterialProcessingFlag.FURNACE,
                        MaterialProcessingFlag.EXTRUDABLE_SIMPLE,
                        MaterialProcessingFlag.MORTAR)
                .localName("Pu-240")
                .source("hbm", "HBM's Nuclear Tech Mod")
                .tools(3, 6.0F, 512L, 3)
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MACHINE_CASINGS",
                        "MACHINE_TOOL_HEADS",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "TOOL_HEADS",
                        "WIRES",
                        "round",
                        "toolHeadArrow",
                        "toolHeadHammer")
                .aliases("Pu_240")
                .build());
        result.add(MaterialDefinition.builder(943, "Plutonium241")
                .displayName("Plutonium-241")
                .color(0xF54646)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(912)
                .boilingPointKelvin(3501)
                .density(19.84F)
                .chemicalFormula("Pu-241")
                .atomicProperties(94, 94, 147, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE)
                .processingFlags(
                        MaterialProcessingFlag.FURNACE,
                        MaterialProcessingFlag.EXTRUDABLE_SIMPLE,
                        MaterialProcessingFlag.MORTAR)
                .localName("Pu-241")
                .tools(3, 6.0F, 512L, 3)
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MACHINE_CASINGS",
                        "MACHINE_TOOL_HEADS",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "TOOL_HEADS",
                        "WIRES",
                        "round",
                        "toolHeadArrow",
                        "toolHeadHammer")
                .aliases("Pu_241")
                .build());
        result.add(MaterialDefinition.builder(945, "Plutonium243")
                .displayName("Plutonium-243")
                .color(0xFA4602)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(912)
                .boilingPointKelvin(3501)
                .density(19.84F)
                .chemicalFormula("Pu-243")
                .atomicProperties(94, 94, 149, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE)
                .processingFlags(
                        MaterialProcessingFlag.FURNACE,
                        MaterialProcessingFlag.EXTRUDABLE_SIMPLE,
                        MaterialProcessingFlag.MORTAR)
                .localName("Pu-243")
                .tools(3, 6.0F, 512L, 3)
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MACHINE_CASINGS",
                        "MACHINE_TOOL_HEADS",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "TOOL_HEADS",
                        "WIRES",
                        "round",
                        "toolHeadArrow",
                        "toolHeadHammer")
                .aliases("Pu_243")
                .build());
        result.add(MaterialDefinition.builder(840, "Polonium")
                .displayName("Polonium")
                .color(0x547C01)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(527)
                .boilingPointKelvin(1235)
                .density(9.32F)
                .atomicProperties(84, 84, 124, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE)
                .processingFlags(
                        MaterialProcessingFlag.FURNACE,
                        MaterialProcessingFlag.EXTRUDABLE_SIMPLE,
                        MaterialProcessingFlag.MORTAR)
                .localName("Po")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("Po")
                .build());
        result.add(MaterialDefinition.builder(190, "Potassium")
                .displayName("Potassium")
                .color(0xFAFAFA)
                .texture(MaterialTextureSet.ROUGH)
                .meltingPointKelvin(336)
                .boilingPointKelvin(1032)
                .density(0.862F)
                .chemicalFormula("K")
                .atomicProperties(19, 19, 20, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM)
                .processingFlags(
                        MaterialProcessingFlag.EXTRUDABLE_SIMPLE,
                        MaterialProcessingFlag.FURNACE,
                        MaterialProcessingFlag.MORTAR,
                        MaterialProcessingFlag.THERMAL_MOLTEN)
                .localName("K")
                .source("Railcraft", "Railcraft")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("K")
                .build());
        result.add(MaterialDefinition.builder(590, "Praseodymium")
                .displayName("Praseodymium")
                .color(0x3B5100)
                .texture(MaterialTextureSet.METALLIC)
                .meltingPointKelvin(1208)
                .boilingPointKelvin(3793)
                .density(6.773F)
                .atomicProperties(59, 59, 81, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM)
                .localName("Pr")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("Pr")
                .build());
        result.add(MaterialDefinition.builder(610, "Promethium")
                .displayName("Promethium")
                .color(0x3D5302)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(1315)
                .boilingPointKelvin(3273)
                .density(7.26F)
                .atomicProperties(61, 61, 83, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE)
                .localName("Pm")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("Pm")
                .build());
        result.add(MaterialDefinition.builder(910, "Protactinium")
                .displayName("Protactinium")
                .color(0x5B8A01)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(1841)
                .boilingPointKelvin(4300)
                .density(15.37F)
                .atomicProperties(91, 91, 138, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE)
                .localName("Pa")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("Pa")
                .build());
        result.add(MaterialDefinition.builder(880, "Radium")
                .displayName("Radium")
                .color(0xFFFFCD)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(973)
                .boilingPointKelvin(2010)
                .density(5.5F)
                .chemicalFormula("Ra")
                .atomicProperties(88, 88, 138, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE)
                .processingFlags(
                        MaterialProcessingFlag.EXTRUDABLE_SIMPLE,
                        MaterialProcessingFlag.FURNACE,
                        MaterialProcessingFlag.MORTAR,
                        MaterialProcessingFlag.THERMAL_MOLTEN)
                .localName("Ra")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("Ra")
                .build());
        result.add(MaterialDefinition.builder(860, "Radon")
                .displayName("Radon")
                .color(0xFF00FF)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(202)
                .boilingPointKelvin(211)
                .density(0.00973F)
                .chemicalFormula("Rn")
                .atomicProperties(86, 86, 134, 0)
                .alpha(255)
                .properties(MaterialProperty.ELEMENT, MaterialProperty.GAS, MaterialProperty.LIQUID)
                .localName("Rn")
                .forms("CONTAINERS_GAS", "GASES")
                .aliases("Rn")
                .build());
        result.add(MaterialDefinition.builder(750, "Rhenium")
                .displayName("Rhenium")
                .color(0xFFFFC8)
                .texture(MaterialTextureSet.SHINY)
                .meltingPointKelvin(3459)
                .boilingPointKelvin(5869)
                .density(21.02F)
                .chemicalFormula("Re")
                .atomicProperties(75, 75, 111, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM)
                .localName("Re")
                .byproducts("Chalcopyrite", "Molybdenite")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("Re")
                .build());
        result.add(MaterialDefinition.builder(450, "Rhodium")
                .displayName("Rhodium")
                .color(0x909090)
                .texture(MaterialTextureSet.SHINY)
                .meltingPointKelvin(2237)
                .boilingPointKelvin(3968)
                .density(12.41F)
                .chemicalFormula("Rh")
                .atomicProperties(45, 45, 58, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM)
                .localName("Rh")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("Rh")
                .build());
        result.add(MaterialDefinition.builder(1110, "Roentgenium")
                .displayName("Roentgenium")
                .color(0x6FA902)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(1000)
                .boilingPointKelvin(3000)
                .density(28.7F)
                .atomicProperties(111, 111, 169, 0)
                .alpha(255)
                .properties(MaterialProperty.ELEMENT)
                .localName("Rg")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "round")
                .aliases("Rg")
                .build());
        result.add(MaterialDefinition.builder(370, "Rubidium")
                .displayName("Rubidium")
                .color(0xF01E1E)
                .texture(MaterialTextureSet.SHINY)
                .meltingPointKelvin(312)
                .boilingPointKelvin(961)
                .density(1.532F)
                .chemicalFormula("Rb")
                .atomicProperties(37, 37, 48, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM)
                .processingFlags(
                        MaterialProcessingFlag.EXTRUDABLE_SIMPLE,
                        MaterialProcessingFlag.FURNACE,
                        MaterialProcessingFlag.MORTAR,
                        MaterialProcessingFlag.THERMAL_MOLTEN)
                .localName("Rb")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("Rb")
                .build());
        result.add(MaterialDefinition.builder(440, "Ruthenium")
                .displayName("Ruthenium")
                .color(0x9B9B9B)
                .texture(MaterialTextureSet.SHINY)
                .meltingPointKelvin(2607)
                .boilingPointKelvin(4423)
                .density(12.37F)
                .chemicalFormula("Ru")
                .atomicProperties(44, 44, 57, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM)
                .localName("Ru")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("Ru")
                .build());
    }

    private static void part8(List<MaterialDefinition.Declaration> result) {
        result.add(MaterialDefinition.builder(1040, "Rutherfordium")
                .displayName("Rutherfordium")
                .color(0x68A102)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(2400)
                .boilingPointKelvin(5800)
                .density(23.2F)
                .atomicProperties(104, 104, 161, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE)
                .localName("Rf")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("Rf")
                .build());
        result.add(MaterialDefinition.builder(9815, "SaltedWater")
                .displayName("Salted Water")
                .color(0xFF00C8)
                .texture(MaterialTextureSet.FINE)
                .meltingPointKelvin(273)
                .boilingPointKelvin(363)
                .density(1.0F)
                .chemicalFormula("(H₂O)(KCl)")
                .atomicProperties(43, 43, 55, 0)
                .alpha(255)
                .properties(MaterialProperty.GAS, MaterialProperty.LIQUID, MaterialProperty.UUM)
                .localName("Saltedwater")
                .composition(
                        4L,
                        new MaterialInfoDefinition.Part("Water", 1945944000L),
                        new MaterialInfoDefinition.Part("Sylvite", 648648000L))
                .forms("CONTAINERS", "CONTAINERS_FLUID", "GASES", "PLANTS")
                .build());
        result.add(MaterialDefinition.builder(9804, "Saltwater")
                .displayName("Saltwater")
                .color(0xFF00FF)
                .texture(MaterialTextureSet.FINE)
                .meltingPointKelvin(273)
                .boilingPointKelvin(363)
                .density(1.0F)
                .chemicalFormula("(H₂O)(NaCl)")
                .atomicProperties(43, 43, 55, 0)
                .alpha(255)
                .properties(MaterialProperty.GAS, MaterialProperty.LIQUID, MaterialProperty.UUM)
                .localName("SaltWater")
                .composition(
                        4L,
                        new MaterialInfoDefinition.Part("Water", 1945944000L),
                        new MaterialInfoDefinition.Part("Salt", 648648000L))
                .forms("CONTAINERS", "CONTAINERS_FLUID", "LIQUID", "PLANTS")
                .aliases("SaltWater")
                .build());
        result.add(MaterialDefinition.builder(620, "Samarium")
                .displayName("Samarium")
                .color(0x3E5800)
                .texture(MaterialTextureSet.METALLIC)
                .meltingPointKelvin(1345)
                .boilingPointKelvin(2067)
                .density(7.52F)
                .atomicProperties(62, 62, 88, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM)
                .localName("Sm")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("Sm")
                .build());
        result.add(MaterialDefinition.builder(210, "Scandium")
                .displayName("Scandium")
                .color(0x151802)
                .texture(MaterialTextureSet.METALLIC)
                .meltingPointKelvin(1814)
                .boilingPointKelvin(3109)
                .density(2.989F)
                .chemicalFormula("Sc")
                .atomicProperties(21, 21, 24, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM)
                .localName("Sc")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("Sc")
                .build());
        result.add(MaterialDefinition.builder(1060, "Seaborgium")
                .displayName("Seaborgium")
                .color(0x6AA502)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(1000)
                .boilingPointKelvin(3000)
                .density(35.0F)
                .atomicProperties(106, 106, 165, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE)
                .processingFlags(
                        MaterialProcessingFlag.FURNACE,
                        MaterialProcessingFlag.EXTRUDABLE_SIMPLE,
                        MaterialProcessingFlag.MORTAR)
                .localName("Sg")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("Sg")
                .build());
        result.add(MaterialDefinition.builder(340, "Selenium")
                .displayName("Selenium")
                .color(0x6F1414)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(453)
                .boilingPointKelvin(958)
                .density(4.809F)
                .chemicalFormula("Se")
                .atomicProperties(34, 34, 45, 0)
                .alpha(255)
                .properties(MaterialProperty.ELEMENT, MaterialProperty.UUM)
                .localName("Se")
                .byproducts("Pyrite", "Galena", "Sphalerite", "Indium", "Gallium", "Cadmium")
                .forms("DUSTS", "GEMS", "ORES", "PLANTS", "PROJECTILES")
                .aliases("Se")
                .processingFlags(MaterialProcessingFlag.BRITTLE)
                .build());
        result.add(MaterialDefinition.builder(140, "Silicon")
                .displayName("Silicon")
                .color(0x3C3C50)
                .texture(MaterialTextureSet.COPPER)
                .meltingPointKelvin(1687)
                .boilingPointKelvin(3538)
                .density(2.3296F)
                .chemicalFormula("Si")
                .atomicProperties(14, 14, 14, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.DUST,
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM)
                .localName("Si")
                .source("appliedenergistics2", "Applied Energistics")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "bouleGt",
                        "plateGem",
                        "round")
                .aliases("Si")
                .processingFlags(
                        MaterialProcessingFlag.DATA_PRIORITY_PLATE_GEM,
                        MaterialProcessingFlag.NO_CRUSHED_FORMS,
                        MaterialProcessingFlag.THERMAL_MOLTEN)
                .build());
        result.add(MaterialDefinition.builder(470, "Silver")
                .displayName("Silver")
                .color(0xDCDCFF)
                .texture(MaterialTextureSet.SHINY)
                .meltingPointKelvin(1234)
                .boilingPointKelvin(2435)
                .density(10.501F)
                .chemicalFormula("Ag")
                .atomicProperties(47, 47, 60, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM)
                .localName("Ag")
                .source("Redpower", "Redpower")
                .tools(3, 10.0F, 64L, 2)
                .byproducts("Lead", "Sulfur", "Bromargyrite")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MACHINE_CASINGS",
                        "MACHINE_TOOL_HEADS",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "RAILS",
                        "STICKS",
                        "TOOL_HEADS",
                        "WIRES",
                        "round",
                        "toolHeadArrow",
                        "toolHeadHammer")
                .aliases("Ag")
                .processingFlags(
                        MaterialProcessingFlag.MORTAR,
                        MaterialProcessingFlag.SOFT,
                        MaterialProcessingFlag.THERMAL_MOLTEN,
                        MaterialProcessingFlag.WASH_MERCURY)
                .build());
        result.add(MaterialDefinition.builder(110, "Sodium")
                .displayName("Sodium")
                .color(0x000096)
                .texture(MaterialTextureSet.ROUGH)
                .meltingPointKelvin(370)
                .boilingPointKelvin(1156)
                .density(0.971F)
                .chemicalFormula("Na")
                .atomicProperties(11, 11, 11, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM)
                .processingFlags(
                        MaterialProcessingFlag.EXTRUDABLE_SIMPLE,
                        MaterialProcessingFlag.FURNACE,
                        MaterialProcessingFlag.MORTAR,
                        MaterialProcessingFlag.THERMAL_MOLTEN)
                .localName("Na")
                .fuel(4000L, "", 0L)
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("Na")
                .build());
        result.add(MaterialDefinition.builder(380, "Strontium")
                .displayName("Strontium")
                .color(0xC8C8C8)
                .texture(MaterialTextureSet.METALLIC)
                .meltingPointKelvin(1050)
                .boilingPointKelvin(1655)
                .density(2.64F)
                .chemicalFormula("Sr")
                .atomicProperties(38, 38, 49, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM)
                .processingFlags(
                        MaterialProcessingFlag.EXTRUDABLE_SIMPLE,
                        MaterialProcessingFlag.FURNACE,
                        MaterialProcessingFlag.MORTAR,
                        MaterialProcessingFlag.THERMAL_MOLTEN)
                .localName("Sr")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("Sr")
                .build());
        result.add(MaterialDefinition.builder(160, "Sulfur")
                .displayName("Sulfur")
                .color(0xEAEA00)
                .texture(MaterialTextureSet.FINE)
                .meltingPointKelvin(388)
                .boilingPointKelvin(717)
                .density(2.067F)
                .chemicalFormula("S")
                .atomicProperties(16, 16, 16, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.FLAMMABLE,
                        MaterialProperty.MELTING,
                        MaterialProperty.UUM)
                .properties(MaterialProperty.MOLTEN)
                .localName("S")
                .source("Railcraft", "Railcraft")
                .fuel(1000L, "", 0L)
                .byproducts(
                        "Pyrite",
                        "Sphalerite",
                        "Cinnabar",
                        "Chalcopyrite",
                        "Arsenopyrite",
                        "Galena",
                        "Stibnite",
                        "Gypsum")
                .forms("DUSTS", "GEMS", "MOLTEN", "ORES", "PLANTS", "PROJECTILES")
                .aliases("S")
                .processingFlags(
                        MaterialProcessingFlag.BRITTLE,
                        MaterialProcessingFlag.DATA_PRIORITY_DUST,
                        MaterialProcessingFlag.MORTAR,
                        MaterialProcessingFlag.THERMAL_MOLTEN)
                .build());
        result.add(MaterialDefinition.builder(9834, "SulfurDioxide")
                .displayName("Sulfur Dioxide")
                .color(0xFFC800)
                .texture(MaterialTextureSet.FINE)
                .meltingPointKelvin(100)
                .boilingPointKelvin(200)
                .density(0.6899527F)
                .chemicalFormula("SO₂")
                .atomicProperties(43, 43, 55, 0)
                .alpha(255)
                .properties(MaterialProperty.GAS, MaterialProperty.LIQUID, MaterialProperty.UUM)
                .localName("SulphurDioxide")
                .composition(
                        3L,
                        new MaterialInfoDefinition.Part("Sulfur", 648648000L),
                        new MaterialInfoDefinition.Part("Oxygen", 1297296000L))
                .forms("CONTAINERS", "CONTAINERS_GAS", "GASES", "PLANTS")
                .aliases("SO2")
                .build());
        result.add(MaterialDefinition.builder(9835, "SulfurTrioxide")
                .displayName("Sulfur Trioxide")
                .color(0xFFDC00)
                .texture(MaterialTextureSet.FINE)
                .meltingPointKelvin(100)
                .boilingPointKelvin(200)
                .density(0.5178217F)
                .chemicalFormula("SO₃")
                .atomicProperties(43, 43, 55, 0)
                .alpha(255)
                .properties(MaterialProperty.GAS, MaterialProperty.LIQUID, MaterialProperty.UUM)
                .localName("SulphurTrioxide")
                .composition(
                        4L,
                        new MaterialInfoDefinition.Part("Sulfur", 648648000L),
                        new MaterialInfoDefinition.Part("Oxygen", 1945944000L))
                .forms("CONTAINERS", "CONTAINERS_GAS", "GASES", "PLANTS")
                .aliases("SO3")
                .build());
        result.add(MaterialDefinition.builder(730, "Tantalum")
                .displayName("Tantalum")
                .color(0x78788C)
                .texture(MaterialTextureSet.COPPER)
                .meltingPointKelvin(3290)
                .boilingPointKelvin(5731)
                .density(16.654F)
                .chemicalFormula("Ta")
                .atomicProperties(73, 73, 107, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM)
                .localName("Ta")
                .source("hbm", "HBM's Nuclear Tech Mod")
                .crushing("Tantalite", 648648000L)
                .multipliers(2, 1)
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "gem",
                        "plateGem",
                        "round")
                .aliases("Ta")
                .processingFlags(MaterialProcessingFlag.WASH_FIRESTONE, MaterialProcessingFlag.NO_CRUSHED_FORMS)
                .build());
    }

    private static void part9(List<MaterialDefinition.Declaration> result) {
        result.add(MaterialDefinition.builder(430, "Technetium")
                .displayName("Technetium")
                .color(0x424263)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(2430)
                .boilingPointKelvin(4538)
                .density(11.5F)
                .chemicalFormula("Tc")
                .atomicProperties(43, 43, 55, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE)
                .localName("Tc")
                .tools(3, 10.0F, 1280L, 1)
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MACHINE_CASINGS",
                        "MACHINE_TOOL_HEADS",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "TOOL_HEADS",
                        "WIRES",
                        "round",
                        "toolHeadArrow",
                        "toolHeadHammer")
                .aliases("Tc")
                .build());
        result.add(MaterialDefinition.builder(520, "Tellurium")
                .displayName("Tellurium")
                .color(0x344B02)
                .texture(MaterialTextureSet.SHINY)
                .meltingPointKelvin(722)
                .boilingPointKelvin(1261)
                .density(6.232F)
                .chemicalFormula("Te")
                .atomicProperties(52, 52, 75, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM)
                .processingFlags(
                        MaterialProcessingFlag.EXTRUDABLE_SIMPLE,
                        MaterialProcessingFlag.FURNACE,
                        MaterialProcessingFlag.MORTAR,
                        MaterialProcessingFlag.THERMAL_MOLTEN)
                .localName("Te")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("Te")
                .build());
        result.add(MaterialDefinition.builder(650, "Terbium")
                .displayName("Terbium")
                .color(0x415D00)
                .texture(MaterialTextureSet.METALLIC)
                .meltingPointKelvin(1629)
                .boilingPointKelvin(3503)
                .density(8.229F)
                .atomicProperties(65, 65, 93, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM)
                .localName("Tb")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("Tb")
                .build());
        result.add(MaterialDefinition.builder(810, "Thallium")
                .displayName("Thallium")
                .color(0x517B00)
                .texture(MaterialTextureSet.METALLIC)
                .meltingPointKelvin(577)
                .boilingPointKelvin(1746)
                .density(11.85F)
                .atomicProperties(81, 81, 123, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM)
                .processingFlags(
                        MaterialProcessingFlag.FURNACE,
                        MaterialProcessingFlag.EXTRUDABLE_SIMPLE,
                        MaterialProcessingFlag.MORTAR)
                .localName("Tl")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("Tl")
                .build());
        result.add(MaterialDefinition.builder(900, "Thorium")
                .displayName("Thorium")
                .color(0x001E00)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(2115)
                .boilingPointKelvin(5061)
                .density(11.72F)
                .chemicalFormula("Th")
                .atomicProperties(90, 90, 142, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE)
                .localName("Th")
                .source("gt6ce", "GregTech 6 Community Edition")
                .tools(3, 6.0F, 512L, 2)
                .byproducts("Lead", "Radium", "RareEarth")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MACHINE_CASINGS",
                        "MACHINE_TOOL_HEADS",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "TOOL_HEADS",
                        "WIRES",
                        "round",
                        "toolHeadArrow",
                        "toolHeadHammer")
                .aliases("Th")
                .build());
        result.add(MaterialDefinition.builder(690, "Thulium")
                .displayName("Thulium")
                .color(0x456300)
                .texture(MaterialTextureSet.METALLIC)
                .meltingPointKelvin(1818)
                .boilingPointKelvin(2223)
                .density(9.321F)
                .atomicProperties(69, 69, 99, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM)
                .localName("Tm")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("Tm")
                .build());
        result.add(MaterialDefinition.builder(500, "Tin")
                .displayName("Tin")
                .color(0xDCDCDC)
                .texture(MaterialTextureSet.COPPER)
                .meltingPointKelvin(505)
                .boilingPointKelvin(2875)
                .density(7.287F)
                .chemicalFormula("Sn")
                .atomicProperties(50, 50, 68, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.DUST,
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM)
                .processingFlags(
                        MaterialProcessingFlag.EXTRUDABLE_SIMPLE,
                        MaterialProcessingFlag.FURNACE,
                        MaterialProcessingFlag.MORTAR,
                        MaterialProcessingFlag.SOFT,
                        MaterialProcessingFlag.THERMAL_MOLTEN)
                .localName("Sn")
                .source("IC2", "IndustrialCraft 2")
                .byproducts(
                        "Molybdenite",
                        "Wolframite",
                        "BlackFluorite",
                        "Arsenopyrite",
                        "Stannite",
                        "Sperrylite",
                        "Huebnerite",
                        "Apatite")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MACHINE_CASINGS",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("Sn")
                .build());
        result.add(MaterialDefinition.builder(220, "Titanium")
                .displayName("Titanium")
                .color(0xDCA0F0)
                .texture(MaterialTextureSet.METALLIC)
                .meltingPointKelvin(1941)
                .boilingPointKelvin(3560)
                .density(4.54F)
                .chemicalFormula("Ti")
                .atomicProperties(22, 22, 26, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.DUST,
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.NEVER_FURNACE,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM)
                .localName("Ti")
                .source("Mariculture", "Mariculture")
                .tools(3, 8.0F, 2560L, 3)
                .crushing("Rutile", 648648000L)
                .multipliers(2, 1)
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MACHINE_CASINGS",
                        "MACHINE_TOOL_HEADS",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "RAILS",
                        "STICKS",
                        "TOOL_HEADS",
                        "WIRES",
                        "round",
                        "toolHeadArrow",
                        "toolHeadHammer")
                .aliases("Ti")
                .processingFlags(
                        MaterialProcessingFlag.NO_CRUSHED_FORMS,
                        MaterialProcessingFlag.THERMAL_MOLTEN,
                        MaterialProcessingFlag.WASH_FIRESTONE)
                .build());
        result.add(MaterialDefinition.builder(1260, "Trinium")
                .displayName("Trinium")
                .color(0xEAEAEA)
                .texture(MaterialTextureSet.COPPER)
                .meltingPointKelvin(2645)
                .boilingPointKelvin(4523)
                .density(1.06874F)
                .chemicalFormula("Ke")
                .atomicProperties(126, 126, 192, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.DUST,
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM)
                .localName("Ke")
                .source("gt6ce", "GregTech 6 Community Edition")
                .tools(3, 12.0F, 2560L, 4)
                .byproducts("Tin", "Rutile", "Hematite", "DuraniumHexaiodide")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MACHINE_CASINGS",
                        "MACHINE_TOOL_HEADS",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "TOOL_HEADS",
                        "WIRES",
                        "round",
                        "toolHeadArrow",
                        "toolHeadHammer")
                .aliases("Ke")
                .processingFlags(MaterialProcessingFlag.THERMAL_MOLTEN)
                .build());
        result.add(MaterialDefinition.builder(1250, "TritaniumElemental")
                .displayName("TritaniumElemental")
                .color(0x379B9B)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(2000)
                .boilingPointKelvin(3138)
                .density(25.0F)
                .chemicalFormula("Tn")
                .atomicProperties(125, 125, 198, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.UUM,
                        MaterialProperty.SMITHABLE)
                .localName("Tn")
                .source("mo", "Matter Overdrive")
                .byproducts("DiduraniumTrioxide", "Trinium")
                .forms("DUSTS", "MOLTEN", "ORES", "PLANTS")
                .aliases("Tn")
                .processingFlags(MaterialProcessingFlag.THERMAL_MOLTEN)
                .build());
        result.add(MaterialDefinition.builder(12, "Tritium")
                .displayName("Tritium")
                .color(0xFF0000)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(14)
                .boilingPointKelvin(20)
                .density(8.988E-5F)
                .chemicalFormula("T")
                .atomicProperties(1, 1, 2, 0)
                .alpha(255)
                .properties(MaterialProperty.ELEMENT, MaterialProperty.GAS, MaterialProperty.LIQUID)
                .localName("T")
                .forms("CONTAINERS_GAS", "GASES")
                .aliases("T")
                .build());
        result.add(MaterialDefinition.builder(740, "Tungsten")
                .displayName("Tungsten")
                .color(0x323232)
                .texture(MaterialTextureSet.METALLIC)
                .meltingPointKelvin(3695)
                .boilingPointKelvin(5828)
                .density(19.25F)
                .chemicalFormula("W")
                .atomicProperties(74, 74, 109, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.DUST,
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.NEVER_FURNACE,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM)
                .localName("W")
                .source("Redpower", "Redpower")
                .tools(3, 8.0F, 5120L, 3)
                .crushing("Scheelite", 648648000L)
                .multipliers(2, 1)
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MACHINE_CASINGS",
                        "MACHINE_TOOL_HEADS",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "RAILS",
                        "STICKS",
                        "TOOL_HEADS",
                        "WIRES",
                        "round",
                        "toolHeadArrow",
                        "toolHeadHammer")
                .aliases("W")
                .processingFlags(
                        MaterialProcessingFlag.NO_CRUSHED_FORMS,
                        MaterialProcessingFlag.THERMAL_MOLTEN,
                        MaterialProcessingFlag.WASH_FIRESTONE)
                .build());
        result.add(MaterialDefinition.builder(920, "Uranium")
                .displayName("Uranium")
                .color(0x32F032)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(1405)
                .boilingPointKelvin(4404)
                .density(18.95F)
                .chemicalFormula("U")
                .atomicProperties(92, 92, 146, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE)
                .localName("U")
                .source("IC2", "IndustrialCraft 2")
                .tools(3, 6.0F, 512L, 3)
                .crushing("Uraninite", 648648000L)
                .byproducts("Lead", "Radium", "RareEarth")
                .multipliers(2, 1)
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MACHINE_CASINGS",
                        "MACHINE_TOOL_HEADS",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "TOOL_HEADS",
                        "WIRES",
                        "round",
                        "toolHeadArrow",
                        "toolHeadHammer")
                .aliases("U_238")
                .processingFlags(MaterialProcessingFlag.THERMAL_MOLTEN)
                .build());
        result.add(MaterialDefinition.builder(922, "Uranium233")
                .displayName("Uranium-233")
                .color(0x46FA32)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(1405)
                .boilingPointKelvin(4404)
                .density(18.95F)
                .chemicalFormula("U-233")
                .atomicProperties(92, 92, 141, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE)
                .localName("U-233")
                .tools(3, 6.0F, 512L, 3)
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MACHINE_CASINGS",
                        "MACHINE_TOOL_HEADS",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "TOOL_HEADS",
                        "WIRES",
                        "round",
                        "toolHeadArrow",
                        "toolHeadHammer")
                .aliases("U_233")
                .build());
        result.add(MaterialDefinition.builder(921, "Uranium235")
                .displayName("Uranium-235")
                .color(0x46FA46)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(1405)
                .boilingPointKelvin(4404)
                .density(18.95F)
                .chemicalFormula("U-235")
                .atomicProperties(92, 92, 143, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE)
                .localName("U-235")
                .source("IC2", "IndustrialCraft 2")
                .tools(3, 6.0F, 512L, 3)
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MACHINE_CASINGS",
                        "MACHINE_TOOL_HEADS",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "TOOL_HEADS",
                        "WIRES",
                        "round",
                        "toolHeadArrow",
                        "toolHeadHammer")
                .aliases("U_235")
                .processingFlags(MaterialProcessingFlag.THERMAL_MOLTEN)
                .build());
    }

    private static void part10(List<MaterialDefinition.Declaration> result) {
        result.add(MaterialDefinition.builder(230, "Vanadium")
                .displayName("Vanadium")
                .color(0x323232)
                .texture(MaterialTextureSet.METALLIC)
                .meltingPointKelvin(2183)
                .boilingPointKelvin(3680)
                .density(6.11F)
                .chemicalFormula("V")
                .atomicProperties(23, 23, 28, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM)
                .localName("V")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("V")
                .processingFlags(MaterialProcessingFlag.THERMAL_MOLTEN, MaterialProcessingFlag.WASH_FIRESTONE)
                .build());
        result.add(MaterialDefinition.builder(1520, "Vibranium")
                .displayName("Vibranium")
                .color(0xC880FF)
                .texture(MaterialTextureSet.EMERALD)
                .meltingPointKelvin(4852)
                .boilingPointKelvin(9415)
                .density(3.2397838F)
                .chemicalFormula("Vb")
                .atomicProperties(152, 152, 266, 0)
                .alpha(255)
                .properties(MaterialProperty.ELEMENT, MaterialProperty.UUM)
                .localName("Vb")
                .source("gt6ce", "GregTech 6 Community Edition")
                .tools(3, 1000.0F, 512L, 15)
                .forms(
                        "ARMORS",
                        "DUSTS",
                        "GEMS",
                        "LENSES",
                        "MACHINE_TOOL_HEADS",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PROJECTILES",
                        "STICKS",
                        "TOOL_HEADS",
                        "plateGem",
                        "round",
                        "toolHeadArrow",
                        "toolHeadHammer")
                .aliases("Vb")
                .processingFlags(MaterialProcessingFlag.DATA_PRIORITY_GEM)
                .build());
        result.add(MaterialDefinition.builder(8643, "WroughtIron")
                .displayName("Wrought Iron")
                .color(0xC8B4B4)
                .texture(MaterialTextureSet.METALLIC)
                .meltingPointKelvin(2011)
                .boilingPointKelvin(3134)
                .density(7.874F)
                .chemicalFormula("Fe")
                .atomicProperties(0, 0, 0, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.NEVER_FURNACE,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM,
                        MaterialProperty.MAGNETIC)
                .localName("WrougtIron")
                .source("terrafirmacraft", "TerraFirmaCraft")
                .tools(3, 6.0F, 384L, 2)
                .pulverizing("Iron", 648648000L)
                .composition(1L, new MaterialInfoDefinition.Part("Iron", 648648000L))
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MACHINE_CASINGS",
                        "MACHINE_TOOL_HEADS",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "PARTS",
                        "PLATES",
                        "PROJECTILES",
                        "RAILS",
                        "STICKS",
                        "TOOL_HEADS",
                        "WIRES",
                        "round",
                        "toolHeadArrow",
                        "toolHeadHammer")
                .processingFlags(MaterialProcessingFlag.MORTAR, MaterialProcessingFlag.THERMAL_MOLTEN)
                .build());
        result.add(MaterialDefinition.builder(540, "Xenon")
                .displayName("Xenon")
                .color(0x00FFFF)
                .texture(MaterialTextureSet.DULL)
                .meltingPointKelvin(161)
                .boilingPointKelvin(165)
                .density(0.005887F)
                .chemicalFormula("Xe")
                .atomicProperties(54, 54, 77, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT, MaterialProperty.GAS, MaterialProperty.LIQUID, MaterialProperty.UUM)
                .localName("Xe")
                .forms("CONTAINERS_GAS", "GASES")
                .aliases("Xe")
                .build());
        result.add(MaterialDefinition.builder(700, "Ytterbium")
                .displayName("Ytterbium")
                .color(0xA7A7A7)
                .texture(MaterialTextureSet.METALLIC)
                .meltingPointKelvin(1097)
                .boilingPointKelvin(1469)
                .density(6.965F)
                .chemicalFormula("Yb")
                .atomicProperties(70, 70, 103, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM)
                .processingFlags(
                        MaterialProcessingFlag.FURNACE,
                        MaterialProcessingFlag.EXTRUDABLE_SIMPLE,
                        MaterialProcessingFlag.MORTAR)
                .localName("Yb")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("Yb")
                .build());
        result.add(MaterialDefinition.builder(390, "Yttrium")
                .displayName("Yttrium")
                .color(0xDCFADC)
                .texture(MaterialTextureSet.METALLIC)
                .meltingPointKelvin(1799)
                .boilingPointKelvin(3609)
                .density(4.469F)
                .chemicalFormula("Y")
                .atomicProperties(39, 39, 50, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM)
                .localName("Y")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("Y")
                .build());
        result.add(MaterialDefinition.builder(300, "Zinc")
                .displayName("Zinc")
                .color(0xFAF0F0)
                .texture(MaterialTextureSet.COPPER)
                .meltingPointKelvin(692)
                .boilingPointKelvin(1180)
                .density(7.134F)
                .chemicalFormula("Zn")
                .atomicProperties(30, 30, 35, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM)
                .processingFlags(
                        MaterialProcessingFlag.EXTRUDABLE_SIMPLE,
                        MaterialProcessingFlag.FURNACE,
                        MaterialProcessingFlag.MORTAR,
                        MaterialProcessingFlag.SOFT,
                        MaterialProcessingFlag.THERMAL_MOLTEN,
                        MaterialProcessingFlag.WASH_MERCURY,
                        MaterialProcessingFlag.WASH_PERSULFATE)
                .localName("Zn")
                .source("gt6ce", "GregTech 6 Community Edition")
                .byproducts("Tin", "Gallium")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "WIRES",
                        "round")
                .aliases("Zn")
                .build());
        result.add(MaterialDefinition.builder(400, "Zirconium")
                .displayName("Zirconium")
                .color(0xC8FFFF)
                .texture(MaterialTextureSet.DIAMOND)
                .meltingPointKelvin(2128)
                .boilingPointKelvin(4682)
                .density(6.506F)
                .chemicalFormula("Zr")
                .atomicProperties(40, 40, 51, 0)
                .alpha(255)
                .properties(
                        MaterialProperty.ELEMENT,
                        MaterialProperty.MELTING,
                        MaterialProperty.METAL,
                        MaterialProperty.SMITHABLE,
                        MaterialProperty.UUM)
                .localName("Zr")
                .source("tropicraft", "Tropicraft")
                .tools(3, 8.0F, 1280L, 3)
                .byproducts("Rutile", "Hafnium")
                .forms(
                        "ARMORS",
                        "DENSEPLATES",
                        "DUSTS",
                        "FOILS",
                        "GEMS",
                        "INGOTS",
                        "INGOTS_HOT",
                        "LENSES",
                        "MACHINE_CASINGS",
                        "MACHINE_TOOL_HEADS",
                        "MOLTEN",
                        "MULTIINGOTS",
                        "MULTIPLATES",
                        "ORES",
                        "PARTS",
                        "PLANTS",
                        "PLATES",
                        "PROJECTILES",
                        "STICKS",
                        "TOOL_HEADS",
                        "WIRES",
                        "plateGem",
                        "round",
                        "toolHeadArrow",
                        "toolHeadHammer")
                .aliases("Zr")
                .processingFlags(MaterialProcessingFlag.WASH_FIRESTONE)
                .build());
    }
}
