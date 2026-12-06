package gregtech.mixin;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.stream.Stream;
import net.minecraft.client.gui.screens.recipebook.RecipeCollection;
import net.minecraft.client.searchtree.FullTextSearchTree;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
//? if >=1.21.1 {
/*import net.minecraft.client.searchtree.SearchTree;
import org.spongepowered.asm.mixin.injection.Redirect;
*///?} else {
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.ModifyArg;
//?}

@Mixin(FullTextSearchTree.class)
public abstract class RecipeBookSearchMixin<T> {
//? if >=1.21.1 {
    /*@Redirect(
            method = "<init>",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/client/searchtree/SearchTree;plainText(Ljava/util/List;Ljava/util/function/Function;)Lnet/minecraft/client/searchtree/SearchTree;"),
            require = 0)
    private SearchTree<T> gregtech$deduplicateRecipeTerms(List<T> contents, Function<T, Stream<String>> filler) {
        if (contents.isEmpty() || !(contents.get(0) instanceof RecipeCollection)) {
            return SearchTree.plainText(contents, filler);
        }
        return SearchTree.plainText(contents, gregtech$deduplicate(filler));
    }
*///?} else {
    @Shadow
    @Final
    private List<T> contents;

    @ModifyArg(
            method = "refresh()V",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/client/searchtree/PlainTextSearchTree;create(Ljava/util/List;Ljava/util/function/Function;)Lnet/minecraft/client/searchtree/PlainTextSearchTree;"),
            index = 1,
            require = 0)
    private Function<T, Stream<String>> gregtech$deduplicateRecipeTerms(Function<T, Stream<String>> filler) {
        if (contents.isEmpty() || !(contents.get(0) instanceof RecipeCollection)) return filler;
        return gregtech$deduplicate(filler);
    }
//?}

    @Unique
    private static <E> Function<E, Stream<String>> gregtech$deduplicate(Function<E, Stream<String>> filler) {
        return collection -> {
            var seen = new HashSet<String>();
            // Match the suffix array's case folding, and pass the first occurrence to the original builder.
            return filler.apply(collection).sequential().filter(text -> seen.add(text.toLowerCase(Locale.ROOT)));
        };
    }
}
