package gregtech.content.item;

import gregtech.bridge.item.TooltipItem;
import gregtech.bridge.stack.StackData;
import gregtech.compat.guideme.GuideMeBridge;
import gregtech.content.block.BookShelfBlock;
import gregtech.content.book.GuideBookCatalog;
import gregtech.engine.mod.GregTechIdentity;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChiseledBookShelfBlock;

/** Opens the {@code gt6ce:guide} GuideME guidebook, optionally targeting a specific manual page. */
public final class GuideBookItem extends Item implements TooltipItem {

    public static final String PAGE_KEY = "gt.guide.page";
    private static final String PAGE_PREFIX = GregTechIdentity.REGISTRY_NAMESPACE + ":";

    public GuideBookItem(Properties properties) {
        super(properties);
    }

    public static @Nullable String pageOf(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        String page = StackData.getString(stack, PAGE_KEY, "").trim();
        return page.isEmpty() ? null : page;
    }

    private static String localPagePath(String page) {
        return page.startsWith(PAGE_PREFIX) ? page.substring(PAGE_PREFIX.length()) : page;
    }

    @Override
    public Component getName(ItemStack stack) {
        String page = pageOf(stack);
        if (page != null) {
            var entry = GuideBookCatalog.byPagePath(localPagePath(page));
            if (entry.isPresent()) return Component.translatable(entry.get().langKey());
        }
        return super.getName(stack);
    }

    @Override
    public boolean doesSneakBypassUse(ItemStack stack, LevelReader level, BlockPos pos, Player player) {
        Block block = level.getBlockState(pos).getBlock();
        return block instanceof BookShelfBlock || block instanceof ChiseledBookShelfBlock;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide && !GuideMeBridge.openGuide(player, pageOf(stack))) {
            player.displayClientMessage(
                    Component.translatable("message.gt6ce.guide_book.missing_guideme")
                            .withStyle(ChatFormatting.YELLOW),
                    false);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendTooltip(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        String page = pageOf(stack);
        if (page != null && GuideBookCatalog.byPagePath(localPagePath(page)).isPresent()) {
            tooltip.add(Component.translatable("item.gt6ce.guide_book").withStyle(ChatFormatting.GRAY));
        } else {
            tooltip.add(Component.translatable("item.gt6ce.guide_book.tooltip").withStyle(ChatFormatting.GRAY));
        }
        if (!GuideMeBridge.isLoaded()) {
            tooltip.add(Component.translatable("item.gt6ce.guide_book.missing_guideme_tooltip")
                    .withStyle(ChatFormatting.YELLOW));
        }
    }
}
