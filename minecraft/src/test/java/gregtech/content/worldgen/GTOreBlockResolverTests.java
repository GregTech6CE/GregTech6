package gregtech.content.worldgen;

import gregtech.content.block.OreBlock;
import gregtech.content.block.OreHostStone;
import gregtech.content.data.OreHostPhysics;
import gregtech.engine.material.MaterialBlockDefinitions;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

/** Host-resolution regressions for {@link GTOreBlockResolver}. */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class GTOreBlockResolverTests {
    private GTOreBlockResolverTests() {}

    @GameTest(template = "test_empty", timeoutTicks = 100)
    public static void vanillaMudIsAPassiveHostForNormalAndSmallOres(GameTestHelper helper) {
        BlockState mud = Blocks.MUD.defaultBlockState();
        helper.assertTrue(
                GTOreBlockResolver.sedimentOf(mud) == OreHostStone.MUD,
                "vanilla minecraft:mud must resolve as the mud sediment host");
        helper.assertTrue(
                GTOreBlockResolver.oreHost(mud) == OreHostStone.MUD,
                "vanilla minecraft:mud must be ore-replaceable ground");

        assertResolves(helper, mud, false);
        assertResolves(helper, mud, true);
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 100)
    public static void sandstoneHostsUseTheirSourcePhysics(GameTestHelper helper) {
        BlockState sandstone = Blocks.SANDSTONE.defaultBlockState();
        helper.assertTrue(
                GTOreBlockResolver.oreHost(sandstone) == OreHostStone.SANDSTONE,
                "vanilla sandstone must resolve as the sandstone host");
        var placement = GTOreBlockResolver.resolve(sandstone, oreMaterial(), false);
        helper.assertTrue(placement != null, "sandstone must host a normal ore");
        var params = OreHostPhysics.params(placement.state());
        helper.assertTrue(
                params.isPresent() && "PICKAXE".equals(params.get().tool()),
                "sandstone-hosted ores must use the source pickaxe tuple");
        helper.succeed();
    }

    private static void assertResolves(GameTestHelper helper, BlockState host, boolean small) {
        var material = oreMaterial();
        var placement = GTOreBlockResolver.resolve(host, material, small);
        String size = small ? "small" : "normal";
        helper.assertTrue(
                placement != null
                        && placement.stone() == OreHostStone.MUD
                        && placement.state().getBlock() instanceof OreBlock ore
                        && ore.material() == material.resolve()
                        && ore.isSmall() == small
                        && OreBlock.stoneOf(placement.state()) == OreHostStone.MUD,
                "mud must host " + size + " " + material.getName() + " ore with the mud host state");
    }

    private static gregtech.api.material.GTMaterial oreMaterial() {
        return MaterialBlockDefinitions.all().stream()
                .filter(definition -> "ore".equals(definition.prefix().getName()))
                .findFirst()
                .orElseThrow()
                .material();
    }
}
