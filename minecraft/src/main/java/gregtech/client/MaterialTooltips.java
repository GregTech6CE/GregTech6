package gregtech.client;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.GTValues;
import gregtech.api.material.MaterialComponent;
import gregtech.api.material.MaterialProperty;
import gregtech.api.mod.ModData;
import gregtech.bridge.platform.Mc;
import gregtech.content.block.BlockMaterialWeights;
import gregtech.content.block.stone.StoneVariant;
import gregtech.content.data.GregTechConstants;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.data.ModReferences;
import gregtech.content.recipe.ShapelessRecipeTooltipIndex;
import gregtech.engine.machine.FurnaceFuelValue;
import gregtech.engine.material.FormIdentity;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.ItemComposition;
import gregtech.engine.material.ItemMaterialForms;
import gregtech.engine.material.ItemMaterialRegistry;
import gregtech.engine.material.MaterialPresentation;
import gregtech.engine.mod.GregTechIdentity;
import gregtech.engine.prefix.BlockMaterialPrefix;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import org.jetbrains.annotations.Nullable;

/**
 * GregTech-style material item tooltips (mirrors GT6 {@code GT_API_Proxy_Client} material section).
 */
public final class MaterialTooltips {
    private MaterialTooltips() {}

    public static void append(
            ItemStack stack, GTMaterial material, MaterialPrefix prefix, List<Component> tooltip, TooltipFlag flag) {
        appendWithMaterials(stack, material, components(stack), prefix, tooltip, flag);
    }

    public static void appendBlock(
            ItemStack stack,
            GTMaterial material,
            BlockMaterialPrefix prefix,
            List<Component> tooltip,
            TooltipFlag flag) {
        var components = components(stack);
        if (components.isEmpty() && prefix == BlockMaterialPrefix.oreSmall)
            components = BlockMaterialWeights.contained(material, prefix);
        appendWithMaterials(stack, material, components, null, tooltip, flag);
    }

    /** Decorative stone blocks ({@link gregtech.content.block.stone.GTStoneBlock}). */
    public static void appendStoneBlock(
            ItemStack stack,
            GTMaterial material,
            StoneVariant variant,
            boolean slab,
            List<Component> tooltip,
            TooltipFlag flag) {
        appendWithMaterials(stack, material, components(stack), null, tooltip, flag);
    }

    private static void appendWithMaterials(
            ItemStack stack,
            GTMaterial material,
            List<MaterialComponent> materials,
            @Nullable MaterialPrefix prefix,
            List<Component> tooltip,
            TooltipFlag flag) {
        GTMaterial mat = material.resolve();
        if (mat.getId() <= 0) {
            appendComponents(materials, tooltip, flag);
            return;
        }

        if (prefix != null) appendToolStats(mat, tooltip);

        if (prefix != null
                && java.util.Arrays.stream(gregtech.engine.tool.GTToolType.values())
                        .anyMatch(type -> type.headPrefix() == prefix && type.requiresHeadAssembly())) {
            var handle = gregtech.content.tool.OriginalToolMaterials.requiredHandleMaterial(mat);
            if (handle != null)
                tooltip.add(Component.translatable("gt.lang.needs.handle")
                        .append(MaterialPresentation.name(handle))
                        .withStyle(ChatFormatting.YELLOW));
        }

        if (mat == gregtech.content.material.generated.OreMaterials.Pyrite) {
            tooltip.add(
                    Component.translatable("tooltip.gt6ce.pyrite.fools_gold").withStyle(ChatFormatting.YELLOW));
        }

        appendFuelValue(FurnaceFuelValue.getBurnValue(stack), tooltip);
        appendFlammableTooltip(mat, tooltip);

        String chemical = mat.getResolvedTooltipChemical();
        if (gregtech.GregTechConfig.chemicalFormulas() && chemical != null && !chemical.isEmpty()) {
            tooltip.add(Component.literal(chemical).withStyle(ChatFormatting.YELLOW));
        }

        if (prefix != null) {
            List<Integer> shapeless = ShapelessRecipeTooltipIndex.inputAmounts(prefix, mat);
            if (!shapeless.isEmpty()) {

                tooltip.add(
                        Component.translatable("tooltip." + GregTechIdentity.REGISTRY_NAMESPACE + ".shapeless_recipes")
                                .append(Component.literal(shapeless.toString()).withStyle(ChatFormatting.WHITE))
                                .withStyle(ChatFormatting.AQUA));
            }
        }

        appendComponents(materials, tooltip, flag);

        if (flag.isAdvanced() && prefix != null) {
            var form = FormIdentity.item(prefix, mat);
            String tag = gregtech.engine.material.MaterialTagNames.tagPath(form);
            if (tag != null)
                tooltip.add(Component.translatable("tooltip.gt6ce.material_tag", "forge:" + tag)
                        .withStyle(ChatFormatting.DARK_GRAY));
            GTMaterial target =
                    prefix == MaterialPrefix.oreRaw ? mat.getTargetCrushingMaterial() : mat.getTargetPulverMaterial();
            if (target.resolve() != mat)
                tooltip.add(Component.translatable(
                                prefix == MaterialPrefix.oreRaw
                                        ? "tooltip.gt6ce.crushing_result"
                                        : "tooltip.gt6ce.pulver_result",
                                MaterialPresentation.name(target))
                        .withStyle(ChatFormatting.GRAY));
        }
        appendSourceModTooltip(tooltip, mat);
    }

    private static List<MaterialComponent> components(ItemStack stack) {
        return ItemMaterialRegistry.get(stack).map(ItemComposition::components).orElse(List.of());
    }

    private static void appendComponents(
            List<MaterialComponent> components, List<Component> tooltip, TooltipFlag flag) {
        if (components.isEmpty() || !gregtech.GregTechConfig.materialDetails()) return;
        if (!flag.isAdvanced()) {
            tooltip.add(Component.translatable("tooltip.gt6ce.f3h_hint").withStyle(ChatFormatting.DARK_GRAY));
            return;
        }
        tooltip.add(Component.translatable("tooltip.gt6ce.contained_materials").withStyle(ChatFormatting.DARK_AQUA));
        for (var component : components) tooltip.add(containedMaterialLine(component.material(), component.amount()));
    }

    public static void appendSourceModTooltip(List<Component> tooltip, GTMaterial mat) {
        ModData source = mat.getSourceMod();
        if (source == null || source == ModReferences.UNKNOWN) {

            tooltip.add(Component.translatable("tooltip." + GregTechIdentity.REGISTRY_NAMESPACE + ".material_from_gt")
                    .withStyle(ChatFormatting.BLUE));
            return;
        }
        if (source == ModReferences.MC) {

            tooltip.add(Component.translatable("tooltip." + GregTechIdentity.REGISTRY_NAMESPACE + ".vanilla_material")
                    .withStyle(ChatFormatting.BLUE));
            return;
        }
        if ((source == ModReferences.GT || source == ModReferences.GAPI) && isPeriodicTableElement(mat)) {

            tooltip.add(Component.translatable(
                            "tooltip." + GregTechIdentity.REGISTRY_NAMESPACE + ".material_from_periodic_table")
                    .withStyle(ChatFormatting.BLUE));
            return;
        }
        if (source == ModReferences.GT || source == ModReferences.GAPI) {

            tooltip.add(Component.translatable("tooltip." + GregTechIdentity.REGISTRY_NAMESPACE + ".material_from_gt")
                    .withStyle(ChatFormatting.BLUE));
            return;
        }
        var owners = gregtech.engine.addon.AddonMaterials.owners(mat);
        if (owners.size() > 1) {
            tooltip.add(Component.translatable(
                            "tooltip." + GregTechIdentity.REGISTRY_NAMESPACE + ".material_from_addons",
                            String.join(", ", owners))
                    .withStyle(ChatFormatting.BLUE));
            return;
        }
        String sourceKey = gregtech.engine.material.GTMaterialRegistry.isCoreMaterial(mat)
                // Version-specific branch.
                ? "tooltip." + GregTechIdentity.REGISTRY_NAMESPACE + ".material_from_mod"
                : "tooltip." + GregTechIdentity.REGISTRY_NAMESPACE + ".material_from_addon";
        tooltip.add(Component.translatable(sourceKey, source.name).withStyle(ChatFormatting.BLUE));
    }

    private static boolean isPeriodicTableElement(GTMaterial mat) {
        return GTMaterialRegistry.isPeriodicTableElement(mat);
    }

    public static void appendForeign(
            ItemStack stack, gregtech.engine.material.ItemComposition data, List<Component> tooltip, TooltipFlag flag) {
        appendRecoveryState(stack, tooltip, flag);
        var form = gregtech.engine.material.MaterialEquivalence.processingForm(stack);
        if (form != null) {
            appendWithMaterials(stack, form.material(), data.components(), form.prefix(), tooltip, flag);
            return;
        }
        GTMaterial mat = data.material();
        if (mat.getId() <= 0) {
            appendComponents(data.components(), tooltip, flag);
            return;
        }

        String chemical = data.components().size() == 1 ? mat.getResolvedTooltipChemical() : "";
        if (gregtech.GregTechConfig.chemicalFormulas() && chemical != null && !chemical.isEmpty()) {
            tooltip.add(Component.literal(chemical).withStyle(ChatFormatting.YELLOW));
        }

        if (data.components().size() == 1) {
            appendFuelTooltip(mat, ItemMaterialForms.processingPrefix(stack.getItem()), data.amount(), tooltip);
            appendFlammableTooltip(mat, tooltip);
        }
        appendComponents(data.components(), tooltip, flag);

        tooltip.add(Component.translatable(
                        Mc.itemId(stack.getItem()).getNamespace().equals("minecraft")
                                ? "tooltip.gt6ce.vanilla_material"
                                : "tooltip.gt6ce.foreign_material")
                .withStyle(ChatFormatting.BLUE));
    }

    private static void appendRecoveryState(ItemStack stack, List<Component> tooltip, TooltipFlag flag) {
        if (!flag.isAdvanced()) return;
        if (stack.isDamaged())
            tooltip.add(Component.translatable("tooltip.gt6ce.composition_scaled_damage")
                    .withStyle(ChatFormatting.GRAY));
        var rejection = gregtech.engine.material.ItemMaterialRegistry.recoveryRejection(stack);
        String key = switch (rejection) {
            case NO_COMPOSITION, NO_COMPONENTS -> "tooltip.gt6ce.composition_nonmaterial";
            case STORED_CONTENTS -> "tooltip.gt6ce.composition_stored_contents";
            case UNSUPPORTED_CONTAINER -> "tooltip.gt6ce.composition_container";
            default -> null;
        };
        if (key != null) tooltip.add(Component.translatable(key).withStyle(ChatFormatting.GRAY));
    }

    public static Component containedMaterialLine(GTMaterial mat, long amount) {
        if (!mat.isValid()) {
            return Component.empty();
        }
        double weightKg = weightKg(mat, amount);
        long frac = ((long) (weightKg * 1000)) % 1000;

        Component kelvin = Component.translatable("tooltip." + GregTechIdentity.REGISTRY_NAMESPACE + ".ui.unit.kelvin")
                .withStyle(ChatFormatting.RED);
        Component melting = Component.translatable(
                        "tooltip." + GregTechIdentity.REGISTRY_NAMESPACE + ".material.melting_point",
                        Component.literal(String.valueOf(mat.getMeltingPoint())).withStyle(ChatFormatting.WHITE),
                        kelvin)
                .withStyle(ChatFormatting.AQUA);
        Component boiling = Component.translatable(
                        "tooltip." + GregTechIdentity.REGISTRY_NAMESPACE + ".material.boiling_point",
                        Component.literal(String.valueOf(mat.getBoilingPoint())).withStyle(ChatFormatting.WHITE),
                        kelvin)
                .withStyle(ChatFormatting.AQUA);
        Component weight = Component.translatable(
                        "tooltip." + GregTechIdentity.REGISTRY_NAMESPACE + ".material.weight",
                        Component.literal(formatWeight(weightKg, frac)).withStyle(ChatFormatting.WHITE),
                        Component.translatable("tooltip." + GregTechIdentity.REGISTRY_NAMESPACE + ".ui.unit.kilogram")
                                .withStyle(ChatFormatting.YELLOW))
                .withStyle(ChatFormatting.AQUA);

        return Component.translatable(
                        "tooltip." + GregTechIdentity.REGISTRY_NAMESPACE + ".material.contained_line",
                        Component.literal(displayUnits(amount)).withStyle(ChatFormatting.WHITE),
                        MaterialPresentation.name(mat).copy().withStyle(ChatFormatting.YELLOW),
                        melting,
                        boiling,
                        weight)
                .withStyle(ChatFormatting.WHITE);
    }

    /** {@code (g/cm³ × amount × 0.111 - /U  -> kg}, same as GT6 {@code OreDictMaterial#getWeight}. */
    public static double weightKg(GTMaterial material, long amount) {
        return weightKg(material, amount, material.getDensity());
    }

    public static double weightKg(GTMaterial material, long amount, double densityGPerCm3) {
        return gregtech.engine.material.MaterialMass.kilograms(densityGPerCm3, amount);
    }

    public static String displayUnits(long amount) {
        if (amount < 0) {
            return "?.???";
        }
        long digits = ((amount % GTValues.U) * 1000) / GTValues.U;
        return (amount / GTValues.U) + "." + pad3(digits);
    }

    public static String pad3(long digits) {
        if (digits < 1) return "000";
        if (digits < 10) return "00" + digits;
        if (digits < 100) return "0" + digits;
        return Long.toString(digits);
    }

    private static String formatWeight(double whole, long frac) {
        long w = (long) whole;
        return w + "." + pad3(frac);
    }

    /** Material tool quality, speed, and durability. */
    public static void appendToolStats(GTMaterial mat, List<Component> tooltip) {
        if (!mat.hasToolStats()) return;
        tooltip.add(Component.translatable(
                        "tooltip.gt6ce.tool_stats",
                        mat.getToolQuality(),
                        formatSpeed(mat.getToolSpeed()),
                        mat.getToolDurability())
                .withStyle(ChatFormatting.BLUE));
    }

    private static String formatSpeed(float speed) {
        if (Math.abs(speed - Math.round(speed)) < 0.001F) {
            return String.format(Locale.ROOT, "%.1f", speed);
        }
        return String.format(Locale.ROOT, "%s", speed);
    }

    public static void appendFuelTooltip(
            GTMaterial material, @Nullable MaterialPrefix prefix, long amount, List<Component> tooltip) {
        appendFuelValue(FurnaceFuelValue.getBurnValue(material, prefix, amount), tooltip);
    }

    private static void appendFuelValue(long burnValue, List<Component> tooltip) {
        if (burnValue <= 0) {
            return;
        }
        long heat = burnValue * GregTechConstants.EU_PER_FURNACE_TICK;
        tooltip.add(Component.empty()
                .append(Component.translatable("tooltip." + GregTechIdentity.REGISTRY_NAMESPACE + ".fuel_value.label")
                        .withStyle(ChatFormatting.RED))
                .append(Component.translatable(
                                "tooltip." + GregTechIdentity.REGISTRY_NAMESPACE + ".fuel_value.amount",
                                burnValue,
                                heat,
                                Component.translatable("gt.td.short.energy.heat")
                                        .withStyle(ChatFormatting.RED))
                        .withStyle(ChatFormatting.WHITE)));
    }

    public static void appendFlammableTooltip(GTMaterial material, List<Component> tooltip) {
        if (material.resolve().has(MaterialProperty.FLAMMABLE)) {

            tooltip.add(Component.translatable("tooltip." + GregTechIdentity.REGISTRY_NAMESPACE + ".flammable")
                    .withStyle(ChatFormatting.RED));
        }
    }
}
