package gregtech.content.recipe;

import gregtech.content.data.MachineRecipeMaps;
import gregtech.engine.mod.GregTechIdentity;
import gregtech.engine.mod.SetupOnce;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeBuilder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
//? if >=1.21.1 {
/*import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent;
import net.neoforged.neoforge.fluids.FluidStack;
*///?} else {
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.event.lifecycle.FMLLoadCompleteEvent;
//?}

/**
 * Built-in Centrifuge events from GT6 ({@code Loader_Recipes_Handlers} / {@code C}) for
 * eggs, vanilla slime balls, and sticky goo. Runs once on load-complete so existing bootstrap
 * and addon rows retain priority.
 */
@EventBusSubscriber(modid = GregTechIdentity.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public final class BuiltinEventCentrifugeRecipes {
    private static final SetupOnce SETUP = new SetupOnce();

    private BuiltinEventCentrifugeRecipes() {}

    @SubscribeEvent
    public static void loadComplete(FMLLoadCompleteEvent event) {
        java.util.Objects.requireNonNull(event, "load-complete event").enqueueWork(
                BuiltinEventCentrifugeRecipes::registerAfterNativeLoad);
    }

    private static void registerAfterNativeLoad() {
        SETUP.run(() -> {
            ItemStack eggWhite = gtItem("egg_white");
            ItemStack eggYolk = gtItem("egg_yolk");
            ItemStack boneMeal = new ItemStack(Items.BONE_MEAL);
            if (!eggWhite.isEmpty() && !eggYolk.isEmpty()) {
                registerEgg(new ItemStack(Items.EGG), eggWhite, eggYolk, boneMeal);
                registerEgg(gtItem("egg"), eggWhite, eggYolk, boneMeal);
            }

            FluidStack latex = DyeProcessingRecipes.fluid("Latex", 72);
            FluidStack glue = DyeProcessingRecipes.fluid("Glue", 250);
            if (latex != null && !latex.isEmpty() && glue != null && !glue.isEmpty()) {
                add(RecipeBuilder.of(16, 64)
                        .optimize(true)
                        .itemInputs(new ItemStack(Items.SLIME_BALL))
                        .fluidOutputs(latex, glue)
                        .build());
            }
            ItemStack stickyGoo = gtItem("sticky_goo");
            if (!stickyGoo.isEmpty() && glue != null && !glue.isEmpty()) {
                add(RecipeBuilder.of(16, 64)
                        .optimize(true)
                        .itemInputs(stickyGoo)
                        .fluidOutputs(glue.copy())
                        .build());
            }
        });
    }

    private static void registerEgg(ItemStack input, ItemStack eggWhite, ItemStack eggYolk, ItemStack boneMeal) {
        if (input.isEmpty()) return;
        add(RecipeBuilder.of(16, 64)
                .optimize(true)
                .itemInputs(input)
                .itemOutputs(eggWhite.copy(), eggYolk.copy(), boneMeal.copy())
                .chances(10000L, 10000L, 10000L)
                .build());
    }

    private static void add(Recipe recipe) {
        if (recipe != null) MachineRecipeMaps.Centrifuge.addRecipe(recipe);
    }

    private static ItemStack gtItem(String path) {
        Item item = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(GregTechIdentity.MOD_ID, path));
        return item == Items.AIR ? ItemStack.EMPTY : new ItemStack(item);
    }
}
