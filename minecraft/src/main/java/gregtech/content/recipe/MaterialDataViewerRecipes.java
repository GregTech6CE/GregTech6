/* GregTech-6 Team / Gregorius Techneticies; LGPL-3.0-or-later.
 * Presentation of RecipeMapScannerMolecular, RecipeMapPrinter and RecipeMapReplicator rules. */
package gregtech.content.recipe;

import gregtech.api.material.*;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.engine.material.*;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeMap;
import java.util.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.*;

/** Bounded viewer rows over real registered items; machines still use their current medium's data. */
public final class MaterialDataViewerRecipes {

    private MaterialDataViewerRecipes() {}

    private static boolean registered;
    private static volatile List<Recipe> scans = List.of();
    private static final List<Recipe> REPLICATIONS = new ArrayList<>();

    public static List<Recipe> scans() {
        return scans;
    }

    public static List<Recipe> replications() {
        return Collections.unmodifiableList(REPLICATIONS);
    }

    private static ItemStack medium() {
        var usb = new ItemStack(
                BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse("gt6ce:usb3_stick")));
        if (usb.isEmpty()) throw new IllegalStateException("Missing molecular scanner USB medium");
        return usb;
    }

    static void clearScans() {
        MachineRecipeMaps.ScannerMolecular.removeAll(scans);
        scans = List.of();
    }

    /** A new identity or exclusion changes scanner alternatives even when the ledger is unchanged. */
    static void rebuildScans() {
        clearScans();
        var usb = medium();
        var rows = new ArrayList<Recipe>();
        var forms = new TreeMap<GTMaterial, List<ItemStack>>(
                Comparator.comparingInt(GTMaterial::getId).thenComparing(GTMaterial::getName));
        for (var item : BuiltInRegistries.ITEM) {
            var form = ItemMaterialForms.dynamic(item)
                    ? ItemMaterialForms.itemForm(new ItemStack(item))
                    : ItemMaterialForms.itemForm(item);
            var material = GTMaterialDataRecipes.scannable(form);
            if (material != null)
                forms.computeIfAbsent(material, ignored -> new ArrayList<>()).add(new ItemStack(item));
        }
        for (var entry : forms.entrySet()) {
            var material = entry.getKey();
            var choices = entry.getValue();
            choices.sort(Comparator.comparing(
                    stack -> BuiltInRegistries.ITEM.getKey(stack.getItem()).toString()));
            var scan = GTMaterialDataRecipes.scanner(List.of(choices.get(0), usb), List.of());
            if (scan == null)
                throw new IllegalStateException("Registered scannable form has no scanner recipe: " + material);
            scan.withViewerInputAlternatives(0, choices);
            var added = MachineRecipeMaps.ScannerMolecular.addRecipe(scan, RecipeMap.Registration.DISPLAY);
            if (added != null) rows.add(added);
        }
        scans = List.copyOf(rows);
    }

    public static synchronized int register() {
        if (registered) return 0;
        rebuildScans();
        var usb = medium();
        var materials = new TreeSet<GTMaterial>(
                Comparator.comparingInt(GTMaterial::getId).thenComparing(GTMaterial::getName));
        for (var raw : GTMaterialRegistry.allMaterials()) {
            var material = raw.resolve();
            if (material.isValid() && material.getId() > 0) materials.add(material);
        }
        for (var material : materials) {
            var medium = GTMaterialDataRecipes.withMaterialData(usb, material);
            var replication = GTMaterialDataRecipes.replicator(List.of(medium), List.of());
            if (replication != null) {
                MachineRecipeMaps.Replicator.addRecipe(replication, RecipeMap.Registration.DISPLAY);
                REPLICATIONS.add(replication);
            }
        }
        registered = true;
        return scans.size() + REPLICATIONS.size();
    }
}
