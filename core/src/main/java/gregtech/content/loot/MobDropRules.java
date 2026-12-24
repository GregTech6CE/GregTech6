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

// Adapted vanilla/backported branches of Override_Drops.java.
package gregtech.content.loot;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntUnaryOperator;

/** Minecraft-independent rules for the original vanilla/backported entity branches. */
public final class MobDropRules {
    private MobDropRules() {}

    public enum Kind {
        OTHER,
        ZOMBIE,
        ZOMBIE_VILLAGER,
        PIG_ZOMBIE,
        SPIDER,
        SKELETON,
        WITCH,
        HOGLIN,
        ZOGLIN,
        STRIDER,
        WOLF,
        HORSE,
        DONKEY,
        MULE,
        ZOMBIE_HORSE,
        SKELETON_HORSE,
        SHEEP,
        COW,
        MOOSHROOM,
        PIG,
        CHICKEN,
        RABBIT
    }

    public record Context(
            Kind kind,
            int looting,
            boolean babyAnimal,
            boolean playerKill,
            double jump,
            double health) {
        public Context {
            looting = Math.max(0, looting);
        }
    }

    public record Drop(String spec, int count) {}

    public record Batch(List<Drop> additions, boolean replaceIron) {}

    public record Fixed(Kind kind, String spec, int denominator, boolean playerOnly, boolean beforeRock) {}

    public record Part(Kind kind, String item, int attempts, int denominator) {}

    public static final List<Fixed> FIXED = List.of(
            new Fixed(Kind.ZOMBIE, "tech:bagged_sapling:1", 50, true, true),
            new Fixed(Kind.ZOMBIE, "tech:seed_pouch:1", 50, true, true),
            new Fixed(Kind.ZOMBIE, "v:stick:1", 5, true, false),
            new Fixed(Kind.ZOMBIE, "tech:mud_2:1", 10, true, false),
            new Fixed(Kind.ZOMBIE, "tech:match:1", 20, true, false),
            new Fixed(Kind.PIG_ZOMBIE, "i:stick:Crimson:1", 2, false, true),
            new Fixed(Kind.PIG_ZOMBIE, "v:bone:1", 5, true, false),
            new Fixed(Kind.PIG_ZOMBIE, "i:rockGt:Gold:1", 10, true, false),
            new Fixed(Kind.PIG_ZOMBIE, "tech:match:1", 20, true, false));
    public static final List<Part> PARTS = List.of(
            new Part(Kind.COW, "cow_hoof", 4, 100),
            new Part(Kind.COW, "cow_horn", 2, 100),
            new Part(Kind.MOOSHROOM, "cow_hoof", 4, 100),
            new Part(Kind.MOOSHROOM, "cow_horn", 2, 100),
            new Part(Kind.HOGLIN, "hoglin_tusk", 2, 100),
            new Part(Kind.ZOGLIN, "hoglin_tusk", 2, 200),
            new Part(Kind.HORSE, "horse_hoof", 4, 100),
            new Part(Kind.DONKEY, "donkey_hoof", 4, 100),
            new Part(Kind.MULE, "mule_hoof", 4, 100),
            new Part(Kind.ZOMBIE_HORSE, "horse_hoof", 4, 200),
            new Part(Kind.SKELETON_HORSE, "horse_hoof", 4, 200));
    // Leave the former three milk rolls empty; removing them must not increase arrow drops.
    private static final int EMPTY_ROLLS = 3;
    public static final List<String> SKELETON_RARE = List.of(
            "i:arrowGtWood:Bronze:1",
            "i:arrowGtWood:Bronze:1",
            "i:arrowGtWood:Bronze:1",
            "i:arrowGtWood:DamascusSteel:1");
    public static final int SKELETON_RARE_ROLLS = EMPTY_ROLLS + SKELETON_RARE.size();

    public static int rareBound(int looting) {
        return (int) Math.max(36L, 144L - 3L * looting);
    }

    public static int partChance(int looting, int denominator) {
        return (int) Math.min(denominator, 26L + 5L * Math.max(0, looting));
    }

    public static boolean horse(Kind kind) {
        return kind == Kind.HORSE
                || kind == Kind.DONKEY
                || kind == Kind.MULE
                || kind == Kind.ZOMBIE_HORSE
                || kind == Kind.SKELETON_HORSE;
    }

    public static Batch additions(Context context, IntUnaryOperator random) {
        int rotation = random.applyAsInt(rareBound(context.looting));
        var drops = new ArrayList<Drop>();
        Kind kind = context.kind;
        boolean replaceIron = kind != Kind.OTHER && kind != Kind.RABBIT;
        if (context.babyAnimal) return new Batch(List.of(), true);
        int loot = context.looting;
        switch (kind) {
            case PIG_ZOMBIE -> {
                fixed(drops, context, random, kind, true);
                if (context.playerKill) {
                    if (random.applyAsInt(2) == 0)
                        add(drops, random.applyAsInt(2) == 0 ? "i:rockGt:Netherrack:1" : "v:flint:1", 1);
                    fixed(drops, context, random, kind, false);
                }
            }
            case ZOMBIE, ZOMBIE_VILLAGER -> {
                if (context.playerKill) {
                    fixed(drops, context, random, Kind.ZOMBIE, true);
                    if (random.applyAsInt(2) == 0)
                        add(drops, random.applyAsInt(2) == 0 ? "i:rockGt:Stone:1" : "v:flint:1", 1);
                    fixed(drops, context, random, Kind.ZOMBIE, false);
                    if (kind == Kind.ZOMBIE_VILLAGER) {
                        add(drops, "tech:dusty_guide_book:1", 1 + random.applyAsInt(3));
                    }
                }
            }
            case SPIDER -> {
                if (!context.playerKill) chance(drops, random, 4, "v:spider_eye:1");
            }
            case SKELETON -> {
                if (context.playerKill && rotation == 0) {
                    int roll = random.applyAsInt(SKELETON_RARE_ROLLS) - EMPTY_ROLLS;
                    if (roll >= 0) add(drops, SKELETON_RARE.get(roll), 1);
                }
            }
            case WITCH -> {
                if (context.playerKill || rotation == 0)
                    add(drops, "tech:loot_bottle:1", 1 + random.applyAsInt(loot + 1));
            }
            case HOGLIN, ZOGLIN -> parts(drops, random, context);
            case HORSE, DONKEY, MULE -> parts(drops, random, context);
            case ZOMBIE_HORSE, SKELETON_HORSE -> {
                int count = 1 + random.applyAsInt(3) + (loot > 0 ? random.applyAsInt(loot + 1) : 0);
                if (random.applyAsInt(Math.max(1, 10 - (int) (context.jump * 10))) == 0)
                    count += 1 + random.applyAsInt(loot + 1) / 2;
                if (random.applyAsInt(Math.max(1, 30 - (int) context.health)) == 0)
                    count += 1 + random.applyAsInt(loot + 1) / 2;
                add(drops, kind == Kind.ZOMBIE_HORSE ? "v:rotten_flesh:1" : "v:bone:1", count);
                parts(drops, random, context);
            }
            case COW, MOOSHROOM -> {
                parts(drops, random, context);
            }
            case RABBIT -> {
                if (random.applyAsInt(100) <= 10 + loot) add(drops, "v:carrot:1", 1);
            }
            // Modern Minecraft already supplies the original optional sheep-meat backport.
            default -> {}
        }
        return new Batch(List.copyOf(drops), replaceIron);
    }

    private static void chance(List<Drop> drops, IntUnaryOperator random, int bound, String spec) {
        if (random.applyAsInt(bound) == 0) add(drops, spec, 1);
    }

    private static void fixed(
            List<Drop> drops, Context context, IntUnaryOperator random, Kind kind, boolean beforeRock) {
        for (var row : FIXED)
            if (row.kind == kind && row.beforeRock == beforeRock && (!row.playerOnly || context.playerKill))
                chance(drops, random, row.denominator, row.spec);
    }

    private static void parts(List<Drop> drops, IntUnaryOperator random, Context context) {
        for (var row : PARTS)
            if (row.kind == context.kind)
                for (int i = 0; i < row.attempts; i++)
                    if (random.applyAsInt(row.denominator) < partChance(context.looting, row.denominator))
                        add(drops, "tech:" + row.item + ":1", 1);
    }

    private static void add(List<Drop> drops, String spec, int count) {
        if (count > 0) drops.add(new Drop(spec, count));
    }

    public static boolean headlessArrow(int looting, IntUnaryOperator random) {
        return random.applyAsInt(Math.max(4, looting * 2 + 4)) < 3;
    }
}
