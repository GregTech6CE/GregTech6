package gregtech.compat.dynamic.machine.families;

import gregtech.bridge.platform.Mc;
import gregtech.compat.dynamic.FocusQuery;
import gregtech.compat.dynamic.machine.DynamicMachineFamily;
import gregtech.compat.dynamic.machine.MachineDisplaySpec;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.recipe.ArcWelderRecipes;
import gregtech.content.recipe.ArcWelderRecipes.TemplateVariant;
import gregtech.content.recipe.ArcWelderRecipes.ViewerTemplate;
import gregtech.engine.material.ItemMaterialForms;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Dynamic machine recipe family for the EU Arc Welder ({@link MachineRecipeMaps#ArcWelder}).
 *
 * <p>Exposes compact aggregated {@link MachineDisplaySpec} templates for EMI fallback/filter
 * anchors, deterministic representative rows for unfocused JEI browsing, and on-demand focus
 * resolution shared by both EMI and JEI.</p>
 */
public final class ArcWelderMachineFamily implements DynamicMachineFamily {
    public static final String FAMILY_ID = "arc_welder";

    @Override
    public String familyId() {
        return FAMILY_ID;
    }

    @Override
    public RecipeMap recipeMap() {
        return MachineRecipeMaps.ArcWelder;
    }

    @Override
    public long stateVersion() {
        return ItemMaterialForms.revision();
    }

    @Override
    public List<MachineDisplaySpec> viewerTemplates() {
        List<ViewerTemplate> rawTemplates = ArcWelderRecipes.viewerTemplates();
        if (rawTemplates.isEmpty()) {
            return List.of();
        }
        var specs = new ArrayList<MachineDisplaySpec>(rawTemplates.size());
        for (ViewerTemplate template : rawTemplates) {
            List<TemplateVariant> variants = template.variants();
            if (variants.isEmpty()) {
                continue;
            }
            var recipes = new ArrayList<Recipe>(variants.size());
            for (TemplateVariant variant : variants) {
                recipes.add(variant.recipe());
            }
            var id = Mc.gregtechId(
                    "/arc_welder/" + template.id() + "/" + template.gas().name().toLowerCase(Locale.ROOT));
            specs.add(new MachineDisplaySpec(id, FAMILY_ID, MachineRecipeMaps.ArcWelder, recipes));
        }
        return specs.isEmpty() ? List.of() : List.copyOf(specs);
    }

    @Override
    public List<Recipe> representativeRecipes() {
        return ArcWelderRecipes.viewerRepresentativeRecipes();
    }

    @Override
    public List<Recipe> lookup(FocusQuery query) {
        return MachineFamilySupport.resolveQuery(
                query,
                ArcWelderRecipes::recipesForOutput,
                ArcWelderRecipes::recipesForInput,
                ArcWelderRecipes::recipesForFluid);
    }
}
