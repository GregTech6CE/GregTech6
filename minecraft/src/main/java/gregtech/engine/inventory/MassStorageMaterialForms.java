package gregtech.engine.inventory;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.GTValues;
import gregtech.bridge.stack.StackData;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.registry.GTItems;
import gregtech.engine.material.FormIdentity;
import gregtech.engine.material.ItemMaterialForms;
import gregtech.engine.material.ItemMaterialRegistry;
import gregtech.engine.material.MaterialEquivalence;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;

/** The deliberately narrow GT6 Mass Storage form families, not every form of one material. */
public final class MassStorageMaterialForms {
    private enum Family {
        DUST,
        INGOT,
        WIRE,
        GEM,
        PLATE,
        GEM_PLATE,
        CRUSHED,
        CRUSHED_PURIFIED,
        CRUSHED_CENTRIFUGED,
        RAW,
        VANILLA_RAW
    }

    private record Form(Family family, GTMaterial material, long units) {}

    private MassStorageMaterialForms() {}

    /** Material units represented by one candidate item, or zero when GT6 would reject it. */
    public static long compatibleUnits(ItemStack template, ItemStack candidate) {
        return compatibleUnits(template, candidate, false);
    }

    private static long compatibleUnits(ItemStack template, ItemStack candidate, boolean ignoreNbt) {
        if (template.isEmpty()
                || candidate.isEmpty()
                || (!ignoreNbt && (StackData.hasAnyData(template) || StackData.hasAnyData(candidate)))
                || template.isDamaged()
                || candidate.isDamaged()) return 0;
        Form stored = form(template);
        if (stored == null) return 0;
        // The stored primary fixes one family. Only the offered stack may use an input
        // alias; a pane template must not bridge ordinary plates and gem plates.
        Form offered = form(candidate, stored.family);
        return offered != null && stored.family == offered.family && stored.material == offered.material
                ? offered.units
                : 0;
    }

    /** The stored form's own weight. Unknown items still support exact-item bulk storage. */
    public static long templateUnits(ItemStack template) {
        Form form = form(template);
        return form == null ? 0 : form.units;
    }

    /**
     * Represent a Mass Storage's sub-template remainder as real items on harvest.
     * GT6's {@code getPartialStack} chooses forms from the stored material family;
     * this version may return several stacks so a large block-form remainder does
     * not overflow a single 1.20.1 ItemStack. Any sub-smallest-form residue is not
     * representable by an item, just as in GT6.
     */
    public static List<ItemStack> partialDrops(ItemStack template, long units) {
        Form form = form(template);
        if (form == null || units <= 0) return List.of();
        List<ItemStack> drops = new ArrayList<>();
        if (form.family == Family.WIRE) {
            var wire = ItemMaterialForms.nativeWire("wireGt01", form.material);
            if (wire != null) appendPartial(drops, template, new ItemStack(wire), units);
            return drops;
        }
        if (form.family == Family.VANILLA_RAW) {
            for (var raw : new net.minecraft.world.item.Item[] {
                net.minecraft.world.item.Items.RAW_COPPER,
                net.minecraft.world.item.Items.RAW_IRON,
                net.minecraft.world.item.Items.RAW_GOLD
            }) {
                var candidate = new ItemStack(raw);
                if (compatibleUnits(template, candidate) > 0) {
                    appendPartial(drops, template, candidate, units);
                    break;
                }
            }
            return drops;
        }
        if (form.family == Family.INGOT) {
            appendIngots(drops, template, form.material, units);
            return drops;
        }
        MaterialPrefix[] candidates = switch (form.family) {
            case DUST ->
                new MaterialPrefix[] {
                    MaterialPrefix.dust, MaterialPrefix.dustSmall, MaterialPrefix.dustTiny, MaterialPrefix.dustDiv72
                };
            case GEM -> new MaterialPrefix[] {MaterialPrefix.gem};
            case PLATE -> new MaterialPrefix[] {MaterialPrefix.plate};
            case GEM_PLATE -> new MaterialPrefix[] {MaterialPrefix.plateGem};
            case CRUSHED -> new MaterialPrefix[] {MaterialPrefix.crushedTiny};
            case CRUSHED_PURIFIED -> new MaterialPrefix[] {MaterialPrefix.crushedPurifiedTiny};
            case CRUSHED_CENTRIFUGED -> new MaterialPrefix[] {MaterialPrefix.crushedCentrifugedTiny};
            case RAW -> new MaterialPrefix[] {MaterialPrefix.oreRaw};
            case WIRE, VANILLA_RAW, INGOT -> throw new IllegalStateException("special family handled above");
        };
        long remaining = units;
        for (MaterialPrefix prefix : candidates) {
            // Output policy is explicit. A pane may be returned as a fraction of glass gem plates.
            var candidate =
                    gregtech.engine.material.MaterialUnification.vanillaFormStack(prefix.getName(), form.material);
            if (candidate.isEmpty()) candidate = GTItems.getStack(prefix, form.material);
            remaining -= appendPartial(drops, template, candidate, remaining);
        }
        return drops;
    }

    private static void appendIngots(List<ItemStack> drops, ItemStack template, GTMaterial material, long units) {
        ItemStack ingot = GTItems.getStack(MaterialPrefix.ingot, material);
        ItemStack chunk = GTItems.getStack(MaterialPrefix.chunkGt, material);
        ItemStack nugget = GTItems.getStack(MaterialPrefix.nugget, material);
        long chunkUnits = compatibleUnits(template, chunk);
        long nuggetUnits = compatibleUnits(template, nugget);
        long bulkUnits = units;
        if (chunkUnits > 0 && nuggetUnits > 0) {
            // Reserve nuggets before taking whole ingots or chunks. Nine nuggets
            // equal four chunks, so only zero through eight can improve the remainder.
            for (long reserve = nuggetUnits; reserve < GTValues.U && reserve <= units; reserve += nuggetUnits) {
                if ((units - reserve) % chunkUnits < bulkUnits % chunkUnits) bulkUnits = units - reserve;
            }
        }
        long used = appendPartial(drops, template, ingot, bulkUnits);
        used += appendPartial(drops, chunk, chunkUnits, bulkUnits - used);
        appendPartial(drops, nugget, nuggetUnits, units - used);
    }

    private static long appendPartial(List<ItemStack> drops, ItemStack template, ItemStack candidate, long remaining) {
        return appendPartial(drops, candidate, compatibleUnits(template, candidate), remaining);
    }

    private static long appendPartial(List<ItemStack> drops, ItemStack candidate, long perItem, long remaining) {
        if (perItem <= 0 || remaining < perItem) return 0;
        long count = remaining / perItem;
        long used = count * perItem;
        int maxStack = Math.max(1, candidate.getMaxStackSize());
        while (count > 0) {
            int batch = (int) Math.min(count, maxStack);
            drops.add(candidate.copyWithCount(batch));
            count -= batch;
        }
        return used;
    }

    /** Dump reservations ignore NBT as GT6's ItemStackSet does, but keep family boundaries. */
    public static boolean reserves(ItemStack template, ItemStack candidate) {
        return !template.isEmpty()
                && !candidate.isEmpty()
                && (template.is(candidate.getItem()) && template.getDamageValue() == candidate.getDamageValue()
                        || compatibleUnits(template, candidate, true) > 0);
    }

    private static Form form(ItemStack stack) {
        return form(stack, null);
    }

    private static Form form(ItemStack stack, Family requested) {
        if (stack.isEmpty()) return null;
        var item = stack.getItem();
        // Reservations deliberately ignore stack data; actual insertions reject it above.
        var plain = stack.isDamaged() || StackData.hasAnyData(stack) ? new ItemStack(item) : stack;
        var identity = MaterialEquivalence.pureForm(plain);
        if (identity != null) {
            if (requested == Family.GEM_PLATE && ItemMaterialForms.acceptsAlias(item, identity, "plateGem"))
                return new Form(
                        requested, identity.material(), identity.prefix().getMaterialWeight());
            var prefix = identity.prefix();
            var form = form(prefix.getName(), identity.material(), prefix.getMaterialWeight());
            if (requested == null || form != null && form.family == requested) return form;
        }
        var key = ItemMaterialForms.usableFormOf(plain);
        if (key == null || !key.roles().isEmpty()) return null;
        String prefix = key.name();
        if (prefix.equals("rawVanilla") || prefix.equals("blockRawVanilla") || prefix.startsWith("wireGt")) {
            var data = ItemMaterialRegistry.base(item).orElse(null);
            if (data == null || data.components().size() != 1 || key.material() != data.material()) return null;
            if (prefix.startsWith("wireGt")) {
                var wire = form(prefix, data.material(), data.amount());
                return wire != null && wire.units == data.amount() ? wire : null;
            }
            long units = prefix.equals("rawVanilla") ? GTValues.U : 9 * GTValues.U;
            return data.amount() == 2 * units ? new Form(Family.VANILLA_RAW, data.material(), units) : null;
        }
        if (!(item instanceof BlockItem)) return null;
        var block = MaterialEquivalence.pureBlockForm(plain);
        if (block == null) return null;
        var blockPrefix = block.blockPrefix();
        return form(block.name(), block.material(), blockPrefix.getMaterialWeight());
    }

    private static Form form(String prefix, GTMaterial material, long units) {
        if (material == null || !material.isValid() || units <= 0) return null;
        // Bare wire sizes 01..16 share one family at half a unit per strand.
        int size = FormIdentity.bareWireSize(prefix);
        if (size > 0) return new Form(Family.WIRE, material, size * GTValues.U2);
        Family family = switch (prefix) {
            case "dust", "dustSmall", "dustTiny", "dustDiv72", "blockDust" -> Family.DUST;
            case "ingot", "nugget", "billet", "chunkGt", "blockIngot" -> Family.INGOT;
            case "gem", "blockGem" -> Family.GEM;
            case "plate", "blockPlate" -> Family.PLATE;
            case "plateGem", "blockPlateGem" -> Family.GEM_PLATE;
            case "crushed", "crushedTiny" -> Family.CRUSHED;
            case "crushedPurified", "crushedPurifiedTiny" -> Family.CRUSHED_PURIFIED;
            case "crushedCentrifuged", "crushedCentrifugedTiny" -> Family.CRUSHED_CENTRIFUGED;
            case "oreRaw", "blockRaw" -> Family.RAW;
            default -> null;
        };
        // GT6 Mass Storage intentionally counts raw ore as U, unlike the port's
        // general ore-processing material weights of 2U and 18U.
        if (prefix.equals("oreRaw")) units = GTValues.U;
        else if (prefix.equals("blockRaw")) units = GTValues.U * 9;
        return family == null ? null : new Form(family, material, units);
    }
}
