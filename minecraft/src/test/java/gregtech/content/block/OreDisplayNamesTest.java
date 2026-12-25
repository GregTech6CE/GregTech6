package gregtech.content.block;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.MaterialProperty;
import gregtech.api.material.MaterialTextureSet;
import gregtech.content.data.RegisteredFluids;
import gregtech.content.registry.GTFluidType;
import gregtech.engine.material.MaterialNameResolver;
import gregtech.engine.material.MaterialPresentation;
import gregtech.engine.material.NameExpr;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.util.FormattedCharSequence;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Per-function unit tests for zero-mixin {@link MaterialPresentation#toComponent(NameExpr)},
 * {@link OreDisplayNames}, and {@link GTFluidType} under real Minecraft {@code {**en_us, **locale}}
 * language overlay semantics.
 */
@ExtendWith(MockitoExtension.class)
class OreDisplayNamesTest {
    /** Plain vanilla storage-only {@link Language} with ZERO ClientLanguage mixin or resolver hooks. */
    private static Language plainLanguage(Map<String, String> storage) {
        return new Language() {
            @Override
            public String getOrDefault(String key, String fallback) {
                return storage.getOrDefault(key, fallback);
            }

            @Override
            public boolean has(String key) {
                return storage.containsKey(key);
            }

            @Override
            public boolean isDefaultRightToLeft() {
                return false;
            }

            @Override
            public FormattedCharSequence getVisualOrder(FormattedText text) {
                return FormattedCharSequence.EMPTY;
            }
        };
    }

    /** Models vanilla Minecraft {@code ClientLanguage.loadFrom}: {@code en_us} loaded first, locale overlaid on top. */
    private static Language overlaidOn(Map<String, String> enUsBase, Map<String, String> localeOverlay) {
        Map<String, String> merged = new HashMap<>(enUsBase);
        merged.putAll(localeOverlay);
        return plainLanguage(Map.copyOf(merged));
    }

    private static void assertOnlyTranslatable(Component component) {
        var translatable = assertInstanceOf(
                TranslatableContents.class,
                component.getContents(),
                "Wire-safe component must use TranslatableContents: " + component);
        for (Object arg : translatable.getArgs()) {
            if (arg instanceof Component child) {
                assertOnlyTranslatable(child);
            }
        }
        for (Component sibling : component.getSiblings()) {
            assertOnlyTranslatable(sibling);
        }
    }

    @Test
    void withHostReturnsDefensiveCopyForStoneAndNull() {
        Component base = Component.translatable("block.gt6ce.ore", Component.translatable("material.gt6ce.iron"));

        Component plain = OreDisplayNames.withHost(OreHostStone.STONE, base);
        Component nullHost = OreDisplayNames.withHost(null, base);

        assertEquals(base, plain);
        assertNotSame(base, plain);
        assertEquals(base, nullHost);
        assertNotSame(base, nullHost);
    }

    @Test
    void withHostWrapsNonStoneWithPerHostAndGenericOreHostedFallback() {
        Component base = Component.translatable("block.gt6ce.ore", Component.translatable("material.gt6ce.iron"));

        Component hosted = OreDisplayNames.withHost(OreHostStone.DEEPSLATE, base);
        assertOnlyTranslatable(hosted);

        var contents = assertInstanceOf(TranslatableContents.class, hosted.getContents());
        assertEquals("block.gt6ce.ore_hosted.deepslate", contents.getKey());
        assertEquals("%3$s", contents.getFallback());
        var hostArg = assertInstanceOf(TranslatableContents.class, ((Component) contents.getArgs()[0]).getContents());
        assertEquals(OreHostStone.DEEPSLATE.hostTranslationKey(), hostArg.getKey());
        assertEquals(base, contents.getArgs()[1]);

        var genericFallback =
                assertInstanceOf(TranslatableContents.class, ((Component) contents.getArgs()[2]).getContents());
        assertEquals("block.gt6ce.ore_hosted", genericFallback.getKey());
        assertEquals(contents.getArgs()[0], genericFallback.getArgs()[0]);
        assertEquals(base, genericFallback.getArgs()[1]);
    }

    @Test
    void zeroMixinComponentsResolveAcrossRealEnUsOverlayLocalesAndResourcePacks() {
        GTMaterial gold = mock(GTMaterial.class, withSettings().lenient());
        when(gold.resolve()).thenReturn(gold);
        when(gold.getName()).thenReturn("Gold");
        when(gold.getDisplayNameFallback()).thenReturn("Gold");
        when(gold.getTranslationKey()).thenReturn("material.gt6ce.gold");
        when(gold.has(MaterialProperty.ELEMENT)).thenReturn(true);
        when(gold.has(MaterialProperty.SMITHABLE)).thenReturn(true);
        when(gold.getProtons()).thenReturn(79L);
        when(gold.getMeltingPoint()).thenReturn(1337);
        when(gold.getTargetCrushingMaterial()).thenReturn(gold);

        GTMaterial basalt = mock(GTMaterial.class, withSettings().lenient());
        when(basalt.resolve()).thenReturn(basalt);
        when(basalt.getName()).thenReturn("Basalt");
        when(basalt.getDisplayNameFallback()).thenReturn("Basalt");
        when(basalt.getTranslationKey()).thenReturn("material.gt6ce.basalt");
        when(basalt.has(MaterialProperty.STONE)).thenReturn(true);

        GTMaterial stone = mock(GTMaterial.class, withSettings().lenient());
        when(stone.resolve()).thenReturn(stone);
        when(stone.getName()).thenReturn("Stone");
        when(stone.getDisplayNameFallback()).thenReturn("Stone");
        when(stone.getTranslationKey()).thenReturn("material.gt6ce.stone");
        when(stone.has(MaterialProperty.STONE)).thenReturn(true);

        GTMaterial netherrack = mock(GTMaterial.class, withSettings().lenient());
        when(netherrack.resolve()).thenReturn(netherrack);
        when(netherrack.getName()).thenReturn("Netherrack");
        when(netherrack.getDisplayNameFallback()).thenReturn("Netherrack");
        when(netherrack.getTranslationKey()).thenReturn("material.gt6ce.netherrack");
        when(netherrack.has(MaterialProperty.STONE)).thenReturn(true);

        GTMaterial oak = mock(GTMaterial.class, withSettings().lenient());
        when(oak.resolve()).thenReturn(oak);
        when(oak.getName()).thenReturn("Oak");
        when(oak.getDisplayNameFallback()).thenReturn("Oak");
        when(oak.getTranslationKey()).thenReturn("material.gt6ce.oak");
        when(oak.has(MaterialProperty.WOOD)).thenReturn(true);
        when(oak.getTextureSet()).thenReturn(MaterialTextureSet.WOOD);

        GTMaterial bone = mock(GTMaterial.class, withSettings().lenient());
        when(bone.resolve()).thenReturn(bone);
        when(bone.getName()).thenReturn("Bone");
        when(bone.getDisplayNameFallback()).thenReturn("Bone");
        when(bone.getTranslationKey()).thenReturn("material.gt6ce.bone");

        GTMaterial pyrite = mock(GTMaterial.class, withSettings().lenient());
        when(pyrite.resolve()).thenReturn(pyrite);
        when(pyrite.getName()).thenReturn("Pyrite");
        when(pyrite.getDisplayNameFallback()).thenReturn("Pyrite");
        when(pyrite.getTranslationKey()).thenReturn("material.gt6ce.pyrite");

        Map<String, String> enUsBase = Map.ofEntries(
                Map.entry("block.gt6ce.ore", "%s Ore"),
                Map.entry("block.gt6ce.ore.native", "Native %s Ore"),
                Map.entry("block.gt6ce.ore_small", "Small %s Ore"),
                Map.entry("block.gt6ce.ore_small.native", "Small Native %s Ore"),
                Map.entry("block.gt6ce.ore_hosted", "%1$s %2$s"),
                Map.entry("block.gt6ce.ore_hosted.netherrack", "Nether %2$s"),
                Map.entry("item.gt6ce.dust", "%s Dust"),
                Map.entry("item.gt6ce.dust.wood", "%s Pulp"),
                Map.entry("item.gt6ce.pebble_stone", "Stone Rock"),
                Map.entry("item.gt6ce.rock_gt_stone", "%s Rock"),
                Map.entry("material.gt6ce.gold", "Gold"),
                Map.entry("material.gt6ce.sand", "Sand"),
                Map.entry("material.gt6ce.basalt", "Basalt"),
                Map.entry("material.gt6ce.netherrack", "Netherrack"),
                Map.entry("material.gt6ce.oak", "Oak"),
                Map.entry("material.gt6ce.pyrite", "Pyrite"),
                Map.entry("material.gt6ce.pyrite.ore", "Gold"),
                Map.entry("oredict.oreBone", "Fossil"),
                Map.entry("oredict.rockGtNetherrack", "Nether Rock"));

        Language previous = Language.getInstance();
        try {
            // Construct Components under a Chinese LAN host language — must NEVER bake Chinese or probe Language!
            Language.inject(overlaidOn(
                    enUsBase,
                    Map.of(
                            "oredict.oreSandGold", "原生金矿石矿沙",
                            "oredict.dustOak", "橡木锯末")));

            Component sandGoldOre = OreDisplayNames.oreName(gold, false, OreHostStone.SAND);
            Component smallSandGoldOre = OreDisplayNames.oreName(gold, true, OreHostStone.SAND);
            Component netherBoneOre = OreDisplayNames.oreName(bone, false, OreHostStone.NETHERRACK);
            Component basaltPyriteOre = OreDisplayNames.oreName(pyrite, false, OreHostStone.BASALT);
            Component basaltRock = MaterialPresentation.formName(
                    "rockGt", basalt, Component.translatable("item.gt6ce.rock_gt", MaterialPresentation.name(basalt)));
            Component stoneRock = MaterialPresentation.formName(
                    "rockGt", stone, Component.translatable("item.gt6ce.rock_gt", MaterialPresentation.name(stone)));
            Component netherRock = MaterialPresentation.formName(
                    "rockGt",
                    netherrack,
                    Component.translatable("item.gt6ce.rock_gt", MaterialPresentation.name(netherrack)));
            Component oakDust = MaterialPresentation.formName(
                    "dust", oak, Component.translatable("item.gt6ce.dust", MaterialPresentation.name(oak)));

            assertOnlyTranslatable(sandGoldOre);
            assertOnlyTranslatable(smallSandGoldOre);
            assertOnlyTranslatable(netherBoneOre);
            assertOnlyTranslatable(basaltPyriteOre);
            assertOnlyTranslatable(basaltRock);
            assertOnlyTranslatable(stoneRock);
            assertOnlyTranslatable(netherRock);
            assertOnlyTranslatable(oakDust);

            // 1. Plain vanilla en_us (dedicated server OR English client — ZERO mixin!).
            Language.inject(plainLanguage(enUsBase));
            assertEquals("Sand Native Gold Ore", sandGoldOre.getString());
            assertEquals("Sand Small Native Gold Ore", smallSandGoldOre.getString());
            assertEquals("Nether Fossil", netherBoneOre.getString());
            assertEquals("Basalt Gold Ore", basaltPyriteOre.getString());
            assertEquals("Basalt Rock", basaltRock.getString());
            assertEquals("Stone Rock", stoneRock.getString());
            assertEquals("Nether Rock", netherRock.getString());
            assertEquals("Oak Pulp", oakDust.getString());

            // 2. Real {**en_us, **ja_jp} overlay with masked ore_hosted.netherrack & rockGtNetherrack (ZERO English
            // leaks!).
            Language.inject(overlaidOn(
                    enUsBase,
                    Map.ofEntries(
                            Map.entry("block.gt6ce.ore", "%s鉱石"),
                            Map.entry("block.gt6ce.ore.native", "%s鉱石"),
                            Map.entry("block.gt6ce.ore_small", "小さな%s鉱石"),
                            Map.entry("block.gt6ce.ore_small.native", "小さな%s鉱石"),
                            Map.entry("block.gt6ce.ore_hosted", "%1$sの%2$s"),
                            Map.entry("block.gt6ce.ore_hosted.netherrack", "%1$sの%2$s"),
                            Map.entry("item.gt6ce.dust", "%sの粉"),
                            Map.entry("item.gt6ce.dust.wood", "%sのパルプ"),
                            Map.entry("item.gt6ce.pebble_stone", "小石"),
                            Map.entry("item.gt6ce.rock_gt.stone", "%sの岩石"),
                            Map.entry("material.gt6ce.gold", "金"),
                            Map.entry("material.gt6ce.sand", "砂"),
                            Map.entry("material.gt6ce.basalt", "玄武岩"),
                            Map.entry("material.gt6ce.netherrack", "ネザーラック"),
                            Map.entry("material.gt6ce.oak", "オーク"),
                            Map.entry("material.gt6ce.pyrite", "黄鉄鉱"),
                            Map.entry("material.gt6ce.pyrite.ore", "金"),
                            Map.entry("oredict.oreBone", "化石"),
                            Map.entry("oredict.rockGtNetherrack", "ネザーラックの岩石"))));
            assertEquals("砂の金鉱石", sandGoldOre.getString());
            assertEquals("砂の小さな金鉱石", smallSandGoldOre.getString());
            assertEquals("ネザーラックの化石", netherBoneOre.getString());
            assertEquals("玄武岩の金鉱石", basaltPyriteOre.getString());
            assertEquals("玄武岩の岩石", basaltRock.getString());
            assertEquals("小石", stoneRock.getString());
            assertEquals("ネザーラックの岩石", netherRock.getString());
            assertEquals("オークのパルプ", oakDust.getString());

            // 3. Real {**en_us, **zh_cn} overlay with per-host sand & netherrack masks (ZERO English leaks!).
            Language.inject(overlaidOn(
                    enUsBase,
                    Map.ofEntries(
                            Map.entry("block.gt6ce.ore", "%s矿石"),
                            Map.entry("block.gt6ce.ore.native", "原生%s矿石"),
                            Map.entry("block.gt6ce.ore_small", "贫瘠%s矿石"),
                            Map.entry("block.gt6ce.ore_small.native", "贫瘠原生%s矿石"),
                            Map.entry("block.gt6ce.ore_hosted", "%1$s%2$s"),
                            Map.entry("block.gt6ce.ore_hosted.netherrack", "%1$s%2$s"),
                            Map.entry("block.gt6ce.ore_hosted.sand", "%2$s矿沙"),
                            Map.entry("item.gt6ce.dust", "%s粉"),
                            Map.entry("item.gt6ce.dust.wood", "%s锯末"),
                            Map.entry("item.gt6ce.rock_gt.stone", "%s岩石"),
                            Map.entry("material.gt6ce.gold", "金"),
                            Map.entry("material.gt6ce.sand", "沙子"),
                            Map.entry("material.gt6ce.basalt", "玄武岩"),
                            Map.entry("material.gt6ce.netherrack", "下界"),
                            Map.entry("material.gt6ce.oak", "橡木"),
                            Map.entry("material.gt6ce.pyrite", "黄铁"),
                            Map.entry("material.gt6ce.pyrite.ore", "金"),
                            Map.entry("oredict.oreBone", "化石"))));
            assertEquals("原生金矿石矿沙", sandGoldOre.getString());
            assertEquals("贫瘠原生金矿石矿沙", smallSandGoldOre.getString());
            assertEquals("下界化石", netherBoneOre.getString());
            assertEquals("玄武岩金矿石", basaltPyriteOre.getString());
            assertEquals("玄武岩岩石", basaltRock.getString());
            assertEquals("橡木锯末", oakDust.getString());

            // 4. Resource-pack override on rockGtBasalt, rockGtStone, and dustOak works via Override wrapper.
            Language.inject(overlaidOn(
                    enUsBase,
                    Map.of(
                            "block.gt6ce.ore", "%s руда",
                            "block.gt6ce.ore.native", "Самородная %s руда",
                            "block.gt6ce.ore_hosted", "%2$s (%1$s)",
                            "material.gt6ce.gold", "золотая",
                            "material.gt6ce.sand", "песок",
                            "oredict.dustOak", "Дубовые опилки (пакет)",
                            "oredict.rockGtBasalt", "Камень базальта (пакет)",
                            "oredict.rockGtStone", "Галька (пакет)")));
            assertEquals("Самородная золотая руда (песок)", sandGoldOre.getString());
            assertEquals("Дубовые опилки (пакет)", oakDust.getString());
            assertEquals("Камень базальта (пакет)", basaltRock.getString());
            assertEquals("Галька (пакет)", stoneRock.getString());
        } finally {
            Language.inject(previous);
        }
    }

    @Test
    void fluidDescribeIsWireSafeAndResolvesAcrossLocalesWithoutServerProbing() {
        var entry = new RegisteredFluids.FluidEntry("distilled_water");
        Language previous = Language.getInstance();
        try {
            Language.inject(plainLanguage(Map.of("fluid.distilled_water", "蒸馏水")));
            Component described = GTFluidType.describe(entry, "distilled_water");
            assertOnlyTranslatable(described);

            Language.inject(plainLanguage(Map.of("fluid_type.gt6ce.distilled_water", "Distilled Water")));
            assertEquals("Distilled Water", described.getString());

            Language.inject(plainLanguage(Map.of("fluid.distilled_water", "蒸留水")));
            assertEquals("蒸留水", described.getString());

            Language.inject(plainLanguage(Map.of()));
            assertEquals("distilled_water", described.getString());
        } finally {
            Language.inject(previous);
        }
    }

    @Test
    void everyNonStoneHostDeclaresTranslationKeyAndRegisteredHostSpec() {
        for (OreHostStone host : OreHostStone.values()) {
            assertFalse(host.hostTranslationKey().isBlank(), host.id());
            if (host == OreHostStone.STONE) {
                assertNull(host.orePrefix());
            } else {
                assertNotNull(host.orePrefix(), host.id());
                var spec = MaterialNameResolver.hostSpec(host.orePrefix());
                assertNotNull(spec, host.orePrefix());
                assertEquals(host.id(), spec.hostId());
                assertEquals(host.hostTranslationKey(), spec.hostTranslationKey());
            }
        }
    }
}
