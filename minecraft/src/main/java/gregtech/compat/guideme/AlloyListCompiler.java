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
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

/**
 * Renders live grouped alloy crucible reactions from {@link GuideBookCatalog#groupedAlloyReactions()} as visual
 * recipe cards with representative icons, fluid/gas participants, and hover tooltips for {@code <gt6ce:AlloyList />}.
 */
final class AlloyListCompiler extends BlockTagCompiler {
    @Override
    public Set<String> getTagNames() {
        return Set.of("gt6ce:AlloyList");
    }

    @Override
    protected void compile(PageCompiler compiler, LytBlockContainer parent, MdxJsxElementFields el) {
        Map<GTMaterial, AlloyRecipeCard.MaterialVisual> visuals = new HashMap<>();
        for (GuideBookCatalog.AlloyGroup group : GuideBookCatalog.groupedAlloyReactions()) {
            parent.append(new AlloyRecipeCard(
                    group, material -> visuals.computeIfAbsent(material.resolve(), AlloyListCompiler::resolveVisual)));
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
                return new AlloyRecipeCard.FluidVisual(
                        fluid, fluidTooltipLines(material, fluidIcon.gas(), GregTechConfig.chemicalFormulas()));
            }
        }
        return new AlloyRecipeCard.ColorVisual(
                material.getColor(), fluidTooltipLines(material, false, GregTechConfig.chemicalFormulas()));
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

    /** Localized tooltip lines for non-solid crucible participants (Air, Lava, gases, and liquids). */
    static List<Component> fluidTooltipLines(GTMaterial rawMaterial, boolean gas, boolean includeFormula) {
        GTMaterial material = rawMaterial.resolve();
        List<Component> lines = new ArrayList<>(5);
        lines.add(MaterialPresentation.name(material).copy().withStyle(ChatFormatting.WHITE));

        String chemical = material.getResolvedTooltipChemical();
        if (includeFormula && chemical != null && !chemical.isEmpty()) {
            lines.add(Component.literal(chemical).withStyle(ChatFormatting.YELLOW));
        }

        lines.add(Component.translatable(gas ? "guideme.gt6ce.alloy.phase.gas" : "guideme.gt6ce.alloy.phase.liquid")
                .withStyle(ChatFormatting.GRAY));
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
