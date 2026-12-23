package gregtech.compat.emi;

import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiCraftingRecipe;
import dev.emi.emi.api.render.EmiTexture;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.GeneratedSlotWidget;
import dev.emi.emi.api.widget.WidgetHolder;
import gregtech.api.material.GTMaterial;
import gregtech.compat.common.ElectricToolModularCatalog;
import gregtech.content.item.ChemicalBatteryItem;
import gregtech.content.material.Materials;
import gregtech.content.registry.GTItems;
import gregtech.content.tool.ElectricToolAssembly;
import gregtech.platform.Mc;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import org.jetbrains.annotations.Nullable;

/**
 * Display-only aggregated vanilla-crafting EMI views for dynamic modular and 3x3 direct electric
 * tool assembly.
 *
 * <p>Registers 2 entries per electric tool (28 total: 14 modular + 14 3x3 direct) instead of
 * expanding all 168 materials into thousands of separate crafting pages. Head, battery, and output
 * slots share a deterministic {@link GeneratedSlotWidget} seed so head material, battery chemistry,
 * and assembled tool capacity cycle in lockstep every second. Like EMI's built-in
 * {@code EmiPatternCraftingRecipe}, these cycling views return {@code false} from
 * {@link #supportsRecipeTree()} so EMI keeps recipe-tree / {@code +} transfer focused on the 8
 * static empty-chassis recipes ({@code gt6ce:electric_tools/chassis/*}) rather than binding a
 * single steel/NiCd placeholder into BoM or AE2 pattern encoding.</p>
 */
final class ElectricToolCraftingEmiRecipe extends EmiCraftingRecipe {
    private final ElectricToolAssembly assembly;
    private final List<GTMaterial> materials;
    private final List<EmiStack> headDisplayStacks;
    private final List<ChemicalBatteryItem> batteries;
    private final List<EmiStack> batteryDisplayStacks;
    private final boolean[] headSlotMask;
    private final int batterySlot;
    private final int unique;

    private ElectricToolCraftingEmiRecipe(
            List<EmiIngredient> inputs,
            EmiStack output,
            ResourceLocation id,
            boolean shapeless,
            ElectricToolAssembly assembly,
            List<GTMaterial> materials,
            List<EmiStack> headDisplayStacks,
            List<ChemicalBatteryItem> batteries,
            List<EmiStack> batteryDisplayStacks,
            boolean[] headSlotMask,
            int batterySlot) {
        super(inputs, output, id, shapeless);
        this.assembly = assembly;
        this.materials = materials;
        this.headDisplayStacks = headDisplayStacks;
        this.batteries = batteries;
        this.batteryDisplayStacks = batteryDisplayStacks;
        this.headSlotMask = headSlotMask;
        this.batterySlot = batterySlot;
        this.unique = id.hashCode();
    }

    @Override
    public boolean supportsRecipeTree() {
        return false;
    }

    @Override
    public boolean canFit(int width, int height) {
        return shapeless ? input.size() <= width * height : width == 3 && height == 3;
    }

    @Override
    public void addWidgets(WidgetHolder widgets) {
        widgets.addTexture(EmiTexture.EMPTY_ARROW, 60, 18);
        if (shapeless) {
            widgets.addTexture(EmiTexture.SHAPELESS, 97, 0);
        }
        boolean syncHead = materials.size() > 1;
        boolean syncBattery = batteries.size() > 1 && batterySlot >= 0;
        for (int i = 0; i < 9; i++) {
            int x = (i % 3) * 18;
            int y = (i / 3) * 18;
            if (syncHead && i < headSlotMask.length && headSlotMask[i]) {
                widgets.add(new GeneratedSlotWidget(this::pickHeadStack, unique, x, y));
            } else if (syncBattery && i == batterySlot) {
                widgets.add(new GeneratedSlotWidget(this::pickBatteryStack, unique, x, y));
            } else if (i < input.size()) {
                widgets.addSlot(input.get(i), x, y);
            } else {
                widgets.addSlot(EmiStack.EMPTY, x, y);
            }
        }
        if (syncHead || syncBattery) {
            widgets.add(new GeneratedSlotWidget(this::pickOutputStack, unique, 92, 14)
                    .large(true)
                    .recipeContext(this));
        } else {
            widgets.addSlot(output, 92, 14).large(true).recipeContext(this);
        }
    }

    private EmiIngredient pickHeadStack(Random random) {
        return headDisplayStacks.get(random.nextInt(materials.size()));
    }

    private EmiIngredient pickBatteryStack(Random random) {
        random.nextInt(materials.size());
        return batteryDisplayStacks.get(random.nextInt(batteries.size()));
    }

    private EmiIngredient pickOutputStack(Random random) {
        var chosenMaterial = materials.get(random.nextInt(materials.size()));
        var chosenBattery = batteries.get(random.nextInt(batteries.size()));
        return EmiStack.of(assembly.item().assembled(chosenMaterial, chosenBattery, 0L));
    }

    static void register(EmiRegistry registry) {
        var manager = registry.getRecipeManager();
        boolean includeModular = ElectricToolModularCatalog.isModularActive(manager);
        boolean includeDirect = ElectricToolModularCatalog.isDirectActive(manager);
        if (!includeModular && !includeDirect) return;

        Map<Integer, EmiIngredient> batteryIngredientByTier = new HashMap<>();
        Map<Integer, List<ChemicalBatteryItem>> batteriesByTier = new HashMap<>();
        Map<Integer, List<EmiStack>> batteryDisplayByTier = new HashMap<>();
        Map<gregtech.content.item.ElectricToolItem, EmiStack> chassisByCarrier = new HashMap<>();

        for (var assembly : ElectricToolAssembly.values()) {
            int tier = assembly.definition().tier();
            List<ChemicalBatteryItem> batteries =
                    batteriesByTier.computeIfAbsent(tier, ignored -> assembly.compatibleBatteries());
            if (batteries.isEmpty()) continue;
            List<EmiStack> batteryDisplays = batteryDisplayByTier.computeIfAbsent(
                    tier,
                    ignored -> batteries.stream()
                            .map(ItemStack::new)
                            .map(EmiStack::of)
                            .toList());
            EmiIngredient batteryIngredient = batteryIngredientByTier.computeIfAbsent(tier, ignored -> {
                Ingredient raw = assembly.batteryIngredient();
                return raw.isEmpty() ? EmiStack.EMPTY : EmiIngredient.of(raw);
            });
            if (batteryIngredient.isEmpty()) continue;

            var materials = new ArrayList<GTMaterial>();
            var headDisplays = new ArrayList<EmiStack>();
            var headLookupParts = new ArrayList<EmiIngredient>();
            for (var material : assembly.validMaterials()) {
                var headStack = GTItems.getStack(assembly.inputHeadPrefix(), material, 1);
                Ingredient headRaw = assembly.headIngredient(material);
                if (headStack.isEmpty() || headRaw.isEmpty()) continue;
                materials.add(material);
                headDisplays.add(EmiStack.of(headStack));
                headLookupParts.add(EmiIngredient.of(headRaw));
            }
            if (materials.isEmpty()) continue;

            List<GTMaterial> materialList = List.copyOf(materials);
            List<EmiStack> headDisplayList = List.copyOf(headDisplays);
            EmiIngredient allHeadsIngredient = EmiIngredient.of(headLookupParts);

            GTMaterial representative = materialList.contains(Materials.Steel) ? Materials.Steel : materialList.get(0);
            EmiStack output = EmiStack.of(assembly.item().assembled(representative, assembly.defaultBattery(), 0L));

            EmiStack chassisStack = chassisByCarrier.computeIfAbsent(
                    assembly.chassisCarrierItem(), carrier -> EmiStack.of(carrier.emptyChassis()));

            if (includeModular) {
                var inputs = new ArrayList<EmiIngredient>(assembly.headInputCount() + 2);
                boolean[] headMask = new boolean[9];
                inputs.add(chassisStack);
                for (int i = 0; i < assembly.headInputCount(); i++) {
                    headMask[inputs.size()] = true;
                    inputs.add(allHeadsIngredient);
                }
                int modularBatterySlot = inputs.size();
                inputs.add(batteryIngredient);
                ResourceLocation id =
                        Mc.gregtechId("/" + assembly.modularSummaryRecipeId().getPath());
                registry.addRecipe(new ElectricToolCraftingEmiRecipe(
                        List.copyOf(inputs),
                        output,
                        id,
                        true,
                        assembly,
                        materialList,
                        headDisplayList,
                        batteries,
                        batteryDisplays,
                        headMask,
                        modularBatterySlot));
            }
            if (includeDirect) {
                String[] rows = assembly.rows();
                EmiIngredient[] fixedSlots = buildFixedSlots(assembly, rows);
                if (fixedSlots != null) {
                    boolean[] headMask = new boolean[9];
                    int directBatterySlot = -1;
                    var grid = new ArrayList<EmiIngredient>(9);
                    for (int i = 0; i < 9; i++) {
                        char symbol = rows[i / 3].charAt(i % 3);
                        if (symbol == 'A' || symbol == 'S') {
                            headMask[i] = true;
                            grid.add(allHeadsIngredient);
                        } else if (symbol == 'V') {
                            directBatterySlot = i;
                            grid.add(batteryIngredient);
                        } else {
                            grid.add(fixedSlots[i]);
                        }
                    }
                    ResourceLocation id =
                            Mc.gregtechId("/" + assembly.directSummaryRecipeId().getPath());
                    registry.addRecipe(new ElectricToolCraftingEmiRecipe(
                            List.copyOf(grid),
                            output,
                            id,
                            false,
                            assembly,
                            materialList,
                            headDisplayList,
                            batteries,
                            batteryDisplays,
                            headMask,
                            directBatterySlot));
                }
            }
        }
    }

    private static @Nullable EmiIngredient[] buildFixedSlots(ElectricToolAssembly assembly, String[] rows) {
        var slots = new EmiIngredient[9];
        for (int i = 0; i < 9; i++) {
            char symbol = rows[i / 3].charAt(i % 3);
            if (symbol == ' ' || symbol == 'A' || symbol == 'S' || symbol == 'V') {
                slots[i] = EmiStack.EMPTY;
                continue;
            }
            Ingredient raw = assembly.fixedDisplayIngredient(symbol);
            if (raw.isEmpty()) return null;
            slots[i] = EmiIngredient.of(raw);
        }
        return slots;
    }
}
