package gregtech.compat.jei;
import gregtech.engine.mod.GregTechIdentity;


import gregtech.engine.recipe.*;
import gregtech.client.gui.RecipeGuiLayout;
import gregtech.engine.fluid.FluidDisplayBinding;
//? if >=1.21.1 {
/*import mezz.jei.api.neoforge.NeoForgeTypes;
*///?} else {
import mezz.jei.api.forge.ForgeTypes;
//?}
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.IRecipeSlotBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.ingredients.IIngredientType;
import mezz.jei.api.recipe.*;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.fluids.FluidStack;
*///?} else {
import net.minecraftforge.fluids.FluidStack;
//?}
import java.util.Locale;

/** Compact shared GUI components with native JEI ingredients and recipe indexing. */
public final class RecipeMapCategory implements IRecipeCategory<Recipe> {
    private static final ThreadLocal<RecipeMapCategory> INDEXING = new ThreadLocal<>();
//? if >=1.21.1 {
    /*private static final IIngredientType<FluidStack> FLUID_STACK = NeoForgeTypes.FLUID_STACK;
*///?} else {
    private static final IIngredientType<FluidStack> FLUID_STACK = ForgeTypes.FLUID_STACK;
//?}

    private final RecipeMap map;
    private final RecipeType<Recipe> type;
    private IDrawable background;
    private final IDrawable icon;
    private final IGuiHelper helper;
    private final java.util.Map<java.util.List<ItemStack>, java.util.List<ItemStack>> unitAliases = new java.util.IdentityHashMap<>();
    private java.util.Map<gregtech.engine.material.ItemMaterialForm, java.util.List<net.minecraft.world.item.Item>> formAliases;
    private long materialRevision = -1;
    private java.util.List<ItemStack> unitAliases(Recipe.MaterialInputDisplay unit) {
        long revision = gregtech.engine.material.ItemMaterialRegistry.compositionRevision();
        if (revision != materialRevision) {
            unitAliases.clear();
            formAliases = gregtech.engine.material.ItemMaterialForms.aliases();
            materialRevision = revision;
        }
        return unitAliases.computeIfAbsent(unit.alternatives(),
                alternatives -> gregtech.compat.common.MaterialUnitAliases.physicalAlternatives(alternatives, formAliases));
    }
    public RecipeMapCategory(IGuiHelper helper,RecipeMap map,ItemStack icon) {
        this.map=map;
        type=recipeType(map);
        this.helper=helper;
        background=helper.createBlankDrawable(140,96);
        this.icon=helper.createDrawableItemStack(icon);

    }
    /** JEI fixes dimensions per category; choose the smallest bounds containing its actual rows. */
    public void fitRecipes(java.util.List<Recipe> recipes) {
        var size = RecipeGuiLayout.fit(map, recipes);
        background = helper.createBlankDrawable(size.width(), size.height());
    }

    /** JEI synchronously calls setRecipe for the ingredient index during addRecipes. */
    void indexRecipes(Runnable registration) {
        var previous = INDEXING.get();
        INDEXING.set(this);
        try {
            registration.run();
        } finally {
            if (previous == null) INDEXING.remove();
            else INDEXING.set(previous);
        }
    }
    public static RecipeType<Recipe> recipeType(RecipeMap map) {
        return RecipeType.create(GregTechIdentity.REGISTRY_NAMESPACE,map.internalName.toLowerCase(Locale.ROOT),Recipe.class);
    }
    @Override public RecipeType<Recipe> getRecipeType() {return type;}
    @Override public Component getTitle() {return Component.translatableWithFallback(map.internalName, map.displayName);}
    @Override public IDrawable getBackground() {return background;}
    @Override public IDrawable getIcon() {return icon;}
    @Override public void setRecipe(IRecipeLayoutBuilder builder,Recipe recipe,IFocusGroup focuses) {
        var layout = INDEXING.get() == this ? null : new RecipeGuiLayout(map, recipe);
        addSide(builder,true,recipe.itemInputs,recipe.fluidInputs,recipe,layout);
        addSide(builder,false,recipe.itemOutputs,recipe.fluidOutputs,recipe,layout);
    }
    private void addSide(IRecipeLayoutBuilder builder, boolean input, ItemStack[] items, FluidStack[] fluids,
                         Recipe recipe, @Nullable RecipeGuiLayout layout) {
        var role=input?RecipeIngredientRole.INPUT:RecipeIngredientRole.OUTPUT;
        boolean visual = layout != null;
        for (int i=0;i<items.length;i++) {
            if (items[i]==null||items[i].isEmpty()) continue;
            var itemRole=input&&recipe.isCatalystInput(i)?RecipeIngredientRole.CATALYST:role;
            var itemSlot = slot(builder, layout, itemRole, input, false, i);
            var unit = input ? recipe.materialInputDisplay(i) : null;
            if (unit != null) {
                itemSlot.addItemStack(items[i].copyWithCount(1));
                if (visual) itemSlot
                        .setCustomRenderer(mezz.jei.api.constants.VanillaTypes.ITEM_STACK, new MaterialUnitRenderer(unit.amount()))
                        .addTooltipCallback((view, tooltip) -> tooltip.addAll(gregtech.client.MaterialUnitDisplay.tooltip(unit)));
                var aliases = unitAliases(unit);
                if (!aliases.isEmpty()) builder.addInvisibleIngredients(itemRole).addItemStacks(aliases);
                continue;
            }
            var choices=input?recipe.viewerInputAlternatives(i):java.util.List.<ItemStack>of();
            if (input && recipe.itemTag(i) == null && !recipe.exactItemInputs && !recipe.hasItemInputGuard(i)) {
                var displayed = choices.isEmpty() ? java.util.List.of(items[i]) : choices;
                var expanded = new java.util.ArrayList<ItemStack>();
                for (var candidate : displayed) {
                    var preferred = gregtech.engine.material.MaterialUnification.canonical(candidate);
                    if (preferred.getItem() != candidate.getItem()) expanded.add(preferred);
                    expanded.add(candidate);
                }
                choices = expanded;
            }
            if (choices.isEmpty()){if (!input||recipe.itemTag(i)==null)itemSlot.addItemStack(items[i]);}else itemSlot.addItemStacks(choices);
            if (!input || recipe.itemTag(i) == null) {
                var aliases = gregtech.content.recipe.CrucibleDisplayItems.isCrucible(map)
                        ? gregtech.content.recipe.CrucibleDisplayItems.aliases(items[i])
                        : gregtech.engine.material.MaterialDisplayBinding.alternatives(items[i]);
                if (!aliases.isEmpty()) builder.addInvisibleIngredients(itemRole).addItemStacks(aliases);
            }
            if (visual) {
                var inputNote=input?recipe.viewerInputNote(i):"";
                if (!inputNote.isEmpty()) itemSlot.addTooltipCallback((view,tooltip)->tooltip.add(
                        Component.translatable(inputNote)));
                int chance=recipe.getOutputChance(i);
                boolean showChance=!input&&(chance<10000||gregtech.engine.addon.ExclusiveOutputMaps.enabled(map));
                if (showChance) itemSlot.addTooltipCallback((view,tooltip)->tooltip.add(
                        Component.translatable("gt6ce.jei.chance",chance/100.0).withStyle(net.minecraft.ChatFormatting.YELLOW)));
            }
        }
        for (int i=0;i<fluids.length;i++) {
            var fluid=fluids[i];
            if (fluid==null||fluid.getFluid()==net.minecraft.world.level.material.Fluids.EMPTY) continue;
            boolean presence=input&&recipe.isPresenceFluidInput(i);
            boolean catalyst=input&&(presence||recipe.isCatalystFluidInput(i));
            var fluidRole=catalyst?RecipeIngredientRole.CATALYST:role;
            var fluidSlot = slot(builder, layout, fluidRole, input, true, i);
            for (var shown : input ? recipe.viewerFluidInputAlternatives(i) : java.util.List.of(fluid)) {
                var level = net.minecraft.client.Minecraft.getInstance().level;
                var display = FluidDisplayBinding.display(shown, level == null ? null : level.registryAccess());
                if (input) {
                    var containers = gregtech.engine.fluid.FluidContainerDisplayBinding.containers(shown);
                    if (!containers.isEmpty()) builder.addInvisibleIngredients(fluidRole).addItemStacks(containers);
                }
                if (!display.isEmpty()) fluidSlot.addItemStack(display);
                else {
                    fluidSlot.addIngredient(FLUID_STACK, shown);
                    if (visual) fluidSlot.setFluidRenderer(Math.max(1000, shown.getAmount()), false, 16, 16);
                }
                builder.addInvisibleIngredients(fluidRole).addIngredient(FLUID_STACK, shown);
                // Generic creative proxies still find all compatible fluid variants via U/R.
                if (!display.isEmpty()) {
                    builder.addInvisibleIngredients(fluidRole).addItemStack(new ItemStack(display.getItem()));
                }
            }
            if (visual) {
                fluidSlot.addTooltipCallback((view,tooltip)->tooltip.add(gregtech.engine.fluid.FluidUnits.text("gt6ce.fluid.amount",presence?0:fluid.getAmount())));
                if (catalyst) fluidSlot.addTooltipCallback((view,tooltip)->tooltip.add(gregtech.engine.fluid.FluidUnits.text(
                        presence ? "gt6ce.jei.fluid_presence" : "gt6ce.jei.catalyst")));
            }
        }
    }

    private static IRecipeSlotBuilder slot(IRecipeLayoutBuilder builder, @Nullable RecipeGuiLayout layout,
                                           RecipeIngredientRole role, boolean input, boolean fluid, int index) {
        if (layout == null) return builder.addSlot(role, 0, 0);
        var point = layout.point(input, fluid, index);
        return builder.addSlot(role, point.x(), point.y()).setSlotName(role.name() + (fluid ? "_fluid_" : "_item_") + index);
    }
    @Override public void draw(Recipe recipe,IRecipeSlotsView slots,GuiGraphics graphics,double mouseX,double mouseY) {
        new RecipeGuiLayout(map, recipe).draw(graphics);
    }
    @Override public java.util.List<Component> getTooltipStrings(Recipe recipe,IRecipeSlotsView slots,double mouseX,double mouseY) {
        if (map==gregtech.content.data.MachineRecipeMaps.Anvil || map==gregtech.content.data.MachineRecipeMaps.AnvilBendBig || map==gregtech.content.data.MachineRecipeMaps.AnvilBendSmall) {
            for (int i=0;i<recipe.itemInputs.length;i++) if (recipe.itemInputs[i]==null || recipe.itemInputs[i].isEmpty()) {
                var point=new RecipeGuiLayout(map,recipe).point(true,false,i);
                if (mouseX>=point.x()&&mouseX<point.x()+16&&mouseY>=point.y()&&mouseY<point.y()+16)
                    return java.util.List.of(Component.translatable("gt6ce.jei.empty_workpiece"));
            }
        }
        return java.util.List.of();
    }
}
