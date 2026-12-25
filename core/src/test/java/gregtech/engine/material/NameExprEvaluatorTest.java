package gregtech.engine.material;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Map;
import org.junit.jupiter.api.Test;

/** Unit tests for {@link NameExpr} and {@link NameExprEvaluator}. */
class NameExprEvaluatorTest {
    @Test
    void evaluatesKeyWithOptionalFallback() {
        Map<String, String> storage = Map.of("block.minecraft.gravel", "Gravel");
        assertEquals("Gravel", NameExprEvaluator.eval(new NameExpr.Key("block.minecraft.gravel"), storage));
        assertEquals("Sand", NameExprEvaluator.eval(new NameExpr.Key("missing.key", "Sand"), storage));
        assertNull(NameExprEvaluator.eval(new NameExpr.Key("missing.key"), storage));
    }

    @Test
    void evaluatesMaterialSlotWithBaseAndFallbackPrecedence() {
        Map<String, String> storage = Map.of(
                "material.gt6ce.talc", "Talc",
                "material.gt6ce.talc.ore", "Soapstone",
                "material.gt6ce.iron", "Iron");
        assertEquals("Soapstone", NameExprEvaluator.eval(new NameExpr.Material("talc", "ore", "Talc"), storage));
        assertEquals("Talc", NameExprEvaluator.eval(new NameExpr.Material("talc", "dust", "Talc"), storage));
        assertEquals("Iron", NameExprEvaluator.eval(new NameExpr.Material("iron", "ore", "Iron"), storage));
        assertEquals("Cobalt", NameExprEvaluator.eval(new NameExpr.Material("cobalt", "ore", "Cobalt"), storage));
        assertNull(NameExprEvaluator.eval(new NameExpr.Material("cobalt", "ore"), storage));
    }

    @Test
    void evaluatesFormatWithQualifierAndPositionalPlaceholders() {
        Map<String, String> ru = Map.of(
                "block.gt6ce.ore", "%s руда",
                "block.gt6ce.ore.native", "Самородная %s руда",
                "block.gt6ce.ore_hosted", "%2$s (%1$s)",
                "block.gt6ce.ore_hosted.sand", "%2$s в песке",
                "material.gt6ce.gold", "золотая",
                "material.gt6ce.basalt", "базальт",
                "material.gt6ce.sand", "песок");

        NameExpr baseGold = new NameExpr.Format("block.gt6ce.ore", "native", new NameExpr.Material("gold", "ore"));
        NameExpr basaltGold = new NameExpr.Format(
                "block.gt6ce.ore_hosted", "basalt", new NameExpr.Key("material.gt6ce.basalt"), baseGold);
        NameExpr sandGold = new NameExpr.Format(
                "block.gt6ce.ore_hosted", "sand", new NameExpr.Key("material.gt6ce.sand"), baseGold);

        assertEquals("Самородная золотая руда (базальт)", NameExprEvaluator.eval(basaltGold, ru));
        assertEquals("Самородная золотая руда в песке", NameExprEvaluator.eval(sandGold, ru));
    }

    @Test
    void evaluatesOverrideBeforeFallbackAndNeverReparsesValuesAsKeys() {
        Map<String, String> storage = Map.of(
                "oredict.oreGold", "block.gt6ce.ore",
                "block.gt6ce.ore", "%s Ore",
                "material.gt6ce.iron", "%1$s oredict.oreIron",
                "item.gt6ce.dust", "100%% %s Dust");

        // Override returns raw storage value literally without re-evaluating it as a key.
        NameExpr overridden = new NameExpr.Override(
                "oredict.oreGold",
                new NameExpr.Format("block.gt6ce.ore", new NameExpr.Material("gold", "ore", "Gold")));
        assertEquals("block.gt6ce.ore", NameExprEvaluator.eval(overridden, storage));

        // Argument values containing placeholders or keys are never re-substituted or re-parsed.
        NameExpr dust = new NameExpr.Format("item.gt6ce.dust", new NameExpr.Material("iron", "dust", "Iron"));
        assertEquals("100% %1$s oredict.oreIron Dust", NameExprEvaluator.eval(dust, storage));
    }

    @Test
    void returnsNullWhenTemplateOrRequiredArgumentIsMissing() {
        Map<String, String> storage = Map.of("item.gt6ce.dust", "%s Dust");
        assertNull(NameExprEvaluator.eval(
                new NameExpr.Format("item.gt6ce.missing", new NameExpr.Key("a", "Iron")), storage));
        assertNull(NameExprEvaluator.eval(
                new NameExpr.Format("item.gt6ce.dust", new NameExpr.Material("iron", "dust")), storage));
    }
}
