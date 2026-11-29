package gregtech.gametest;

import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;

//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class ToolCombatTests {
    private ToolCombatTests() {}

    @GameTest(template = "test_empty", batch = "tool_combat", timeoutTicks = 20)
    public static void wrenchEffectsApplyOnlyToUsableMeleeAttacks(GameTestHelper helper) {
        var player = ToolParityRegressionTests.survivalPlayer(helper);
        var golem = helper.spawn(EntityType.IRON_GOLEM, new BlockPos(0, 1, 0));
        var wrench = GTToolHelper.displayTool(GTToolType.WRENCH);
        player.setItemInHand(InteractionHand.MAIN_HAND, wrench);
        try {
            var melee = player.damageSources().playerAttack(player);
            var thorns = player.damageSources().thorns(player);
            float health = golem.getHealth();
            helper.assertTrue(golem.hurt(thorns, 1.0F)
                    && golem.getHealth() == health - 1.0F && golem.invulnerableTime == 20,
                    "thorns damage does not use wrench damage or cooldown");
            helper.assertFalse(thorns.getLocalizedDeathMessage(golem).getContents() instanceof TranslatableContents text
                    && text.getKey().equals("death.attack.gt6ce.wrench"), "thorns keeps its own death message");

            golem.invulnerableTime = 0;
            health = golem.getHealth();
            helper.assertTrue(golem.hurt(melee, 1.0F)
                    && golem.getHealth() == health - 2.0F && golem.invulnerableTime == 40,
                    "the wrench doubles melee damage to a golem and its cooldown");
            helper.assertTrue(melee.getLocalizedDeathMessage(golem).getContents() instanceof TranslatableContents text
                    && text.getKey().equals("death.attack.gt6ce.wrench"), "usable wrench melee uses its death message");

            wrench.setDamageValue(wrench.getMaxDamage());
            golem.invulnerableTime = 0;
            health = golem.getHealth();
            helper.assertTrue(golem.hurt(melee, 1.0F)
                    && golem.getHealth() == health - 1.0F && golem.invulnerableTime == 20,
                    "a worn-out wrench does not add combat effects");
            helper.assertFalse(melee.getLocalizedDeathMessage(golem).getContents() instanceof TranslatableContents text
                    && text.getKey().equals("death.attack.gt6ce.wrench"), "a worn-out wrench uses the usual death message");
        } finally {
            golem.discard();
            player.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "tool_combat", timeoutTicks = 20)
    public static void wrenchExhaustionIsChargedOnlyOnAHit(GameTestHelper helper) {
        var player = ToolParityRegressionTests.survivalPlayer(helper);
        var golem = helper.spawn(EntityType.IRON_GOLEM, new BlockPos(0, 1, 0));
        player.setItemInHand(InteractionHand.MAIN_HAND, GTToolHelper.displayTool(GTToolType.WRENCH));
        try {
            float startingExhaustion = player.getFoodData().getExhaustionLevel();
            float health = golem.getHealth();
            player.attack(golem);
            helper.assertTrue(golem.getHealth() < health, "the first wrench swing hits");
            float afterHit = player.getFoodData().getExhaustionLevel();
            helper.assertTrue(Math.abs(afterHit - startingExhaustion - 0.6F) < 0.0001F,
                    "the successful wrench hit costs 0.6 exhaustion");
            player.attack(golem);
            helper.assertTrue(player.getFoodData().getExhaustionLevel() == afterHit,
                    "a wrench swing rejected during the damage cooldown costs no exhaustion");
        } finally {
            golem.discard();
            player.discard();
        }
        helper.succeed();
    }
}
