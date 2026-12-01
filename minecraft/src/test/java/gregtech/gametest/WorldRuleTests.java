package gregtech.gametest;

import gregtech.GregTechConfig;
import gregtech.content.hazard.BreathingGasEvents;
import gregtech.content.hazard.WorldFluidEffects;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.OreFeature;
import net.minecraft.world.level.levelgen.feature.configurations.OreConfiguration;
import net.minecraft.world.level.levelgen.structure.templatesystem.BlockMatchTest;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class WorldRuleTests {
    @GameTest(template = "test_empty", batch = "world_rules", timeoutTicks = 20)
    public static void oreRuleOverrideKeepsExplicitValuesAndConfigFallback(GameTestHelper helper)
            throws InterruptedException {
        verifyRuleOverride(helper, GregTechConfig.Rule.DISABLE_VANILLA_ORES,
                GregTechConfig::overrideDisableVanillaOresForTesting);
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "world_rules", timeoutTicks = 20)
    public static void tankToolRuleOverrideKeepsExplicitValuesAndConfigFallback(GameTestHelper helper)
            throws InterruptedException {
        verifyRuleOverride(helper, GregTechConfig.Rule.TANKS_REQUIRE_FLUID_TOOLS,
                GregTechConfig::overrideTanksRequireFluidToolsForTesting);
        helper.succeed();
    }

    private static void verifyRuleOverride(GameTestHelper helper, GregTechConfig.Rule rule, Consumer<Boolean> setter)
            throws InterruptedException {
        setter.accept(null);
        boolean configured = rule.enabled();
        var stop = new AtomicBoolean();
        var toggling = new java.util.concurrent.CountDownLatch(1);
        var writer = new Thread(() -> {
            toggling.countDown();
            while (!stop.get()) {
                setter.accept(true);
                setter.accept(null);
            }
        }, "gt6ce-test-config-overrides");
        try {
            setter.accept(true);
            helper.assertTrue(rule.enabled(), rule + " must keep explicit true");
            setter.accept(false);
            helper.assertTrue(!rule.enabled(), rule + " must keep explicit false");
            setter.accept(null);
            helper.assertTrue(rule.enabled() == configured, rule + " must fall back to configuration");
            writer.start();
            toggling.await();
            for (int i = 0; i < 500_000; i++) rule.enabled();
        } finally {
            stop.set(true);
            writer.join();
            setter.accept(null);
        }
    }

    @GameTest(template = "test_empty", batch = "world_rules", timeoutTicks = 20)
    public static void mixedOreFeatureKeepsEnabledTargets(GameTestHelper helper) {
        GregTechConfig.overrideDisableVanillaOresForTesting(true);
        try {
            verifyMixedOreFeature(helper);
        } finally {
            GregTechConfig.overrideDisableVanillaOresForTesting(null);
        }
        helper.succeed();
    }

    private static void verifyMixedOreFeature(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        var stone = Blocks.STONE.defaultBlockState();
        var rule = new BlockMatchTest(Blocks.STONE);
        var disabled = OreConfiguration.target(rule, Blocks.IRON_ORE.defaultBlockState());
        var enabled = OreConfiguration.target(rule, Blocks.CALCITE.defaultBlockState());
        var config = new OreConfiguration(List.of(disabled, enabled), 1);
        var random = RandomSource.create(0);
        var generator = level.getChunkSource().getGenerator();
        var candidate = pos.mutable();
        helper.assertTrue(!OreFeature.canPlaceOre(stone, level::getBlockState, random, config, disabled, candidate)
                        && OreFeature.canPlaceOre(stone, level::getBlockState, random, config, enabled, candidate),
                "The shared ore placement check must reject only the disabled target");
        level.setBlockAndUpdate(pos, stone);
        Feature.SCATTERED_ORE.place(config, level, generator, RandomSource.create(0), pos);
        helper.assertTrue(level.getBlockState(pos).is(Blocks.CALCITE),
                "The first disabled target suppressed a valid fallback in the same feature");
        level.setBlockAndUpdate(pos, stone);
        var disabledOnly = new OreConfiguration(List.of(disabled), 1);
        helper.assertTrue(!Feature.SCATTERED_ORE.place(disabledOnly, level, generator, RandomSource.create(0), pos)
                        && level.getBlockState(pos).is(Blocks.STONE),
                "A feature containing only disabled outputs must leave the world unchanged");

        var hostBlocks = BlockPos.betweenClosed(pos.offset(-1, 0, -1), pos.offset(1, 2, 1));
        for (var host : hostBlocks) level.setBlockAndUpdate(host, stone);
        var vein = new OreConfiguration(List.of(disabled, enabled), 7);
        boolean placed = Feature.ORE.place(vein, level, generator, RandomSource.create(0), pos.above(2));
        boolean foundAllowed = false;
        for (var host : hostBlocks) {
            var state = level.getBlockState(host);
            helper.assertTrue(!state.is(Blocks.IRON_ORE), "Regular ore features must skip disabled targets");
            foundAllowed |= state.is(Blocks.CALCITE);
        }
        helper.assertTrue(placed && foundAllowed, "A mixed regular ore feature suppressed its enabled target");
    }

    @GameTest(template = "test_empty", batch = "world_rules", timeoutTicks = 30)
    public static void breathingDamageTickAppliesEachEffectOnce(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        var gas = BuiltInRegistries.FLUID.get(ResourceLocation.fromNamespaceAndPath("gt6ce", WorldFluidEffects.NATURAL_GAS));
        var effectCalls = new AtomicInteger();
        var pig = new Pig(EntityType.PIG, level) {
            @Override public boolean addEffect(MobEffectInstance effect, Entity source) {
                effectCalls.incrementAndGet();
                return super.addEffect(effect, source);
            }
        };
        pig.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        int delay = (int) (BreathingGasEvents.DROWN_INTERVAL
                - Math.floorMod(level.getGameTime(), (long) BreathingGasEvents.DROWN_INTERVAL));
        helper.runAfterDelay(delay, () -> {
            level.setBlockAndUpdate(BreathingGasEvents.headPos(pig), gas.defaultFluidState().createLegacyBlock());
            helper.assertTrue(BreathingGasEvents.isDrownTick(level.getGameTime()), "Fixture did not reach a damage tick");
            int expectedCalls = WorldFluidEffects.headInsideRows(BreathingGasEvents.headFluid(pig)).size();
            helper.assertTrue(expectedCalls > 0, "The fixture fluid did not declare breathing effects");
            float health = pig.getHealth();
//? if >=1.21.1 {
            /*BreathingGasEvents.onLivingTick(new EntityTickEvent.Pre(pig));
*///?} else {
            BreathingGasEvents.onLivingTick(new LivingEvent.LivingTickEvent(pig));
//?}
            helper.assertTrue(effectCalls.get() == expectedCalls && pig.getHealth() < health,
                    "Damage ticks must apply each breathing effect once and deal damage");
            helper.succeed();
        });
    }
}
