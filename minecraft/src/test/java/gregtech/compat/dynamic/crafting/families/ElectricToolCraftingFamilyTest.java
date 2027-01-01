package gregtech.compat.dynamic.crafting.families;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.bridge.platform.Mc;
import gregtech.compat.common.ElectricToolModularCatalog;
import gregtech.compat.dynamic.FocusQuery;
import gregtech.content.data.MaterialPrefixes;
import gregtech.content.tool.ElectricToolAssembly;
import gregtech.testjunit.VanillaTestBootstrap;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Registry-free unit tests for {@link ElectricToolCraftingFamily} native recipe hiding gates,
 * {@link ElectricToolModularCatalog} fallback guards, and empty/multi-item focus handling.
 */
final class ElectricToolCraftingFamilyTest {
    private final ElectricToolCraftingFamily family = new ElectricToolCraftingFamily();

    @BeforeAll
    static void initBootstrap() {
        VanillaTestBootstrap.ensureBootstrapped();
        MaterialPrefixes.bootstrap();
    }

    @Test
    void hidesOnlyModularAndDirectDynamicRecipeIdsWhenManagerIsAbsent() {
        assertTrue(ElectricToolModularCatalog.isModularActive(null));
        assertTrue(ElectricToolModularCatalog.isDirectActive(null));
        assertTrue(family.hidesNativeRecipe(ElectricToolAssembly.MODULAR_RECIPE_ID, null));
        assertTrue(family.hidesNativeRecipe(ElectricToolAssembly.DIRECT_RECIPE_ID, null));
        assertFalse(family.hidesNativeRecipe(Mc.gregtechId("electric_tools/chassis/power_unit_lv"), null));
        assertFalse(family.hidesNativeRecipe(ResourceLocation.fromNamespaceAndPath("minecraft", "iron_pickaxe"), null));
    }

    @Test
    void modularCatalogReturnsEmptySubtypeAndNoLookupTwinForNonElectricStacks() {
        assertEquals("", ElectricToolModularCatalog.viewerSubtype(ItemStack.EMPTY));
        assertEquals("", ElectricToolModularCatalog.viewerSubtype(new ItemStack(Items.IRON_PICKAXE)));
        assertTrue(ElectricToolModularCatalog.chargedLookupStack(null).isEmpty());
        assertTrue(
                ElectricToolModularCatalog.chargedLookupStack(ItemStack.EMPTY).isEmpty());
        assertTrue(ElectricToolModularCatalog.chargedLookupStack(new ItemStack(Items.IRON_PICKAXE))
                .isEmpty());
    }

    @Test
    void emptyAndMultiItemFocusesResolveNothingInEitherDirection() {
        assertTrue(family.lookup(FocusQuery.empty(FocusQuery.Role.OUTPUT), null).isEmpty());
        assertTrue(family.lookup(FocusQuery.empty(FocusQuery.Role.INPUT), null).isEmpty());
        assertFalse(family.lookup(FocusQuery.empty(FocusQuery.Role.INPUT), null).replaceStaticSummaries());
        assertTrue(family.lookup(
                        FocusQuery.inputItems(
                                List.of(new ItemStack(Items.IRON_INGOT), new ItemStack(Items.GOLD_INGOT))),
                        null)
                .isEmpty());
    }
}
