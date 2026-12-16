/* Copyright GregTech-6 Team / Gregorius Techneticies; LGPL-3.0-or-later.
 * MultiTileEntityMold/Basin/Faucet/Crossing.addToolTips, with native saved item shape data. */
package gregtech.client;

import gregtech.content.block.machine.MoldItemData;
import gregtech.content.data.MaterialPrefix;
import gregtech.engine.machine.CrucibleSpec;
import gregtech.engine.machine.crucible.MoldShapes;
import gregtech.engine.prefix.BlockMaterialPrefix;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;

public final class SmelteryCompanionTooltips {
    private static final MoldShapes.Recipe BLOCK_SOLID_RECIPE = new MoldShapes.Recipe(null, true);

    private SmelteryCompanionTooltips() {}

    /** Unified localization key shared by mold item tooltips and Jade across all shapes and blockSolid. */
    public static String shapeTranslationKey(MoldShapes.Recipe recipe) {
        if (recipe.blockSolid()) {
            return "itemGroup.gt6ce." + BlockMaterialPrefix.blockSolid.getRegistryName();
        }
        MaterialPrefix prefix = recipe.itemPrefix();
        // The pinned original billet tab is English even in its Chinese language file.
        return prefix == MaterialPrefix.billet
                ? "jade.gt6ce.mold.shape.billet"
                : "itemGroup.gt6ce." + prefix.getRegistryName();
    }

    public static String shapeDisplayFallback(MoldShapes.Recipe recipe) {
        return recipe.blockSolid()
                ? BlockMaterialPrefix.blockSolid.getDisplayName()
                : recipe.itemPrefix().getDisplayName();
    }

    private static Component shapeName(MoldShapes.Recipe recipe) {
        return Component.translatableWithFallback(shapeTranslationKey(recipe), shapeDisplayFallback(recipe));
    }

    public static void appendMold(ItemStack stack, CrucibleSpec spec, List<Component> tooltip) {
        MoldShapes.CastingPlan plan = MoldShapes.plan(MoldItemData.shape(stack));
        if (plan.isEmpty())
            tooltip.add(Component.translatable("gt.lang.recipes.mold.select").withStyle(ChatFormatting.AQUA));
        else tooltip.add(formatMoldSummary(plan));
        appendInteract(tooltip, true);
        appendHeat(spec, tooltip, true);
        add(tooltip, "tooltip.gt6ce.smeltery.tool.pincers", ChatFormatting.DARK_GRAY);
        add(tooltip, "gt.lang.use.monkey.wrench.to.toggle.auto.inputs", ChatFormatting.DARK_GRAY);
        add(tooltip, "gt.lang.use.soft.hammer.to.reset", ChatFormatting.DARK_GRAY);
    }

    public static Component formatMoldSummary(MoldShapes.CastingPlan plan) {
        MutableComponent outputs = Component.empty();
        for (int i = 0; i < plan.outputs().size(); i++) {
            if (i > 0) outputs.append(" + ");
            MoldShapes.Entry entry = plan.outputs().get(i);
            if (entry.count() > 1) outputs.append(entry.count() + "× ");
            outputs.append(shapeName(entry.recipe()));
        }
        return Component.translatable("gt.lang.recipes.mold")
                .append(" ")
                .append(outputs)
                .append(" ")
                .append(Component.literal("(")
                        .append(Component.translatable(
                                "tooltip.gt6ce.ui.units", MaterialTooltips.displayUnits(plan.requiredMaterialUnits())))
                        .append(")")
                        .withStyle(ChatFormatting.WHITE))
                .withStyle(ChatFormatting.AQUA);
    }

    public static Component formatBasinSummary() {
        return Component.translatable("gt.lang.recipes.mold")
                .append(" ")
                .append(shapeName(BLOCK_SOLID_RECIPE))
                .withStyle(ChatFormatting.AQUA);
    }

    public static void appendMoldBasin(CrucibleSpec spec, List<Component> tooltip) {
        tooltip.add(formatBasinSummary());
        appendInteract(tooltip, true);
        appendHeat(spec, tooltip, true);
        add(tooltip, "tooltip.gt6ce.smeltery.tool.pincers", ChatFormatting.DARK_GRAY);
    }

    public static void appendCrucibleFaucet(CrucibleSpec spec, List<Component> tooltip) {
        appendInteract(tooltip, false);
        appendHeat(spec, tooltip, false);
        add(tooltip, "gt.lang.use.monkey.wrench.to.toggle.auto.inputs", ChatFormatting.DARK_GRAY);
        add(tooltip, "gt.lang.use.soft.hammer.to.reset", ChatFormatting.DARK_GRAY);
    }
    /** Crossing defines no specialized rows in the original. */
    public static void appendCrucibleCrossing(CrucibleSpec spec, List<Component> tooltip) {}

    private static void appendInteract(List<Component> tooltip, boolean top) {
        var line = Component.translatable("gt.lang.nogui.rightclick.interact");
        if (top)
            line.append(" (").append(Component.translatable("gt.lang.face.top")).append(")");
        tooltip.add(line.withStyle(ChatFormatting.GOLD));
    }

    private static void appendHeat(CrucibleSpec spec, List<Component> tooltip, boolean contact) {
        if (spec.acidProof()) add(tooltip, "gt.lang.proof.acid", ChatFormatting.GOLD);
        tooltip.add(Component.translatable("gt.lang.hazard.meltdown")
                .append(" (" + spec.meltDownTemperatureK() + " K)")
                .withStyle(ChatFormatting.DARK_RED));
        if (contact) add(tooltip, "gt.lang.hazard.contact", ChatFormatting.DARK_RED);
    }

    private static void add(List<Component> tooltip, String key, ChatFormatting color) {
        tooltip.add(Component.translatable(key).withStyle(color));
    }
}
