package gregtech.engine.machine.crucible;

import gregtech.api.material.GTMaterial;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.material.Materials;
import gregtech.content.registry.GTBlocks;
import gregtech.content.tool.UtilityToolRules;
import gregtech.engine.material.FormIdentity;
import gregtech.engine.material.ItemMaterialForms;
import gregtech.engine.material.ItemMaterialRegistry;
import gregtech.engine.material.MaterialEquivalence;
import gregtech.engine.prefix.BlockMaterialPrefix;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;

/** Resolves single-item crucible inputs independently of bulk recycling permissions. */
public final class CrucibleItemInput {
    private CrucibleItemInput() {}

    /** Loose feed can react while solid. Other items stay intact until one component reaches its melting point. */
    public static List<CrucibleMaterialStack> parseReady(ItemStack stack, long temperatureK) {
        var parts = parse(stack);
        if (parts.isEmpty()) return parts;
        for (var part : parts) {
            if (temperatureK >= part.material.getMeltingPoint()) return parts;
        }
        var form = MaterialEquivalence.processingForm(stack);
        if (form != null && form.prefix() == MaterialPrefix.scrapGt) return parts;
        return isDust(stack, form) ? parts : List.of();
    }

    public static boolean isDust(ItemStack stack) {
        return isDust(stack, MaterialEquivalence.processingForm(stack));
    }

    private static boolean isDust(ItemStack stack, FormIdentity form) {
        if (form != null && UtilityToolRules.dust(form.name())) return true;
        if (!(stack.getItem() instanceof BlockItem item)) return false;
        var block = ItemMaterialForms.nativeBlockForm(item);
        if (block != null) return block.blockPrefix() == BlockMaterialPrefix.blockDust;
        // Black sands use a direct blockDust binding; a tag alias alone is not loose feed.
        var dust = ItemMaterialForms.usableFormOf(stack);
        if (dust == null || dust.blockPrefix() != BlockMaterialPrefix.blockDust) return false;
        var data = ItemMaterialRegistry.base(item).orElse(null);
        if (data == null || data.components().size() != 1 || data.material() != dust.material()) return false;
        var bound = GTBlocks.getObject(BlockMaterialPrefix.blockDust, dust.material());
        return bound != null && bound.isPresent() && bound.get() == item.getBlock();
    }

    public static List<CrucibleMaterialStack> parse(ItemStack stack) {
        List<CrucibleMaterialStack> result = new ArrayList<>();
        if (stack.isEmpty() || ItemMaterialRegistry.hasStoredContents(stack)) return result;
        // Small ores have no registered recovery components; their crucible payload is the block weight.
        var item = stack.getItem();
        var block = ItemMaterialForms.nativeBlockForm(item);
        if (block != null
                && block.blockPrefix() == BlockMaterialPrefix.oreSmall
                && ItemMaterialRegistry.base(item).isEmpty()) {
            if (ItemMaterialForms.usableFormOf(stack) == null) return result;
            result.add(CrucibleMaterialStack.of(
                    block.material(), block.blockPrefix().getMaterialWeight()));
            return result;
        }
        // Vanilla raw items and their storage blocks use the same GT6 ore payload.
        if (!ItemMaterialRegistry.canMelt(stack)) return result;
        var raw = vanillaOre(stack);
        if (raw != null) {
            result.add(raw);
            return result;
        }

        var data = ItemMaterialRegistry.get(stack).orElse(null);
        if (data == null) return result;
        // Crushing is a processing rule rather than an alternative source of physical components.
        var prefix = ItemMaterialForms.processingPrefix(item);
        if (prefix == MaterialPrefix.oreVanillastone || prefix == MaterialPrefix.oreRaw) {
            result.add(ore(data.material(), 1));
        } else if (prefix == MaterialPrefix.oreDense) {
            result.add(ore(data.material(), 2));
        } else if (block != null && block.blockPrefix() == BlockMaterialPrefix.blockRaw) {
            result.add(ore(data.material(), 9));
        } else {
            for (var component : data.components())
                CrucibleMaterialStack.of(component.material(), component.amount())
                        .addToList(result);
        }
        return result;
    }

    private static CrucibleMaterialStack ore(GTMaterial material, long count) {
        return CrucibleInputRules.ore(material, count);
    }

    /** Only overworld ores of the three vanilla raw metals use the GT6 crushing payload. */
    private static CrucibleMaterialStack vanillaOre(ItemStack stack) {
        if (ItemMaterialForms.origin(stack.getItem()) != ItemMaterialForms.Origin.UNIFICATION) return null;
        var form = ItemMaterialForms.usableFormOf(stack);
        if (form == null) return null;
        var material = form.material();
        if (material != Materials.Iron && material != Materials.Copper && material != Materials.Gold) return null;
        return switch (form.name()) {
            case "ore" -> "stone".equals(form.hostId()) || "deepslate".equals(form.hostId()) ? ore(material, 1) : null;
            case "rawVanilla" -> ore(material, 1);
            case "blockRawVanilla" -> ore(material, 9);
            default -> null;
        };
    }

    public static boolean isValid(ItemStack stack) {
        return !parse(stack).isEmpty();
    }
}
