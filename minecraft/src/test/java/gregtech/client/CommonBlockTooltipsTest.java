package gregtech.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.content.item.behavior.BehaviorScanner;
import gregtech.testjunit.VanillaTestBootstrap;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Unit tests for CommonBlockTooltips dedup boundaries and BehaviorScanner harvest/blast lines. */
class CommonBlockTooltipsTest {
    @BeforeAll
    static void init() {
        VanillaTestBootstrap.ensureBootstrapped();
    }

    @Test
    void gtLabelWrapperStillDeduplicatesWhileThirdPartyNestedComponentsSurviveWithoutFlippingFlammable() {
        Component itemName = Component.literal("Test GT Block");
        Component staleGtHarvest = TooltipHelper.label("gt.lang.tool.to.harvest", ChatFormatting.DARK_GRAY)
                .append(Component.translatable("gt.lang.tool.name.shovel").withStyle(ChatFormatting.WHITE));
        Component thirdPartyHarvest =
                Component.translatable("chat.square_brackets", Component.translatable("gt.lang.tool.to.harvest"));
        Component thirdPartyFlammable =
                Component.translatable("chat.square_brackets", Component.translatable("gt.lang.flammable"));

        assertTrue(CommonBlockTooltips.containsKey(List.of(staleGtHarvest), "gt.lang.tool.to.harvest"));
        assertFalse(CommonBlockTooltips.containsKey(List.of(thirdPartyHarvest), "gt.lang.tool.to.harvest"));
        assertFalse(CommonBlockTooltips.containsKey(List.of(thirdPartyFlammable), "gt.lang.flammable"));

        var lines = new ArrayList<Component>(List.of(itemName, staleGtHarvest, thirdPartyHarvest, thirdPartyFlammable));
        CommonBlockTooltips.appendForGregTechBlock(new ItemStack(Items.STONE), Blocks.STONE, lines);

        // Stale GT label-wrapped harvest row was removed and replaced by a single fresh harvest row.
        assertFalse(lines.contains(staleGtHarvest));
        long gtHarvestCount = lines.stream()
                .filter(line -> CommonBlockTooltips.containsKey(List.of(line), "gt.lang.tool.to.harvest"))
                .count();
        assertEquals(1, gtHarvestCount);

        // Third-party nested lines must survive untouched and must not trigger flammable flag on non-flammable stone.
        assertTrue(lines.contains(thirdPartyHarvest));
        assertTrue(lines.contains(thirdPartyFlammable));
        assertFalse(CommonBlockTooltips.containsKey(lines, "gt.lang.flammable"));
    }

    @Test
    void scannerHarvestLineOmitsPreferredToolWhenBlockHasNoneAndBlastResistanceUsesSharedThresholds() {
        Component dandelion = BehaviorScanner.harvestLine(Blocks.DANDELION.defaultBlockState());
        assertTrue(dandelion.getContents() instanceof TranslatableContents tc
                && "tooltip.gt6ce.ui.hand_harvest".equals(tc.getKey()));

        Component dirt = BehaviorScanner.harvestLine(Blocks.DIRT.defaultBlockState());
        assertTrue(dirt.getContents() instanceof TranslatableContents tc
                && "message.gt6ce.scanner.harvest_hand".equals(tc.getKey()));

        Component terrible = BehaviorScanner.blastResistance(3.9D);
        Component ghast = BehaviorScanner.blastResistance(4.0D);
        Component creeper = BehaviorScanner.blastResistance(12.0D);
        Component tnt = BehaviorScanner.blastResistance(40.0D);
        Component dynamite = BehaviorScanner.blastResistance(41.0D);
        assertEquals("3.9", blastValue(terrible));
        assertEquals("message.gt6ce.scanner.blast_resistance.terrible", blastRatingKey(terrible));
        assertEquals("message.gt6ce.scanner.blast_resistance.ghast_proof", blastRatingKey(ghast));
        assertEquals("message.gt6ce.scanner.blast_resistance.creeper_proof", blastRatingKey(creeper));
        assertEquals("message.gt6ce.scanner.blast_resistance.tnt_proof", blastRatingKey(tnt));
        assertEquals("message.gt6ce.scanner.blast_resistance.strong_dynamite_proof", blastRatingKey(dynamite));
    }

    private static String blastValue(Component c) {
        return (String) ((TranslatableContents) c.getContents()).getArgs()[0];
    }

    private static String blastRatingKey(Component c) {
        Component rating = (Component) ((TranslatableContents) c.getContents()).getArgs()[1];
        return ((TranslatableContents) rating.getContents()).getKey();
    }
}
