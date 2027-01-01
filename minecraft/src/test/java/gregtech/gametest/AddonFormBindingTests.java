package gregtech.gametest;

import gregtech.api.addon.platform.AddonFormContributor;
import gregtech.api.addon.platform.AddonItems;
import gregtech.api.addon.platform.FormRegistrar;
import gregtech.api.material.DataKey;
import gregtech.api.material.MaterialKey;
import gregtech.api.material.form.FormKey;
import gregtech.api.material.form.MaterialForm;
import gregtech.bridge.stack.StackData;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

/** A real platform contributor, loaded from the test service file before form freeze. */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class AddonFormBindingTests {
    private static final DataKey HOST = new DataKey("gt6ce", "host");
    private static final MaterialForm WIRE =
            new MaterialForm(new FormKey("wireGt01"), new MaterialKey("Copper"), Map.of());
    private static volatile FormRegistrar closed;

    private static Item item(String path) {
        return BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(MaterialTagProbeFixture.NAMESPACE, path));
    }

    private static MaterialForm ore(String host) {
        return new MaterialForm(new FormKey("oreSmall"), new MaterialKey("Iron"),
                Map.of(HOST, new MaterialForm.IdRef(new DataKey("gt6ce", host))));
    }

    public static final class Provider implements AddonFormContributor {
        @Override
        public String addonId() {
            return MaterialTagProbeFixture.NAMESPACE;
        }

        @Override
        public void register(FormRegistrar registrar) {
            closed = registrar;
            registrar.bind(item("api_iron_wire"), new MaterialForm(new FormKey("wireGt02"), new MaterialKey("Iron"), Map.of()));
            registrar.bind(item("api_crushed"), new MaterialForm(new FormKey("crushed"), new MaterialKey("Iron"), Map.of()));
            registrar.bind(item("api_ruby"), new MaterialForm(new FormKey("dust"), new MaterialKey("Ruby"), Map.of()));
            registrar.bind(item("api_wire"), WIRE);
            registrar.bind(item("api_wire"), WIRE);
            registrar.bindDynamic(item("api_ore_small"), ore("stone"), stack -> {
                var host = StackData.getString(stack, "probe_host", "stone");
                stack.setCount(1); // Verify that the extractor only receives a detached copy.
                return switch (host) {
                    case "missing" -> Map.of();
                    case "unexpected" -> Map.of(new DataKey("sample", "extra"), new MaterialForm.MaterialRef(new MaterialKey("Iron")));
                    case "wrong_type" -> Map.of(HOST, new MaterialForm.MaterialRef(new MaterialKey("Iron")));
                    case "invalid" -> null;
                    default -> ore(host).roles();
                };
            });
        }
    }

    @GameTest(template = "test_empty", batch = "material_tag_convergence")
    public static void explicitBindingsDoNotBecomeNativeAndStackRolesAreChecked(GameTestHelper helper) {
        for (var legacy : java.util.List.of(net.minecraft.world.item.Items.FLINT, net.minecraft.world.item.Items.GLASS_PANE))
            helper.assertTrue(AddonItems.composition(new ItemStack(legacy)).prefix().isEmpty(),
                    "Legacy composition prefix must not become the item identity: " + legacy);
        helper.assertTrue(AddonItems.composition(new ItemStack(item("api_crushed"))).units().isEmpty(),
                "A crushed declaration must not grant recoverable material");
        helper.assertTrue(!gregtech.content.data.MachineRecipeMaps.Generifier.containsInput(new ItemStack(item("api_ruby"))),
                "A bound Ruby dust is not a native generifier input");
        helper.assertTrue(!gregtech.content.data.MachineRecipeMaps.Extruder.containsInput(new ItemStack(item("api_iron_wire"))),
                "Wire identity alone must not become a physical extrusion source");
        var wire = item("api_wire");
        helper.assertTrue(AddonItems.formOf(wire).orElseThrow().equals(WIRE), "Expected a single wire identity");
        helper.assertTrue(!AddonItems.isNative(wire), "Explicit form must not grant native wire behavior");
        helper.assertTrue(AddonItems.composition(new ItemStack(wire)).units().isEmpty(),
                "A wire binding must not invent material amounts");
        var small = item("api_ore_small");
        var stack = new ItemStack(small, 3);
        helper.assertTrue(AddonItems.formOf(stack).orElseThrow().equals(ore("stone")), "Default stone host");
        StackData.putString(stack, "probe_host", "gravel");
        helper.assertTrue(AddonItems.usableFormOf(stack).orElseThrow().equals(ore("gravel")), "Expected gravel host");
        helper.assertTrue(stack.getCount() == 3, "Extractor must not change the original");
        helper.assertTrue(AddonItems.formOf(small).orElseThrow().equals(ore("stone")), "Catalog identity changed");
        for (String host : new String[] {"missing", "unexpected", "wrong_type", "invalid"}) {
            StackData.putString(stack, "probe_host", host);
            helper.assertTrue(AddonItems.formOf(stack).isEmpty(), "Invalid roles admitted: " + host);
        }
        try {
            closed.bind(wire, WIRE);
            helper.fail("Registrar must not escape its callback");
        } catch (IllegalStateException expected) {
            helper.succeed();
        }
    }
}
