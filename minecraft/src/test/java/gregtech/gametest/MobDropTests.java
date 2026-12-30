package gregtech.gametest;

import gregtech.bridge.platform.Mc;
import gregtech.bridge.stack.NbtCompat;
import gregtech.bridge.stack.StackData;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.loot.MobDropEvents;
import gregtech.content.registry.GTItems;
import gregtech.engine.material.GTMaterialRegistry;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class MobDropTests {
    private MobDropTests() {}

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 20)
    public static void ironToLeadKeepsDropDataAndSkipsStoredContents(GameTestHelper helper) {
        var level = helper.getLevel();
        var plain = new ItemStack(Items.IRON_INGOT, 2);
        var named = plain.copy();
        Mc.setCustomName(named, Component.literal("Lucky"));
        var loaded = named.copy();
        var items = new ListTag();
        items.add(NbtCompat.saveItem(new ItemStack(Items.DIAMOND), level.registryAccess()));
        StackData.update(loaded, tag -> tag.put("Items", items));
        var drops = new ArrayList<ItemEntity>();
        for (var input : List.of(plain, named, loaded)) drops.add(new ItemEntity(level, 0, 0, 0, input.copy()));

        MobDropEvents.apply(new Zombie(level), drops, 0, false);

        var lead = GTItems.getStack(MaterialPrefix.ingot, GTMaterialRegistry.get("Lead"), 2);
        helper.assertTrue(!lead.isEmpty() && ItemStack.matches(drops.get(0).getItem(), lead),
                "ordinary iron drops convert into the same count of lead ingots");
        Mc.setCustomName(lead, Component.literal("Lucky"));
        helper.assertTrue(ItemStack.matches(drops.get(1).getItem(), lead),
                "the conversion preserves the custom name and stack size");
        helper.assertTrue(ItemStack.matches(drops.get(2).getItem(), loaded),
                "an ingot with stored contents must keep its identity and data");
        helper.succeed();
    }
}
