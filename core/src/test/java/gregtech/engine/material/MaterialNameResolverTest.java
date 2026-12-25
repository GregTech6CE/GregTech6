package gregtech.engine.material;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.MaterialProperty;
import gregtech.api.material.MaterialSentinels;
import gregtech.api.material.MaterialTextureSet;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/** Unit tests for {@link MaterialNameResolver} across locales, domains, slots, hosts, and addons. */
class MaterialNameResolverTest {
    private static GTMaterial mockMat(String name, String display, MaterialProperty... props) {
        return mockMat(name, display, null, props);
    }

    private static GTMaterial mockMat(
            String name, String display, MaterialTextureSet textureSet, MaterialProperty... props) {
        GTMaterial mat = mock(GTMaterial.class);
        when(mat.resolve()).thenReturn(mat);
        when(mat.getName()).thenReturn(name);
        when(mat.getDisplayNameFallback()).thenReturn(display);
        when(mat.getTranslationKey()).thenReturn("material.gt6ce." + name.toLowerCase(java.util.Locale.ROOT));
        when(mat.getTextureSet()).thenReturn(textureSet);
        for (MaterialProperty prop : props) {
            when(mat.has(prop)).thenReturn(true);
        }
        return mat;
    }

    private static GTMaterial mockNativeMetal(String name, String display, long protons, int meltingPoint) {
        GTMaterial mat = mockMat(
                name,
                display,
                MaterialTextureSet.SHINY,
                MaterialProperty.ELEMENT,
                MaterialProperty.METAL,
                MaterialProperty.SMITHABLE);
        when(mat.getProtons()).thenReturn(protons);
        when(mat.getMeltingPoint()).thenReturn(meltingPoint);
        when(mat.getTargetCrushingMaterial()).thenReturn(mat);
        return mat;
    }

    private static Map<String, GTMaterial> fixtureMaterials() {
        GTMaterial iron = mockMat(
                "Iron",
                "Iron",
                MaterialTextureSet.METALLIC,
                MaterialProperty.ELEMENT,
                MaterialProperty.METAL,
                MaterialProperty.SMITHABLE);
        GTMaterial hematite = mockMat("Hematite", "Hematite");
        when(iron.getProtons()).thenReturn(26L);
        when(iron.getMeltingPoint()).thenReturn(1811);
        when(iron.getTargetCrushingMaterial()).thenReturn(hematite);

        GTMaterial gold = mockNativeMetal("Gold", "Gold", 79, 1337);
        GTMaterial oak =
                mockMat("Oak", "Oak", MaterialTextureSet.WOOD, MaterialProperty.WOOD, MaterialProperty.FLAMMABLE);
        GTMaterial basalt = mockMat("Basalt", "Basalt", MaterialTextureSet.STONE, MaterialProperty.STONE);
        GTMaterial stone = mockMat("Stone", "Stone", MaterialTextureSet.STONE, MaterialProperty.STONE);
        GTMaterial rubber = mockMat(
                "Rubber", "Rubber", MaterialTextureSet.RUBBER, MaterialProperty.FLAMMABLE, MaterialProperty.MELTING);
        GTMaterial coal = mockMat("Coal", "Coal", MaterialTextureSet.LIGNITE, MaterialProperty.FLAMMABLE);
        GTMaterial pyrite = mockMat("Pyrite", "Pyrite", MaterialTextureSet.SHINY);
        GTMaterial talc = mockMat("Talc", "Talc", MaterialTextureSet.DULL);
        GTMaterial wheat = mockMat("Wheat", "Wheat", MaterialTextureSet.FINE);
        GTMaterial bone = mockMat("Bone", "Bone", MaterialTextureSet.DULL);
        GTMaterial photon = mockMat("Photon", "Photon", MaterialTextureSet.NONE, MaterialProperty.PARTICLE);
        GTMaterial addonMetal = mockNativeMetal("Mythril", "Mythril", 50, 1500);

        Map<String, GTMaterial> map = new HashMap<>();
        for (GTMaterial m : new GTMaterial[] {
            iron, gold, oak, basalt, stone, rubber, coal, pyrite, talc, wheat, bone, photon, addonMetal
        }) {
            map.put(m.getName(), m);
        }
        map.put("Empty", MaterialSentinels.EMPTY);
        return map;
    }

    @Test
    void resolvesAllFiveDomainsAcrossEnglishChineseJapaneseAndRussian() {
        Map<String, GTMaterial> mats = fixtureMaterials();
        Function<String, GTMaterial> lookup = mats::get;

        Map<String, String> en = Map.ofEntries(
                Map.entry("item.gt6ce.dust", "%s Dust"),
                Map.entry("item.gt6ce.dust.wood", "%s Pulp"),
                Map.entry("item.gt6ce.dust.polymer", "%s Pulp"),
                Map.entry("item.gt6ce.plate", "%s Plate"),
                Map.entry("item.gt6ce.plate.wood", "%s Plank"),
                Map.entry("item.gt6ce.plate.polymer", "%s Sheet"),
                Map.entry("item.gt6ce.ingot", "%s Ingot"),
                Map.entry("item.gt6ce.ingot.fuel", "%s Brick"),
                Map.entry("item.gt6ce.nugget", "%s Nugget"),
                Map.entry("item.gt6ce.nugget.fuel", "%s Pellet"),
                Map.entry("item.gt6ce.rock_gt", "%s bearing Rock"),
                Map.entry("item.gt6ce.rock_gt.stone", "%s Rock"),
                Map.entry("item.gt6ce.scrap_gt.stone", "%s Pebbles"),
                Map.entry("item.gt6ce.pebble_stone", "Stone Rock"),
                Map.entry("block.gt6ce.ore", "%s Ore"),
                Map.entry("block.gt6ce.ore.native", "Native %s Ore"),
                Map.entry("material.gt6ce.oak", "Oak"),
                Map.entry("material.gt6ce.basalt", "Basalt"),
                Map.entry("material.gt6ce.stone", "Stone"),
                Map.entry("material.gt6ce.gold", "Gold"),
                Map.entry("material.gt6ce.rubber", "Rubber"),
                Map.entry("material.gt6ce.coal", "Coal"),
                Map.entry("material.gt6ce.wheat", "Wheat"),
                Map.entry("oredict.dustWheat", "Flour"));

        var enResolver = new MaterialNameResolver(en, lookup);
        assertEquals("Oak Pulp", enResolver.resolve("oredict.dustOak"));
        assertEquals("Oak Plank", enResolver.resolve("oredict.plateOak"));
        assertEquals("Basalt Rock", enResolver.resolve("oredict.rockGtBasalt"));
        assertEquals("Basalt Pebbles", enResolver.resolve("oredict.scrapGtBasalt"));
        assertEquals("Stone Rock", enResolver.resolve("oredict.rockGtStone"));
        assertEquals("Native Gold Ore", enResolver.resolve("oredict.oreGold"));
        assertEquals("Rubber Pulp", enResolver.resolve("oredict.dustRubber"));
        assertEquals("Rubber Sheet", enResolver.resolve("oredict.plateRubber"));
        assertEquals("Coal Brick", enResolver.resolve("oredict.ingotCoal"));
        assertEquals("Coal Pellet", enResolver.resolve("oredict.nuggetCoal"));
        assertEquals("Flour", enResolver.resolve("oredict.dustWheat"));

        Map<String, String> ja = Map.ofEntries(
                Map.entry("item.gt6ce.dust", "%sの粉"),
                Map.entry("item.gt6ce.dust.wood", "%sのパルプ"),
                Map.entry("item.gt6ce.plate.polymer", "%sシート"),
                Map.entry("item.gt6ce.ingot.fuel", "%sのレンガ"),
                Map.entry("item.gt6ce.rock_gt.stone", "%sの岩石"),
                Map.entry("block.gt6ce.ore", "%s鉱石"),
                Map.entry("block.gt6ce.ore.native", "%s鉱石"),
                Map.entry("material.gt6ce.oak", "オーク"),
                Map.entry("material.gt6ce.basalt", "玄武岩"),
                Map.entry("material.gt6ce.gold", "金"),
                Map.entry("material.gt6ce.rubber", "ゴム"),
                Map.entry("material.gt6ce.coal", "石炭"));

        var jaResolver = new MaterialNameResolver(ja, lookup);
        assertEquals("オークのパルプ", jaResolver.resolve("oredict.dustOak"));
        assertEquals("玄武岩の岩石", jaResolver.resolve("oredict.rockGtBasalt"));
        assertEquals("金鉱石", jaResolver.resolve("oredict.oreGold"));
        assertEquals("ゴムシート", jaResolver.resolve("oredict.plateRubber"));
        assertEquals("石炭のレンガ", jaResolver.resolve("oredict.ingotCoal"));

        Map<String, String> zh = Map.ofEntries(
                Map.entry("item.gt6ce.dust", "%s粉"),
                Map.entry("item.gt6ce.dust.wood", "%s锯末"),
                Map.entry("item.gt6ce.plate.polymer", "%s片"),
                Map.entry("item.gt6ce.ingot.fuel", "%s砖"),
                Map.entry("item.gt6ce.rock_gt.stone", "%s岩石"),
                Map.entry("block.gt6ce.ore", "%s矿石"),
                Map.entry("block.gt6ce.ore.native", "原生%s矿石"),
                Map.entry("material.gt6ce.oak", "橡木"),
                Map.entry("material.gt6ce.basalt", "玄武岩"),
                Map.entry("material.gt6ce.gold", "金"),
                Map.entry("material.gt6ce.rubber", "橡胶"),
                Map.entry("material.gt6ce.coal", "煤"));

        var zhResolver = new MaterialNameResolver(zh, lookup);
        assertEquals("橡木锯末", zhResolver.resolve("oredict.dustOak"));
        assertEquals("玄武岩岩石", zhResolver.resolve("oredict.rockGtBasalt"));
        assertEquals("原生金矿石", zhResolver.resolve("oredict.oreGold"));
        assertEquals("橡胶片", zhResolver.resolve("oredict.plateRubber"));
        assertEquals("煤砖", zhResolver.resolve("oredict.ingotCoal"));

        Map<String, String> ru = Map.of(
                "block.gt6ce.ore", "%s руда",
                "block.gt6ce.ore.native", "Самородная %s руда",
                "block.gt6ce.ore_hosted", "%2$s (%1$s)",
                "material.gt6ce.gold", "золотая",
                "material.gt6ce.basalt", "базальт");

        var ruResolver = new MaterialNameResolver(ru, lookup);
        assertEquals("Самородная золотая руда (базальт)", ruResolver.resolve("oredict.oreBasaltGold"));
    }

    @Test
    void resolvesAllThreeMaterialSlotsAndPyriteDisguise() {
        Map<String, GTMaterial> mats = fixtureMaterials();
        Map<String, String> zh = Map.ofEntries(
                Map.entry("block.gt6ce.ore", "%s矿石"),
                Map.entry("block.gt6ce.ore_small", "贫瘠%s矿石"),
                Map.entry("block.gt6ce.ore_hosted", "%1$s%2$s"),
                Map.entry("block.gt6ce.ore_hosted.sand", "%2$s矿沙"),
                Map.entry("item.gt6ce.crushed", "粉碎%s矿石"),
                Map.entry("item.gt6ce.dust", "%s粉"),
                Map.entry("block.gt6ce.block_dust", "%s粉块"),
                Map.entry("item.gt6ce.rock_gt", "含%s岩石"),
                Map.entry("material.gt6ce.talc", "滑石"),
                Map.entry("material.gt6ce.talc.ore", "皂石"),
                Map.entry("material.gt6ce.talc.rock", "皂石"),
                Map.entry("material.gt6ce.wheat", "小麦"),
                Map.entry("material.gt6ce.wheat.dust", "面"),
                Map.entry("material.gt6ce.pyrite", "黄铁"),
                Map.entry("material.gt6ce.pyrite.ore", "金"),
                Map.entry("material.gt6ce.sand", "沙子"));

        var resolver = new MaterialNameResolver(zh, mats::get);

        assertEquals("皂石矿石", resolver.resolve("oredict.oreTalc"));
        assertEquals("粉碎皂石矿石", resolver.resolve("oredict.crushedTalc"));
        assertEquals("含皂石岩石", resolver.resolve("oredict.rockGtTalc"));
        assertEquals("滑石粉", resolver.resolve("oredict.dustTalc"));
        assertEquals("面粉", resolver.resolve("oredict.dustWheat"));
        assertEquals("面粉块", resolver.resolve("oredict.blockDustWheat"));

        // Pyrite disguise applies to ore forms (#ORE) and hosted ores, NOT crushed or rockGt.
        assertEquals("金矿石", resolver.resolve("oredict.orePyrite"));
        assertEquals("贫瘠金矿石", resolver.resolve("oredict.oreSmallPyrite"));
        assertEquals("金矿石矿沙", resolver.resolve("oredict.oreSandPyrite"));
        assertEquals("粉碎黄铁矿石", resolver.resolve("oredict.crushedPyrite"));
        assertEquals("含黄铁岩石", resolver.resolve("oredict.rockGtPyrite"));
    }

    @Test
    void resolvesHostedOresIncludingSandRedSandGravelAndStaticBaseOverrides() {
        Map<String, GTMaterial> mats = fixtureMaterials();
        Map<String, String> zh = Map.ofEntries(
                Map.entry("block.gt6ce.ore", "%s矿石"),
                Map.entry("block.gt6ce.ore_small", "贫瘠%s矿石"),
                Map.entry("block.gt6ce.ore_hosted", "%1$s%2$s"),
                Map.entry("block.gt6ce.ore_hosted.sand", "%2$s矿沙"),
                Map.entry("block.gt6ce.ore_hosted.red_sand", "%2$s红矿沙"),
                Map.entry("block.gt6ce.ore_hosted.gravel", "%2$s沙砾"),
                Map.entry("block.gt6ce.ore.native", "原生%s矿石"),
                Map.entry("material.gt6ce.iron", "铁"),
                Map.entry("material.gt6ce.gold", "金"),
                Map.entry("material.gt6ce.basalt", "玄武岩"),
                Map.entry("material.gt6ce.sand", "沙子"),
                Map.entry("material.gt6ce.redsand", "红沙"),
                Map.entry("block.minecraft.gravel", "沙砾"),
                Map.entry("oredict.oreBasaltIron", "资源包覆盖铁矿"),
                Map.entry("oredict.oreBone", "化石"),
                Map.entry("oredict.oreSmallBone", "贫瘠化石"));

        var resolver = new MaterialNameResolver(zh, mats::get);

        assertEquals("铁矿石矿沙", resolver.resolve("oredict.oreSandIron"));
        assertEquals("铁矿石红矿沙", resolver.resolve("oredict.oreRedSandIron"));
        assertEquals("铁矿石沙砾", resolver.resolve("oredict.oreGravelIron"));
        assertEquals("原生金矿石矿沙", resolver.resolve("oredict.oreSandGold"));
        assertEquals("资源包覆盖铁矿", resolver.resolve("oredict.oreBasaltIron"));
        assertEquals("玄武岩化石", resolver.resolve("oredict.oreBasaltBone"));
        assertEquals(
                "玄武岩贫瘠化石", resolver.resolveHostedOre(mats.get("Bone"), true, "basalt", "material.gt6ce.basalt", "玄武岩"));

        // Verify hosted ore AST uses nested Format("block.gt6ce.ore_hosted", hostId, [Key, Override(Format)])
        NameExpr ast = MaterialNameResolver.expressionFor("oreSand", mats.get("Gold"));
        var override = assertInstanceOf(NameExpr.Override.class, ast);
        var outer = assertInstanceOf(NameExpr.Format.class, override.fallback());
        assertEquals("block.gt6ce.ore_hosted", outer.baseKey());
        assertEquals("sand", outer.qualifier());
        assertEquals(2, outer.args().size());
    }

    @Test
    void resolvesEmptyAndParticleSentinelsAddonMaterialsAndZeroRecursion() {
        Map<String, GTMaterial> mats = fixtureMaterials();
        Map<String, String> storage = Map.of(
                "block.gt6ce.ore", "%s鉱石",
                "block.gt6ce.ore.native", "%s鉱石",
                "block.gt6ce.ore_unidentified", "不明な鉱石",
                "item.gt6ce.ore_processed_unidentified", "処理済みの不明な鉱石",
                "item.gt6ce.arrow_gt_wood_empty", "矢尻のない木の矢",
                "item.gt6ce.ingot", "%sインゴット",
                // Adversarial storage values pointing back at oredict keys must never recurse.
                "material.gt6ce.iron", "oredict.ingotIron",
                "oredict.dustIron", "oredict.dustIron");

        var resolver = new MaterialNameResolver(storage, mats::get);
        assertEquals("Mythril鉱石", resolver.resolve("oredict.oreMythril"));
        assertEquals("Mythrilインゴット", resolver.resolve("oredict.ingotMythril"));
        assertEquals("矢尻のない木の矢", resolver.resolve("oredict.arrowGtWoodEmpty"));
        assertEquals("不明な鉱石", resolver.resolve("oredict.oreEmpty"));
        assertEquals("不明な鉱石", resolver.resolve("oredict.orePhoton"));
        assertEquals("処理済みの不明な鉱石", resolver.resolve("oredict.crushedEmpty"));

        assertEquals("oredict.ingotIronインゴット", resolver.resolve("oredict.ingotIron"));
        assertEquals("oredict.dustIron", resolver.resolve("oredict.dustIron"));
        assertNull(resolver.resolve("oredict.prefix.ingot"));
        assertNull(resolver.resolve("item.gt6ce.ingot"));
        assertNull(resolver.resolve("oredict.dustUnknownMaterial"));
    }
}
