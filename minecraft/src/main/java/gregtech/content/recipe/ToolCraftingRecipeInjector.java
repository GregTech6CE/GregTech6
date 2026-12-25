package gregtech.content.recipe;

import gregtech.bridge.platform.Mc;
import gregtech.content.tool.ElectricToolAssembly;
import gregtech.content.tool.ManualToolRecipeCatalog;
import gregtech.engine.tool.GTToolType;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.resources.ResourceLocation;

/** Registers GT6's manual and electric tool crafting rows as runtime crafting recipes. */
public final class ToolCraftingRecipeInjector {
    private static final List<String> REGISTERED = new ArrayList<>();

    private ToolCraftingRecipeInjector() {}

    /** Recipe ids the last server start added, for tests and reports. */
    public static List<String> registeredIds() {
        return List.copyOf(REGISTERED);
    }

    static void add(GeneratedCraftingSink sink) {
        REGISTERED.clear();
        int shaped = 0;
        int heads = 0;
        int assemblies = 0;
        List<String> withoutRecipe = new ArrayList<>();
        for (GTToolType type : GTToolType.values()) {
            List<GTToolRecipes.Pattern> patterns = GTToolRecipes.shaped(type);
            for (int i = 0; i < patterns.size(); i++) {
                if (!GTToolPatternRecipe.hasMaterials(type, patterns.get(i))) continue;
                ResourceLocation id = Mc.gregtechId("tools/" + type.id() + (i == 0 ? "" : "_" + i));
                sink.custom(
                        id,
                        type == GTToolType.FLINT_AND_TINDER
                                ? new GTFlintAndTinderRecipe(id)
                                : new GTToolCraftingRecipe(id, type, i));
                REGISTERED.add(id.toString());
                shaped++;
            }
            boolean assembly = ManualToolRecipeCatalog.isHeadAssembly(type.definition());
            if (assembly) {
                ResourceLocation id = Mc.gregtechId("tools/" + type.id() + "_assembly");
                sink.custom(id, new GTToolAssemblyRecipe(id, type));
                REGISTERED.add(id.toString());
                assemblies++;
            }
            if (patterns.isEmpty() && !assembly) withoutRecipe.add(type.id());
            List<GTToolRecipes.Pattern> headPatterns = GTToolRecipes.heads(type);
            for (int i = 0; i < headPatterns.size(); i++) {
                if (!GTToolPatternRecipe.hasMaterials(type, headPatterns.get(i))) continue;
                ResourceLocation id = Mc.gregtechId("tool_heads/" + type.id() + (i == 0 ? "" : "_" + i));
                sink.custom(id, new GTToolHeadRecipe(id, type, i));
                REGISTERED.add(id.toString());
                heads++;
            }
        }
        int powered = ElectricToolAssembly.contribute(sink, id -> REGISTERED.add(id.toString()));
        Mc.logger().info("Registered {} modular GT6 electric tool crafting rows (chassis + dynamic)", powered);
        Mc.logger()
                .info(
                        "Registered GT6 tool crafting rows: {} shaped tools, {} head + handle"
                                + " assemblies, {} tool heads ({} tools without a manual recipe: {})",
                        shaped,
                        assemblies,
                        heads,
                        withoutRecipe.size(),
                        withoutRecipe);
    }
}
