package gregtech.engine.material;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.MaterialProperty;
import gregtech.api.material.MaterialSentinels;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.material.MaterialTestFixture;
import gregtech.engine.prefix.BlockMaterialPrefix;
import gregtech.engine.prefix.BlockPrefixRegistry;
import gregtech.engine.prefix.PrefixRegistry;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * End-to-end multilingual parity and regression tests evaluating {@link MaterialNameResolver} and
 * {@link NameExprEvaluator} against real Minecraft {@code {**en_us, **locale}} overlays for
 * {@code en_us.json}, {@code ja_jp.json}, and {@code zh_cn.json}.
 */
class MaterialNameParityTest {
    private static final Path LANG_DIR = Path.of("src/main/resources/assets/gt6ce/lang");

    private static MaterialNameResolver enResolver;
    private static MaterialNameResolver jaResolver;
    private static MaterialNameResolver zhResolver;

    @BeforeAll
    static void setUp() throws IOException {
        MaterialTestFixture.ensureInitialized();
        Map<String, String> en = loadBase("en_us.json", "Stone", "Sandstone", "Gravel");
        // Model vanilla Minecraft LanguageManager overlay: en_us.json loaded first, active locale overlaid on top.
        Map<String, String> ja = overlayOnEnUs(en, "ja_jp.json", "石", "砂岩", "砂利");
        Map<String, String> zh = overlayOnEnUs(en, "zh_cn.json", "石头", "砂岩", "沙砾");
        enResolver = new MaterialNameResolver(en);
        jaResolver = new MaterialNameResolver(ja);
        zhResolver = new MaterialNameResolver(zh);
    }

    private static Map<String, String> loadBase(String fileName, String stone, String sandstone, String gravel)
            throws IOException {
        Map<String, String> map = new LinkedHashMap<>(LanguageFilesTest.parseStrictJsonObject(
                fileName, Files.readString(LANG_DIR.resolve(fileName), StandardCharsets.UTF_8)));
        map.putIfAbsent("block.minecraft.stone", stone);
        map.putIfAbsent("block.minecraft.sandstone", sandstone);
        map.putIfAbsent("block.minecraft.gravel", gravel);
        return Map.copyOf(map);
    }

    private static Map<String, String> overlayOnEnUs(
            Map<String, String> baseEn, String localeFile, String stone, String sandstone, String gravel)
            throws IOException {
        Map<String, String> merged = new LinkedHashMap<>(baseEn);
        merged.putAll(LanguageFilesTest.parseStrictJsonObject(
                localeFile, Files.readString(LANG_DIR.resolve(localeFile), StandardCharsets.UTF_8)));
        merged.put("block.minecraft.stone", stone);
        merged.put("block.minecraft.sandstone", sandstone);
        merged.put("block.minecraft.gravel", gravel);
        return Map.copyOf(merged);
    }

    private static GTMaterial mat(String name) {
        GTMaterial material = GTMaterialRegistry.get(name);
        assertTrue(material != null && material.isValid(), "Expected registered material: " + name);
        return material;
    }

    private static GTMaterial mockElementalMetal(String name, String display, long protons, int meltingPoint) {
        GTMaterial material = mock(GTMaterial.class);
        when(material.resolve()).thenReturn(material);
        when(material.getName()).thenReturn(name);
        when(material.getDisplayNameFallback()).thenReturn(display);
        when(material.has(MaterialProperty.ELEMENT)).thenReturn(true);
        when(material.getProtons()).thenReturn(protons);
        when(material.getMeltingPoint()).thenReturn(meltingPoint);
        when(material.getTargetCrushingMaterial()).thenReturn(material);
        when(material.has(MaterialProperty.SMITHABLE)).thenReturn(true);
        return material;
    }

    @Test
    void nativeElementalMetalsAndHostedOverlaysHaveZeroEnglishLeaks() {
        assertEquals("Native Gold Ore", enResolver.resolve("ore", mat("Gold")));
        assertEquals("Red Sand Native Gold Ore", enResolver.resolve("oreRedSand", mat("Gold")));
        assertEquals("Deepslate Native Gold Ore", enResolver.resolve("oreDeepslate", mat("Gold")));
        assertEquals("Nether Native Gold Ore", enResolver.resolve("oreNetherrack", mat("Gold")));
        assertEquals("End Native Gold Ore", enResolver.resolve("oreEndstone", mat("Gold")));
        assertEquals("Granite Native Gold Ore", enResolver.resolve("oreBlackgranite", mat("Gold")));
        assertEquals("Schist Native Gold Ore", enResolver.resolve("oreBlueschist", mat("Gold")));
        assertEquals("Crushed Native Gold Ore", enResolver.resolve("crushed", mat("Gold")));
        assertEquals("Block of Native Gold Ore", enResolver.resolve("blockRaw", mat("Gold")));
        assertEquals("Native Copper Ore", enResolver.resolve("ore", mat("Copper")));
        assertEquals("Native Bismuth Ore", enResolver.resolve("ore", mat("Bismuth")));

        // Real {**en_us, **ja_jp} overlay must NEVER leak "Nether "/"End "/"Granite "/"Schist " into Japanese!
        assertEquals("金鉱石", jaResolver.resolve("ore", mat("Gold")));
        assertEquals("深層岩の金鉱石", jaResolver.resolve("oreDeepslate", mat("Gold")));
        assertEquals("ネザーラックの鉄鉱石", jaResolver.resolve("oreNetherrack", mat("Iron")));
        assertEquals("エンドストーンの金鉱石", jaResolver.resolve("oreEndstone", mat("Gold")));
        assertEquals("黒色花崗岩の鉄鉱石", jaResolver.resolve("oreBlackgranite", mat("Iron")));
        assertEquals("赤色花崗岩の鉄鉱石", jaResolver.resolve("oreRedgranite", mat("Iron")));
        assertEquals("青色片岩の銅鉱石", jaResolver.resolve("oreBlueschist", mat("Copper")));
        assertEquals("緑色片岩の銅鉱石", jaResolver.resolve("oreGreenschist", mat("Copper")));
        assertEquals(
                "ネザーラックの小さな鉄鉱石",
                jaResolver.resolveHostedOre(mat("Iron"), true, "netherrack", "material.gt6ce.netherrack", null));

        // Real {**en_us, **zh_cn} overlay must NEVER leak "Nether "/"Granite "/"Schist " into Chinese small/normal
        // ores!
        assertEquals("原生金矿石", zhResolver.resolve("ore", mat("Gold")));
        assertEquals("原生金矿石矿沙", zhResolver.resolve("oreSand", mat("Gold")));
        assertEquals("原生金矿石红矿沙", zhResolver.resolve("oreRedSand", mat("Gold")));
        assertEquals("原生金矿石沙砾", zhResolver.resolve("oreGravel", mat("Gold")));
        assertEquals(
                "下界贫瘠铁矿石",
                zhResolver.resolveHostedOre(mat("Iron"), true, "netherrack", "material.gt6ce.netherrack", null));
        assertEquals(
                "黑色花岗岩贫瘠原生金矿石",
                zhResolver.resolveHostedOre(
                        mat("Gold"), true, "stone_granite_black", "material.gt6ce.graniteblack", null));
        assertEquals(
                "蓝片岩贫瘠原生铜矿石",
                zhResolver.resolveHostedOre(
                        mat("Copper"), true, "stone_blueschist", "material.gt6ce.blueschist", null));

        // Exclusions: radioactive (Z > 83), isotopes, liquid (mp <= 273), non-self-crushing, non-element.
        assertFalse(MaterialNameResolver.isNativeElementMetal(mockElementalMetal("Polonium", "Polonium", 84, 527)));
        assertFalse(MaterialNameResolver.isNativeElementMetal(mockElementalMetal("Plutonium", "Plutonium", 94, 912)));
        assertFalse(MaterialNameResolver.isNativeElementMetal(mockElementalMetal("Gold198", "Gold-198", 79, 1337)));
        assertFalse(MaterialNameResolver.isNativeElementMetal(mockElementalMetal("Mercury", "Mercury", 80, 234)));
        assertEquals("Iron Ore", enResolver.resolve("ore", mat("Iron")));
        assertEquals("Magnetic Iron Ore", enResolver.resolve("ore", mat("IronMagnetic")));
    }

    @Test
    void staticEnglishOverridesAndOverlayMasksPreserveExpectedDisplayNames() {
        // Bone / Fossil / Bonemeal (and hosted Fossil without per-host oredict.ore<Host>Bone keys!)
        assertEquals("Fossil", enResolver.resolve("ore", mat("Bone")));
        assertEquals("Small Fossil", enResolver.resolve("oreSmall", mat("Bone")));
        assertEquals("Andesite Fossil", enResolver.resolve("oreAndesite", mat("Bone")));
        assertEquals(
                "Andesite Small Fossil",
                enResolver.resolveHostedOre(mat("Bone"), true, "andesite", "material.gt6ce.andesite", "Andesite"));
        assertEquals("Bonemeal", enResolver.resolve("dust", mat("Bone")));
        assertEquals("Crushed Bones", enResolver.resolve("crushed", mat("Bone")));
        assertEquals("化石", jaResolver.resolve("ore", mat("Bone")));
        assertEquals("骨粉", zhResolver.resolve("dust", mat("Bone")));
        assertEquals("化石", zhResolver.resolve("ore", mat("Bone")));

        // Pyrite disguise (Gold Ore for #ORE, Pyrite for crushed/rockGt)
        assertEquals("Gold Ore", enResolver.resolve("ore", mat("Pyrite")));
        assertEquals("Small Gold Ore", enResolver.resolve("oreSmall", mat("Pyrite")));
        assertEquals("Raw Gold Ore", enResolver.resolve("oreRaw", mat("Pyrite")));
        assertEquals("Block of Gold Ore", enResolver.resolve("blockRaw", mat("Pyrite")));
        assertEquals("Basalt Gold Ore", enResolver.resolve("oreBasalt", mat("Pyrite")));
        assertEquals("Crushed Pyrite Ore", enResolver.resolve("crushed", mat("Pyrite")));
        assertEquals("Pyrite bearing Rock", enResolver.resolve("rockGt", mat("Pyrite")));
        assertEquals("金鉱石", jaResolver.resolve("ore", mat("Pyrite")));
        assertEquals("粉砕した黄鉄鉱鉱石", jaResolver.resolve("crushed", mat("Pyrite")));
        assertEquals("金矿石", zhResolver.resolve("ore", mat("Pyrite")));

        // Mineral aliases (Talc/Soapstone, AluminiumHydroxide/Gibbsite, MagnesiumCarbonate/Magnesite,
        // Asbestos/Chrysotile)
        assertEquals("Soapstone Ore", enResolver.resolve("ore", mat("Talc")));
        assertEquals("Crushed Soapstone Ore", enResolver.resolve("crushed", mat("Talc")));
        assertEquals("Soapstone bearing Rock", enResolver.resolve("rockGt", mat("Talc")));
        assertEquals("ソープストーン鉱石", jaResolver.resolve("ore", mat("Talc")));
        assertEquals("ソープストーンを含む岩石", jaResolver.resolve("rockGt", mat("Talc")));
        assertEquals("Gibbsite Ore", enResolver.resolve("ore", mat("AluminiumHydroxide")));
        assertEquals("Magnesite Ore", enResolver.resolve("ore", mat("MagnesiumCarbonate")));
        assertEquals("Chrysotile Ore", enResolver.resolve("ore", mat("Asbestos")));

        // Paper / Wheat / AncientDebris / Glass / Gunpowder / Cheese / Chocolate / Fluix / Soulsand
        assertEquals("Cardboard", enResolver.resolve("plateQuadruple", mat("Paper")));
        assertEquals("Chad", enResolver.resolve("dust", mat("Paper")));
        assertEquals("Flour", enResolver.resolve("dust", mat("Wheat")));
        assertEquals("Netherite Scrap", enResolver.resolve("ingot", mat("AncientDebris")));
        assertEquals("Recycled Ancient Debris", enResolver.resolve("crushed", mat("AncientDebris")));
        assertEquals("Ancient Debris", enResolver.resolve("ore", mat("AncientDebris")));
        assertEquals("Glass Crystal", enResolver.resolve("gem", mat("Glass")));
        assertEquals("Cast Glass Pane", enResolver.resolve("plateGem", mat("Glass")));
        assertEquals("Glass Marble", enResolver.resolve("round", mat("Glass")));
        assertEquals("Clay Powder", enResolver.resolve("dust", mat("Clay")));
        assertEquals("Gunpowder", enResolver.resolve("dust", mat("Gunpowder")));
        assertEquals("Salt", enResolver.resolve("dust", mat("Salt")));
        assertEquals("Soulsand", enResolver.resolve("ore", mat("Soulsand")));

        // Zero English leaks into zh_cn for previously unmasked en_us overrides
        assertEquals("火药", zhResolver.resolve("dust", mat("Gunpowder")));
        assertEquals("奶酪条", zhResolver.resolve("ingot", mat("Cheese")));
        assertEquals("巧克力条", zhResolver.resolve("ingot", mat("Chocolate")));
        assertEquals("福鲁伊克斯水晶", zhResolver.resolve("gem", mat("Fluix")));
        assertEquals("玻璃板", zhResolver.resolve("plateGem", mat("Glass")));

        // rockGt + STONE overrides (including Flint -> Mario, Netherrack -> Nether Rock, Endstone -> End Rock,
        // Prismarine -> Shard)
        assertEquals("Stone Rock", enResolver.resolve("rockGt", mat("Stone")));
        assertEquals("Basalt Rock", enResolver.resolve("rockGt", mat("Basalt")));
        assertEquals("Mario", enResolver.resolve("rockGt", mat("Flint")));
        assertEquals("Nether Rock", enResolver.resolve("rockGt", mat("Netherrack")));
        assertEquals("End Rock", enResolver.resolve("rockGt", mat("Endstone")));
        assertEquals("Bed Rock", enResolver.resolve("rockGt", mat("Bedrock")));
        assertEquals("Living Rock", enResolver.resolve("rockGt", mat("Livingrock")));
        assertEquals("Mars Surface Rock", enResolver.resolve("rockGt", mat("MarsSand")));
        assertEquals("Light Prismarine Shard", enResolver.resolve("rockGt", mat("Prismarine")));
        assertEquals("Dark Prismarine Shard", enResolver.resolve("rockGt", mat("PrismarineDark")));
        // Zero English leaks into ja_jp for masked rockGt / WoodTreated / Peat keys
        assertEquals("火打石の岩石", jaResolver.resolve("rockGt", mat("Flint")));
        assertEquals("ネザーラックの岩石", jaResolver.resolve("rockGt", mat("Netherrack")));
        assertEquals("エンドストーンの岩石", jaResolver.resolve("rockGt", mat("Endstone")));
        assertEquals("ライトプリズマリンの岩石", jaResolver.resolve("rockGt", mat("Prismarine")));
        assertEquals("防腐木材の棒", jaResolver.resolve("stick", mat("WoodTreated")));
        assertEquals("短い防腐木材の棒", jaResolver.resolve("bolt", mat("WoodTreated")));
        assertEquals("泥炭のペレット", jaResolver.resolve("nugget", mat("Peat")));

        // Wood, WoodTreated, Stone, Prismarine, Polymer, Fuel domains
        assertEquals("Oak Pulp", enResolver.resolve("dust", mat("Oak")));
        assertEquals("Oak Plank", enResolver.resolve("plate", mat("Oak")));
        assertEquals("オークのパルプ", jaResolver.resolve("dust", mat("Oak")));
        assertEquals("橡木锯末", zhResolver.resolve("dust", mat("Oak")));
        assertEquals("Treated Stick", enResolver.resolve("stick", mat("WoodTreated")));
        assertEquals("Short Treated Stick", enResolver.resolve("bolt", mat("WoodTreated")));
        assertEquals("Basalt Pebbles", enResolver.resolve("scrapGt", mat("Basalt")));
        assertEquals("Light Prismarine Shards", enResolver.resolve("scrapGt", mat("Prismarine")));
        assertEquals("Plastic Sheet", enResolver.resolve("plate", mat("Plastic")));
        assertEquals("Rubber Bar", enResolver.resolve("ingot", mat("Rubber")));
        assertEquals("Thin Rubber Sheet", enResolver.resolve("foil", mat("Rubber")));
        assertEquals("ゴムシート", jaResolver.resolve("plate", mat("Rubber")));
        assertEquals("Coal Brick", enResolver.resolve("ingot", mat("Coal")));
        assertEquals("Coal Pellet", enResolver.resolve("nugget", mat("Coal")));
        assertEquals("石炭のレンガ", jaResolver.resolve("ingot", mat("Coal")));
        assertEquals("Peat", enResolver.resolve("dust", mat("Peat")));
        assertEquals("Peat Brick", enResolver.resolve("ingot", mat("Peat")));
    }

    @Test
    void hostedOresDistinguishRedSandFromSandAndFormatEmptyAndParticleOres() {
        GTMaterial iron = mat("Iron");
        String sand = enResolver.resolve("oreSand", iron);
        String redSand = enResolver.resolve("oreRedSand", iron);
        assertEquals("Sand Iron Ore", sand);
        assertEquals("Red Sand Iron Ore", redSand);
        assertNotEquals(sand, redSand);
        assertEquals("Deepslate Iron Ore", enResolver.resolve("oreDeepslate", iron));
        assertEquals("Tuff Iron Ore", enResolver.resolve("oreTuff", iron));
        assertEquals("Nether Iron Ore", enResolver.resolve("oreNetherrack", iron));
        assertEquals("End Iron Ore", enResolver.resolve("oreEndstone", iron));
        assertEquals("Iron Item Casing", enResolver.resolve("itemCasing", iron));

        // Empty ammo + Empty / PARTICLE unidentified ores
        assertEquals("Headless Wood Arrow", enResolver.resolve("arrowGtWood", MaterialSentinels.EMPTY));
        assertEquals("Large Bullet Casing", enResolver.resolve("bulletGtLarge", MaterialSentinels.EMPTY));
        assertEquals("Unidentified Ore", enResolver.resolve("ore", MaterialSentinels.EMPTY));
        assertEquals("Unidentified Ore", enResolver.resolve("ore", mat("Photon")));
        assertEquals("Processed Unidentified Ore", enResolver.resolve("crushed", MaterialSentinels.EMPTY));
        assertEquals("不明な鉱石", jaResolver.resolve("ore", MaterialSentinels.EMPTY));
        assertEquals("処理済みの不明な鉱石", jaResolver.resolve("crushed", MaterialSentinels.EMPTY));
        assertEquals("未知矿石", zhResolver.resolve("ore", MaterialSentinels.EMPTY));
    }

    @Test
    void registeredPrefixesCoverActiveItemAndBlockFormsAndRejectDeadLegacyPrefixes() {
        Set<String> registered = MaterialNameResolver.registeredPrefixes();
        for (MaterialPrefix prefix : MaterialItemDefinitions.candidatePrefixes()) {
            if (prefix == MaterialPrefix.unit) continue;
            String sourceName = PrefixRegistry.sourceName(prefix.getName());
            assertTrue(registered.contains(sourceName), "Missing active item prefix: " + sourceName);
            assertNotNull(MaterialNameResolver.expressionFor(prefix.getName(), mat("Iron")), sourceName);
        }
        for (BlockMaterialPrefix prefix : BlockPrefixRegistry.all()) {
            if (prefix.isAddon()) continue;
            assertTrue(registered.contains(prefix.getName()), "Missing active block prefix: " + prefix.getName());
            assertNotNull(MaterialNameResolver.expressionFor(prefix.getName(), mat("Iron")), prefix.getName());
        }

        GTMaterial iron = mat("Iron");
        for (String dead : List.of(
                "oreNonexistentHost",
                "oreMoon",
                "plateSteamcraft",
                "cleanGravel",
                "armorHelmet",
                "chemtube",
                "wireGt01")) {
            assertNull(MaterialNameResolver.expressionFor(dead, iron), dead);
        }
    }
}
