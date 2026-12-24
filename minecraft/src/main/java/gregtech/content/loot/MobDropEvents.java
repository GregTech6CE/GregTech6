/**
 * Copyright (c) 2025 GregTech-6 Team
 *
 * This file is part of GregTech.
 *
 * GregTech is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Lesser General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * GregTech is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with GregTech. If not, see <http://www.gnu.org/licenses/>.
 */

// Adapted from Override_Drops.java and the LOWEST LivingDrops listener in GT_Proxy.
package gregtech.content.loot;

import gregtech.api.material.*;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.tool.OriginalToolMaterials;
import gregtech.engine.material.*;
import java.util.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.*;
import net.minecraft.world.entity.animal.horse.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.*;
import net.minecraft.world.entity.monster.hoglin.Hoglin;
import net.minecraft.world.item.*;

/** Original default-enabled mob drops, on the authoritative server drop collection. */
public final class MobDropEvents {
    private MobDropEvents() {}

    public static MobDropRules.Kind kind(LivingEntity entity) {
        if (entity instanceof ZombifiedPiglin) return MobDropRules.Kind.PIG_ZOMBIE;
        if (entity instanceof ZombieVillager) return MobDropRules.Kind.ZOMBIE_VILLAGER;
        if (entity instanceof Zombie) return MobDropRules.Kind.ZOMBIE;
        if (entity instanceof Spider) return MobDropRules.Kind.SPIDER;
        if (entity instanceof AbstractSkeleton) return MobDropRules.Kind.SKELETON;
        if (entity instanceof Witch) return MobDropRules.Kind.WITCH;
        if (entity instanceof Hoglin) return MobDropRules.Kind.HOGLIN;
        if (entity instanceof Zoglin) return MobDropRules.Kind.ZOGLIN;
        if (entity instanceof Strider) return MobDropRules.Kind.STRIDER;
        if (entity instanceof Wolf) return MobDropRules.Kind.WOLF;
        if (entity instanceof ZombieHorse) return MobDropRules.Kind.ZOMBIE_HORSE;
        if (entity instanceof SkeletonHorse) return MobDropRules.Kind.SKELETON_HORSE;
        if (entity instanceof Donkey) return MobDropRules.Kind.DONKEY;
        if (entity instanceof Mule) return MobDropRules.Kind.MULE;
        if (entity instanceof AbstractHorse) return MobDropRules.Kind.HORSE;
        if (entity instanceof MushroomCow) return MobDropRules.Kind.MOOSHROOM;
        if (entity instanceof Cow) return MobDropRules.Kind.COW;
        if (entity instanceof Sheep) return MobDropRules.Kind.SHEEP;
        if (entity instanceof Pig) return MobDropRules.Kind.PIG;
        if (entity instanceof Chicken) return MobDropRules.Kind.CHICKEN;
        if (entity instanceof Rabbit) return MobDropRules.Kind.RABBIT;
        return MobDropRules.Kind.OTHER;
    }

    public static void apply(LivingEntity dead, Collection<ItemEntity> drops, int looting, boolean playerKill) {
        String type = dead.getClass().getSimpleName().toLowerCase(java.util.Locale.ROOT);
        if (type.equals("entitytflichminion") || type.equals("entityskeletonboss")) return;
        var random = dead.getRandom();
        var kind = kind(dead);
        double jump = dead instanceof AbstractHorse horse ? gregtech.platform.Mc.horseJumpStrength(horse) : 0;
        var context = new MobDropRules.Context(
                kind,
                looting,
                dead instanceof Animal && dead.isBaby(),
                playerKill,
                jump,
                dead.getMaxHealth());
        var batch = MobDropRules.additions(context, random::nextInt);
        for (var addition : batch.additions()) {
            var stack = resolved(addition);
            if (!stack.isEmpty()) drops.add(entity(dead, stack));
        }
        drops.removeIf(Objects::isNull);
        for (var item : drops) {
            var stack = item.getItem();
            if (stack.isEmpty()) continue;
            if (!playerKill) {
                if (woodTool(stack)) stack = new ItemStack(Items.STICK);
                else if (stoneTool(stack)) stack = new ItemStack(Items.STICK, 2);
            }
            if (stack.is(Items.ARROW) && MobDropRules.headlessArrow(looting, random::nextInt)) {
                var headless = GTLootTables.stackOf("i:arrowGtWood:Empty:1");
                if (!headless.isEmpty()) stack = preservingMetadata(stack, headless, stack.getCount());
            }
            if (batch.replaceIron() || type.startsWith("entitygaia")) {
                var lead = lead(stack);
                if (!lead.isEmpty()) stack = preservingMetadata(stack, lead, stack.getCount());
            }
            item.setItem(stack);
        }
        if (dead instanceof Mob mob && mob.isPersistenceRequired() && mob.hasCustomName()) {
            var tag = new ItemStack(Items.NAME_TAG);
            gregtech.platform.Mc.setCustomName(tag, mob.getCustomName());
            drops.add(entity(dead, tag));
        }
    }
    // ST.set(..., checkNBT=false) keeps source stack metadata during item replacement.
    private static ItemStack preservingMetadata(ItemStack source, ItemStack target, int count) {
        var result = target.copyWithCount(count);
        gregtech.engine.stack.StackData.copyAll(source, result);
        return result;
    }

    public static ItemStack resolved(MobDropRules.Drop drop) {
        var stack = GTLootTables.stackOf(drop.spec()).copy();
        if (!stack.isEmpty()) {
            stack.setCount(drop.count());
        }
        return stack;
    }

    private static ItemEntity entity(LivingEntity dead, ItemStack stack) {
        return new ItemEntity(dead.level(), dead.getX(), dead.getY(), dead.getZ(), stack);
    }

    private static boolean woodTool(ItemStack s) {
        return s.is(Items.WOODEN_SWORD)
                || s.is(Items.WOODEN_PICKAXE)
                || s.is(Items.WOODEN_SHOVEL)
                || s.is(Items.WOODEN_AXE)
                || s.is(Items.WOODEN_HOE);
    }

    private static boolean stoneTool(ItemStack s) {
        return s.is(Items.STONE_SWORD)
                || s.is(Items.STONE_PICKAXE)
                || s.is(Items.STONE_SHOVEL)
                || s.is(Items.STONE_AXE)
                || s.is(Items.STONE_HOE);
    }

    public static ItemStack lead(ItemStack stack) {
        var form = MaterialEquivalence.form(stack);
        // Vanilla composition rows describe recovery amounts, without a form prefix.
        if (form == null && stack.is(Items.IRON_INGOT))
            form = new MaterialEquivalence.Form(MaterialPrefix.ingot, GTMaterialRegistry.get("Iron"));
        if (form == null && stack.is(Items.IRON_NUGGET))
            form = new MaterialEquivalence.Form(MaterialPrefix.nugget, GTMaterialRegistry.get("Iron"));
        if (form == null || !OriginalToolMaterials.inFamily(form.material(), "AnyIronOrSteel")) return ItemStack.EMPTY;
        var prefix = form.prefix();
        if (prefix != MaterialPrefix.plate
                && prefix != MaterialPrefix.ingot
                && prefix != MaterialPrefix.chunkGt
                && prefix != MaterialPrefix.nugget) return ItemStack.EMPTY;
        return gregtech.content.registry.GTItems.getStack(prefix, GTMaterialRegistry.get("Lead"), 1);
    }
}
