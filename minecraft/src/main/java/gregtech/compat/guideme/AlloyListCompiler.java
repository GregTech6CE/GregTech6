package gregtech.compat.guideme;

import gregtech.GregTechConfig;
import gregtech.api.material.GTMaterial;
import gregtech.content.book.AlloyGuidePlan;
import gregtech.content.book.GuideBookCatalog;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.registry.GTFluids;
import gregtech.content.registry.GTItems;
import gregtech.engine.material.MaterialPresentation;
import guideme.compiler.IndexingContext;
import guideme.compiler.IndexingSink;
import guideme.compiler.PageCompiler;
import guideme.compiler.tags.BlockTagCompiler;
import guideme.document.block.LytBlockContainer;
import guideme.libs.mdast.mdx.model.MdxJsxElementFields;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

/**
 * Renders live grouped alloy crucible reactions from {@link GuideBookCatalog#groupedAlloyReactions()} as visual
 * recipe cards with merged substitute-material routes, slot count badges, required crucible temperatures, and
 * dynamically evaluated wrapped hover tooltips for {@code <gt6ce:AlloyList />}.
 */
final class AlloyListCompiler extends BlockTagCompiler {
    static final int MAX_TOOLTIP_WIDTH = 180;

    @Override
    public Set<String> getTagNames() {
        return Set.of("gt6ce:AlloyList");
    }

    @Override
    protected void compile(PageCompiler compiler, LytBlockContainer parent, MdxJsxElementFields el) {
        Map<GTMaterial, AlloyRecipeCard.MaterialVisual> visuals = new HashMap<>();
        for (GuideBookCatalog.AlloyGroup group : GuideBookCatalog.groupedAlloyReactions()) {
            parent.append(new AlloyRecipeCard(
                    group,
                    material -> visuals.computeIfAbsent(material.resolve(), AlloyListCompiler::resolveVisual),
                    GregTechConfig::chemicalFormulas,
                    lines -> GuideMeTooltips.wrapForScreen(lines, MAX_TOOLTIP_WIDTH)));
        }
    }

    @Override
    public void index(IndexingContext indexer, MdxJsxElementFields el, IndexingSink sink) {}

    private static AlloyRecipeCard.MaterialVisual resolveVisual(GTMaterial material) {
        AlloyGuidePlan.IconChoice choice = AlloyGuidePlan.resolveIcon(
                material, prefix -> hasMaterialItem(prefix, material), field -> GTFluids.stillFluid(field) != null);

        if (choice instanceof AlloyGuidePlan.ItemIcon itemIcon) {
            ItemStack stack = GTItems.getStack(itemIcon.prefix(), material, 1);
            if (!stack.isEmpty()) {
                return new AlloyRecipeCard.ItemVisual(stack);
            }
        } else if (choice instanceof AlloyGuidePlan.FluidIcon fluidIcon) {
            Fluid fluid = resolveFluid(fluidIcon);
            if (fluid != null && fluid != Fluids.EMPTY) {
                return new AlloyRecipeCard.FluidVisual(fluid, material, fluidIcon.gas());
            }
        }
        return new AlloyRecipeCard.ColorVisual(material.getColor(), material);
    }

    private static boolean hasMaterialItem(MaterialPrefix prefix, GTMaterial material) {
        var holder = GTItems.getObject(prefix, material);
        return holder != null
                && holder.isPresent()
                && !GTItems.getStack(prefix, material, 1).isEmpty();
    }

    private static Fluid resolveFluid(AlloyGuidePlan.FluidIcon icon) {
        return switch (icon.kind()) {
            case VANILLA_WATER -> Fluids.WATER;
            case VANILLA_LAVA -> Fluids.LAVA;
            case REGISTERED_FLUID -> GTFluids.stillFluid(icon.fluidField());
        };
    }

    /** Localized tooltip lines for fluid/gas crucible participants (Air, Lava, gases, and liquids). */
    static List<Component> fluidTooltipLines(GTMaterial rawMaterial, boolean gas, boolean includeFormula) {
        return materialTooltipLines(rawMaterial, Boolean.valueOf(gas), includeFormula);
    }

    /** Localized tooltip lines for color-swatch fallbacks without asserting a fluid/gas phase. */
    static List<Component> fallbackTooltipLines(GTMaterial rawMaterial, boolean includeFormula) {
        return materialTooltipLines(rawMaterial, null, includeFormula);
    }

    /** Computes the tooltip width budget for alloy cards via {@link GuideMeTooltips#maxTooltipWidth(int, int)}. */
    static int tooltipMaxWidth(int screenWidth) {
        return GuideMeTooltips.maxTooltipWidth(screenWidth, MAX_TOOLTIP_WIDTH);
    }

    private static List<Component> materialTooltipLines(
            GTMaterial rawMaterial, @Nullable Boolean gasPhase, boolean includeFormula) {
        GTMaterial material = rawMaterial.resolve();
        List<Component> lines = new ArrayList<>(5);
        lines.add(MaterialPresentation.name(material).copy().withStyle(ChatFormatting.WHITE));

        String chemical = material.getResolvedTooltipChemical();
        if (includeFormula && chemical != null && !chemical.isEmpty()) {
            lines.add(Component.literal(chemical).withStyle(ChatFormatting.YELLOW));
        }

        if (gasPhase != null) {
            lines.add(Component.translatable(
                            gasPhase ? "guideme.gt6ce.alloy.phase.gas" : "guideme.gt6ce.alloy.phase.liquid")
                    .withStyle(ChatFormatting.GRAY));
        }
        lines.add(Component.translatable("guideme.gt6ce.alloy.melting", String.valueOf(material.getMeltingPoint()))
                .append(Component.literal(" · "))
                .append(Component.translatable(
                        "guideme.gt6ce.alloy.boiling", String.valueOf(material.getBoilingPoint())))
                .withStyle(ChatFormatting.GRAY));

        if (AlloyGuidePlan.isAirBlastMaterial(material)) {
            lines.add(Component.translatable("guideme.gt6ce.alloy.air_blast").withStyle(ChatFormatting.AQUA));
        }
        return List.copyOf(lines);
    }
}
