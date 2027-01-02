package gregtech.mixin;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import org.junit.jupiter.api.Test;

class GTMixinConfigPluginTest {
    @Test
    void gatesOptionalThirdPartyMixinsOnModPresence() {
        assertFalse(GTMixinConfigPlugin.shouldApply("gregtech.mixin.EmiFocusHookMixin", true, Set.of()::contains));
        assertFalse(GTMixinConfigPlugin.shouldApply("gregtech.mixin.EmiFocusHookMixin", false, id -> true));
        assertTrue(GTMixinConfigPlugin.shouldApply("gregtech.mixin.EmiFocusHookMixin", true, Set.of("emi")::contains));

        assertFalse(
                GTMixinConfigPlugin.shouldApply("gregtech.mixin.JadeOreHarvestToolMixin", true, Set.of()::contains));
        assertFalse(GTMixinConfigPlugin.shouldApply("gregtech.mixin.JadeOreHarvestToolMixin", false, id -> true));
        assertTrue(GTMixinConfigPlugin.shouldApply(
                "gregtech.mixin.JadeOreHarvestToolMixin", true, Set.of("jade")::contains));

        assertFalse(
                GTMixinConfigPlugin.shouldApply("gregtech.mixin.PolymorphToolResultMixin", true, Set.of()::contains));
        assertFalse(GTMixinConfigPlugin.shouldApply("gregtech.mixin.PolymorphToolResultMixin", false, id -> true));
        assertTrue(GTMixinConfigPlugin.shouldApply(
                "gregtech.mixin.PolymorphToolResultMixin", true, Set.of("polymorph")::contains));
    }

    @Test
    void yieldsOptionalOptimizationsToDedicatedMods() {
        assertTrue(GTMixinConfigPlugin.shouldApply("gregtech.mixin.GTStateTransitionsMixin", true, Set.of()::contains));
        assertFalse(GTMixinConfigPlugin.shouldApply(
                "gregtech.mixin.GTStateTransitionsMixin", true, Set.of("ferritecore")::contains));
        assertFalse(GTMixinConfigPlugin.shouldApply("gregtech.mixin.GTStateTransitionsMixin", false, id -> false));

        assertTrue(GTMixinConfigPlugin.shouldApply("gregtech.mixin.SuffixArrayMixin", true, Set.of()::contains));
        assertFalse(GTMixinConfigPlugin.shouldApply(
                "gregtech.mixin.SuffixArrayMixin", true, Set.of("jecharacters")::contains));
        assertFalse(GTMixinConfigPlugin.shouldApply(
                "gregtech.mixin.SuffixArrayMixin", true, Set.of("modernfix")::contains));
        assertTrue(GTMixinConfigPlugin.shouldApply("gregtech.mixin.SuffixArrayMixin", false, id -> false));
    }

    @Test
    void allowsRegularCoreMixinsUnconditionally() {
        assertTrue(GTMixinConfigPlugin.shouldApply("gregtech.mixin.ConstructionRecipeMixin", true, Set.of()::contains));
    }
}
