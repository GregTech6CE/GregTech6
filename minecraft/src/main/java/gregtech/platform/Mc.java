package gregtech.platform;

import gregtech.engine.mod.GregTechIdentity;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
//? if >=1.21.1 {
/*import net.minecraft.core.component.DataComponents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.ItemInteractionResult;
*///?} else {
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.MobType;
//?}
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.common.Tags;
*///?} else {
import net.minecraftforge.common.Tags;
import net.minecraftforge.network.NetworkHooks;
//?}
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.lang.StackWalker.Option;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.stream.Stream;
import javax.annotation.Nullable;

/**
 * Platform shim. NeoForge has a class with the same name and the same methods.
 * Each method keeps the behavior of the Forge call it replaces, except {@link #logger()} which
 * uses per-class SLF4J loggers on both loaders.
 */
public final class Mc {
    private Mc() {}


    /** Names the logger after the calling class. */
    public static Logger logger() {
        Class<?> caller = StackWalker.getInstance(Option.RETAIN_CLASS_REFERENCE)
                .walk(frames -> frames.skip(1).findFirst().orElseThrow().getDeclaringClass());
        return LoggerFactory.getLogger(caller);
    }

    public static ResourceLocation gregtechId(String path) {
        return ResourceLocation.fromNamespaceAndPath(
                GregTechIdentity.REGISTRY_NAMESPACE, path.toLowerCase(Locale.ROOT));
    }

    public static ResourceLocation id(String namespace, String path) {
        return ResourceLocation.fromNamespaceAndPath(namespace, path);
    }

    public static ResourceLocation parseId(String id) {
        return ResourceLocation.parse(id);
    }

    public static Item item(ResourceLocation id) {
        return BuiltInRegistries.ITEM.get(id);
    }

    public static ResourceLocation itemId(Item item) {
        return BuiltInRegistries.ITEM.getKey(item);
    }

    public static boolean hasBlock(ResourceLocation id) {
        return BuiltInRegistries.BLOCK.containsKey(id);
    }

    public static Block block(ResourceLocation id) {
        return BuiltInRegistries.BLOCK.get(id);
    }

    public static ResourceLocation blockId(Block block) {
        return BuiltInRegistries.BLOCK.getKey(block);
    }

    public static Fluid fluid(ResourceLocation id) {
        return BuiltInRegistries.FLUID.get(id);
    }

    public static ResourceLocation fluidId(Fluid fluid) {
        return BuiltInRegistries.FLUID.getKey(fluid);
    }

    public static boolean hasFluid(ResourceLocation id) {
        return BuiltInRegistries.FLUID.containsKey(id);
    }

    public static Iterable<Fluid> fluids() {
        return BuiltInRegistries.FLUID;
    }

    public static Iterable<Block> blocks() {
        return BuiltInRegistries.BLOCK;
    }

    public static Iterable<Item> items() {
        return BuiltInRegistries.ITEM;
    }

    public static Stream<Item> itemStream() {
        return BuiltInRegistries.ITEM.stream();
    }

    public static TagKey<Block> oresBlockTag() {
        return Tags.Blocks.ORES;
    }

//? if >=1.21.1 {
/*    public static BlockBehaviour.Properties copyBlockProperties(BlockBehaviour source) {
        return BlockBehaviour.Properties.ofFullCopy(source);
    }

    public static String tagDirectory(String pluralKind) {
        return switch (pluralKind) {
            case "items" -> "item";
            case "blocks" -> "block";
            case "fluids" -> "fluid";
            default -> pluralKind;
        };
    }

    /^* 1.21.1 stores tags under singular directories; callers keep the 1.20.1 plural spelling. ^/
    public static String normalizeTagPath(String path) {
        return path.replace(":tags/items/", ":tags/item/")
                .replace(":tags/blocks/", ":tags/block/")
                .replace(":tags/fluids/", ":tags/fluid/");
    }

    public static String lootTableRoot() {
        return "loot_table";
    }

    public static TagKey<Item> sandstoneItemsTag() {
        return Tags.Items.SANDSTONE_BLOCKS;
    }

    public static boolean isCommonItemTag(ItemStack stack, String path) {
        return stack.is(TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("forge", path)))
                || stack.is(TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("c", path)));
    }
*///?} else {
    public static BlockBehaviour.Properties copyBlockProperties(BlockBehaviour source) {
        return BlockBehaviour.Properties.copy(source);
    }

    public static String tagDirectory(String pluralKind) {
        return pluralKind;
    }

    /** 1.21.1 stores tags under singular directories; callers keep the 1.20.1 plural spelling. */
    public static String normalizeTagPath(String path) {
        return path;
    }

    public static String lootTableRoot() {
        return "loot_tables";
    }

    public static TagKey<Item> sandstoneItemsTag() {
        return Tags.Items.SANDSTONE;
    }

    public static boolean isCommonItemTag(ItemStack stack, String path) {
        return stack.is(TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("forge", path)));
    }
//?}

    public static boolean sameItemData(ItemStack a, ItemStack b) {
//? if >=1.21.1 {
/*        return ItemStack.isSameItemSameComponents(a, b);
*///?} else {
        return ItemStack.isSameItemSameTags(a, b);
//?}
    }

    public static void setCustomName(ItemStack stack, Component name) {
//? if >=1.21.1 {
/*        stack.set(DataComponents.CUSTOM_NAME, name);
*///?} else {
        stack.setHoverName(name);
//?}
    }

    /**
     * The stack a player picks when they middle-click this block.
     *
     * <p>Forge 1.20.1 exposes the hook through {@code IForgeBlockState} and NeoForge 1.21.1 through
     * {@code IBlockStateExtension}; both dispatch to the block's own {@code getCloneItemStack}, and
     * {@code LevelReader} narrows to the 1.20.1 {@code BlockGetter} parameter, so one call serves
     * both nodes.</p>
     */
    public static ItemStack cloneItemStack(BlockState state, @Nullable HitResult target,
            LevelReader level, BlockPos pos, @Nullable Player player) {
        return state.getCloneItemStack(target, level, pos, player);
    }

    public static InteractionResult useBlock(BlockState state, ItemStack stack, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
//? if >=1.21.1 {
/*        ItemInteractionResult itemResult = state.useItemOn(stack, level, player, hand, hit);
        return itemResult == ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION
                ? state.useWithoutItem(level, player, hit)
                : itemResult.result();
*///?} else {
        return state.use(level, player, hand, hit);
//?}
    }

//? if >=1.21.1 {
/*    public static boolean isArthropod(LivingEntity entity) {
        return entity.getType().is(EntityTypeTags.ARTHROPOD);
    }

    public static boolean isUndead(LivingEntity entity) {
        return entity.getType().is(EntityTypeTags.UNDEAD);
    }
*///?} else {
    public static boolean isArthropod(LivingEntity entity) {
        return entity.getMobType() == MobType.ARTHROPOD;
    }

    public static boolean isUndead(LivingEntity entity) {
        return entity.getMobType() == MobType.UNDEAD;
    }
//?}

//? if >=1.21.1 {
/*    public static void openMenu(ServerPlayer player, MenuProvider provider,
            Consumer<RegistryFriendlyByteBuf> extraData) {
        player.openMenu(provider, extraData);
    }
*///?} else {
    public static void openMenu(ServerPlayer player, MenuProvider provider,
            Consumer<FriendlyByteBuf> extraData) {
        NetworkHooks.openScreen(player, provider, extraData);
    }
//?}
}
